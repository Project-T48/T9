package com.projectt48.T9.db;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.DnsSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les chiffres de la vue d'ensemble, sur la base que surefire place sous {@code target/program-data}. */
class DnsSummaryTest {

    private final DnsListDataBase dns = new DnsListDataBase();

    @BeforeEach
    void noEntry() throws SQLException {
        assertTrue(DbParam.jdbcUrl().replace('\\', '/').contains("/target/program-data/"),
                "ce test efface des données : il ne tourne que sur la base de test, pas sur " + DbParam.jdbcUrl());
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM dnsConfigurations");
            stmt.execute("DELETE FROM dnsPrimaryDomains");
        }
    }

    @Test
    void withoutEntryNothingHasEverSucceeded() {
        assertEquals(new DnsSummary(0, 0, 0, List.of()), dns.summary(null));
    }

    @Test
    void onlyFollowedEntriesFailAndTheLatestComesFirst() {
        dns.savePrimaryDomain("alice", "conf-a", "alice.test");
        dns.savePrimaryDomain("bob", "conf-b", "bob.test");
        save("alice", "conf-a", "www.alice.test", true, SyncState.SYNCED, 100, 100, null);
        save("alice", "conf-a", "old.alice.test", true, SyncState.ERROR, 200, 50, "refusé");
        save("bob", "conf-b", "gone.bob.test", true, SyncState.DESYNC, 300, 0, "absent");
        save("bob", "conf-b", "off.bob.test", false, SyncState.ERROR, 400, 0, "décochée depuis");

        final DnsSummary summary = dns.summary(null);

        assertEquals(3, summary.followed());
        assertEquals(1, summary.ignored());
        assertEquals(100, summary.lastSuccess());
        assertEquals(List.of(new DnsSummary.Failing("bob", "gone.bob.test", SyncState.DESYNC, "absent"),
                new DnsSummary.Failing("alice", "old.alice.test", SyncState.ERROR, "refusé")), summary.failing());

        // l'espace d'un titulaire ne compte que ses entrées
        assertEquals(new DnsSummary(2, 0, 100, List.of(new DnsSummary.Failing("alice", "old.alice.test", SyncState.ERROR, "refusé"))),
                dns.summary("alice"));
        assertEquals(new DnsSummary(0, 0, 0, List.of()), dns.summary("carole"));
    }

    private void save(String idUser, String idConf, String name, boolean followed, SyncState state,
                      long lastModified, long lastSyncAt, String error) {
        final DnsEntry entry = new DnsEntry();
        entry.idSubDomain = name;
        entry.subDomainName = name;
        entry.ipSupport = IpSupport.IPV4_AND_IPV6;
        entry.domainVerified = followed;
        entry.getInternalData().setSyncState(state);
        entry.getInternalData().setLastModified(lastModified);
        entry.getInternalData().setLastSyncAt(lastSyncAt);
        entry.getInternalData().setLastError(error);
        dns.saveDns(idUser, idConf, entry);
    }
}
