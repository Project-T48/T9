package com.projectt48.T9.enums;

/** Les services interrogés, dans l'ordre. Leurs textes sont dans les fichiers de langue, sous {@code ProviderIpV4_*}. */
public enum ProviderIpV4 {

    provider_A("https://api.ipify.org", "https://icanhazip.com", "https://ifconfig.me/ip"),
    provider_B("https://icanhazip.com", "https://ifconfig.me/ip", "https://v4.ident.me"),
    provider_C("https://ifconfig.me/ip", "https://v4.ident.me", "https://api.ipify.org"),
    provider_D("https://v4.ident.me", "https://api.ipify.org", "https://icanhazip.com");

    private final String urlMain;
    private final String urlBackup1;
    private final String urlBackup2;

    ProviderIpV4(String urlMain, String urlBackup1, String urlBackup2) {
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