/*
 *
 */
package com.projectt48.T9.enums;

/**
 * Les longueurs d'identifiants générés.
 *
 * <p>Une méthode {@code valueOf(int)} indexait une table par la valeur et n'était appelée nulle part ;
 * elle est retirée.
 */
public enum Length {

    idShort(10),

    idMedium(15),

    idLong(30);

    private final int value;

    Length(int i) {
        this.value = i;
    }

    public int getValue() {
        return value;
    }
}
