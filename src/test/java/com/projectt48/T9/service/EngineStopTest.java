package com.projectt48.T9.service;

import com.projectt48.T9.db.AccountDataBase;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.InternalDataDns;
import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.service.CloudflareConfigService.Zone;
import com.projectt48.T9.service.UpdateService.DomainUpdate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le vrai moteur arrêté, remplacé ou privé d'un compte pendant que Cloudflare tarde à répondre. Le faux
 * Cloudflare a alors déjà changé l'adresse : ce qui coupe l'appel ne sait pas qu'il avait réussi.
 */
@Timeout(60)
class EngineStopTest {

    private static final String USER = "alice";
    private static final String OLD = "203.0.113.5";
    private static final String NEW = "203.0.113.77";

    private final BiFunction<String, Boolean, String> realLookup = ServiceUtil.publicAddress;
    private final CountDownLatch answer = new CountDownLatch(1);
    private FakeCloudflare cloudflare;
    private UpdateService engine;
    private String idConf;

    @BeforeEach
    void anActiveAccountWithTwoEntriesThatAreWrong() throws Exception {
        cloudflare = new FakeCloudflare(USER);
        ServiceUtil.publicAddress = (idUser, ipv4) -> ipv4 ? NEW : null;
        cloudflare.zone.addAll(List.of("A www.exemple.test " + OLD, "A vpn.exemple.test " + OLD));
        final CloudflareConfigService service = new CloudflareConfigService();
        final Zone zone = service.read(USER, "zone1", FakeCloudflare.TOKEN);
        zone.records().getDnsList().forEach(entry -> entry.setDomainVerified(true));
        idConf = service.create(USER, zone).idConf();
        ServiceUserService.removeManualDisable(USER);
        cloudflare.answersWait = answer;
    }

    @AfterEach
    void backToTheRealWorld() {
        answer.countDown();
        // une mise à jour qui continuait changeait la base sous le test suivant
        if (engine != null) engine.shutDown();
        ServiceUtil.publicAddress = realLookup;
        cloudflare.close();
    }

    @Test
    void theEntryBeingUpdatedIsFinishedAndTheNextOneIsNotStarted() {
        waitForAnswer(Duration.ofSeconds(10));

        engine.stop();
        assertFalse(engine.isServiceRunning());
        answer.countDown();

        until(() -> state(0).getSyncState() == SyncState.SYNCED);
        assertEquals(List.of("www.exemple.test SYNCED A → " + NEW), history());
        assertEquals(1, cloudflare.attempts.get());
        assertEquals(SyncState.STOPPED, engine.getStatus(), "le cycle finissant ne remet pas le moteur en marche");
    }

    @Test
    void theDataBaseIsReplacedOnlyOnceNothingRuns() throws Exception {
        waitForAnswer(Duration.ofSeconds(10));
        final AtomicBoolean replaced = new AtomicBoolean();
        final CompletableFuture<Void> restore = CompletableFuture.runAsync(() -> engine.whileNothingRuns(() -> {
            assertEquals(SyncState.SYNCED, state(0).getSyncState(), "ce qui était commencé est fini");
            assertThrows(IllegalStateException.class, engine::startForEnabledUsers);
            assertEquals(DomainUpdate.ALREADY_RUNNING, engine.updateDomainNow(USER, idConf));
            assertTrue(engine.whileIdle(USER, idConf, () -> "écrit").isEmpty());
            replaced.set(true);
        }));

        until(() -> !engine.isServiceRunning());
        Thread.sleep(300);
        assertFalse(replaced.get());
        answer.countDown();
        restore.get(20, TimeUnit.SECONDS);

        assertTrue(replaced.get());
        assertTrue(engine.isServiceRunning(), "il tournait : il repart");
        assertTrue(engine.isUserClockTracking(USER));
        engine.forceImmediateUpdate();
        until(() -> state(1).getSyncState() == SyncState.SYNCED && engine.getStatus() == SyncState.IDLE);
        assertEquals(DomainUpdate.STARTED, engine.updateDomainNow(USER, idConf));
    }

    @Test
    void anUpdateCutShortIsNeitherAFailureNorASuccess() {
        waitForAnswer(Duration.ofMillis(200));
        final AtomicBoolean replaced = new AtomicBoolean();

        engine.whileNothingRuns(() -> {
            assertEquals(List.of(), history());
            assertEquals(SyncState.PENDING, state(0).getSyncState());
            replaced.set(true);
        });

        assertTrue(replaced.get());
    }

    @Test
    void anUpdateAskedFromAScreenIsAwaitedToo() throws Exception {
        engine = new UpdateService(Executors::newSingleThreadScheduledExecutor, Duration.ofSeconds(10));
        assertEquals(DomainUpdate.STARTED, engine.updateDomainNow(USER, idConf));
        until(() -> cloudflare.attempts.get() == 1);

        final CompletableFuture<Void> end = CompletableFuture.runAsync(engine::shutDown);
        Thread.sleep(300);
        assertFalse(end.isDone());
        answer.countDown();
        end.get(20, TimeUnit.SECONDS);

        assertEquals(SyncState.SYNCED, state(0).getSyncState());
        assertEquals(1, cloudflare.attempts.get(), "la seconde entrée n'est pas commencée");
        assertEquals(DomainUpdate.ALREADY_RUNNING, engine.updateDomainNow(USER, idConf), "plus rien ne commence");
    }

    @Test
    void anAccountIsErasedOnlyOnceItsUpdateIsOver() throws Exception {
        waitForAnswer(Duration.ofSeconds(10));
        final CompletableFuture<Integer> erased = CompletableFuture.supplyAsync(() ->
                engine.forget(USER, () -> new AccountDataBase().deleteAccount(USER)));
        Thread.sleep(300);
        assertFalse(erased.isDone());

        answer.countDown();

        assertTrue(erased.get(20, TimeUnit.SECONDS) > 0);
        until(() -> engine.getStatus() == SyncState.IDLE);
        assertEquals(List.of(), history());
        assertFalse(engine.isUserClockTracking(USER));
        assertEquals(1, cloudflare.attempts.get());
        assertTrue(engine.isServiceRunning(), "les autres comptes continuent");
    }

    // ----------------------------------------------------------------

    /** Démarre le moteur, jusqu'à la première écriture, qui attend sa réponse. */
    private void waitForAnswer(Duration patience) {
        engine = new UpdateService(Executors::newSingleThreadScheduledExecutor, patience);
        engine.startForEnabledUsers();
        engine.forceImmediateUpdate();
        until(() -> cloudflare.attempts.get() == 1);
    }

    private static void until(BooleanSupplier condition) {
        final long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "toujours pas");
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        }
    }

    private InternalDataDns state(int index) {
        return DnsConfigurationService.getAllConfigurationDNS(USER, idConf).getDnsList().get(index).getInternalData();
    }

    private static List<String> history() {
        return HistoryService.changes(10).stream()
                .map((EntryChange change) -> change.name() + " " + change.state() + " " + change.detail()).toList();
    }
}
