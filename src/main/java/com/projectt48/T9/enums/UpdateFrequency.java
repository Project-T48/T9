package com.projectt48.T9.enums;

/** Le temps entre deux mises à jour. Ses textes sont dans les fichiers de langue, sous {@code UpdateFrequency_*}. */
public enum UpdateFrequency {

    MINUTELY(60),
    EVERY_5_MINUTES(300),
    EVERY_15_MINUTES(900),
    EVERY_30_MINUTES(1800),
    HOURLY(3600),
    EVERY_12_HOURS(43200),
    DAILY(86400);

    private final int delay; // en secondes

    UpdateFrequency(int delay) {
        this.delay = delay;
    }

    /**
     * Retrouve une fréquence via son délai en secondes.
     */
    public static UpdateFrequency fromDelay(int delay) {
        for (UpdateFrequency freq : UpdateFrequency.values()) {
            if (freq.getDelay() == delay) {
                return freq;
            }
        }
        return HOURLY; // Valeur par défaut
    }

    public int getDelay() {
        return delay;
    }

    /**
     * Retourne le délai converti en millisecondes.
     */
    public long getDelayInMs() {
        return (long) this.delay * 1000;
    }
}