package com.projectt48.T9.enums;

public enum UpdateFrequency {

    MINUTELY("Chaque minute", 60, "1 min"),
    EVERY_5_MINUTES("Toutes les 5 minutes", 300, "5 min"),
    EVERY_15_MINUTES("Toutes les 15 minutes", 900, "15 min"),
    EVERY_30_MINUTES("Toutes les 30 minutes", 1800, "30 min"),
    HOURLY("Chaque heure", 3600, "1 h"),
    EVERY_12_HOURS("Toutes les 12 heures", 43200, "12 h"),
    DAILY("Chaque jour", 86400, "24 h");

    private final String name;              // Description de l'action (ex: "Chaque heure")
    private final int delay;                 // Délai en secondes (ex: 3600)
    private final String delayFriendlyName;  // Format court de la durée (ex: "1 h")

    // Constructeur
    UpdateFrequency(String name, int delay, String delayFriendlyName) {
        this.name = name;
        this.delay = delay;
        this.delayFriendlyName = delayFriendlyName;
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

    // Getters
    public String getName() {
        return name;
    }

    public int getDelay() {
        return delay;
    }

    public String getDelayFriendlyName() {
        return delayFriendlyName;
    }

    /**
     * Retourne le délai converti en millisecondes.
     */
    public long getDelayInMs() {
        return (long) this.delay * 1000;
    }
}