/*
 *
 */
package com.projectt48.T9.configstore;

/**
 * Quand une révision de configuration prend effet.
 *
 * <p>Le mode est porté par chaque révision du manifeste : l'historique dit non seulement ce qui a
 * changé, mais comment le changement a été appliqué.
 */
public enum ApplyMode {

    /**
     * Actif sur-le-champ, sans interruption : la valeur est relue par le code qui l'emploie, les
     * écouteurs de la section sont prévenus.
     */
    HOT,

    /**
     * Déposé à côté de l'actif, promu au prochain démarrage par {@link BootPromoter}. Le processus en
     * marche continue de lire l'ancienne valeur jusqu'au bout.
     */
    RESTART,

    /**
     * Actif sur-le-champ, puis l'application se redéploie — pools et sessions coupés. C'est à
     * l'application d'exécuter le redéploiement : le socle ne connaît que la révision.
     */
    REDEPLOY
}
