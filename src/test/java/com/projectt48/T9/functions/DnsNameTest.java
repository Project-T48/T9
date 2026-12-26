package com.projectt48.T9.functions;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DnsNameTest {

    private static final String ZONE = "exemple.test";

    @Test
    void whatIsTypedBecomesTheFullName() {
        assertName("exemple.test", "", " ", "@", "exemple.test", "Exemple.Test.");
        assertName("vpn.exemple.test", "vpn", " VPN ", "vpn.exemple.test", "vpn.exemple.test.");
        assertName("a.b.exemple.test", "a.b");
        assertName("*.dev.exemple.test", "*.dev");
        assertName("_acme.exemple.test", "_acme");
        assertName("xn--caf-dma.exemple.test", "xn--caf-dma");
    }

    @Test
    void whatIsNotANameIsRefused() {
        for (String typed : new String[]{"deux mots", "café", "-a", "a-", "a..b", ".a", "a.*", "a/b", "a?x=1", "a".repeat(64), "a.".repeat(125)}) {
            assertEquals(Optional.empty(), DnsName.inZone(typed, ZONE), typed);
        }
    }

    private static void assertName(String expected, String... typed) {
        for (String one : typed) assertEquals(Optional.of(expected), DnsName.inZone(one, ZONE), one);
    }
}
