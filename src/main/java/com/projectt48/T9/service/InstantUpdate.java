package com.projectt48.T9.service;

import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.records.DnsUpdateResult;

import java.util.ArrayList;
import java.util.function.Consumer;

/**
 * La mise à jour d'une entrée DNS chez son registrar.
 *
 * <p>Ce n'est plus une classe qu'on instancie pour déclencher des appels réseau : son constructeur
 * s'exécutait dans le fil de l'écran — jusqu'à une minute par entrée — et même pour un utilisateur
 * désactivé. La mise à jour immédiate passe par {@code UpdateService.updateConfigurationNow}.
 */
public final class InstantUpdate {

    private InstantUpdate() {
    }

    /**
     * Met une entrée à jour chez son registrar et en consigne le résultat : l'unique chemin, pour le
     * cycle du moteur comme pour la mise à jour immédiate.
     * <ul>
     *   <li>une entrée non suivie — case décochée — n'est jamais envoyée au registrar : elle passe
     *       {@link SyncState#SKIPPED}, écrit une seule fois ;</li>
     *   <li>un sous-domaine absent de la zone passe {@link SyncState#DESYNC} : T9 et le registrar ne
     *       voient plus la même zone ;</li>
     *   <li>un échec — refus HTTP du registrar, adresse publique introuvable, configuration ou registrar
     *       absents — donne {@link SyncState#ERROR} et sa raison.</li>
     * </ul>
     *
     * @param onChange prévenu à chaque changement d'état de l'entrée — les écrans qui suivent le moteur
     * @return vrai si une panne passagère a empêché la mise à jour : un nouvel essai a un sens
     */
    public static boolean syncEntry(DnsEntry entry, RegisterNormalised normalised, Setting setting, String idUser, String idConf,
                                 String ipV4, String ipV6, Consumer<DnsEntry> onChange) {
        if (!entry.isDomainVerified()) {
            if (entry.getInternalData().getSyncState() != SyncState.SKIPPED) {
                entry.getInternalData().setSyncState(SyncState.SKIPPED);
                entry.getInternalData().setLastModified(System.currentTimeMillis());
                DnsConfigurationService.saveState(idUser, idConf, entry);
                onChange.accept(entry);
            }
            return false;
        }

        final SyncState before = entry.getInternalData().getSyncState();
        entry.getInternalData().setSyncState(SyncState.PENDING);
        entry.getInternalData().setLastModified(System.currentTimeMillis());
        onChange.accept(entry);

        DnsUpdateResult result;
        try {
            result = callRegistrarAPI(entry, normalised, setting, idUser, idConf, ipV4, ipV6);
        } catch (Exception e) {
            // réseau coupé, réponse illisible, base occupée : rien ici n'est un refus du registrar
            result = DnsUpdateResult.failed(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(), true);
        }

        if (result.succeeded()) {
            entry.getInternalData().setLastSyncAt(System.currentTimeMillis());
            entry.getInternalData().setLastError(null);
            entry.getInternalData().setSyncState(SyncState.SYNCED);
        } else {
            entry.getInternalData().setLastError(result.detail());
            entry.getInternalData().setSyncState(result.outcome() == DnsUpdateResult.Outcome.DESYNCHRONIZED
                    ? SyncState.DESYNC : SyncState.ERROR);
        }
        // les adresses affichées restaient celles du jour de l'ajout, même après une mise à jour réussie
        if (!result.records().isEmpty()) entry.setRecordTypeList(new ArrayList<>(result.records()));
        DnsConfigurationService.saveState(idUser, idConf, entry);
        if (isNews(before, entry.getInternalData().getSyncState(), result.changed())) {
            HistoryService.entryChanged(idUser, entry, result.detail());
        }
        AlertService.entryChanged(idConf, entry, before, result.detail());
        onChange.accept(entry);
        return result.passing();
    }

    /** Ce que l'historique garde : une adresse posée, une panne qui commence ou qui finit. Pas chaque cycle. */
    static boolean isNews(SyncState before, SyncState after, boolean changed) {
        return changed || before != after && (isFailing(before) || isFailing(after));
    }

    static boolean isFailing(SyncState state) {
        return state == SyncState.ERROR || state == SyncState.DESYNC;
    }

    /**
     * Aiguillage vers le fournisseur, par polymorphisme.
     * <p>
     * Cette méthode testait la constante {@code RegisterNormalised.CloudFlare} — le
     * {@code switch/case} que {@code createServiceInstance()} existe précisément pour supprimer.
     * Chaque fournisseur porte désormais sa propre mise à jour, et en ajouter un ne demande plus
     * de rouvrir ce fichier.
     */
    public static DnsUpdateResult callRegistrarAPI(DnsEntry item, RegisterNormalised normalised, Setting configurationSetting,
                                                   String idUser, String idConf, String ipV4, String ipV6) throws Exception {
        if (normalised == null) return DnsUpdateResult.failed("registrar inconnu pour la configuration " + idConf);
        if (idUser == null || idUser.isBlank()) return DnsUpdateResult.failed("utilisateur absent");
        return normalised.createServiceInstance()
                .updateDns(idUser, idConf, item, configurationSetting.isPermitCreateEntry(), ipV4, ipV6);
    }
}
