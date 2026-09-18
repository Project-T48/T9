/*
 *
 */
package com.projectt48.T9.configstore;

/**
 * L'état d'une section, pour les écrans d'exploitation.
 *
 * @param hasActive  un fichier actif existe ; sinon la section sert ses valeurs par défaut
 * @param hasPending une valeur attend le prochain démarrage
 * @param readable   le fichier actif se relit
 * @param intact     le fichier actif est celui que le manifeste connaît
 * @param active     la révision active, ou {@code null}
 * @param pending    la révision en attente, ou {@code null}
 * @param lastFailed la dernière révision refusée à la promotion, ou {@code null}
 */
public record SectionState(String id,
                           ApplyMode mode,
                           boolean hasActive,
                           boolean hasPending,
                           boolean readable,
                           boolean intact,
                           Revision active,
                           Revision pending,
                           Revision lastFailed) {

    /** Un refus plus récent que la valeur active : quelqu'un attend encore un changement qui n'a pas eu lieu. */
    public boolean hasUnresolvedFailure() {
        return lastFailed != null && (active == null || lastFailed.rev() > active.rev());
    }

    public boolean healthy() {
        return readable && intact && !hasUnresolvedFailure();
    }
}
