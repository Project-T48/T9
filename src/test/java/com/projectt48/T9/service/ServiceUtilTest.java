package com.projectt48.T9.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * La validation des adresses renvoyées par les fournisseurs d'IP publique, sans réseau.
 */
class ServiceUtilTest {

    @Test
    void ipv4RequiresFourOctetsInRange() {
        assertTrue(ServiceUtil.isValidIpFormat("1.2.3.4", true));
        assertTrue(ServiceUtil.isValidIpFormat("255.255.255.255", true));
        assertTrue(ServiceUtil.isValidIpFormat("0.0.0.0", true));
        assertFalse(ServiceUtil.isValidIpFormat("256.1.1.1", true));
        assertFalse(ServiceUtil.isValidIpFormat("999.999.999.999", true), "l'ancienne expression l'acceptait");
        assertFalse(ServiceUtil.isValidIpFormat("1.2.3", true));
        assertFalse(ServiceUtil.isValidIpFormat("<html>1.2.3.4</html>", true));
        assertFalse(ServiceUtil.isValidIpFormat("", true));
    }

    @Test
    void ipv6MustParseAsAnIpv6Address() {
        assertTrue(ServiceUtil.isValidIpFormat("2001:db8::1", false));
        assertTrue(ServiceUtil.isValidIpFormat("2001:0DB8:0000:0000:0000:0000:0000:0001", false));
        assertFalse(ServiceUtil.isValidIpFormat("::ffff:1.2.3.4", false), "IPv4 transposée : pas une adresse IPv6 publique");
        assertFalse(ServiceUtil.isValidIpFormat("2001:db8:::1", false));
        assertFalse(ServiceUtil.isValidIpFormat("1.2.3.4", false));
        assertFalse(ServiceUtil.isValidIpFormat("::::::::::", false));
        assertFalse(ServiceUtil.isValidIpFormat("example.com", false));
    }
}
