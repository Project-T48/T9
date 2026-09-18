package com.projectt48.T9.enums;

public enum IpSupport {

    IPV4("IPv4 uniquement", "IPv4"),
    IPV6("IPv6 uniquement", "IPv6"),
    IPV4_AND_IPV6("IPv4 et IPv6 (Dual-Stack)", "IPv4 + IPv6");

    private final String name;          // Nom complet descriptif (ex: "IPv4 et IPv6 (Dual-Stack)")
    private final String friendlyName;    // Format court compact (ex: "IPv4 + IPv6")

    // Constructeur
    IpSupport(String name, String friendlyName) {
        this.name = name;
        this.friendlyName = friendlyName;
    }

    // Getters
    public String getName() {
        return name;
    }

    public String getFriendlyName() {
        return friendlyName;
    }
}