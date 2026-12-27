package com.projectt48.T9.service;

import com.projectt48.T9.model.Setting;

/**
 * Le compte à rebours d'un compte dans le moteur, en secondes.
 *
 * @param cycle     le temps entre deux mises à jour, choisi par le compte
 * @param total     la durée de l'attente en cours : {@code cycle}, ou moins quand le compte rejoint le moteur
 *                  et après une panne passagère
 * @param remaining ce qu'il reste de cette attente
 * @param failures  les pannes passagères de suite
 */
record UserClock(long cycle, long total, long remaining, int failures) {

    /**
     * L'attente d'un compte qui rejoint le moteur. Elle durait un cycle entier : une adresse changée pendant
     * que T9 était arrêté restait fausse jusqu'à un jour, et une machine éteinte chaque soir ne mettait
     * jamais rien à jour. Trente secondes laissent au réseau le temps de venir ; un compte réglé pour ne pas
     * attendre passe à la première seconde.
     */
    private static final long FIRST_UPDATE_SECONDS = 30;

    /** Les attentes après une panne passagère ; la dernière se répète tant que la panne dure. */
    private static final long[] RETRY_SECONDS = {60, 300, 900};

    static UserClock joining(Setting setting) {
        return waiting(setting.getUpdateFrequency().getDelay(), setting.isFirstRunRunning() ? 1 : FIRST_UPDATE_SECONDS, 0);
    }

    /** @param retry une panne passagère a empêché une partie de la mise à jour */
    UserClock afterUpdate(boolean retry) {
        return retry
                ? waiting(cycle, RETRY_SECONDS[Math.min(failures, RETRY_SECONDS.length - 1)], failures + 1)
                : waiting(cycle, cycle, 0);
    }

    private static UserClock waiting(long cycle, long seconds, int failures) {
        final long total = Math.min(cycle, seconds);
        return new UserClock(cycle, total, total, failures);
    }

    UserClock tick() {
        return new UserClock(cycle, total, remaining - 1, failures);
    }

    /** Une mise à jour forcée : si elle échoue, les essais repartent du plus court. */
    UserClock dueNow() {
        return new UserClock(cycle, total, 0, 0);
    }

    UserClock withCycle(long seconds) {
        return new UserClock(seconds, total, remaining, failures);
    }

    /** Une nouvelle fréquence, appliquée à l'attente en cours : au même point du cycle, sans dépasser le nouveau. */
    UserClock rescaledTo(long seconds) {
        if (remaining > seconds) return new UserClock(seconds, seconds, seconds, failures);
        // une attente courte, de démarrage ou de nouvel essai, ne dépend pas de la fréquence
        if (total < cycle) return withCycle(seconds);
        return new UserClock(seconds, seconds, Math.max(1, Math.round((double) seconds * remaining / cycle)), failures);
    }
}
