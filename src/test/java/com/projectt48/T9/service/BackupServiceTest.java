package com.projectt48.T9.service;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.db.AlertDataBase;
import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.db.HistoryDataBase;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.records.AlertSetting;
import com.projectt48.T9.records.BackupSetting;
import com.projectt48.T9.service.BackupService.Backup;
import com.projectt48.T9.service.BackupService.Origin;
import com.projectt48.T9.service.BackupService.UnreadableBackupException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les sauvegardes de la base, sur la base et le répertoire de test. */
class BackupServiceTest {

    private static final String ACTOR = "test";
    private static final LocalDateTime NOON = LocalDateTime.of(2026, 12, 26, 12, 0);

    @TempDir
    private Path elsewhere;

    @BeforeEach
    void oneAddressAndNoBackup() throws SQLException, IOException {
        assertTrue(DbParam.jdbcUrl().replace('\\', '/').contains("/target/program-data/")
                        && BackupService.directory().toString().replace('\\', '/').contains("/target/program-data/"),
                "ce test efface des données : il ne tourne que sur la base de test, pas sur " + DbParam.jdbcUrl());
        new HistoryDataBase();
        address("203.0.113.1");
        if (Files.isDirectory(BackupService.directory())) {
            try (Stream<Path> files = Files.list(BackupService.directory())) {
                for (Path file : files.toList()) Files.delete(file);
            }
        }
    }

    @AfterEach
    void notScheduled() {
        schedule(BackupSetting.defaults());
        BackupScheduler.tick(NOON);
    }

    // ---------------------------------------------------------------- garder, remettre

    @Test
    void aBackupComesBackAndTheStateBeforeItStays() throws SQLException {
        final Path backup = BackupService.create(Origin.MANUAL, ACTOR, NOON);
        address("203.0.113.2");

        BackupService.restore(backup, ACTOR);

        assertEquals("203.0.113.1", address());
        final Backup before = BackupService.list().stream().filter(one -> one.origin() == Origin.BEFORE_RESTORE).findFirst().orElseThrow();
        BackupService.restore(before.file(), ACTOR);
        assertEquals("203.0.113.2", address());
    }

    @Test
    void aDamagedFileNeverEmptiesTheDatabase() throws IOException {
        final byte[] good = Files.readAllBytes(BackupService.create(Origin.MANUAL, ACTOR, NOON));
        final byte[] altered = good.clone();
        for (int i = good.length / 2; i < good.length / 2 + 64; i++) altered[i] ^= 0x5A;

        final List<byte[]> all = new ArrayList<>(List.of("pas une sauvegarde".getBytes(), altered));
        // coupée n'importe où, y compris entre deux blocs chiffrés
        for (int length = 0; length < good.length; length += 16) all.add(Arrays.copyOf(good, length));
        for (byte[] damaged : all) {
            final Path file = Files.write(BackupService.directory().resolve("db-20260101-000000.h2script"), damaged);
            final int kept = BackupService.list().size();
            assertThrows(UnreadableBackupException.class, () -> BackupService.restore(file, ACTOR), damaged.length + " octets sur " + good.length);
            assertEquals("203.0.113.1", address());
            assertEquals(kept, BackupService.list().size(), "rien n'a été tenté");
        }
    }

    @Test
    void aBackupOfAnotherInstallationIsRefused() throws SQLException, IOException {
        final Path foreign = elsewhere.resolve("db-20260101-000000.h2script");
        try (Connection other = DriverManager.getConnection("jdbc:h2:mem:"); Statement statement = other.createStatement()) {
            statement.execute("CREATE TABLE publicAddresses (id INT)");
            statement.execute("SCRIPT TO '" + foreign + "' COMPRESSION DEFLATE CIPHER AES PASSWORD 'unAutreMotDePasse'");
        }

        assertThrows(UnreadableBackupException.class, () -> BackupService.importFrom(foreign, foreign.getFileName().toString(), ACTOR));
        assertEquals(List.of(), BackupService.list());
    }

    @Test
    void aDownloadedBackupComesBackWithItsDate() throws IOException {
        final Path backup = BackupService.create(Origin.SCHEDULED, ACTOR, NOON);
        final Path received = Files.write(elsewhere.resolve("upload.tmp"), BackupService.download(backup, ACTOR));
        BackupService.delete(backup, ACTOR);

        final Path imported = BackupService.importFrom(received, backup.getFileName().toString(), ACTOR);

        assertArrayEquals(Files.readAllBytes(received), Files.readAllBytes(imported));
        assertEquals(List.of(NOON + " " + Origin.IMPORTED), shown());
        BackupService.importFrom(received, "../../ailleurs.h2script", ACTOR);
        assertEquals(2, BackupService.list().size(), "le nom reçu ne choisit pas l'emplacement");
    }

    @Test
    void onlyABackupOfTheDirectoryIsRemoved() throws IOException {
        BackupService.create(Origin.MANUAL, ACTOR, NOON);
        final Path outside = Files.write(elsewhere.resolve("db-20260101-000000.h2script"), new byte[]{1});
        final Path other = Files.write(BackupService.directory().resolve("notes.txt"), new byte[]{1});

        assertThrows(IllegalStateException.class, () -> BackupService.delete(outside, ACTOR));
        assertThrows(IllegalStateException.class, () -> BackupService.download(other, ACTOR));
        assertThrows(IllegalStateException.class, () -> BackupService.delete(other, ACTOR));
        assertTrue(Files.exists(outside) && Files.exists(other));
    }

    @Test
    void twoBackupsOfTheSameSecondBothStay() {
        BackupService.create(Origin.MANUAL, ACTOR, NOON);
        BackupService.create(Origin.MANUAL, ACTOR, NOON);

        assertEquals(List.of(NOON.plusSeconds(1) + " " + Origin.MANUAL, NOON + " " + Origin.MANUAL), shown());
    }

    @Test
    void theAlertAddressSurvivesARestoreOfAnOlderBackup() throws SQLException {
        execute("DROP TABLE IF EXISTS alertSetting");
        final Path old = BackupService.create(Origin.MANUAL, ACTOR, NOON);
        new AlertDataBase();

        BackupService.restore(old, ACTOR);

        assertEquals(Optional.empty(), AlertService.setting());
        AlertService.save(new AlertSetting("https://alerte.test/secret", "fr"));
        assertEquals("alerte.test", AlertService.setting().orElseThrow().host());
        AlertService.remove();
    }

    // ---------------------------------------------------------------- planifier

    @Test
    void nothingIsWrittenUntilSomeoneAsks() {
        BackupScheduler.tick(NOON);
        assertEquals(List.of(), BackupService.list());
    }

    @Test
    void theScheduleKeepsItsPaceAndItsNumberOfFiles() {
        final Path byHand = BackupService.create(Origin.MANUAL, ACTOR, NOON.minusYears(1));
        schedule(new BackupSetting(true, 24, 2));

        BackupScheduler.tick(NOON);
        BackupScheduler.tick(NOON.plusHours(23));
        assertEquals(1, scheduled().size(), "pas avant l'échéance");
        BackupScheduler.tick(NOON.plusHours(24));
        BackupScheduler.tick(NOON.plusHours(24 + 30));

        assertEquals(List.of(NOON.plusHours(54), NOON.plusHours(24)), scheduled(), "la plus ancienne est partie");
        assertTrue(Files.exists(byHand), "une sauvegarde faite à la main ne s'efface jamais seule");
        assertEquals(Optional.of(NOON.plusHours(78)), BackupScheduler.next(BackupScheduler.setting()));
    }

    @Test
    void aFailureWaitsAnHourBeforeAnotherTry() throws IOException {
        schedule(new BackupSetting(true, 24, 2));
        final Path directory = BackupService.directory();
        Files.createDirectories(directory);
        Files.delete(directory);
        Files.write(directory, new byte[]{1}); // un fichier à la place du répertoire
        try {
            BackupScheduler.tick(NOON);
            assertTrue(BackupScheduler.failure().isPresent());
        } finally {
            Files.delete(directory);
        }

        BackupScheduler.tick(NOON.plusMinutes(59));
        assertEquals(List.of(), BackupService.list());
        BackupScheduler.tick(NOON.plusMinutes(60));
        assertEquals(1, scheduled().size());
        assertEquals(Optional.empty(), BackupScheduler.failure());
    }

    // ----------------------------------------------------------------

    private static void schedule(BackupSetting setting) {
        T9ConfigStore.store().activate(T9ConfigStore.BACKUP, setting, ApplyMode.HOT, ACTOR, "");
    }

    private static List<LocalDateTime> scheduled() {
        return BackupService.list().stream().filter(backup -> backup.origin() == Origin.SCHEDULED).map(Backup::at).toList();
    }

    private static List<String> shown() {
        return BackupService.list().stream().map(backup -> backup.at() + " " + backup.origin()).toList();
    }

    private static String address() {
        return HistoryService.latestAddress(true).orElseThrow().address();
    }

    private static void address(String address) throws SQLException {
        execute("DELETE FROM publicAddresses");
        new HistoryDataBase().insertAddress(IpSupport.IPV4, address, System.currentTimeMillis());
    }

    private static void execute(String sql) throws SQLException {
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }
}
