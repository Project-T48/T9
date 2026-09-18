package com.projectt48.T9.enums;

public enum ProviderIpV6 {

    provider_A("https://api6.ipify.org", "https://ipv6.icanhazip.com", "https://v6.ident.me", "Priorité Ipify v6 (Secours: Icanhazip / Ident.me)"),
    provider_B("https://ipv6.icanhazip.com", "https://v6.ident.me", "https://api6.ipify.org", "Priorité Icanhazip v6 (Secours: Ident.me / Ipify)"),
    provider_C("https://v6.ident.me", "https://api6.ipify.org", "https://ipv6.icanhazip.com", "Priorité Ident.me v6 (Secours: Ipify / Icanhazip)");

    private final String urlMain;
    private final String urlBackup1;
    private final String urlBackup2;
    private final String friendlyName;

    ProviderIpV6(String urlMain, String urlBackup1, String urlBackup2, String friendlyName) {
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