/*
 *
 */
package com.projectt48.T9.configstore;

import java.util.List;

/**
 * Ce que le démarrage a fait de la configuration : révisions promues, refusées, fichiers modifiés
 * à la main reconnus, erreurs.
 *
 * <p>Chaque élément est lisible tel quel — {@code "common r12"}, {@code "server r3 : port hors plage"}.
 */
public record BootReport(long timestamp,
                         List<String> promoted,
                         List<String> failed,
                         List<String> adopted,
                         List<String> errors) {

    public BootReport {
        promoted = promoted == null ? List.of() : List.copyOf(promoted);
        failed = failed == null ? List.of() : List.copyOf(failed);
        adopted = adopted == null ? List.of() : List.copyOf(adopted);
        errors = errors == null ? List.of() : List.copyOf(errors);
    }

    /** Aucun refus ni erreur : ce qui attendait a été appliqué. */
    public boolean clean() {
        return failed.isEmpty() && errors.isEmpty();
    }

    public boolean changed() {
        return !promoted.isEmpty() || !adopted.isEmpty();
    }
}
