/*
 *
 */
package com.projectt48.T9.configstore;

/**
 * L'état d'une révision dans le manifeste d'une section.
 *
 * <p>À tout instant, une section compte au plus une révision {@link #ACTIVE} et au plus une
 * {@link #PENDING}.
 */
public enum RevisionStatus {
    /** Déposée, en attente du prochain démarrage. */
    PENDING,
    /** La valeur en service. */
    ACTIVE,
    /** A été active, remplacée depuis. Son contenu reste dans l'historique. */
    ARCHIVED,
    /** Déposée puis retirée, ou remplacée par un autre dépôt avant d'avoir été promue. */
    DISCARDED,
    /** Refusée à la promotion : illisible ou invalide. L'actif n'a pas bougé. */
    FAILED
}
