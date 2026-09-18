/*
 *
 */
package com.projectt48.T9.enums;

/**
 * Les chaînes internes de T9.
 *
 * <p>Sa méthode {@code valueOf(int)} cherchait un entier dans une table indexée par des chaînes et
 * rendait toujours {@code null} ; personne ne l'appelait, elle est retirée.
 */
public enum InternalString {

    nameListI18n("T9ListI18N"),
    beta("beta"),
    release("release"),
    selectI18n("https://data.project-t48.com/T9/"),
    nameApp("T9"),

    urlVerifyCloudFlare("https://api.cloudflare.com/client/v4/zones/");

    private final String value;

    InternalString(String i) {
        this.value = i;
    }

    public String getValue() {
        return value;
    }
}
