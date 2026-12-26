package com.projectt48.T9.enums;

/** Les services interrogés, dans l'ordre. Leurs textes sont dans les fichiers de langue, sous {@code ProviderIpV6_*}. */
public enum ProviderIpV6 {

    provider_A("https://api6.ipify.org", "https://ipv6.icanhazip.com", "https://v6.ident.me"),
    provider_B("https://ipv6.icanhazip.com", "https://v6.ident.me", "https://api6.ipify.org"),
    provider_C("https://v6.ident.me", "https://api6.ipify.org", "https://ipv6.icanhazip.com");

    private final String urlMain;
    private final String urlBackup1;
    private final String urlBackup2;

    ProviderIpV6(String urlMain, String urlBackup1, String urlBackup2) {
        this.urlMain = urlMain;
        this.urlBackup1 = urlBackup1;
        this.urlBackup2 = urlBackup2;
    }

    public String getUrlMain() {
        return urlMain;
    }

    public String getUrlBackup1() {
        return urlBackup1;
    }

    public String getUrlBackup2() {
        return urlBackup2;
    }

    /** Le service prioritaire : c'est ce que l'audit retient d'un changement de réglage. */
    @Override
    public String toString() {
        return urlMain;
    }
}