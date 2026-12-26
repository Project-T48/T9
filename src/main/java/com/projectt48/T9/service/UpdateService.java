package com.projectt48.T9.service;

import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.interfaces.UpdateServiceListener;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.records.Countdown;
import com.projectt48.T9.records.DdnsEngineSetting;
import com.projectt48.logFacility.LogAPI;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.projectt48.T9.service.ServiceUserService.updateAndGetListUserEnable;
import static com.projectt48.T9.service.SettingService.getConfigurationSetting;

public class UpdateService {

    private static final UpdateService instanceUpdateService = new UpdateService();
    private static final String CHANNEL = LogChannel.globalLog.getValue();

    private final List<UpdateServiceListener> listeners = new CopyOnWriteArrayList<>();
    private final Map<String, List<String>> activeDomainsPerUser = new ConcurrentHashMap<>();
    private final Map<String, Long> cycleDurationSeconds = new ConcurrentHashMap<>();
    private final Map<String, Long> timeRemaining = new ConcurrentHashMap<>();
    private ScheduledExecutorService scheduler;
    // écrit par le fil du moteur, lu par l'interface : volatile, sans quoi un écran peut voir un état périmé
    private volatile SyncState currentStatus = SyncState.STOPPED;
    private volatile boolean stopRequested = false;

    /**
     * Change à chaque démarrage et à chaque arrêt. Un cycle retient la génération qui l'a lancé : arrêté
     * puis relancé pendant qu'il tournait, le moteur ne reçoit plus rien de lui — ni état IDLE, ni
     * minuteries remises à zéro.
     */
    private final AtomicLong generation = new AtomicLong();

    /**
     * Vrai dès qu'un cycle est confié à l'ordonnanceur, jusqu'à sa fin. L'horloge ne décompte ni ne lance
     * rien pendant ce temps : un tick déjà en file et la mise à jour forcée pouvaient lancer deux cycles
     * sur les mêmes utilisateurs. Un indicateur neuf à chaque démarrage.
     */
    private volatile AtomicBoolean cycleInFlight = new AtomicBoolean();

    /**
     * Les domaines en cours de traitement. Le cycle et une mise à jour demandée peuvent viser le même : à
     * deux, ils créeraient deux fois un enregistrement manquant. Le second venu passe son tour.
     */
    private final Set<String> domainsInProgress = ConcurrentHashMap.newKeySet();

    /** Ce que devient une mise à jour demandée pour un domaine. */
    public enum DomainUpdate { STARTED, ALREADY_RUNNING, USER_INACTIVE }

    private UpdateService() {
    }

    public static UpdateService getInstanceUpdateService() {
        return instanceUpdateService;
    }

    // ==========================================================================
    // API PUBLIQUE POUR L'ORCHESTRATEUR (CONTRÔLE DE LA MÉMOIRE A CHAUD)
    // ==========================================================================

    public synchronized void startUserClock(String idUser, long delayInSeconds) {
        this.cycleDurationSeconds.put(idUser, delayInSeconds);
        this.timeRemaining.put(idUser, delayInSeconds);
        refreshUiCountdown();
    }

    public synchronized void stopUserClock(String idUser) {
        this.cycleDurationSeconds.remove(idUser);
        this.timeRemaining.remove(idUser);
        refreshUiCountdown();
    }

    public boolean isUserClockTracking(String idUser) {
        return this.cycleDurationSeconds.containsKey(idUser);
    }

    private void refreshUiCountdown() {
        final Countdown snapshot = snapshot();
        notifyListeners(l -> l.onCountdownTick(snapshot));
    }

    private Countdown snapshot() {
        final DdnsEngineSetting engine = engineSetting();
        final boolean anyFrozen = timeRemaining.entrySet().stream()
                .anyMatch(entry -> isFrozen(engine, entry.getKey(), entry.getValue()));
        return new Countdown(new ConcurrentHashMap<>(timeRemaining), new ConcurrentHashMap<>(cycleDurationSeconds), anyFrozen);
    }

    private boolean isFrozen(DdnsEngineSetting engine, String idUser, long remaining) {
        final Long cycle = cycleDurationSeconds.get(idUser);
        return cycle != null && remaining <= engine.freezeSecondsFor(cycle);
    }

    // ==========================================================================
    // GESTION DES ÉCOUTEURS & CONFIGURATION
    // ==========================================================================
    public void addListener(UpdateServiceListener listener) {
        listeners.add(listener);
        try {
            listener.onStatusChanged(currentStatus);
            listener.onCountdownTick(snapshot());
        } catch (RuntimeException e) {
            listeners.remove(listener);
            LogAPI.warn(CHANNEL, "écouteur du moteur DDNS refusé : " + e);
        }
    }

    public void removeListener(UpdateServiceListener listener) {
        listeners.remove(listener);
    }

    /**
     * Prévient chaque écouteur. Un écouteur qui lève — typiquement un écran fermé entre deux ticks —
     * est retiré : il ne doit ni interrompre le cycle en cours ni bloquer le moteur.
     */
    private void notifyListeners(Consumer<UpdateServiceListener> event) {
        for (UpdateServiceListener listener : listeners) {
            try {
                event.accept(listener);
            } catch (RuntimeException e) {
                listeners.remove(listener);
                LogAPI.warn(CHANNEL, "écouteur du moteur DDNS retiré après une erreur : " + e);
            }
        }
    }

    public void setActiveDomains(String idUser, boolean cleanOldConf, List<String> domains) {
        if (idUser == null || idUser.isEmpty()) return;
        if (cleanOldConf) activeDomainsPerUser.remove(idUser);
        if (domains != null && !domains.isEmpty()) {
            activeDomainsPerUser.put(idUser, new CopyOnWriteArrayList<>(domains));
        }
    }

    // ==========================================================================
    // CYCLE DE VIE DU MOTEUR
    // ==========================================================================
    public synchronized void start() {
        if (scheduler != null && !scheduler.isShutdown()) return;

        this.cycleDurationSeconds.clear();
        this.timeRemaining.clear();

        for (String idUser : updateAndGetListUserEnable()) {
            try {
                Setting globalSetting = getConfigurationSetting(idUser);
                long delay = (long) globalSetting.getUpdateFrequency().getDelay();
                this.cycleDurationSeconds.put(idUser, delay);
                this.timeRemaining.put(idUser, delay);
            } catch (RuntimeException e) {
                // réglages illisibles : cet utilisateur attend, les autres démarrent
                LogAPI.error(CHANNEL, "réglages de " + idUser + " illisibles, horloge non démarrée", e);
            }
        }

        generation.incrementAndGet();
        cycleInFlight = new AtomicBoolean();
        stopRequested = false;
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DDNS-Clock-Core");
            t.setDaemon(true);
            return t;
        });

        changeStatus(SyncState.IDLE);
        scheduler.scheduleAtFixedRate(this::handleClockTick, 0, 1, TimeUnit.SECONDS);
    }

    /** Démarre le moteur et lui confie les domaines de chaque utilisateur actif. */
    public synchronized void startForEnabledUsers() {
        start();
        for (String idUser : updateAndGetListUserEnable()) {
            try {
                refreshDomains(idUser);
            } catch (RuntimeException e) {
                // un utilisateur illisible ne doit empêcher ni le démarrage du moteur ni celui du serveur
                LogAPI.error(CHANNEL, "domaines de " + idUser + " non chargés", e);
            }
        }
    }

    /**
     * Recharge la liste des configurations de domaine suivies pour un utilisateur.
     *
     * <p>Le cycle ne traite que les domaines connus du moteur : sans cet appel, une configuration
     * ajoutée — ou un utilisateur activé — après le démarrage du moteur restait ignorée jusqu'au
     * redémarrage suivant, et une configuration supprimée continuait d'être appelée.
     */
    public void refreshDomains(String idUser) {
        setActiveDomains(idUser, true, DnsConfigurationService.getAllIdConf(idUser));
    }

    public synchronized void stop() {
        stopRequested = true;
        generation.incrementAndGet();
        changeStatus(SyncState.STOPPED);
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    private void handleClockTick() {
        try {
            final AtomicBoolean inFlight = cycleInFlight;
            if (inFlight.get()) return;

            final DdnsEngineSetting engine = engineSetting();
            boolean anyFrozen = false;
            List<String> usersToSync = new ArrayList<>();

            for (Map.Entry<String, Long> entry : timeRemaining.entrySet()) {
                String idUser = entry.getKey();
                long newTime = entry.getValue() - 1;

                timeRemaining.put(idUser, newTime);

                if (isFrozen(engine, idUser, newTime)) anyFrozen = true;
                if (newTime == engine.preparingSeconds()) changeStatus(SyncState.PREPARING);
                if (newTime <= 0) usersToSync.add(idUser);
            }

            final Countdown snapshot = new Countdown(new ConcurrentHashMap<>(timeRemaining), new ConcurrentHashMap<>(cycleDurationSeconds), anyFrozen);
            notifyListeners(l -> l.onCountdownTick(snapshot));

            if (!usersToSync.isEmpty() && inFlight.compareAndSet(false, true)) {
                submitCycle(usersToSync, inFlight);
            }
        } catch (RuntimeException e) {
            LogAPI.error(CHANNEL, "horloge du moteur DDNS en échec", e);
        }
    }

    private void submitCycle(List<String> usersToSync, AtomicBoolean inFlight) {
        final long cycleGeneration = generation.get();
        try {
            scheduler.execute(() -> executeDNSSyncCycle(usersToSync, cycleGeneration, inFlight));
        } catch (RuntimeException e) {
            inFlight.set(false);
            throw e;
        }
    }

    /**
     * Un cycle de mise à jour.
     *
     * <p>Rien ne peut laisser le moteur à l'état {@code RUNNING} : une exception — valeur illisible en
     * base, écran fermé, registrar injoignable — faisait sortir du cycle sans jamais rendre l'état
     * {@code IDLE}, et l'horloge, qui ignore tout tick pendant un cycle, restait bloquée jusqu'au
     * redémarrage, sans une ligne de journal. Chaque utilisateur et chaque configuration sont isolés ;
     * la sortie du cycle est garantie par {@code finally}.
     */
    private void executeDNSSyncCycle(List<String> usersToSync, long cycleGeneration, AtomicBoolean inFlight) {
        final BooleanSupplier cancelled = () -> stopRequested || generation.get() != cycleGeneration;
        if (cancelled.getAsBoolean()) {
            inFlight.set(false);
            return;
        }

        changeStatus(SyncState.RUNNING);
        try {
            notifyListeners(UpdateServiceListener::onCycleStarted);

            // Nettoyage automatique des expirés (6 mois)
            final ArrayList<String> currentlyEnabledUsers = updateAndGetListUserEnable();
            this.timeRemaining.keySet().retainAll(currentlyEnabledUsers);
            this.cycleDurationSeconds.keySet().retainAll(currentlyEnabledUsers);

            for (String idUser : usersToSync) {
                if (cancelled.getAsBoolean()) break;
                if (!currentlyEnabledUsers.contains(idUser)) continue;
                try {
                    syncUser(idUser, cancelled);
                } catch (RuntimeException e) {
                    LogAPI.error(CHANNEL, "cycle DDNS : utilisateur " + idUser + " en échec", e);
                }
            }
        } catch (RuntimeException e) {
            LogAPI.error(CHANNEL, "cycle DDNS interrompu", e);
        } finally {
            inFlight.set(false);
            if (!cancelled.getAsBoolean()) {
                for (String idUser : usersToSync) {
                    final Long cycle = cycleDurationSeconds.get(idUser);
                    if (cycle != null) timeRemaining.put(idUser, cycle);
                }
                changeStatus(SyncState.IDLE);
                notifyListeners(UpdateServiceListener::onCycleFinished);
            }
        }
    }

    private void syncUser(String idUser, BooleanSupplier cancelled) {
        final List<String> userDomains = activeDomainsPerUser.get(idUser);
        if (userDomains == null || userDomains.isEmpty()) return;

        final Setting configurationSetting = getConfigurationSetting(idUser);
        final ServiceUtil lookup = new ServiceUtil();
        final String ipV4 = lookup.fetchPublicIp(idUser, true);
        final String ipV6 = lookup.fetchPublicIp(idUser, false);

        for (String idConf : userDomains) {
            if (cancelled.getAsBoolean()) return;
            try {
                syncConfiguration(idUser, idConf, configurationSetting, ipV4, ipV6, cancelled);
            } catch (RuntimeException e) {
                LogAPI.error(CHANNEL, "cycle DDNS : configuration " + idConf + " de " + idUser + " en échec", e);
            }
        }
    }

    private void syncConfiguration(String idUser, String idConf, Setting setting, String ipV4, String ipV6, BooleanSupplier cancelled) {
        if (!domainsInProgress.add(idConf)) return;
        try {
            syncEntries(idUser, idConf, setting, ipV4, ipV6, cancelled);
        } finally {
            finishDomain(idConf);
        }
    }

    private void finishDomain(String idConf) {
        domainsInProgress.remove(idConf);
        notifyListeners(l -> l.onDomainFinished(idConf));
        AlertService.domainFinished(idConf);
    }

    private void syncEntries(String idUser, String idConf, Setting setting, String ipV4, String ipV6, BooleanSupplier cancelled) {
        final String idRegisterNormalised = RegisterService.getIdRegister(idUser, idConf);
        if (idRegisterNormalised == null) return; // configuration retirée depuis le chargement des domaines

        final RegisterNormalised normalised = RegisterNormalised.fromIdRegister(idRegisterNormalised);
        final DnsList dnsList = DnsConfigurationService.getAllConfigurationDNS(idUser, idConf);
        if (dnsList == null || dnsList.getDnsList().isEmpty()) return;

        for (DnsEntry dnsItem : dnsList.getDnsList()) {
            if (cancelled.getAsBoolean()) return;
            InstantUpdate.syncEntry(dnsItem, normalised, setting, idUser, idConf, ipV4, ipV6,
                    changed -> notifyListeners(l -> l.onItemProcessed(idConf, changed)));
        }
    }

    /**
     * La « première mise à jour sans délai » d'une configuration qui vient d'être créée ou rechargée,
     * sur un fil à part et hors cycle, avec les mêmes notifications que le cycle.
     *
     * <p>Rien si l'utilisateur ne l'a pas demandée ou si son service n'est pas actif. Elle s'exécutait
     * dans le fil de l'écran, avant que la configuration soit enregistrée, et pour tout utilisateur.
     */
    public void updateConfigurationNow(String idUser, String idConf) {
        if (idUser == null || idUser.isBlank() || idConf == null || idConf.isBlank()) return;
        Thread.ofVirtual().name("dns-first-run-" + idConf).start(() -> {
            try {
                if (!UserServiceStatus.userEnabled.equals(ServiceUserService.getUserStatus(idUser))) return;
                final Setting setting = getConfigurationSetting(idUser);
                if (!setting.isFirstRunRunning()) return;
                final ServiceUtil lookup = new ServiceUtil();
                syncConfiguration(idUser, idConf, setting, lookup.fetchPublicIp(idUser, true), lookup.fetchPublicIp(idUser, false), () -> false);
            } catch (RuntimeException e) {
                LogAPI.error(CHANNEL, "mise à jour immédiate de " + idConf + " en échec", e);
            }
        });
    }

    /**
     * Met à jour un seul domaine, tout de suite et hors cycle, que le moteur tourne ou non : les autres
     * domaines et l'échéance du compte ne bougent pas. Le résultat arrive par les écouteurs.
     */
    public DomainUpdate updateDomainNow(String idUser, String idConf) {
        if (!UserServiceStatus.userEnabled.equals(ServiceUserService.getUserStatus(idUser))) return DomainUpdate.USER_INACTIVE;
        if (!domainsInProgress.add(idConf)) return DomainUpdate.ALREADY_RUNNING;
        Thread.ofVirtual().name("dns-on-demand-" + idConf).start(() -> {
            try {
                final ServiceUtil lookup = new ServiceUtil();
                syncEntries(idUser, idConf, getConfigurationSetting(idUser),
                        lookup.fetchPublicIp(idUser, true), lookup.fetchPublicIp(idUser, false), () -> false);
            } catch (RuntimeException e) {
                LogAPI.error(CHANNEL, "mise à jour demandée de " + idConf + " en échec", e);
            } finally {
                finishDomain(idConf);
            }
        });
        return DomainUpdate.STARTED;
    }

    /**
     * Exécute une écriture chez le registrar pendant que ni le cycle ni une autre demande ne traitent ce
     * domaine : à deux, ils créeraient deux fois le même enregistrement.
     *
     * @return vide si le domaine est en cours de traitement ; rien n'a alors été fait
     */
    <T> Optional<T> whileIdle(String idConf, Supplier<T> write) {
        if (!domainsInProgress.add(idConf)) return Optional.empty();
        try {
            return Optional.of(write.get());
        } finally {
            domainsInProgress.remove(idConf);
        }
    }

    public synchronized void forceImmediateUpdate() {
        final AtomicBoolean inFlight = cycleInFlight;
        if (scheduler == null || scheduler.isShutdown() || !inFlight.compareAndSet(false, true)) return;

        List<String> allActiveUsers = new ArrayList<>(timeRemaining.keySet());
        for (String idUser : allActiveUsers) {
            timeRemaining.put(idUser, 0L);
        }

        refreshUiCountdown();
        changeStatus(SyncState.PREPARING);
        submitCycle(allActiveUsers, inFlight);
    }


    private void changeStatus(SyncState newStatus) {
        this.currentStatus = newStatus;
        notifyListeners(l -> l.onStatusChanged(newStatus));
    }

    public boolean isServiceRunning() {
        return this.currentStatus != SyncState.STOPPED;
    }

    public SyncState getStatus() {
        return this.currentStatus;
    }

    /** Secondes restantes avant le prochain cycle, par utilisateur suivi. */
    public Map<String, Long> remainingSeconds() {
        return Map.copyOf(this.timeRemaining);
    }

    /** Durée du cycle, par utilisateur suivi. */
    public Map<String, Long> cycleSeconds() {
        return Map.copyOf(this.cycleDurationSeconds);
    }

    /** Les seuils de l'horloge, section {@code ddnsEngine} : relus à chaque seconde, donc modifiables à chaud. */
    private static DdnsEngineSetting engineSetting() {
        return T9ConfigStore.store().active(T9ConfigStore.DDNS_ENGINE);
    }

    public synchronized void updateDelay(String idUser, long newDelayInSeconds) {
        if (newDelayInSeconds <= 0 || idUser == null || !cycleDurationSeconds.containsKey(idUser)) return;

        long oldDelay = this.cycleDurationSeconds.get(idUser);
        this.cycleDurationSeconds.put(idUser, newDelayInSeconds);

        long currentTime = this.timeRemaining.get(idUser);

        if (this.currentStatus == SyncState.IDLE || this.currentStatus == SyncState.PREPARING) {
            if (currentTime > newDelayInSeconds) {
                this.timeRemaining.put(idUser, newDelayInSeconds);
            } else {
                double ratio = (double) currentTime / oldDelay;
                this.timeRemaining.put(idUser, Math.max(1, Math.round(newDelayInSeconds * ratio)));
            }
        }
        refreshUiCountdown();
    }
}
