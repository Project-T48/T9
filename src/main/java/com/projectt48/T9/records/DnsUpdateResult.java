package com.projectt48.T9.records;

import java.util.List;

/**
 * Ce qu'a donné la mise à jour d'une entrée DNS chez son registrar.
 *
 * <p>Remplace le compte rendu en texte libre que personne ne lisait : un « HTTP 403 » renvoyé sous
 * forme de chaîne était traité comme une réussite, et l'entrée s'affichait synchronisée.
 *
 * @param detail  ce qui a été fait, ou la raison de l'échec ; jamais {@code null}
 * @param records les enregistrements A et AAAA de l'entrée chez le registrar, après l'opération ; vide s'ils
 *                sont inconnus
 * @param changed au moins un enregistrement a changé — possible même en échec : l'IPv4 posée, l'IPv6 refusée
 * @param passing la panne peut finir d'elle-même — réseau, adresse introuvable, registrar débordé : un
 *                nouvel essai a un sens. Un refus net, comme un jeton révoqué, attend qu'on le corrige
 */
public record DnsUpdateResult(Outcome outcome, String detail, List<RecordType> records, boolean changed, boolean passing) {

    public enum Outcome {
        /** Au moins un enregistrement a été modifié ou créé. */
        UPDATED,
        /** Tout était déjà à jour. */
        UNCHANGED,
        /** Rien n'a pu être garanti : l'enregistrement chez le registrar n'est pas à jour. */
        FAILED,
        /**
         * Le sous-domaine suivi n'existe plus, sous aucune forme, chez le registrar : ce n'est pas un
         * échec de mise à jour mais un écart entre T9 et la zone, que corrige un rechargement.
         */
        DESYNCHRONIZED
    }

    public DnsUpdateResult {
        if (outcome == null) outcome = Outcome.FAILED;
        if (detail == null) detail = "";
        records = records == null ? List.of() : List.copyOf(records);
    }

    public static DnsUpdateResult updated(String detail, List<RecordType> records) {
        return new DnsUpdateResult(Outcome.UPDATED, detail, records, true, false);
    }

    public static DnsUpdateResult unchanged(List<RecordType> records) {
        return new DnsUpdateResult(Outcome.UNCHANGED, "", records, false, false);
    }

    public static DnsUpdateResult failed(String detail) {
        return failed(detail, false);
    }

    public static DnsUpdateResult failed(String detail, boolean passing) {
        return failed(detail, List.of(), false, passing);
    }

    /** Un échec sur une partie des enregistrements. */
    public static DnsUpdateResult failed(String detail, List<RecordType> records, boolean changed, boolean passing) {
        return new DnsUpdateResult(Outcome.FAILED, detail, records, changed, passing);
    }

    public static DnsUpdateResult desynchronized(String detail) {
        return new DnsUpdateResult(Outcome.DESYNCHRONIZED, detail, List.of(), false, false);
    }

    public boolean succeeded() {
        return outcome == Outcome.UPDATED || outcome == Outcome.UNCHANGED;
    }
}
