package com.projectt48.T9.enums;

/**
 * Les répertoires et noms de fichiers de T9, relatifs à sa racine de données.
 *
 * <p>Sa méthode {@code valueOf(int)} cherchait un entier dans une table indexée par des chaînes et
 * rendait toujours {@code null} ; personne ne l'appelait, elle est retirée.
 */
public enum CommonDir {
    configurationDb("H2-file"),
    T9global("globalBase"),
    T9user("userBase"),
    i8nDir("I18N"),
    resourceDir("resource"),
    userDbConf("DB"),
    internalConf("T9-config"),
    // préfixés : noms hérités du temps où la racine de données était partagée avec T10
    configStore("T9-configstore"),
    auditLog("T9-audit"),
    snapshots("T9-snapshots"),
    serviceDir("T9-service");

    private final String value;

    CommonDir(String i) {
        this.value = i;
    }

    public String getValue() {
        return value;
    }
}
