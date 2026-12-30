package com.projectt48.T9.enums;

/**
 * Les canaux de journal de T9.
 *
 * <p>Sa méthode {@code valueOf(int)} cherchait un entier dans une table indexée par des chaînes et
 * rendait toujours {@code null} ; personne ne l'appelait, elle est retirée. Trois canaux où rien n'était
 * jamais écrit le sont aussi : la page « Journaux » les proposait, toujours vides.
 */
public enum LogChannel {
    globalLog("T9-global");

    /**
     * Le nom de T9 dans logFacility, qui en fait le dossier de ses journaux : {@code T9/logFacility}. Chaque appel le
     * donne : le nom par défaut vaut pour tout le programme, et une bibliothèque peut y mettre le sien. T10 le faisait
     * jusqu'à la 0.0.201, et les journaux de T9 allaient dans {@code T10/logFacility}.
     */
    public static final String APPLICATION = "T9";

    private final String value;

    LogChannel(String i) {
        this.value = i;
    }

    public String getValue() {
        return value;
    }
}
