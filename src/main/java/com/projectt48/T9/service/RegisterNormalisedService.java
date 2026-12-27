package com.projectt48.T9.service;

import com.projectt48.T9.db.DomainDataBase;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.interfaces.ConfigurationService;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.model.Register;
import com.projectt48.T9.records.ZoneChanges;
import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static com.projectt48.T9.service.DnsConfigurationService.getAllConfigurationDNS;

/**
 * Le cycle de vie d'une configuration de registrar : ses identifiants, ses entrées DNS et son
 * rattachement au registre de l'utilisateur.
 *
 * <p>Cette classe ne lance plus de mise à jour DNS : c'était une écriture en base qui déclenchait des
 * appels réseau dans le fil de l'écran, et, à la création, avant que la configuration soit enregistrée —
 * la « première mise à jour sans délai » ne trouvait rien et ne se faisait jamais. C'est à l'appelant de
 * la demander une fois tout enregistré ({@code UpdateService.updateConfigurationNow}).
 */
public class RegisterNormalisedService<T> {

    private static final DomainDataBase repository = new DomainDataBase();
    /**
     * La liste des configurations d'un compte se relit, se modifie et se réécrit : sans ce verrou, deux ajouts
     * simultanés en perdaient un, et la même zone entrait deux fois. H2 n'ouvre sa base qu'à un seul processus :
     * il suffit.
     */
    private static final Object WRITES = new Object();

    private final RegisterNormalised normalised;
    private final ConfigurationService<T> service;

    @SuppressWarnings("unchecked")
    public RegisterNormalisedService(@NotNull RegisterNormalised normalise) {
        this.normalised = Objects.requireNonNull(normalise, "Le registre ne peut pas être null");
        this.service = (ConfigurationService<T>) this.normalised.createServiceInstance();
    }

    /**
     * Supprime une configuration avec son jeton, son domaine et toutes ses entrées.
     *
     * @throws IllegalStateException si la suppression échoue ; rien n'est alors supprimé
     */
    public void removeConfigurationConf(@NotNull String idUser, @NotNull String idConf) {
        synchronized (WRITES) {
            final Register register = RegisterService.getConfigurationRegister(idUser, normalised);
            if (register == null || !register.getListIdConf().contains(idConf)) return;
            register.removeListIdDomain(idConf);
            repository.delete(idUser, idConf, register);
            UpdateService.getInstanceUpdateService().refreshDomains(idUser);
        }
    }

    /**
     * Enregistre une nouvelle configuration, ses entrées et son rattachement au compte.
     *
     * @return l'identifiant sous lequel la zone est enregistrée : {@code idConf}, ou celui qu'elle avait déjà —
     *         rien n'est alors changé
     * @throws IllegalStateException si une écriture échoue ; rien n'est alors enregistré
     */
    public String create(@NotNull String idUser, @NotNull String idConf, @NotNull T conf, @NotNull DnsList dns) {
        synchronized (WRITES) {
            final String existing = service.findExistingConfigId(idUser, conf);
            if (existing != null) return existing;

            for (DnsEntry entry : dns.getDnsList()) {
                if (!entry.isDomainVerified()) leaveUnfollowed(entry);
            }
            final Register known = RegisterService.getConfigurationRegister(idUser, normalised);
            final Register register = known == null ? new Register() : known;
            register.setIdRegister(normalised.getValue().getIdRegister());
            register.addListIdRegister(idConf);
            repository.create(idUser, idConf, normalised.name(), conf, dns, register);
            // le moteur suit la nouvelle configuration sans attendre son redémarrage
            UpdateService.getInstanceUpdateService().refreshDomains(idUser);
            return idConf;
        }
    }

    /**
     * Recharge les entrées DNS d'une configuration existante depuis le registrar.
     *
     * <p>Les choix faits sur une entrée survivent au rechargement : suivi, identifiant, date de
     * création, dernier état, et type d'adresse tant que les deux types existent chez le registrar. Tout
     * était remplacé par des entrées neuves — cases recochées, types remis par défaut. Les entrées
     * disparues chez le registrar sont retirées.
     *
     * <p>Rien ne se met à suivre de soi-même : une entrée découverte ici mène peut-être à un autre serveur,
     * et la suivre d'office y remplacerait son adresse au cycle suivant.
     *
     * @param newConf les identifiants à enregistrer aussi ; {@code null} pour garder ceux qui sont en place
     * @param dns     la zone entière. Lue à travers la préférence du compte, elle faisait passer pour disparue une
     *                entrée qui n'a que l'autre type d'adresse, et T9 cessait de la suivre.
     * @param wanted  les adresses demandées pour les entrées que T9 ne connaît pas encore, et pour elles seules
     * @return vide si la configuration a été supprimée entre-temps
     * @throws IllegalStateException si une écriture échoue ; rien n'a alors changé
     */
    public Optional<ZoneChanges> reload(@NotNull String idUser, @NotNull String idConf, @Nullable T newConf, @NotNull DnsList dns, @NotNull IpSupport wanted) {
        synchronized (WRITES) {
            if (service.getConfiguration(idUser, idConf) == null) return Optional.empty();

            final Map<String, DnsEntry> previous = new LinkedHashMap<>();
            getAllConfigurationDNS(idUser, idConf).getDnsList().forEach(entry -> previous.put(entry.getSubDomainName(), entry));

            final List<String> added = new ArrayList<>();
            final List<String> narrowed = new ArrayList<>();
            final List<String> unfollowed = new ArrayList<>();
            final DnsList kept = new DnsList();
            kept.setNameDomain(dns.getNameDomain());
            for (DnsEntry fresh : dns.getDnsList()) {
                final DnsEntry before = previous.remove(fresh.getSubDomainName());
                if (before == null) {
                    if (!limitTo(wanted, fresh)) continue;
                    leaveUnfollowed(fresh);
                    added.add(fresh.getSubDomainName());
                } else {
                    keepChoices(before, fresh, narrowed, unfollowed);
                }
                kept.addDNS(fresh);
            }
            repository.replace(idUser, idConf, normalised.name(), newConf, kept, List.copyOf(previous.values()));
            return Optional.of(new ZoneChanges(added, List.copyOf(previous.keySet()), narrowed, unfollowed));
        }
    }

    private static void keepChoices(DnsEntry before, DnsEntry fresh, List<String> narrowed, List<String> unfollowed) {
        fresh.setIdSubDomain(before.getIdSubDomain());
        fresh.setDomainVerified(before.isDomainVerified());
        fresh.setDateCreated(before.getDateCreated());
        if (before.getInternalData() != null) fresh.setInternalData(before.getInternalData());
        if (fresh.getInternalData().getSyncState() == SyncState.DESYNC) {
            // elle est de nouveau dans la zone
            fresh.getInternalData().setSyncState(SyncState.PENDING);
            fresh.getInternalData().setLastError(null);
        }
        if (fresh.getIpSupport() == IpSupport.IPV4_AND_IPV6) {
            fresh.setIpSupport(before.getIpSupport());
        } else if (before.isDomainVerified() && before.getIpSupport() == IpSupport.IPV4_AND_IPV6) {
            narrowed.add(fresh.getSubDomainName());
        } else if (before.isDomainVerified() && before.getIpSupport() != fresh.getIpSupport()) {
            // l'adresse suivie n'existe plus, et l'autre n'a jamais été confiée à T9
            leaveUnfollowed(fresh);
            unfollowed.add(fresh.getSubDomainName());
        }
    }

    /** @return faux si l'entrée n'a aucune adresse du type demandé */
    private static boolean limitTo(IpSupport wanted, DnsEntry entry) {
        if (wanted == IpSupport.IPV4_AND_IPV6) return true;
        final String type = wanted == IpSupport.IPV4 ? "A" : "AAAA";
        entry.getRecordTypeList().removeIf(record -> !type.equals(record.recordRef()));
        entry.setIpSupport(wanted);
        return !entry.getRecordTypeList().isEmpty();
    }

    /** Non suivie, et affichée comme telle sans attendre que le moteur passe. */
    private static void leaveUnfollowed(DnsEntry entry) {
        entry.setDomainVerified(false);
        entry.getInternalData().setSyncState(SyncState.SKIPPED);
        entry.getInternalData().setLastError(null);
    }

    /**
     * Récupère une configuration spécifique typée par son ID depuis H2.
     */
    public T getConfigurationConf(String idUser, String idConf) {
        return service.getConfiguration(idUser, idConf);
    }

    /**
     * Récupère l'intégralité des configurations enregistrées pour ce fournisseur.
     */
    public ArrayList<T> getAllConfigurationConf(String idUser) {
        return service.getAllConfigurations(idUser);
    }
}
