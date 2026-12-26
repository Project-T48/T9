package com.projectt48.T9.service;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.interfaces.ConfigurationService;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.model.Register;
import com.projectt48.T9.records.ZoneChanges;
import com.projectt48.T9.db.DnsListDataBase;
import com.projectt48.T9.db.RegisterNormalisedDataBase;
import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.projectt48.T9.service.DnsConfigurationService.getAllConfigurationDNS;
import static com.projectt48.T9.service.RegisterService.*;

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

    // Accès aux deux repositories H2 concernés par ce cycle de vie croisé
    private static final RegisterNormalisedDataBase providerRepository = new RegisterNormalisedDataBase();
    private static final DnsListDataBase dnsRepository = new DnsListDataBase();
    private final RegisterNormalised normalised;
    private final ConfigurationService<T> service;

    @SuppressWarnings("unchecked")
    public RegisterNormalisedService(@NotNull RegisterNormalised normalise) {
        this.normalised = Objects.requireNonNull(normalise, "Le registre ne peut pas être null");
        this.service = (ConfigurationService<T>) this.normalised.createServiceInstance();
    }

    /**
     * Supprime une configuration spécifique ou purge le registre complet si l'ID est null/vide.
     *
     * <p>La configuration part avec toutes ses entrées DNS et son domaine : {@code deleteDns} recevait
     * l'identifiant de configuration à la place de celui d'un sous-domaine, et laissait tout en base.
     */
    public void removeConfigurationConf(String idUser, @Nullable String idConf) {
        if (idUser == null || idUser.isEmpty()) return;

        Register register = getConfigurationRegister(idUser, normalised);
        if (register == null || register.getListIdConf().isEmpty()) return;

        if (idConf != null && !idConf.isEmpty()) {
            providerRepository.deleteProviderConfig(idUser, idConf);
            dnsRepository.deleteDomain(idUser, idConf);
            removeIdConfToRegister(idUser, idConf, normalised);
        } else {
            for (String idConfiguration : register.getListIdConf()) {
                dnsRepository.deleteDomain(idUser, idConfiguration);
            }
            providerRepository.purgeProviders(idUser, normalised.name());
            removeIdRegister(idUser, normalised);
        }
    }

    /**
     * Enregistre les entrées DNS d'une configuration qui n'est pas encore connue.
     */
    public void createConfigurationDNS(String idUser, String idConf, @NotNull T conf, @NotNull DnsList dns) {
        Objects.requireNonNull(conf, "La configuration ne peut pas être nulle");
        Objects.requireNonNull(dns, "La liste DNS ne peut pas être nulle");
        if (idUser == null || idUser.isEmpty()) return;
        if (service.findExistingConfigId(idUser, conf) != null) return;

        dnsRepository.savePrimaryDomain(idUser, idConf, dns.getNameDomain());
        for (DnsEntry entry : dns.getDnsList()) {
            if (!entry.isDomainVerified()) leaveUnfollowed(entry);
            dnsRepository.saveDns(idUser, idConf, entry);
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
     */
    public ZoneChanges replaceConfigurationDNS(String idUser, @NotNull T conf, @NotNull DnsList dns) {
        Objects.requireNonNull(conf, "La configuration ne peut pas être nulle");
        Objects.requireNonNull(dns, "La liste DNS ne peut pas être nulle");
        final String idFind = idUser == null || idUser.isEmpty() ? null : service.findExistingConfigId(idUser, conf);
        if (idFind == null) return new ZoneChanges(List.of(), List.of(), List.of());

        final Map<String, DnsEntry> previous = new LinkedHashMap<>();
        final DnsList old = getAllConfigurationDNS(idUser, idFind);
        if (old != null) old.getDnsList().forEach(entry -> previous.put(entry.getSubDomainName(), entry));

        final List<String> added = new ArrayList<>();
        final List<String> unfollowed = new ArrayList<>();
        for (DnsEntry fresh : dns.getDnsList()) {
            final DnsEntry before = previous.remove(fresh.getSubDomainName());
            if (before == null) {
                leaveUnfollowed(fresh);
                added.add(fresh.getSubDomainName());
                continue;
            }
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
            } else if (before.getIpSupport() != IpSupport.IPV4_AND_IPV6 && before.getIpSupport() != fresh.getIpSupport() && before.isDomainVerified()) {
                // l'adresse suivie n'existe plus, et l'autre n'a jamais été confiée à T9
                leaveUnfollowed(fresh);
                unfollowed.add(fresh.getSubDomainName());
            }
        }

        for (DnsEntry gone : previous.values()) {
            dnsRepository.deleteDns(idUser, idFind, gone.getIdSubDomain());
        }
        dnsRepository.savePrimaryDomain(idUser, idFind, dns.getNameDomain());
        dns.getDnsList().forEach(infoDns -> dnsRepository.saveDns(idUser, idFind, infoDns));
        return new ZoneChanges(added, List.copyOf(previous.keySet()), unfollowed);
    }

    /** Non suivie, et affichée comme telle sans attendre que le moteur passe. */
    private static void leaveUnfollowed(DnsEntry entry) {
        entry.setDomainVerified(false);
        entry.getInternalData().setSyncState(SyncState.SKIPPED);
        entry.getInternalData().setLastError(null);
    }

    /**
     * Enregistre ou met à jour la configuration du fournisseur (Cloudflare, etc.)
     */
    public void setConfigurationConf(String idUser, String idConf, @NotNull T conf) throws Exception {
        Objects.requireNonNull(conf, "La configuration à enregistrer ne peut pas être nulle");
        if (idUser == null || idUser.isEmpty()) return;

        final String idFind = service.findExistingConfigId(idUser, conf);

        // Une seule écriture, sous l'identifiant existant s'il y en a un. L'ancienne double écriture
        // posait deux types différents, et la mise à jour écrivait sous idConf au lieu d'idFind — une
        // seconde ligne pour la même zone dès que les deux différaient. L'écriture lève en cas d'échec :
        // une configuration non enregistrée n'est jamais rattachée au registre.
        providerRepository.saveProviderConfig(idUser, idFind != null ? idFind : idConf, normalised.name(), conf);
        if (idFind == null) {
            RegisterService.addIdConfToRegister(idUser, idConf, normalised);
        }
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
