package com.projectt48.T9.configstore;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Le socle hors serveur : dépôt, promotion, rollback, reprise des fichiers modifiés à la main,
 * rétention, instantanés, audit, redémarrage.
 */
public class ConfigStoreTest {

    public enum Kind {alpha, beta}

    public record Setting(String url, int port, Kind kind) implements Serializable {
        public Setting {
            if (url == null) url = "";
            if (kind == null) kind = Kind.alpha;
        }
    }

    private static final ConfigSection<Setting> SECTION = new ConfigSection<>("server", Setting.class,
            ApplyMode.RESTART, () -> new Setting("", 8080, Kind.alpha),
            value -> value.port() < 1 || value.port() > 65535 ? "port hors plage" : null);

    private Path root;
    private AuditTrail audit;
    private ConfigStore store;

    @BeforeEach
    public void setUp() throws IOException {
        root = Files.createTempDirectory("configstore");
        audit = new AuditTrail(root.resolve("audit"), 30);
        store = newStore(5);
    }

    private ConfigStore newStore(int retention) {
        final ConfigStore created = new ConfigStore(root.resolve("config"), retention, audit);
        created.register(SECTION);
        return created;
    }

    @AfterEach
    public void tearDown() throws IOException {
        try (var files = Files.walk(root)) {
            for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }

    @Test
    public void defaultsWhenNothingWritten() {
        assertEquals(8080, store.active(SECTION).port());
        assertFalse(store.hasActive(SECTION));
        assertFalse(store.hasPending(SECTION));
        assertTrue(store.history(SECTION).isEmpty());
    }

    @Test
    public void stageDoesNotTouchActiveUntilPromoted() {
        store.activate(SECTION, new Setting("https://a/", 9000, Kind.alpha), ApplyMode.HOT, "alice", "initial");
        final Revision staged = store.stage(SECTION, new Setting("https://b/", 9100, Kind.beta), "bob", "");

        assertEquals(9000, store.active(SECTION).port());
        assertEquals(9100, store.pending(SECTION).orElseThrow().port());
        assertEquals(RevisionStatus.PENDING, staged.status());

        // un nouveau processus : relit tout depuis le disque
        final ConfigStore restarted = newStore(5);
        final BootReport report = BootPromoter.run(restarted);
        assertTrue(report.clean());
        assertEquals(List.of("server r2"), report.promoted());
        assertEquals(Kind.beta, restarted.active(SECTION).kind());
        assertFalse(restarted.hasPending(SECTION));

        final List<Revision> history = restarted.history(SECTION);
        assertEquals(2, history.size());
        assertEquals(RevisionStatus.ACTIVE, history.get(0).status());
        assertEquals(RevisionStatus.ARCHIVED, history.get(1).status());
        assertTrue(restarted.state(SECTION).healthy());
    }

    @Test
    public void singleRevisionManifestRoundTrips() {
        store.activate(SECTION, new Setting("x", 1, Kind.alpha), ApplyMode.HOT, "a", "");
        final List<Revision> history = newStore(5).history(SECTION);
        assertEquals(1, history.size());
        assertEquals("a", history.getFirst().actor());
        assertEquals(ApplyMode.HOT, history.getFirst().applyMode());
    }

    @Test
    public void newStageDiscardsPreviousOne() {
        store.stage(SECTION, new Setting("1", 1, Kind.alpha), "a", "");
        store.stage(SECTION, new Setting("2", 2, Kind.alpha), "a", "");
        final List<Revision> history = store.history(SECTION);
        assertEquals(RevisionStatus.PENDING, history.get(0).status());
        assertEquals(RevisionStatus.DISCARDED, history.get(1).status());
        assertEquals(2, store.pending(SECTION).orElseThrow().port());
    }

    @Test
    public void invalidValueIsRefusedBeforeWriting() {
        assertThrows(ConfigStoreException.class,
                () -> store.activate(SECTION, new Setting("x", 0, Kind.alpha), ApplyMode.HOT, "a", ""));
        assertFalse(store.hasActive(SECTION));
        assertTrue(store.history(SECTION).isEmpty());
    }

    @Test
    public void invalidPendingFailsPromotionAndKeepsActive() throws IOException {
        store.activate(SECTION, new Setting("ok", 9000, Kind.alpha), ApplyMode.HOT, "a", "");
        final Revision staged = store.stage(SECTION, new Setting("next", 9001, Kind.alpha), "a", "");
        // corrompu à la main entre deux démarrages : port invalide
        final Path pending = root.resolve("config/server/pending.xml");
        Files.writeString(pending, Files.readString(pending).replace("9001", "70000"), StandardCharsets.UTF_8);

        final ConfigStore restarted = newStore(5);
        final BootReport report = BootPromoter.run(restarted);
        assertFalse(report.clean());
        assertEquals(1, report.failed().size());
        assertEquals(9000, restarted.active(SECTION).port());
        assertFalse(restarted.hasPending(SECTION));
        assertTrue(restarted.state(SECTION).hasUnresolvedFailure());
        assertTrue(staged.rev() < restarted.state(SECTION).lastFailed().rev());
    }

    @Test
    public void manualEditOfActiveIsAdoptedAsRevision() throws IOException {
        store.activate(SECTION, new Setting("ok", 9000, Kind.alpha), ApplyMode.HOT, "a", "");
        final Path active = root.resolve("config/server/active.xml");
        Files.writeString(active, Files.readString(active).replace("9000", "9500"), StandardCharsets.UTF_8);

        final ConfigStore restarted = newStore(5);
        assertFalse(restarted.state(SECTION).intact());
        final BootReport report = BootPromoter.run(restarted);
        assertEquals(1, report.adopted().size());
        assertEquals(9500, restarted.active(SECTION).port());
        assertEquals(ConfigStore.ACTOR_FILE, restarted.history(SECTION).getFirst().actor());
        assertTrue(restarted.state(SECTION).intact());
    }

    @Test
    public void rollbackIsANewRevision() {
        store.activate(SECTION, new Setting("one", 1000, Kind.alpha), ApplyMode.HOT, "a", "");
        store.activate(SECTION, new Setting("two", 2000, Kind.beta), ApplyMode.HOT, "a", "");
        final Revision back = store.rollback(SECTION, 1, ApplyMode.HOT, "b");

        assertEquals(3, back.rev());
        assertEquals(1000, store.active(SECTION).port());
        assertEquals(3, store.history(SECTION).size());
        assertEquals("two", store.revisionValue(SECTION, 2).orElseThrow().url());
    }

    @Test
    public void discardRemovesPending() {
        store.stage(SECTION, new Setting("x", 1, Kind.alpha), "a", "");
        assertTrue(store.discard(SECTION, "a"));
        assertFalse(store.hasPending(SECTION));
        assertEquals(RevisionStatus.DISCARDED, store.history(SECTION).getFirst().status());
        assertFalse(store.discard(SECTION, "a"));
    }

    @Test
    public void retentionKeepsActiveAndPending() {
        final ConfigStore small = new ConfigStore(root.resolve("small"), 3, null);
        small.register(SECTION);
        for (int port = 1; port <= 6; port++) {
            small.activate(SECTION, new Setting("x", port, Kind.alpha), ApplyMode.HOT, "a", "");
        }
        small.stage(SECTION, new Setting("x", 99, Kind.alpha), "a", "");

        final List<Revision> history = small.history(SECTION);
        assertEquals(3, history.size());
        assertEquals(7, history.get(0).rev());
        assertEquals(RevisionStatus.PENDING, history.get(0).status());
        assertEquals(RevisionStatus.ACTIVE, history.get(1).status());
        assertFalse(Files.exists(root.resolve("small/server/history/r0001.xml")));
    }

    @Test
    public void lostManifestNeverReusesRevisionNumbers() throws IOException {
        store.activate(SECTION, new Setting("x", 1, Kind.alpha), ApplyMode.HOT, "a", "");
        store.activate(SECTION, new Setting("x", 2, Kind.alpha), ApplyMode.HOT, "a", "");
        Files.writeString(root.resolve("config/server/manifest.xml"), "pas du xml", StandardCharsets.UTF_8);

        final Revision next = newStore(5).activate(SECTION, new Setting("x", 3, Kind.alpha), ApplyMode.HOT, "a", "");
        assertEquals(3, next.rev());
        try (var files = Files.list(root.resolve("config/server"))) {
            assertTrue(files.anyMatch(path -> path.getFileName().toString().startsWith("manifest.xml.corrupt-")));
        }
    }

    @Test
    public void listenersSeeActivatedValue() {
        final AtomicInteger seen = new AtomicInteger();
        store.onActivate(SECTION, value -> seen.set(value.port()));
        store.activate(SECTION, new Setting("x", 4242, Kind.alpha), ApplyMode.HOT, "a", "");
        assertEquals(4242, seen.get());
    }

    @Test
    public void aReceivedSnapshotJoinsTheOthersAndLeavesOnRequest() throws IOException {
        final SnapshotService snapshots = new SnapshotService(store, "T9", root.resolve("snapshots"));
        store.activate(SECTION, new Setting("https://a/", 9000, Kind.alpha), ApplyMode.HOT, "a", "");
        final String exported = snapshots.exportXml("a");
        store.activate(SECTION, new Setting("https://b/", 9001, Kind.beta), ApplyMode.HOT, "a", "");

        final Path first = snapshots.importXml(exported, "b");
        final Path second = snapshots.importXml(exported, "b");

        assertEquals(List.of(second, first), snapshots.list(), "deux dans la même seconde : aucun n'écrase l'autre");
        assertEquals(9001, store.active(SECTION).port(), "importer ne restaure rien");
        assertEquals(exported, snapshots.read(first));
        assertThrows(ConfigStoreException.class, () -> snapshots.importXml("<pas><un/>", "b"));
        assertThrows(ConfigStoreException.class, () -> snapshots.importXml(exported.replace("T9", "HiF"), "b"));

        snapshots.delete(first, "b");
        assertEquals(List.of(second), snapshots.list());
        assertThrows(ConfigStoreException.class, () -> snapshots.delete(first, "b"));
        final Path elsewhere = Files.writeString(root.resolve("snapshot-x.xml"), "x");
        assertThrows(ConfigStoreException.class, () -> snapshots.delete(elsewhere, "b"));
        assertTrue(Files.exists(elsewhere));
    }

    @Test
    public void snapshotPreviewAndRestore() {
        final SnapshotService snapshots = new SnapshotService(store, "T9", root.resolve("snapshots"));
        store.activate(SECTION, new Setting("https://a/<&>", 1000, Kind.alpha), ApplyMode.HOT, "a", "");
        final String exported = snapshots.exportXml("a");

        store.activate(SECTION, new Setting("https://b/", 2000, Kind.beta), ApplyMode.HOT, "a", "");
        final List<SectionDiff> preview = snapshots.preview(exported);
        assertEquals(1, preview.size());
        assertEquals(SectionDiff.Kind.CHANGED, preview.getFirst().kind());
        assertEquals(2000, store.active(SECTION).port());

        snapshots.restore(exported, "b");
        // section RESTART : déposée, pas activée
        assertEquals(2000, store.active(SECTION).port());
        assertEquals("https://a/<&>", store.pending(SECTION).orElseThrow().url());
        assertEquals(1, snapshots.list().size());

        assertThrows(ConfigStoreException.class,
                () -> new SnapshotService(store, "HiF", root.resolve("snapshots")).preview(exported));
    }

    @Test
    public void auditIsWrittenPerDayAndReadBack() {
        store.activate(SECTION, new Setting("x", 1, Kind.alpha), ApplyMode.HOT, "alice", "");
        store.stage(SECTION, new Setting("x", 2, Kind.alpha), "bob", "");

        final AuditTrail reread = new AuditTrail(root.resolve("audit"), 30);
        final List<AuditEntry> today = reread.read(LocalDate.now());
        assertEquals(2, today.size());
        assertEquals("config.activate", today.get(0).action());
        assertEquals("bob", reread.recent(1).getFirst().actor());
        assertEquals(List.of(LocalDate.now()), reread.days());
    }

    @Test
    public void restartRefusedWhenNotSupervised() throws InterruptedException {
        final CountDownLatch exited = new CountDownLatch(1);
        final AtomicInteger code = new AtomicInteger();
        final RestartCoordinator unsupervised = new RestartCoordinator("configstore.test.none", "CONFIGSTORE_TEST_NONE",
                audit, value -> exited.countDown());
        assertFalse(unsupervised.requestRestart("a", "test", Duration.ZERO));

        System.setProperty("configstore.test.supervised", "true");
        try {
            final AtomicInteger drained = new AtomicInteger();
            final RestartCoordinator supervised = new RestartCoordinator("configstore.test.supervised",
                    "CONFIGSTORE_TEST_NONE", audit, value -> {
                code.set(value);
                exited.countDown();
            });
            supervised.addDrainHook(drained::incrementAndGet);
            assertTrue(supervised.requestRestart("a", "test", Duration.ZERO));
            assertFalse(supervised.requestRestart("a", "again", Duration.ZERO));
            assertTrue(exited.await(5, TimeUnit.SECONDS));
            assertEquals(RestartCoordinator.EXIT_RESTART, code.get());
            assertEquals(1, drained.get());
        } finally {
            System.clearProperty("configstore.test.supervised");
        }
    }
}
