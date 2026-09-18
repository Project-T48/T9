package com.projectt48.T9.enums;

public enum ProviderIpV4 {

    provider_A("https://api.ipify.org", "https://icanhazip.com", "https://ifconfig.me/ip", "Priorité Ipify (Secours: Icanhazip / Ifconfig)"),
    provider_B("https://icanhazip.com", "https://ifconfig.me/ip", "https://v4.ident.me", "Priorité Icanhazip (Secours: Ifconfig / Ident.me)"),
    provider_C("https://ifconfig.me/ip", "https://v4.ident.me", "https://api.ipify.org", "Priorité Ifconfig (Secours: Ident.me / Ipify)"),
    provider_D("https://v4.ident.me", "https://api.ipify.org", "https://icanhazip.com", "Priorité Ident.me (Secours: Ipify / Icanhazip)");

    private final String urlMain;
    private final String urlBackup1;
    private final String urlBackup2;
    private final String friendlyName;

    ProviderIpV4(String urlMain, String urlBackup1, String urlBackup2, String friendlyName) {
        this.urlMain = urlMain;
        this.urlBackup1 = urlBackup1;
        this.urlBackup2 = urlBackup2;
        this.friendlyName = friendlyName;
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

    public String getFriendlyName() {
        return friendlyName;
    }

    @Override
    public String toString() {
        return this.friendlyName;
    }
}