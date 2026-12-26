package com.projectt48.T9.service;

import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.AlertSetting;
import com.projectt48.T9.service.AlertService.Delivery;
import com.sun.net.httpserver.HttpServer;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce que reçoit un webhook, tenu ici par un serveur local. */
class AlertServiceTest {

    private static final List<Duration> RETRIES = AlertService.retries;
    private static final Object TEXTS = AlertService.texts;

    private final BlockingQueue<JSONObject> received = new LinkedBlockingQueue<>();
    /** Les réponses à donner, dans l'ordre ; ensuite 204. */
    private final Queue<Integer> answers = new ConcurrentLinkedQueue<>();
    private HttpServer server;

    @BeforeEach
    void someoneToTell() throws IOException {
        assertTrue(DbParam.jdbcUrl().replace('\\', '/').contains("/target/program-data/"), DbParam.jdbcUrl());
        AlertService.texts = (key, locale) -> key.startsWith("T9PanelAlertText") && !key.endsWith("Test") && !key.contains("Backup") ? key + " %d" : key;
        AlertService.retries = List.of(Duration.ofMillis(20), Duration.ofMillis(20));
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            received.add(new JSONObject(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            final Integer status = answers.poll();
            exchange.sendResponseHeaders(status == null ? 204 : status, -1);
            exchange.close();
        });
        server.start();
        AlertService.save(new AlertSetting("http://127.0.0.1:" + server.getAddress().getPort() + "/secret", "fr"));
    }

    @AfterEach
    @SuppressWarnings("unchecked")
    void nobodyToTell() {
        AlertService.remove();
        server.stop(0);
        AlertService.retries = RETRIES;
        AlertService.texts = (java.util.function.BiFunction<String, java.util.Locale, String>) TEXTS;
    }

    @Test
    void aWholeZoneFailingIsOneMessage() throws InterruptedException {
        for (int i = 0; i < 12; i++) changed("conf", "e" + i + ".test", SyncState.SYNCED, SyncState.ERROR, "HTTP 403");
        changed("conf", "back.test", SyncState.DESYNC, SyncState.SYNCED, null);
        changed("other", "other.test", SyncState.SYNCED, SyncState.ERROR, "HTTP 500");
        AlertService.domainFinished("conf");

        final JSONObject message = next();
        assertEquals(12, message.getJSONArray("failed").length());
        assertEquals("back.test", message.getJSONArray("recovered").getJSONObject(0).getString("name"));
        final String text = message.getString("text");
        assertEquals(text, message.getString("content"));
        assertTrue(text.startsWith("T9PanelAlertTextFailed 12\n- e0.test : SyncState_ERROR — HTTP 403\n"), text);
        assertTrue(text.contains("\nT9PanelAlertTextMore 2\nT9PanelAlertTextRecovered 1\n- back.test"), text);
        assertFalse(text.contains("e10.test"));
        assertNone();
    }

    @Test
    void aLastingFailureIsNotRepeated() throws InterruptedException {
        changed("conf", "www.test", SyncState.ERROR, SyncState.ERROR, "HTTP 403");
        changed("conf", "www.test", SyncState.ERROR, SyncState.DESYNC, "absente");
        changed("conf", "www.test", SyncState.PENDING, SyncState.SYNCED, null);
        AlertService.domainFinished("conf");
        assertNone();
    }

    @Test
    void anUnreachableServiceIsTriedAgain() throws InterruptedException {
        answers.addAll(List.of(503, 429));
        AlertService.backupFailed("disque plein");

        assertEquals("T9PanelAlertTextBackupFailed — disque plein", next().getString("text"));
        assertEquals("backup.failed", next().getString("event"));
        assertNotNull(next());
        assertNone();
        assertTrue(AlertService.lastDelivery().orElseThrow().accepted());
    }

    @Test
    void aRefusalIsNotTriedAgain() throws InterruptedException {
        answers.add(404);
        AlertService.backupRecovered();

        assertNotNull(next());
        assertNone();
        final Delivery last = AlertService.lastDelivery().orElseThrow();
        assertEquals("HTTP 404", last.detail());
        assertFalse(last.accepted());
    }

    @Test
    void nobodyIsToldOnceTheAddressIsForgotten() throws InterruptedException {
        AlertService.remove();
        changed("conf", "www.test", SyncState.SYNCED, SyncState.ERROR, "HTTP 403");
        AlertService.domainFinished("conf");
        AlertService.backupFailed("disque plein");
        assertNone();
    }

    @Test
    void aTestSaysWhatBecameOfIt() throws InterruptedException {
        final BlockingQueue<Delivery> results = new LinkedBlockingQueue<>();
        server.stop(0);
        AlertService.test(results::add);
        final Delivery result = results.poll(15, TimeUnit.SECONDS);
        assertNotNull(result);
        assertFalse(result.accepted());
        assertFalse(result.detail().contains("secret"), result.detail());
    }

    @Test
    void onlyAWebAddressIsAccepted() {
        assertTrue(AlertService.isValid("https://alerte.test/a/b?c=d"));
        assertTrue(AlertService.isValid("http://192.168.1.20:8080/hook"));
        for (String refused : new String[]{null, "", "alerte.test/hook", "ftp://alerte.test", "file:///c:/x", "https://", "https://moi:secret@alerte.test",
                "https://alerte.test/ espace", "https://alerte.test/" + "a".repeat(2048)}) {
            assertFalse(AlertService.isValid(refused), refused);
        }
        assertFalse(new AlertSetting("https://alerte.test/secret", "fr").toString().contains("secret"));
    }

    // ----------------------------------------------------------------

    private static void changed(String idConf, String name, SyncState before, SyncState after, String detail) {
        final DnsEntry entry = new DnsEntry();
        entry.setSubDomainName(name);
        entry.getInternalData().setSyncState(after);
        AlertService.entryChanged(idConf, entry, before, detail);
    }

    private JSONObject next() throws InterruptedException {
        final JSONObject message = received.poll(10, TimeUnit.SECONDS);
        assertNotNull(message, "aucun message reçu");
        return message;
    }

    private void assertNone() throws InterruptedException {
        assertNull(received.poll(400, TimeUnit.MILLISECONDS));
    }
}
