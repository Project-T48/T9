package com.projectt48.T9.db;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.Register;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.service.UpdateService;
import com.projectt48.T9.service.UserLifecycleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * L'effacement d'un compte, sur la base que surefire place sous {@code target/program-data} : jamais sur
 * la base réelle.
 */
class AccountDataBaseTest {

    private static final String ALICE = "alice";
    private static final String BOB = "bob";

    @BeforeEach
    void twoAccounts() throws SQLException {
        assertTrue(DbParam.jdbcUrl().replace('\\', '/').contains("/target/program-data/"),
                "ce test efface des données : il ne tourne que sur la base de test, pas sur " + DbParam.jdbcUrl());
        new AccountDataBase();
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            for (String table : tablesWithUser(conn)) stmt.execute("DELETE FROM " + table);
        }
        fill(ALICE);
        fill(BOB);
    }

    private static void fill(String idUser) throws SQLException {
        final String idConf = "conf-" + idUser;
        new ServiceUserDataBase().saveOrUpdateUser(idUser, Long.MAX_VALUE, UserServiceStatus.userEnabled);
        new SettingDataBase(idUser).saveVariable("updateFrequency", "MINUTELY");
        new RegisterNormalisedDataBase().saveProviderConfig(idUser, idConf, "CloudFlare", Map.of("token", "jeton de " + idUser));
        final Register register = new Register();
        register.setIdRegister("registrar");
        register.addListIdRegister(idConf);
        new RegisterDataBase().saveRegister(idUser, register);

        final DnsListDataBase dns = new DnsListDataBase();
        dns.savePrimaryDomain(idUser, idConf, idUser + ".test");
        final DnsEntry entry = new DnsEntry();
        entry.idSubDomain = "sub-" + idUser;
        entry.subDomainName = "www." + idUser + ".test";
        entry.ipSupport = IpSupport.IPV4_AND_IPV6;
        dns.saveDns(idUser, idConf, entry);
        new HistoryDataBase().insertChange(entry.idSubDomain, new EntryChange(idUser, entry.subDomainName, SyncState.SYNCED, "A → 192.0.2.1", 1));
    }

    @Test
    void everyRowOfTheAccountGoesAndNoneOfAnother() throws SQLException {
        final Map<String, Integer> bobBefore = rows(BOB);
        assertEquals(7, bobBefore.size(), "les sept tables de T9 : " + bobBefore);
        assertTrue(bobBefore.values().stream().allMatch(count -> count == 1), bobBefore.toString());

        assertEquals(7, new AccountDataBase().deleteAccount(ALICE));

        assertTrue(rows(ALICE).values().stream().allMatch(count -> count == 0), rows(ALICE).toString());
        assertEquals(bobBefore, rows(BOB));
    }

    @Test
    void aDomainStoredWithoutItsUserGoesToo() throws SQLException {
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("UPDATE dnsPrimaryDomains SET idUser = NULL");
        }

        new AccountDataBase().deleteAccount(ALICE);

        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT namePrimaryDomain FROM dnsPrimaryDomains")) {
            assertTrue(rs.next());
            assertEquals("bob.test", rs.getString(1));
            assertFalse(rs.next());
        }
    }

    @Test
    void theEngineForgetsTheAccount() throws SQLException {
        final UpdateService engine = UpdateService.getInstanceUpdateService();
        engine.startUserClock(ALICE, new Setting());
        engine.startUserClock(BOB, new Setting());

        UserLifecycleService.eraseUser(ALICE);

        assertFalse(engine.isUserClockTracking(ALICE));
        assertTrue(engine.isUserClockTracking(BOB));
        assertTrue(rows(ALICE).values().stream().allMatch(count -> count == 0));
        engine.stopUserClock(BOB);
    }

    @Test
    void theEngineKeepsAnAccountThatCouldNotBeErased() throws SQLException {
        final UpdateService engine = UpdateService.getInstanceUpdateService();
        engine.startUserClock(ALICE, new Setting());
        final Map<String, Integer> before = rows(ALICE);
        rename("appSettings", "appSettingsHidden");
        try {
            assertThrows(IllegalStateException.class, () -> UserLifecycleService.eraseUser(ALICE));
        } finally {
            rename("appSettingsHidden", "appSettings");
        }

        assertTrue(engine.isUserClockTracking(ALICE));
        assertEquals(before, rows(ALICE));
        UserLifecycleService.eraseUser(ALICE);
        assertFalse(engine.isUserClockTracking(ALICE), "l'effacement refait aboutit");
    }

    @Test
    void anErasedAccountDoesNotComeBackInTheHistory() throws SQLException {
        new AccountDataBase().deleteAccount(ALICE);

        // ce qu'un travail lu avant l'effacement écrirait après lui
        new HistoryDataBase().insertChange("sub-alice", new EntryChange(ALICE, "www.alice.test", SyncState.ERROR, "HTTP 403", 2));
        assertFalse(new ServiceUserDataBase().stopExpired(ALICE, Long.MAX_VALUE));

        assertTrue(rows(ALICE).values().stream().allMatch(count -> count == 0), rows(ALICE).toString());
    }

    @Test
    void theExportShowsEveryTableOfTheAccountAndNoSecret() {
        final String export = UserLifecycleService.exportUser(ALICE);
        final JsonObject data = JsonParser.parseString(export).getAsJsonObject().getAsJsonObject("data");

        assertEquals(7, data.size(), "une partie par table : " + export);
        data.asMap().forEach((part, rows) -> assertEquals(1, rows.getAsJsonArray().size(), part));
        assertEquals("www.alice.test", data.getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString());
        assertFalse(export.contains("jeton de"), "un jeton est un secret : " + export);
        assertTrue(export.contains("token"), "ce qui est retenu est nommé : " + export);
        assertFalse(export.contains(BOB), export);
    }

    @Test
    void theExportOfAnUnknownAccountIsEmpty() {
        new AccountDataBase().readAccount("inconnu").asMap()
                .forEach((part, rows) -> assertEquals(0, rows.getAsJsonArray().size(), part));
    }

    /** T10 n'est pas démarré ici : comme en panne, il ne peut pas dire si le compte existe. */
    @Test
    void nothingIsErasedWhenT10CannotAnswer() throws SQLException {
        final Map<String, Integer> before = rows(ALICE);

        assertThrows(RuntimeException.class, UserLifecycleService::usersWithoutAccount);
        assertThrows(RuntimeException.class, () -> UserLifecycleService.eraseUserWithoutAccount(ALICE));

        assertEquals(before, rows(ALICE));
    }

    /** Un compte sans rien dans T9 s'efface aussi : un refus bloquerait l'effacement dans T10. */
    @Test
    void anUnknownAccountIsNoError() {
        assertEquals(0, new AccountDataBase().deleteAccount("inconnu"));
    }

    private static void rename(String table, String name) throws SQLException {
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE " + table + " RENAME TO " + name);
        }
    }

    private static Map<String, Integer> rows(String idUser) throws SQLException {
        final Map<String, Integer> rows = new TreeMap<>();
        try (Connection conn = DbParam.getConnection()) {
            for (String table : tablesWithUser(conn)) {
                try (PreparedStatement stmt = conn.prepareStatement("SELECT COUNT(*) FROM " + table + " WHERE idUser = ?")) {
                    stmt.setString(1, idUser);
                    try (ResultSet rs = stmt.executeQuery()) {
                        rs.next();
                        rows.put(table, rs.getInt(1));
                    }
                }
            }
        }
        return rows;
    }

    /** Toute table qui porte un utilisateur, lue dans la base : une table ajoutée et oubliée fait échouer le test. */
    private static List<String> tablesWithUser(Connection conn) throws SQLException {
        final List<String> tables = new ArrayList<>();
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery("""
                SELECT TABLE_NAME FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = 'PUBLIC' AND COLUMN_NAME = 'IDUSER'
                ORDER BY TABLE_NAME
                """)) {
            while (rs.next()) tables.add(rs.getString(1));
        }
        return tables;
    }
}
