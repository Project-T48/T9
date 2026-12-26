package com.projectt48.T9.records;

import java.io.Serializable;

/**
 * Les seuils de l'horloge du moteur DDNS, section {@code ddnsEngine}, appliqués à chaud.
 *
 * @param preparingSeconds secondes avant l'échéance où le moteur passe en préparation
 * @param freezeSeconds    secondes avant l'échéance où l'interface gèle les modifications
 */
public record DdnsEngineSetting(int preparingSeconds, int freezeSeconds) implements Serializable {

    public static DdnsEngineSetting defaults() {
        return new DdnsEngineSetting(30, 60);
    }

    /**
     * Le seuil de gel pour un cycle donné, jamais plus de la moitié de ce cycle : avec « Chaque minute »,
     * les 60 secondes par défaut couvraient le cycle entier et la grille restait gelée en permanence.
     */
    public long freezeSecondsFor(long cycleSeconds) {
        return Math.min(freezeSeconds, cycleSeconds / 2);
    }
}
