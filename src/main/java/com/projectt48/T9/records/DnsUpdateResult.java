package com.projectt48.T9.records;

/**
 * Ce qu'a donné la mise à jour d'une entrée DNS chez son registrar.
 *
 * <p>Remplace le compte rendu en texte libre que personne ne lisait : un « HTTP 403 » renvoyé sous
 * forme de chaîne était traité comme une réussite, et l'entrée s'affichait synchronisée.
 *
 * @param detail ce qui a été fait, ou la raison de l'échec ; jamais {@code null}
 */
public record DnsUpdateResult(Outcome outcome, String detail) {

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
    }

    public static DnsUpdateResult updated(String detail) {
        return new DnsUpdateResult(Outcome.UPDATED, detail);
    }

    public static DnsUpdateResult unchanged() {
        return new DnsUpdateResult(Outcome.UNCHANGED, "");
    }

    public static DnsUpdateResult failed(String detail) {
        return new DnsUpdateResult(Outcome.FAILED, detail);
    }

    public static DnsUpdateResult desynchronized(String detail) {
        return new DnsUpdateResult(Outcome.DESYNCHRONIZED, detail);
    }

    public boolean succeeded() {
        return outcome == Outcome.UPDATED || outcome == Outcome.UNCHANGED;
    }
}
