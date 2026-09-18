package com.projectt48.T9.service;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * La lecture d'une zone Cloudflare en entrées DNS, sans réseau.
 */
class CloudflareHttpClientTest {

    private static final String ZONE = """
            [
              {"type":"A","name":"www.example.com","content":"1.2.3.4","proxied":true,"ttl":1},
              {"type":"AAAA","name":"www.example.com","content":"2001:db8::1","proxied":true,"ttl":1},
              {"type":"A","name":"api.example.com","content":"1.2.3.5","proxied":false,"ttl":300},
              {"type":"A","name":"api.example.com","content":"1.2.3.6","proxied":false,"ttl":300},
              {"type":"MX","name":"example.com","content":"mail.example.com","ttl":1},
              {"type":"AAAA","name":"v6.example.com","content":"2001:db8::2","ttl":1}
            ]""";

    private static JsonArray zone() {
        return JsonParser.parseString(ZONE).getAsJsonArray();
    }

    private static DnsEntry find(DnsList list, String name) {
        return list.getDnsList().stream().filter(entry -> name.equals(entry.getSubDomainName())).findFirst().orElseThrow();
    }

    @Test
    void dualStackImportMergesByNameAndDerivesAddressFamilies() {
        final DnsList list = CloudflareHttpClient.parseRecords(IpSupport.IPV4_AND_IPV6, zone(), "example.com");

        assertEquals("example.com", list.getNameDomain());
        assertEquals(3, list.getDnsList().size());

        final DnsEntry www = find(list, "www.example.com");
        assertEquals(IpSupport.IPV4_AND_IPV6, www.getIpSupport());
        assertEquals(2, www.getRecordTypeList().size());
        assertEquals(1, www.getExtraFeatures().size());

        final DnsEntry api = find(list, "api.example.com");
        assertEquals(IpSupport.IPV4, api.getIpSupport(), "un nom sans AAAA n'est pas suivi en IPv6");
        assertEquals(2, api.getRecordTypeList().size());
        assertTrue(api.getRecordTypeList().stream().allMatch(record -> "A".equals(record.recordRef())));
        assertEquals(300, api.getTtl());

        assertEquals(IpSupport.IPV6, find(list, "v6.example.com").getIpSupport());
        assertNotEquals(www.getIdSubDomain(), api.getIdSubDomain());
    }

    @Test
    void addressesCompareByValueNotByText() {
        assertTrue(CloudflareHttpClient.sameAddress("2001:db8::1", "2001:0DB8:0:0:0:0:0:1"));
        assertTrue(CloudflareHttpClient.sameAddress("1.2.3.4", "1.2.3.4"));
        assertFalse(CloudflareHttpClient.sameAddress("2001:db8::1", "2001:db8::2"));
        assertFalse(CloudflareHttpClient.sameAddress("1.2.3.4", "1.2.3.5"));
        assertFalse(CloudflareHttpClient.sameAddress("2001:db8::1", "2001:db8:::1"), "adresse illisible : différente");
    }

    @Test
    void ipv4ImportIgnoresAaaaRecords() {
        final DnsList list = CloudflareHttpClient.parseRecords(IpSupport.IPV4, zone(), "example.com");

        assertEquals(2, list.getDnsList().size());
        final DnsEntry www = find(list, "www.example.com");
        assertEquals(IpSupport.IPV4, www.getIpSupport());
        assertEquals(1, www.getRecordTypeList().size());
    }
}
