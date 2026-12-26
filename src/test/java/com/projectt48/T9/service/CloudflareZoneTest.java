package com.projectt48.T9.service;

import com.projectt48.T9.db.AccountDataBase;
import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.db.DnsListDataBase;
import com.projectt48.T9.enums.InternalString;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.records.RecordType;
import com.projectt48.T9.records.ZoneChanges;
import com.projectt48.T9.service.CloudflareConfigService.Outcome;
import com.projectt48.T9.service.CloudflareConfigService.Zone;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lire, ajouter, recharger et mettre à jour une zone, contre un faux Cloudflare local et la base de test. */
class CloudflareZoneTest {

    private static final String USER = "alice";
    private static final String TOKEN = "jeton-de-test";
    private static final String HOME = "203.0.113.5";
    private static final String NEW_HOME = "203.0.113.77";
    private static final String ELSEWHERE = "198.51.100.9";

    private final CloudflareConfigService cloudflare = new CloudflareConfigService();
    /** La zone du faux Cloudflare : « type nom adresse ». */
    private final List<String> zone = new ArrayList<>();
    private final List<String> writes = new ArrayList<>();
    private HttpServer server;

    @BeforeEach
    void emptyDataBaseAndFakeCloudflare() throws Exception {
        assertTrue(DbParam.jdbcUrl().replace('\\', '/').contains("/target/program-data/"),
                "ce test efface des données : il ne tourne que sur la base de test, pas sur " + DbParam.jdbcUrl());
        new AccountDataBase().deleteAccount(USER);
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM publicAddresses");
            stmt.execute("DELETE FROM dnsHistory");
        }
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/zones/zone1", this::answer);
        server.start();
        CloudflareHttpClient.zonesUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/zones/";
    }

    @AfterEach
    void backToCloudflare() {
        CloudflareHttpClient.zonesUrl = InternalString.urlVerifyCloudFlare.getValue();
        server.stop(0);
    }

    // ---------------------------------------------------------------- lire et ajouter

    @Test
    void readingAZoneProposesOnlyWhatLeadsHereAndSavesNothing() {
        zone.addAll(List.of("A www.exemple.test " + HOME, "A mail.exemple.test " + ELSEWHERE, "MX exemple.test mail"));
        HistoryService.addressSeen(true, HOME);
        HistoryService.addressSeen(true, NEW_HOME);

        final Zone read = cloudflare.read(USER, " zone1 ", TOKEN);

        assertEquals(Outcome.READ, read.outcome());
        assertEquals("exemple.test", read.records().getNameDomain());
        assertEquals(List.of("www.exemple.test true", "mail.exemple.test false"), read.records().getDnsList().stream()
                .map(entry -> entry.getSubDomainName() + " " + entry.isDomainVerified()).toList());
        assertEquals(List.of(), DnsConfigurationService.getAllIdConf(USER));
        assertEquals(Outcome.INVALID_CREDENTIALS, cloudflare.read(USER, "zone1", "un autre").outcome());
    }

    @Test
    void aZoneIsAddedOnceWithTheChoicesMade() {
        zone.addAll(List.of("A www.exemple.test " + HOME, "A mail.exemple.test " + ELSEWHERE));
        final Zone read = cloudflare.read(USER, "zone1", TOKEN);
        read.records().getDnsList().getLast().setDomainVerified(true);

        final CloudflareConfigService.Result result = cloudflare.create(USER, read);

        assertEquals(Outcome.CREATED, result.outcome());
        assertFalse(entry(result.idConf(), "www.exemple.test").isDomainVerified());
        assertTrue(entry(result.idConf(), "mail.exemple.test").isDomainVerified());
        assertEquals(Outcome.ALREADY_EXISTS, cloudflare.create(USER, read).outcome());
        assertEquals(Outcome.ALREADY_EXISTS, cloudflare.read(USER, "zone1", TOKEN).outcome());
    }

    // ---------------------------------------------------------------- recharger

    @Test
    void reloadingKeepsTheChoicesAndFollowsNothingNew() {
        zone.addAll(List.of("A www.exemple.test " + HOME, "A off.exemple.test " + HOME, "A gone.exemple.test " + HOME));
        final String idConf = added();
        follow(idConf, "off.exemple.test", false);
        final String idWww = entry(idConf, "www.exemple.test").getIdSubDomain();
        zone.removeLast();
        zone.add("A new.exemple.test " + ELSEWHERE);

        final CloudflareConfigService.Result result = cloudflare.reload(USER, idConf);

        assertEquals(new ZoneChanges(List.of("new.exemple.test"), List.of("gone.exemple.test"), List.of()), result.changes());
        assertEquals(idWww, entry(idConf, "www.exemple.test").getIdSubDomain());
        assertTrue(entry(idConf, "www.exemple.test").isDomainVerified());
        assertFalse(entry(idConf, "off.exemple.test").isDomainVerified());
        assertFalse(entry(idConf, "new.exemple.test").isDomainVerified());
        assertEquals(SyncState.SKIPPED, entry(idConf, "new.exemple.test").getInternalData().getSyncState());
        assertNull(entry(idConf, "gone.exemple.test"));
        assertTrue(cloudflare.reload(USER, idConf).changes().isEmpty());
        assertEquals(List.of(), writes);
        assertEquals(Outcome.NOT_FOUND, cloudflare.reload(USER, "inconnue").outcome());
    }

    @Test
    void anEntryThatOnlyHasTheOtherAddressLeftIsNoLongerFollowed() {
        zone.addAll(List.of("A www.exemple.test " + ELSEWHERE, "AAAA www.exemple.test 2001:db8::1"));
        final String idConf = added();
        final DnsEntry www = entry(idConf, "www.exemple.test");
        www.setIpSupport(IpSupport.IPV6);
        DnsConfigurationService.addConfigurationDNS(USER, idConf, www);
        zone.removeLast();

        assertEquals(List.of("www.exemple.test"), cloudflare.reload(USER, idConf).changes().unfollowed());
        assertFalse(entry(idConf, "www.exemple.test").isDomainVerified());
    }

    @Test
    void anEntryBackInTheZoneIsNoLongerMissing() {
        zone.add("A www.exemple.test " + HOME);
        final String idConf = added();
        zone.clear();
        update(idConf, "www.exemple.test");
        assertEquals(SyncState.DESYNC, entry(idConf, "www.exemple.test").getInternalData().getSyncState());
        zone.add("A www.exemple.test " + HOME);

        assertTrue(cloudflare.reload(USER, idConf).changes().isEmpty());

        assertEquals(SyncState.PENDING, entry(idConf, "www.exemple.test").getInternalData().getSyncState());
        assertNull(entry(idConf, "www.exemple.test").getInternalData().getLastError());
    }

    // ---------------------------------------------------------------- mettre à jour

    @Test
    void anUpdateShowsTheNewAddressAndEntersTheHistoryOnce() {
        zone.add("A www.exemple.test " + HOME);
        final String idConf = added();

        update(idConf, "www.exemple.test");
        update(idConf, "www.exemple.test");

        assertEquals(List.of("PATCH " + NEW_HOME), writes);
        assertEquals(List.of(new RecordType("A", NEW_HOME)), entry(idConf, "www.exemple.test").getRecordTypeList());
        assertEquals(List.of("www.exemple.test SYNCED A → " + NEW_HOME), history());
    }

    @Test
    void aNameTurnedIntoACnameIsMissingAndNotUpToDate() {
        zone.add("A www.exemple.test " + HOME);
        final String idConf = added();
        zone.set(0, "CNAME www.exemple.test ailleurs.test");

        update(idConf, "www.exemple.test");
        update(idConf, "www.exemple.test");

        final DnsEntry www = entry(idConf, "www.exemple.test");
        assertEquals(SyncState.DESYNC, www.getInternalData().getSyncState());
        assertEquals(List.of(new RecordType("A", HOME)), www.getRecordTypeList(), "ses dernières adresses connues restent");
        assertEquals(1, history().size(), "la panne s'inscrit à son début, pas à chaque cycle");
        assertEquals(List.of(), writes);
    }

    @Test
    void theEngineDoesNotUndoWhatWasDecidedDuringItsCall() {
        zone.addAll(List.of("A www.exemple.test " + HOME, "A gone.exemple.test " + HOME));
        final String idConf = added();
        final DnsEntry www = entry(idConf, "www.exemple.test");
        final DnsEntry gone = entry(idConf, "gone.exemple.test");
        follow(idConf, "www.exemple.test", false);
        new DnsListDataBase().deleteDns(USER, idConf, gone.getIdSubDomain());

        // le moteur termine avec ce qu'il avait lu avant
        sync(idConf, www);
        sync(idConf, gone);

        assertFalse(entry(idConf, "www.exemple.test").isDomainVerified());
        assertEquals(SyncState.SYNCED, entry(idConf, "www.exemple.test").getInternalData().getSyncState());
        assertNull(entry(idConf, "gone.exemple.test"));
    }

    @Test
    void anAccountOutsideTheServiceIsNotUpdated() {
        assertEquals(UpdateService.DomainUpdate.USER_INACTIVE,
                UpdateService.getInstanceUpdateService().updateDomainNow(USER, "conf"));
    }

    // ----------------------------------------------------------------

    /** Ajoute la zone, toutes ses entrées suivies. */
    private String added() {
        final Zone read = cloudflare.read(USER, "zone1", TOKEN);
        read.records().getDnsList().forEach(entry -> entry.setDomainVerified(true));
        return cloudflare.create(USER, read).idConf();
    }

    private static DnsEntry entry(String idConf, String name) {
        return DnsConfigurationService.getAllConfigurationDNS(USER, idConf).getDnsList().stream()
                .filter(entry -> name.equals(entry.getSubDomainName())).findFirst().orElse(null);
    }

    private static void follow(String idConf, String name, boolean followed) {
        final DnsEntry entry = entry(idConf, name);
        entry.setDomainVerified(followed);
        DnsConfigurationService.addConfigurationDNS(USER, idConf, entry);
    }

    private static void update(String idConf, String name) {
        sync(idConf, entry(idConf, name));
    }

    private static void sync(String idConf, DnsEntry entry) {
        InstantUpdate.syncEntry(entry, RegisterNormalised.CloudFlare, new Setting(), USER, idConf, NEW_HOME, null, changed -> {
        });
    }

    private static List<String> history() {
        return HistoryService.changes(10).stream()
                .map((EntryChange change) -> change.name() + " " + change.state() + " " + change.detail()).toList();
    }

    private void answer(HttpExchange exchange) throws IOException {
        final String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        final String path = exchange.getRequestURI().getPath();
        final String query = exchange.getRequestURI().getQuery();
        final JSONObject answer = new JSONObject();
        int status = 200;
        if (!("Bearer " + TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
            status = 403;
        } else if (path.endsWith("/zone1")) {
            answer.put("result", new JSONObject().put("name", "exemple.test"));
        } else if (exchange.getRequestMethod().equals("PATCH")) {
            final int index = Integer.parseInt(path.substring(path.lastIndexOf('/') + 1));
            final String[] record = zone.get(index).split(" ");
            final String address = new JSONObject(body).getString("content");
            writes.add("PATCH " + address);
            zone.set(index, record[0] + " " + record[1] + " " + address);
            answer.put("result", new JSONObject());
        } else {
            final String name = query != null && query.startsWith("name=")
                    ? URLDecoder.decode(query.substring(5), StandardCharsets.UTF_8) : null;
            answer.put("result", new JSONArray(zone.stream()
                    .filter(line -> name == null || line.split(" ")[1].equals(name))
                    .map(line -> new JSONObject().put("id", String.valueOf(zone.indexOf(line))).put("type", line.split(" ")[0])
                            .put("name", line.split(" ")[1]).put("content", line.split(" ")[2]).put("ttl", 1))
                    .collect(Collectors.toList())));
        }
        final byte[] bytes = answer.toString().getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
