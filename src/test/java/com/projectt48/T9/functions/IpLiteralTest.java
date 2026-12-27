package com.projectt48.T9.functions;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Une adresse IP en chiffres, et rien d'autre. */
class IpLiteralTest {

    @Test
    void readsBothFamilies() {
        assertEquals("127.0.0.1", IpLiteral.of(" 127.0.0.1 ").orElseThrow().getHostAddress());
        assertEquals("0:0:0:0:0:0:0:1", IpLiteral.of("::1").orElseThrow().getHostAddress());
    }

    @Test
    void refusesNamesAndShortForms() {
        for (String text : new String[]{null, "", "localhost", "5080", "10.1", "300.1.1.1", "1.2.3.4.5", "a:b"}) {
            assertTrue(IpLiteral.of(text).isEmpty(), "accepté : " + text);
        }
    }

    @Test
    void readsAList() {
        assertEquals(List.of("127.0.0.1", "10.0.0.2", "0:0:0:0:0:0:0:1"),
                IpLiteral.list("127.0.0.1, 10.0.0.2 ;::1").stream().map(InetAddress::getHostAddress).toList());
        assertEquals(List.of(), IpLiteral.list(null));
        assertEquals("adresse IP invalide : proxy",
                assertThrows(IllegalArgumentException.class, () -> IpLiteral.list("127.0.0.1, proxy")).getMessage());
    }
}
