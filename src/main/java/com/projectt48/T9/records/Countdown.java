package com.projectt48.T9.records;

/**
 * L'horloge du moteur à un instant, par compte suivi.
 *
 * @param totalSeconds la durée de l'attente en cours : la fréquence du compte, ou moins au démarrage et après
 *                     une panne passagère
 */
public record Countdown(
        java.util.Map<String, Long> remainingSeconds,
        java.util.Map<String, Long> totalSeconds,
        boolean isFrozen
) {
}