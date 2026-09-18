package com.projectt48.T9.enums;

/**
 * Les types de version.
 *
 * <p>Sa méthode {@code valueOf(int)} cherchait un entier dans une table indexée par des chaînes et
 * rendait toujours {@code null} ; personne ne l'appelait, elle est retirée.
 */
public enum VersionType {

    release("Release "),
    beta("Beta"),

    alpha("Alpha"),

    RC("Release candidate");

    private final String value;

    VersionType(String i) {
        this.value = i;
    }

    public String getValue() {
        return value;
    }
}
