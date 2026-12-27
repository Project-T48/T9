package com.projectt48.T9.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * La validation des adresses renvoyées par les fournisseurs d'IP publique, sans réseau.
 */
class ServiceUtilTest {

    @Test
    void ipv4RequiresFourOctetsInRange() {
        assertTrue(ServiceUtil.isPublicAddress("1.2.3.4", true));
        assertTrue(ServiceUtil.isPublicAddress("193.250.1.254", true));
        for (String refused : new String[]{null, "", "256.1.1.1", "999.999.999.999", "1.2.3", "1.2.3.4.5", "08.8.8.8", "1.2.3.4 ",
                "<html>1.2.3.4</html>", "2606:4700:4700::1111"}) {
            assertFalse(ServiceUtil.isPublicAddress(refused, true), "acceptée : " + refused);
        }
    }

    @Test
    void ipv6MustParseAsAnIpv6Address() {
        assertTrue(ServiceUtil.isPublicAddress("2606:4700:4700::1111", false));
        assertTrue(ServiceUtil.isPublicAddress("2A01:0CB1:0000:0000:0000:0000:0000:0001", false));
        for (String refused : new String[]{null, "", "::ffff:1.2.3.4", "2606:4700:::1", "1.2.3.4", "::::::::::", "example.com",
                "[2606:4700:4700::1111]", "2606:4700:4700::1111%eth0"}) {
            assertFalse(ServiceUtil.isPublicAddress(refused, false), "acceptée : " + refused);
        }
    }

    @Test
    void anAddressInternetCannotReachIsRefused() {
        for (String refused : new String[]{"0.0.0.0", "10.0.0.1", "100.64.0.1", "100.127.255.255", "127.0.0.1", "169.254.1.1", "172.16.0.1",
                "172.31.255.255", "192.168.1.10", "198.19.0.1", "203.0.113.5", "224.0.0.1", "255.255.255.255"}) {
            assertFalse(ServiceUtil.isPublicAddress(refused, true), "acceptée : " + refused);
        }
        // juste à côté de ces plages, tout est public
        for (String accepted : new String[]{"9.255.255.255", "11.0.0.0", "100.63.255.255", "100.128.0.0", "172.15.255.255", "172.32.0.0",
                "192.167.255.255", "192.169.0.0", "198.17.255.255", "198.20.0.0", "223.255.255.255"}) {
            assertTrue(ServiceUtil.isPublicAddress(accepted, true), "refusée : " + accepted);
        }
        for (String refused : new String[]{"::", "::1", "fe80::1", "fd00::1", "ff02::1", "2001::1", "2001:db8::1", "3fff::1", "64:ff9b::1"}) {
            assertFalse(ServiceUtil.isPublicAddress(refused, false), "acceptée : " + refused);
        }
        for (String accepted : new String[]{"2001:200::1", "2001:4860:4860::8888", "2a01:cb19::1", "3ffe::1"}) {
            assertTrue(ServiceUtil.isPublicAddress(accepted, false), "refusée : " + accepted);
        }
    }
}
