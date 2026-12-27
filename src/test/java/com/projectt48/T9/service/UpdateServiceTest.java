package com.projectt48.T9.service;

import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.enums.UpdateFrequency;
import com.projectt48.T9.interfaces.UpdateServiceListener;
import com.projectt48.T9.model.InternalDataDns;
import com.projectt48.T9.records.Countdown;
import com.projectt48.T9.records.DdnsEngineSetting;
import com.projectt48.T9.service.CloudflareConfigService.Zone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les cycles du moteur, seconde par seconde, contre un faux Cloudflare local et la base de test. */
class UpdateServiceTest {

    private static final String USER = "alice";
    private static final String OLD = "203.0.113.5";
    private static final String NEW = "203.0.113.77";
    private static final long DAY = 86_400;

    /** L'horloge n'avance que par {@link #tick} et le cycle se fait dans le fil du test. */
    private static final class ByHand extends ScheduledThreadPoolExecutor {
        private Runnable tick;

        private ByHand() {
            super(1);
        }

        @Override
        public ScheduledFuture<?> scheduleAtFixedRate(Runnable command, long initialDelay, long period, TimeUnit unit) {
            tick = command;
            return null;
        }

        @Override
        public void execute(Runnable command) {
            command.run();
        }
    }

    private final BiFunction<String, Boolean, String> realLookup = ServiceUtil.publicAddress;
    private final ByHand clock = new ByHand();
    private final UpdateService engine = new UpdateService(() -> clock);
    private volatile Countdown countdown;
    private FakeCloudflare cloudflare;
    private String idConf;
    private String address = NEW;

    @BeforeEach
    void anActiveAccountWithAnEntryThatIsWrong() throws Exception {
        cloudflare = new FakeCloudflare(USER);
        ServiceUtil.publicAddress = (idUser, ipv4) -> ipv4 ? address : null;
        cloudflare.zone.add("A www.exemple.test " + OLD);
        final CloudflareConfigService service = new CloudflareConfigService();
        final Zone zone = service.read(USER, "zone1", FakeCloudflare.TOKEN);
        zone.records().getDnsList().getFirst().setDomainVerified(true);
        idConf = service.create(USER, zone).idConf();
        ServiceUserService.removeManualDisable(USER);
        frequency(UpdateFrequency.DAILY);
        engine.addListener(new UpdateServiceListener() {
            @Override
            public void onCountdownTick(Countdown snapshot) {
                countdown = snapshot;
            }
        });
    }

    @AfterEach
    void backToTheRealWorld() {
        engine.stop();
        ServiceUtil.publicAddress = realLookup;
        cloudflare.close();
    }

    // ---------------------------------------------------------------- démarrer

    @Test
    void theFirstUpdateComesSoonAndTheNextOnesAtTheChosenFrequency() {
        engine.startForEnabledUsers();
        pass(29);
        assertEquals(List.of(), cloudflare.writes);

        pass(1);

        assertEquals(List.of("PATCH " + NEW), cloudflare.writes);
        assertEquals(SyncState.SYNCED, state().getSyncState());
        assertEquals(SyncState.IDLE, engine.getStatus());
        assertEquals(DAY, waiting());

        address = OLD;
        pass(DAY - 1);
        assertEquals(1, cloudflare.writes.size());
        pass(1);
        assertEquals(List.of("PATCH " + NEW, "PATCH " + OLD), cloudflare.writes);
    }

    @Test
    void anAccountSetNotToWaitIsUpdatedAtOnce() {
        SettingService.updateSetting(USER, setting -> setting.setFirstRunRunning(true));
        engine.startForEnabledUsers();

        pass(1);

        assertEquals(List.of("PATCH " + NEW), cloudflare.writes);
        assertEquals(DAY, waiting());
    }

    @Test
    void anAccountWithoutSettingsIsUpdatedEveryQuarterOfAnHour() {
        assertEquals(UpdateFrequency.EVERY_15_MINUTES, SettingService.getConfigurationSetting("inconnu").getUpdateFrequency());
    }

    @Test
    void anAccountThatJoinsTheRunningEngineIsUpdatedSoon() {
        ServiceUserService.addManualDisable(USER);
        engine.startForEnabledUsers();
        assertFalse(engine.isUserClockTracking(USER));

        ServiceUserService.removeManualDisable(USER);
        engine.refreshDomains(USER);
        engine.startUserClock(USER, SettingService.getConfigurationSetting(USER));
        pass(30);

        assertEquals(List.of("PATCH " + NEW), cloudflare.writes);
    }

    @Test
    void aSuspendedAccountIsNoLongerUpdated() {
        engine.startForEnabledUsers();
        ServiceUserService.addManualDisable(USER);

        pass(30);

        assertEquals(List.of(), cloudflare.writes);
        assertFalse(engine.isUserClockTracking(USER));
    }

    @Test
    void theScreenIsFrozenForHalfOfAShortWaitAtMost() {
        engine.startForEnabledUsers();
        final DdnsEngineSetting setting = DdnsEngineSetting.defaults();

        pass(1);

        assertEquals(30L, countdown.totalSeconds().get(USER));
        assertEquals(29L, countdown.remainingSeconds().get(USER));
        assertFalse(countdown.isFrozen());
        assertTrue(countdown.remainingSeconds().get(USER) > setting.freezeSecondsFor(countdown.totalSeconds().get(USER)));
        assertEquals(DAY, engine.cycleSeconds().get(USER), "la fréquence affichée reste celle du compte");
    }

    // ---------------------------------------------------------------- réessayer

    @Test
    void withoutInternetTheUpdateIsTriedAgainSoonerAndSooner() {
        address = null;
        engine.startForEnabledUsers();
        pass(30);
        assertEquals(SyncState.ERROR, state().getSyncState());

        for (long wait : new long[]{60, 300, 900, 900}) {
            assertEquals(wait, waiting());
            pass(wait);
        }
        address = NEW;
        pass(900);

        assertEquals(List.of("PATCH " + NEW), cloudflare.writes);
        assertEquals(DAY, waiting());
        address = null;
        pass(DAY);
        assertEquals(60, waiting(), "une nouvelle panne repart du plus court");
    }

    @Test
    void anOutageOfCloudflareIsTriedAgainButARefusalIsNot() {
        cloudflare.outage = 503;
        engine.startForEnabledUsers();
        pass(30);
        assertEquals(60, waiting());

        cloudflare.outage = 403;
        pass(60);
        assertEquals(SyncState.ERROR, state().getSyncState());
        assertEquals(DAY, waiting(), "un jeton refusé le restera");

        cloudflare.outage = 0;
        cloudflare.refused = write -> true;
        pass(DAY);
        assertEquals("A : mise à jour refusée, HTTP 400 — refus de test", state().getLastError());
        assertEquals(DAY, waiting());
    }

    @Test
    void anUnreachableCloudflareIsTriedAgain() {
        cloudflare.close();
        CloudflareHttpClient.zonesUrl = "http://127.0.0.1:1/zones/";
        engine.startForEnabledUsers();

        pass(30);

        assertEquals(SyncState.ERROR, state().getSyncState());
        assertEquals(60, waiting());
    }

    @Test
    void anotherTryNeverComesLaterThanTheChosenFrequency() {
        frequency(UpdateFrequency.EVERY_5_MINUTES);
        address = null;
        engine.startForEnabledUsers();
        pass(30);
        for (long wait : new long[]{60, 300, 300}) {
            assertEquals(wait, waiting());
            pass(wait);
        }
    }

    @Test
    void aForcedUpdateStartsTheTriesOver() {
        address = null;
        engine.startForEnabledUsers();
        pass(30 + 60 + 300);
        assertEquals(900, waiting());

        engine.forceImmediateUpdate();

        assertEquals(60, waiting());
    }

    @Test
    void aDomainBusyWithAnotherWriteIsTriedAgain() {
        engine.startForEnabledUsers();
        engine.whileIdle(idConf, () -> {
            pass(30);
            return "";
        });
        assertEquals(List.of(), cloudflare.writes);
        assertEquals(60, waiting());

        pass(60);

        assertEquals(List.of("PATCH " + NEW), cloudflare.writes);
    }

    // ---------------------------------------------------------------- une base muette

    @Test
    void anUnreadableDataBaseMakesTheEngineForgetNobody() throws SQLException {
        engine.startForEnabledUsers();
        execute("ALTER TABLE userService RENAME TO userServiceHidden");
        try {
            pass(30);
            assertTrue(engine.isUserClockTracking(USER));
            assertEquals(SyncState.IDLE, engine.getStatus());
            assertEquals(60, waiting());
        } finally {
            execute("ALTER TABLE userServiceHidden RENAME TO userService");
        }

        pass(60);

        assertEquals(List.of("PATCH " + NEW), cloudflare.writes);
        assertEquals(DAY, waiting());
    }

    @Test
    void accountsUnreadableAtTheStartJoinTheEngineLater() throws SQLException {
        execute("ALTER TABLE userService RENAME TO userServiceHidden");
        try {
            engine.startForEnabledUsers();
            pass(60);
            assertTrue(engine.isServiceRunning());
            assertFalse(engine.isUserClockTracking(USER));
        } finally {
            execute("ALTER TABLE userServiceHidden RENAME TO userService");
        }

        pass(60);
        assertTrue(engine.isUserClockTracking(USER));
        pass(30);

        assertEquals(List.of("PATCH " + NEW), cloudflare.writes);
    }

    @Test
    void anAccountWithUnreadableSettingsJoinsTheEngineLater() throws SQLException {
        frequency(UpdateFrequency.HOURLY);
        execute("ALTER TABLE appSettings RENAME TO appSettingsHidden");
        try {
            engine.startForEnabledUsers();
            assertFalse(engine.isUserClockTracking(USER));
        } finally {
            execute("ALTER TABLE appSettingsHidden RENAME TO appSettings");
        }

        pass(60);

        assertEquals(3600, engine.cycleSeconds().get(USER));
    }

    // ---------------------------------------------------------------- changer de fréquence

    @Test
    void aNewFrequencyKeepsTheShareAlreadyWaited() {
        engine.startForEnabledUsers();
        pass(30);
        pass(DAY / 2);

        engine.updateDelay(USER, DAY / 2);
        assertEquals(DAY / 4, countdown.remainingSeconds().get(USER));
        engine.updateDelay(USER, 60);
        assertEquals(60L, countdown.remainingSeconds().get(USER));
    }

    @Test
    void aNewFrequencyDoesNotTouchAShortWait() {
        engine.startForEnabledUsers();
        pass(10);

        engine.updateDelay(USER, 3600);

        assertEquals(20L, countdown.remainingSeconds().get(USER));
        pass(20);
        assertEquals(3600, waiting());
    }

    // ----------------------------------------------------------------

    private static void frequency(UpdateFrequency frequency) {
        SettingService.updateSetting(USER, setting -> setting.setUpdateFrequency(frequency));
    }

    private void pass(long seconds) {
        for (long i = 0; i < seconds; i++) clock.tick.run();
    }

    /** L'attente que le dernier cycle a laissée, juste après lui. */
    private long waiting() {
        engine.addListener(new UpdateServiceListener() {
            @Override
            public void onCountdownTick(Countdown snapshot) {
                countdown = snapshot;
            }
        });
        assertEquals(countdown.totalSeconds().get(USER), countdown.remainingSeconds().get(USER), "l'attente vient de commencer");
        return countdown.remainingSeconds().get(USER);
    }

    private InternalDataDns state() {
        return DnsConfigurationService.getAllConfigurationDNS(USER, idConf).getDnsList().getFirst().getInternalData();
    }

    private static void execute(String sql) throws SQLException {
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }
}
