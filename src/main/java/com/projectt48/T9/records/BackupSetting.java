package com.projectt48.T9.records;

import java.io.Serializable;

/**
 * La sauvegarde planifiée de la base, section {@code backup}, appliquée à chaud.
 *
 * @param enabled    faux par défaut : rien ne s'écrit sur le disque sans que quelqu'un l'ait demandé
 * @param everyHours heures entre deux sauvegardes planifiées
 * @param keep       sauvegardes planifiées gardées ; les autres sauvegardes ne s'effacent jamais seules
 */
public record BackupSetting(boolean enabled, int everyHours, int keep) implements Serializable {

    public static BackupSetting defaults() {
        return new BackupSetting(false, 24, 14);
    }
}
