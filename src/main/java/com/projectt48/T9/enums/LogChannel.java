package com.projectt48.T9.enums;

/**
 * Les canaux de journal de T9.
 *
 * <p>Sa méthode {@code valueOf(int)} cherchait un entier dans une table indexée par des chaînes et
 * rendait toujours {@code null} ; personne ne l'appelait, elle est retirée.
 */
public enum LogChannel {
    globalLog("T9-global"),
    webSocketSend("webSocketSend"),
    fonctionPoolConnection("fonctionPoolConnection"),
    fonctionSqlSelect("sqlSelect");

    private final String value;

    LogChannel(String i) {
        this.value = i;
    }

    public String getValue() {
        return value;
    }
}
