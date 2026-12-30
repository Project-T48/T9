package com.projectt48.T9.service;

import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.interfaces.OpenZone;
import com.projectt48.T9.interfaces.UpdateServiceListener;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.records.Countdown;
import com.projectt48.T9.records.DdnsEngineSetting;
import com.projectt48.logFacility.LogAPI;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static com.projectt48.T9.service.ServiceUserService.updateAndGetListUserEnable;
import static com.projectt48.T9.service.SettingService.getConfigurationSetting;

public class UpdateService {

    private static final UpdateService instanceUpdateService = new UpdateService();
    private static final String CHANNEL = LogChannel.globalLog.getValue();

    private final List<UpdateServiceListener> listeners = new CopyOnWriteArrayList<>();
    private final Map<String, List<String>> activeDomainsPerUser = new ConcurrentHashMap<>();
    /** L'horloge de chaque compte suivi. */
    private final Map<String, UserClock> clocks = new ConcurrentHashMap<>();
    private final Supplier<ScheduledExecutorService> newScheduler;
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

    /** Ce qui est en cours ; un domaine y est sous son identifiant, et le second venu passe son tour. */
    private final EngineWork work;

    /** Le temps avant de relire des comptes que la base n'a pas pu donner. */
    private static final int RELOAD_SECONDS = 60;
    /** Les secondes avant cette relecture ; 0 si tous les comptes actifs sont suivis. */
    private int reloadIn;

    /** Ce que devient une mise à jour demandée pour un domaine. */
    public enum DomainUpdate { STARTED, ALREADY_RUNNING, USER_INACTIVE }

    private UpdateService() {
        this(() -> Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DDNS-Clock-Core");
            t.setDaemon(true);
            return t;
        }), Duration.ofSeconds(10));
    }

    /**
     * Un moteur dont les tests font avancer l'horloge eux-mêmes.
     *
     * @param patience le temps laissé à un travail en cours pour finir, quand quelque chose l'attend
     */
    UpdateService(Supplier<ScheduledExecutorService> newScheduler, Duration patience) {
        this.newScheduler = newScheduler;
        this.work = new EngineWork(patience);
    }

    public static UpdateService getInstanceUpdateService() {
        return instanceUpdateService;
    }

    // ==========================================================================
    // API PUBLIQUE POUR L'ORCHESTRATEUR (CONTRÔLE DE LA MÉMOIRE A CHAUD)
    // ==========================================================================

    /** Rattache un compte au moteur : sa première mise à jour vient vite, les suivantes à sa fréquence. */
    public synchronized void startUserClock(String idUser, Setting setting) {
        clocks.put(idUser, UserClock.joining(setting));
        refreshUiCountdown();
    }

    public synchronized void stopUserClock(String idUser) {
        clocks.remove(idUser);
        refreshUiCountdown();
    }

    public boolean isUserClockTracking(String idUser) {
        return clocks.containsKey(idUser);
    }

    private void refreshUiCountdown() {
        final Countdown snapshot = snapshot();
        notifyListeners(l -> l.onCountdownTick(snapshot));
    }

    private Countdown snapshot() {
        final DdnsEngineSetting engine = engineSetting();
        final Map<String, UserClock> now = Map.copyOf(clocks);
        return new Countdown(secondsOf(now, UserClock::remaining), secondsOf(now, UserClock::total), now.values().stream()
                .anyMatch(clock -> clock.remaining() <= engine.freezeSecondsFor(clock.total())));
    }

    private static Map<String, Long> secondsOf(Map<String, UserClock> clocks, Function<UserClock, Long> seconds) {
        return clocks.entrySet().stream().collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> seconds.apply(entry.getValue())));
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
            LogAPI.warnFor(LogChannel.APPLICATION, CHANNEL, "écouteur du moteur DDNS refusé : " + e);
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
                LogAPI.warnFor(LogChannel.APPLICATION, CHANNEL, "écouteur du moteur DDNS retiré après une erreur : " + e);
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
    /**
     * Démarre le moteur et lui confie chaque compte actif, avec ses domaines. Sans effet s'il tourne déjà.
     *
     * <p>Une base muette n'empêche ni le moteur ni le serveur de démarrer : les comptes manquants sont relus
     * chaque minute.
     *
     * @throws IllegalStateException si T9 remplace sa base ou s'arrête
     */
    public synchronized void startForEnabledUsers() {
        if (scheduler != null && !scheduler.isShutdown()) return;
        if (work.isClosed(null)) throw new IllegalStateException("T9 restaure sa base ou s'arrête : le moteur ne peut pas démarrer");

        clocks.clear();
        followEnabledAccounts();

        final long started = generation.incrementAndGet();
        cycleInFlight = new AtomicBoolean();
        stopRequested = false;
        scheduler = newScheduler.get();

        changeStatus(SyncState.IDLE);
        scheduler.scheduleAtFixedRate(() -> handleClockTick(started), 0, 1, TimeUnit.SECONDS);
    }

    /**
     * Rattache au moteur les comptes actifs qu'il ne suit pas encore. Un compte illisible n'arrête pas les
     * autres ; il restait hors du moteur jusqu'au redémarrage, sans que rien ne le montre.
     */
    private synchronized void followEnabledAccounts() {
        boolean complete = true;
        try {
            for (String idUser : updateAndGetListUserEnable()) {
                if (clocks.containsKey(idUser)) continue;
                try {
                    refreshDomains(idUser);
                    clocks.put(idUser, UserClock.joining(getConfigurationSetting(idUser)));
                } catch (RuntimeException e) {
                    complete = false;
                    LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "compte " + idUser + " illisible, nouvel essai dans une minute", e);
                }
            }
        } catch (RuntimeException e) {
            complete = false;
            LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "comptes à suivre illisibles, nouvel essai dans une minute", e);
        }
        reloadIn = complete ? 0 : RELOAD_SECONDS;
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

    /**
     * Arrête le moteur sans attendre. L'entrée en cours se termine et rien ne la suit : la couper la notait en
     * erreur, avec une ligne d'historique et une alerte, alors que le registrar l'avait souvent mise à jour.
     */
    public synchronized void stop() {
        stopRequested = true;
        generation.incrementAndGet();
        changeStatus(SyncState.STOPPED);
        if (scheduler != null) {
            scheduler.shutdown();
            scheduler = null;
        }
    }

    /** L'arrêt de T9 : attend la fin de ce qui est en cours, et ne laisse plus rien commencer. */
    public void shutDown() {
        stop();
        if (!work.close(null)) LogAPI.warnFor(LogChannel.APPLICATION, CHANNEL, "T9 s'arrête sans attendre une mise à jour qui ne se termine pas");
    }

    /**
     * Exécute ce qui remplace la base pendant que rien ne tourne, ni cycle ni mise à jour demandée depuis un
     * écran. Le moteur repart ensuite s'il tournait.
     *
     * @throws IllegalStateException si une mise à jour ne se termine pas ; {@code action} n'a alors rien fait
     */
    void whileNothingRuns(Runnable action) {
        final boolean running = isServiceRunning();
        if (running) stop();
        try {
            if (!work.close(null)) throw new IllegalStateException("une mise à jour en cours ne se termine pas : réessayez");
            action.run();
        } finally {
            work.open(null);
            if (running) startForEnabledUsers();
        }
    }

    /**
     * Exécute ce qui efface un compte pendant que rien ne tourne pour lui, puis le retire du moteur. Un cycle en
     * cours finissait son travail après l'effacement, et inscrivait encore le compte dans l'historique.
     *
     * @throws RuntimeException si l'effacement échoue ; le compte continue alors comme avant
     */
    <T> T forget(String idUser, Supplier<T> erase) {
        try {
            if (!work.close(idUser)) throw new IllegalStateException("une mise à jour de ce compte ne se termine pas : réessayez");
            final T erased = erase.get();
            stopUserClock(idUser);
            activeDomainsPerUser.remove(idUser);
            return erased;
        } finally {
            work.open(idUser);
        }
    }

    private void handleClockTick(long started) {
        final Object tick = new Object();
        if (generation.get() != started || !work.begin(tick, null, Thread.currentThread())) return;
        try {
            final AtomicBoolean inFlight = cycleInFlight;
            if (inFlight.get()) return;

            if (reloadIn > 0 && --reloadIn == 0) followEnabledAccounts();

            final int preparing = engineSetting().preparingSeconds();
            final List<String> usersToSync = new ArrayList<>();
            for (String idUser : clocks.keySet()) {
                // un compte retiré entre-temps ne revient pas
                final UserClock clock = clocks.computeIfPresent(idUser, (id, current) -> current.tick());
                if (clock == null) continue;
                if (clock.remaining() == preparing) changeStatus(started, SyncState.PREPARING);
                if (clock.remaining() <= 0) usersToSync.add(idUser);
            }
            refreshUiCountdown();

            if (!usersToSync.isEmpty() && inFlight.compareAndSet(false, true)) {
                submitCycle(usersToSync, inFlight);
            }
        } catch (RuntimeException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "horloge du moteur DDNS en échec", e);
        } finally {
            work.end(tick);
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
     *
     * <p>Un compte dont la mise à jour a buté sur une panne passagère, ou que la base n'a pas laissé lire,
     * est repris plus tôt que sa fréquence. Une liste illisible des comptes actifs passait pour vide : le
     * moteur les oubliait tous et n'en disait rien.
     */
    private void executeDNSSyncCycle(List<String> usersToSync, long cycleGeneration, AtomicBoolean inFlight) {
        final BooleanSupplier cancelled = () -> stopRequested || generation.get() != cycleGeneration;
        if (cancelled.getAsBoolean() || !work.begin(inFlight, null, Thread.currentThread())) {
            inFlight.set(false);
            return;
        }

        changeStatus(cycleGeneration, SyncState.RUNNING);
        final Set<String> toRetry = new HashSet<>(usersToSync);
        try {
            notifyListeners(UpdateServiceListener::onCycleStarted);

            // Nettoyage automatique des expirés (6 mois)
            final List<String> currentlyEnabledUsers = updateAndGetListUserEnable();
            clocks.keySet().retainAll(currentlyEnabledUsers);

            for (String idUser : usersToSync) {
                if (cancelled.getAsBoolean()) break;
                if (!currentlyEnabledUsers.contains(idUser)) continue;
                try {
                    if (!syncUser(idUser, cancelled)) toRetry.remove(idUser);
                } catch (RuntimeException e) {
                    LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "cycle DDNS : utilisateur " + idUser + " en échec", e);
                }
            }
        } catch (RuntimeException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "cycle DDNS interrompu", e);
        } finally {
            inFlight.set(false);
            if (!cancelled.getAsBoolean()) {
                for (String idUser : usersToSync) {
                    clocks.computeIfPresent(idUser, (id, clock) -> clock.afterUpdate(toRetry.contains(id)));
                }
                changeStatus(cycleGeneration, SyncState.IDLE);
                notifyListeners(UpdateServiceListener::onCycleFinished);
            }
            work.end(inFlight);
        }
    }

    /** @return vrai si une panne passagère a empêché une partie de la mise à jour */
    private boolean syncUser(String idUser, BooleanSupplier cancelled) {
        final Object account = new Object();
        if (!work.begin(account, idUser, Thread.currentThread())) return true;
        try {
            final List<String> userDomains = activeDomainsPerUser.get(idUser);
            if (userDomains == null || userDomains.isEmpty()) return false;

            final Setting configurationSetting = getConfigurationSetting(idUser);
            final PublicAddresses addresses = new PublicAddresses(idUser);
            boolean retry = false;
            for (String idConf : userDomains) {
                if (cancelled.getAsBoolean()) return retry;
                try {
                    retry |= syncConfiguration(idUser, idConf, configurationSetting, addresses, cancelled);
                } catch (RuntimeException e) {
                    retry = true;
                    LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "cycle DDNS : configuration " + idConf + " de " + idUser + " en échec", e);
                }
            }
            return retry;
        } finally {
            work.end(account);
        }
    }

    /** @return vrai s'il faut y revenir bientôt : une panne passagère, ou un domaine occupé par une autre écriture */
    private boolean syncConfiguration(String idUser, String idConf, Setting setting, PublicAddresses addresses, BooleanSupplier cancelled) {
        if (!work.begin(idConf, idUser, Thread.currentThread())) return true;
        try {
            return syncEntries(idUser, idConf, setting, addresses, cancelled);
        } finally {
            finishDomain(idConf);
        }
    }

    /** L'alerte lit la base : elle part avant que le travail soit déclaré fini. */
    private void finishDomain(String idConf) {
        try {
            AlertService.domainFinished(idConf);
        } finally {
            work.end(idConf);
        }
        notifyListeners(l -> l.onDomainFinished(idConf));
    }

    private boolean syncEntries(String idUser, String idConf, Setting setting, PublicAddresses addresses, BooleanSupplier cancelled) {
        final String idRegisterNormalised = RegisterService.getIdRegister(idUser, idConf);
        if (idRegisterNormalised == null) return false; // configuration retirée depuis le chargement des domaines

        final DnsList dnsList = DnsConfigurationService.getAllConfigurationDNS(idUser, idConf);
        if (dnsList == null || dnsList.getDnsList().isEmpty()) return false;

        final RegisterNormalised normalised = RegisterNormalised.fromIdRegister(idRegisterNormalised);
        final OpenZone zone = InstantUpdate.openZone(normalised, setting, idUser, idConf, addresses);
        boolean retry = false;
        for (DnsEntry dnsItem : dnsList.getDnsList()) {
            if (cancelled.getAsBoolean() || work.isClosed(idUser)) return retry;
            retry |= InstantUpdate.syncEntry(dnsItem, zone, idUser, idConf,
                    changed -> notifyListeners(l -> l.onItemProcessed(idConf, changed)));
        }
        return retry;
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
                syncConfiguration(idUser, idConf, setting, new PublicAddresses(idUser), () -> false);
            } catch (RuntimeException e) {
                LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "mise à jour immédiate de " + idConf + " en échec", e);
            }
        });
    }

    /**
     * Met à jour un seul domaine, tout de suite et hors cycle, que le moteur tourne ou non : les autres
     * domaines et l'échéance du compte ne bougent pas. Le résultat arrive par les écouteurs.
     */
    public DomainUpdate updateDomainNow(String idUser, String idConf) {
        if (!UserServiceStatus.userEnabled.equals(ServiceUserService.getUserStatus(idUser))) return DomainUpdate.USER_INACTIVE;
        final Thread update = Thread.ofVirtual().name("dns-on-demand-" + idConf).unstarted(() -> {
            try {
                syncEntries(idUser, idConf, getConfigurationSetting(idUser), new PublicAddresses(idUser), () -> false);
            } catch (RuntimeException e) {
                LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "mise à jour demandée de " + idConf + " en échec", e);
            } finally {
                finishDomain(idConf);
            }
        });
        if (!work.begin(idConf, idUser, update)) return DomainUpdate.ALREADY_RUNNING;
        update.start();
        return DomainUpdate.STARTED;
    }

    /**
     * Exécute une écriture chez le registrar pendant que ni le cycle ni une autre demande ne traitent ce
     * domaine : à deux, ils créeraient deux fois le même enregistrement.
     *
     * @return vide si le domaine est en cours de traitement ; rien n'a alors été fait
     */
    <T> Optional<T> whileIdle(String idUser, String idConf, Supplier<T> write) {
        if (!work.begin(idConf, idUser, Thread.currentThread())) return Optional.empty();
        try {
            return Optional.of(write.get());
        } finally {
            work.end(idConf);
        }
    }

    public synchronized void forceImmediateUpdate() {
        final AtomicBoolean inFlight = cycleInFlight;
        if (scheduler == null || scheduler.isShutdown() || !inFlight.compareAndSet(false, true)) return;

        clocks.replaceAll((idUser, clock) -> clock.dueNow());

        refreshUiCountdown();
        changeStatus(SyncState.PREPARING);
        submitCycle(List.copyOf(clocks.keySet()), inFlight);
    }


    /** L'état vu par l'horloge ou un cycle ; ignoré si le moteur qui les a lancés s'est arrêté entre-temps. */
    private synchronized void changeStatus(long started, SyncState newStatus) {
        if (generation.get() == started) changeStatus(newStatus);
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

    /** Le temps entre deux mises à jour, par compte suivi : sa fréquence, même pendant une attente plus courte. */
    public Map<String, Long> cycleSeconds() {
        return secondsOf(Map.copyOf(clocks), UserClock::cycle);
    }

    /** Les seuils de l'horloge, section {@code ddnsEngine} : relus à chaque seconde, donc modifiables à chaud. */
    private static DdnsEngineSetting engineSetting() {
        return T9ConfigStore.store().active(T9ConfigStore.DDNS_ENGINE);
    }

    public synchronized void updateDelay(String idUser, long newDelayInSeconds) {
        if (newDelayInSeconds <= 0 || idUser == null) return;
        final boolean counting = currentStatus == SyncState.IDLE || currentStatus == SyncState.PREPARING;
        clocks.computeIfPresent(idUser, (id, clock) -> counting ? clock.rescaledTo(newDelayInSeconds) : clock.withCycle(newDelayInSeconds));
        refreshUiCountdown();
    }
}
