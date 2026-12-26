package com.projectt48.T9.service;

import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.db.HistoryDataBase;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.records.PublicAddress;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce que T9 retient des adresses publiques et des entrées, sur la base de test. */
class HistoryServiceTest {

    private static final long DAY = Duration.ofDays(1).toMillis();

    @BeforeEach
    void noHistory() throws SQLException {
        assertTrue(DbParam.jdbcUrl().replace('\\', '/').contains("/target/program-data/"),
                "ce test efface des données : il ne tourne que sur la base de test, pas sur " + DbParam.jdbcUrl());
        new HistoryDataBase();
        execute("DELETE FROM publicAddresses");
        execute("DELETE FROM dnsHistory");
    }

    @Test
    void theSameAddressLastsAndAnotherOneOpensALine() {
        HistoryService.addressSeen(IpSupport.IPV4, "203.0.113.5", DAY);
        HistoryService.addressSeen(IpSupport.IPV6, "2001:db8::1", DAY);
        HistoryService.addressSeen(IpSupport.IPV4, "203.0.113.5", 2 * DAY);
        HistoryService.addressSeen(IpSupport.IPV6, "2001:0db8:0:0:0:0:0:1", 3 * DAY);
        HistoryService.addressSeen(IpSupport.IPV4, "203.0.113.6", 4 * DAY);
        HistoryService.addressSeen(IpSupport.IPV4, "203.0.113.5", 5 * DAY);

        assertEquals(List.of(new PublicAddress(IpSupport.IPV4, "203.0.113.5", 5 * DAY, 5 * DAY),
                new PublicAddress(IpSupport.IPV4, "203.0.113.6", 4 * DAY, 4 * DAY),
                new PublicAddress(IpSupport.IPV6, "2001:db8::1", DAY, 3 * DAY),
                new PublicAddress(IpSupport.IPV4, "203.0.113.5", DAY, 2 * DAY)), HistoryService.addresses());
        assertEquals(5 * DAY, HistoryService.latestAddress(true).orElseThrow().since());
    }

    @Test
    void anAddressIsForgottenAYearAfterItsLastSight() {
        HistoryService.addressSeen(IpSupport.IPV4, "203.0.113.5", DAY);
        HistoryService.addressSeen(IpSupport.IPV4, "203.0.113.6", 200 * DAY);
        HistoryService.addressSeen(IpSupport.IPV4, "203.0.113.7", 400 * DAY);

        assertEquals(List.of("203.0.113.7", "203.0.113.6"), HistoryService.addresses().stream().map(PublicAddress::address).toList());
    }

    @Test
    void onlyAChangeIsNews() {
        assertTrue(InstantUpdate.isNews(SyncState.SYNCED, SyncState.SYNCED, true));
        assertTrue(InstantUpdate.isNews(SyncState.ERROR, SyncState.ERROR, true), "l'IPv4 posée malgré une IPv6 introuvable");
        assertTrue(InstantUpdate.isNews(SyncState.SYNCED, SyncState.ERROR, false));
        assertTrue(InstantUpdate.isNews(SyncState.ERROR, SyncState.SYNCED, false));
        assertTrue(InstantUpdate.isNews(SyncState.ERROR, SyncState.DESYNC, false));
        assertFalse(InstantUpdate.isNews(SyncState.ERROR, SyncState.ERROR, false));
        assertFalse(InstantUpdate.isNews(SyncState.PENDING, SyncState.SYNCED, false));
    }

    @Test
    void aBackupFromBeforeTheHistoryIsUsableAtOnce(@TempDir Path directory) throws SQLException {
        execute("DROP TABLE publicAddresses");
        execute("DROP TABLE dnsHistory");
        final Path backup = directory.resolve("ancienne.sql");
        DbParam.backupTo(backup);

        DbParam.restoreFrom(backup);

        HistoryService.addressSeen(IpSupport.IPV4, "203.0.113.5", DAY);
        assertEquals(1, HistoryService.addresses().size());
        assertEquals(List.of(), HistoryService.changes(10));
    }

    private static void execute(String sql) throws SQLException {
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }
}
