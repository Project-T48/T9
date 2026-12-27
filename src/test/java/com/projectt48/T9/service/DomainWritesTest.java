package com.projectt48.T9.service;

import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.model.CloudflareConf;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.records.RecordType;
import com.projectt48.T9.service.CloudflareConfigService.Outcome;
import com.projectt48.T9.service.CloudflareConfigService.Zone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Un domaine s'écrit en entier ou pas du tout, une seule fois, et une base en panne ne passe jamais pour vide. */
class DomainWritesTest {

    private static final String USER = "alice";
    private static final String HOME = "203.0.113.5";

    private final CloudflareConfigService cloudflare = new CloudflareConfigService();
    private FakeCloudflare fake;

    @BeforeEach
    void emptyDataBaseAndFakeCloudflare() throws Exception {
        fake = new FakeCloudflare(USER);
    }

    @AfterEach
    void backToCloudflare() {
        fake.close();
    }

    // ---------------------------------------------------------------- d'un seul bloc

    @Test
    void aFailedAdditionLeavesNothingBehind() throws Exception {
        whileRefusing("providerConfigurations", "typeConf <> 'CloudFlare'", () -> addZone("zone1"));

        assertEquals(List.of(0, 0, 0), rows());
        assertEquals(List.of(), DnsConfigurationService.getAllIdConf(USER));
        assertEquals(Outcome.CREATED, cloudflare.create(USER, zone("zone1")).outcome(), "un nouvel essai passe");
    }

    @Test
    void aFailedRemovalRemovesNothing() throws Exception {
        final String idConf = addZone("zone1");

        whileRefusing("registerConfigurations", "listIdConf <> '[]'", () -> registrar().removeConfigurationConf(USER, idConf));

        assertEquals(List.of(1, 1, 1), rows());
        assertEquals(FakeCloudflare.TOKEN, cloudflare.getConfiguration(USER, idConf).getTokenAuth());

        registrar().removeConfigurationConf(USER, idConf);
        assertEquals(List.of(0, 0, 0), rows(), "le jeton part avec le domaine");
        assertEquals(List.of(), DnsConfigurationService.getAllIdConf(USER));
    }

    @Test
    void aFailedReloadChangesNeitherTheEntriesNorTheToken() throws Exception {
        final String idConf = addZone("zone1");
        final CloudflareConf newToken = conf("zone1");
        newToken.setTokenAuth("jeton-neuf");
        final DnsList empty = new DnsList();
        empty.setNameDomain("exemple.test");

        whileRefusing("providerConfigurations", "jsonConf NOT LIKE '%jeton-neuf%'",
                () -> registrar().reload(USER, idConf, newToken, empty, IpSupport.IPV4_AND_IPV6));

        assertEquals(List.of(1, 1, 1), rows());
        assertEquals(FakeCloudflare.TOKEN, cloudflare.getConfiguration(USER, idConf).getTokenAuth());
        assertTrue(registrar().reload(USER, idConf, newToken, empty, IpSupport.IPV4_AND_IPV6).isPresent());
        assertEquals("jeton-neuf", cloudflare.getConfiguration(USER, idConf).getTokenAuth());
    }

    @Test
    void aDomainRemovedDuringItsReloadDoesNotComeBack() throws Exception {
        final String idConf = addZone("zone1");
        registrar().removeConfigurationConf(USER, idConf);

        assertTrue(registrar().reload(USER, idConf, conf("zone1"), zone("zone1").records(), IpSupport.IPV4_AND_IPV6).isEmpty());

        assertEquals(List.of(0, 0, 0), rows());
    }

    // ---------------------------------------------------------------- une seule fois

    @Test
    void additionsAtTheSameMomentLoseNothingAndDoubleNothing() throws Exception {
        final int zones = 4;
        final CyclicBarrier together = new CyclicBarrier(zones * 3);
        try (ExecutorService accounts = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int round = 0; round < 5; round++) {
                final List<Future<Outcome>> additions = new ArrayList<>();
                for (int i = 0; i < zones * 3; i++) {
                    final Zone zone = zone("round" + round + "zone" + i % zones);
                    additions.add(accounts.submit(() -> {
                        together.await();
                        return cloudflare.create(USER, zone).outcome();
                    }));
                }
                final List<Outcome> outcomes = new ArrayList<>();
                for (Future<Outcome> addition : additions) outcomes.add(addition.get());

                assertEquals(zones, outcomes.stream().filter(Outcome.CREATED::equals).count(), outcomes.toString());
                assertEquals(zones * 2, outcomes.stream().filter(Outcome.ALREADY_EXISTS::equals).count(), outcomes.toString());
                final int expected = zones * (round + 1);
                assertEquals(expected, DnsConfigurationService.getAllIdConf(USER).size());
                assertEquals(List.of(expected, expected, expected), rows());
            }
        }
    }

    // ---------------------------------------------------------------- une base en panne

    @Test
    void anUnreadableDomainIsNotAnEmptyOne() throws Exception {
        final String idConf = addZone("zone1");
        fake.zone.add("A www.exemple.test " + HOME);

        without("dnsConfigurations", () -> DnsConfigurationService.getAllConfigurationDNS(USER, idConf));
        without("dnsConfigurations", () -> cloudflare.reload(USER, idConf));
        without("providerConfigurations", () -> cloudflare.getConfiguration(USER, idConf));
        without("providerConfigurations", () -> cloudflare.create(USER, zone("zone1")));

        assertEquals(List.of(1, 1, 1), rows());
        assertTrue(cloudflare.reload(USER, idConf).changes().isEmpty());
    }

    @Test
    void anUnreadableAccountIsNotAnUnknownOne() throws Exception {
        ServiceUserService.addManualDisable(USER);

        without("userService", () -> ServiceUserService.getUserStatus(USER));
        without("userService", () -> UserLifecycleService.registerUserOnLogin(USER));
        assertEquals(UserServiceStatus.userDisabledManual, ServiceUserService.getUserStatus(USER));

        ServiceUserService.removeManualDisable(USER);
        without("userService", () -> ServiceUserService.addManualDisable(USER));
        assertEquals(UserServiceStatus.userEnabled, ServiceUserService.getUserStatus(USER), "une suspension perdue n'est pas annoncée comme faite");
    }

    // ----------------------------------------------------------------

    /** Le geste échoue tant que la base refuse ces lignes. */
    private static void whileRefusing(String table, String accepted, Executable gesture) throws SQLException {
        execute("ALTER TABLE " + table + " ADD CONSTRAINT refusedByTest CHECK (" + accepted + ") NOCHECK");
        try {
            assertThrows(IllegalStateException.class, gesture);
        } finally {
            execute("ALTER TABLE " + table + " DROP CONSTRAINT refusedByTest");
        }
    }

    /** Le geste échoue tant que la table manque. */
    private static void without(String table, Executable gesture) throws SQLException {
        execute("ALTER TABLE " + table + " RENAME TO goneDuringTest");
        try {
            assertThrows(IllegalStateException.class, gesture);
        } finally {
            execute("ALTER TABLE goneDuringTest RENAME TO " + table);
        }
    }

    private static void execute(String sql) throws SQLException {
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    /** Les domaines, les entrées et les jetons du compte. */
    private static List<Integer> rows() throws SQLException {
        final List<Integer> counts = new ArrayList<>();
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            for (String table : List.of("dnsPrimaryDomains", "dnsConfigurations", "providerConfigurations")) {
                try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + table + " WHERE idUser = '" + USER + "'")) {
                    rs.next();
                    counts.add(rs.getInt(1));
                }
            }
        }
        return counts;
    }

    private String addZone(String idZone) {
        return cloudflare.create(USER, zone(idZone)).idConf();
    }

    /** Une zone telle que Cloudflare l'aurait donnée, avec une seule entrée, suivie. */
    private static Zone zone(String idZone) {
        final DnsEntry entry = new DnsEntry();
        entry.setIdSubDomain("sub-" + idZone);
        entry.setSubDomainName("www.exemple.test");
        entry.setIpSupport(IpSupport.IPV4);
        entry.setDomainVerified(true);
        entry.addRecordType(new RecordType("A", HOME));
        final DnsList records = new DnsList();
        records.setNameDomain("exemple.test");
        records.addDNS(entry);
        return new Zone(Outcome.READ, conf(idZone), records);
    }

    private static CloudflareConf conf(String idZone) {
        final CloudflareConf conf = new CloudflareConf();
        conf.setIdRegister(RegisterNormalised.CloudFlare.getValue().getIdRegister());
        conf.setZoneId(idZone);
        conf.setTokenAuth(FakeCloudflare.TOKEN);
        return conf;
    }

    private static RegisterNormalisedService<CloudflareConf> registrar() {
        return new RegisterNormalisedService<>(RegisterNormalised.CloudFlare);
    }
}
