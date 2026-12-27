package com.projectt48.T9.service;

import com.projectt48.T9.db.AccountDataBase;
import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.enums.InternalString;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.json.JSONArray;
import org.json.JSONObject;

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
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** La zone {@code exemple.test} d'un Cloudflare local, sous l'identifiant {@code zone1}, et une base de test vide. */
final class FakeCloudflare implements AutoCloseable {

    static final String TOKEN = "jeton-de-test";

    /** « type nom adresse », suivi au besoin du TTL et de {@code true} pour un enregistrement derrière le proxy. */
    final List<String> zone = new ArrayList<>();
    /** Ce que T9 a écrit, dans l'ordre. */
    final List<String> writes = new ArrayList<>();
    /** Les écritures à refuser, reconnues à leur texte dans {@link #writes}, où elles n'entrent pas. */
    Predicate<String> refused = write -> false;
    /** Le code que toute demande reçoit pendant une panne ; 0 sinon. */
    int outage;
    /** Les lectures d'enregistrements reçues. */
    final AtomicInteger reads = new AtomicInteger();
    /** Les écritures reçues, abouties ou non. */
    final AtomicInteger attempts = new AtomicInteger();
    /** Vrai : la connexion se coupe à chaque écriture, sans réponse. */
    volatile boolean cutsWrites;
    /** « POST AAAA », « PATCH A » : la prochaine écriture de ce genre se coupe avant d'arriver. Chacune sert une fois. */
    final Set<String> lostRequests = ConcurrentHashMap.newKeySet();
    /** De même, mais l'écriture est faite : seule sa réponse se perd. */
    final Set<String> lostAnswers = ConcurrentHashMap.newKeySet();
    /** La panne qui commence avec la prochaine coupure ; 0 : la zone reste lisible. */
    volatile int outageAfterLoss;
    /** Une écriture attend ici, déjà faite dans la zone, avant de recevoir sa réponse. */
    volatile CountDownLatch answersWait;

    private final HttpServer server;

    FakeCloudflare(String... accounts) throws IOException, SQLException {
        assertTrue(DbParam.jdbcUrl().replace('\\', '/').contains("/target/program-data/"),
                "ce test efface des données : il ne tourne que sur la base de test, pas sur " + DbParam.jdbcUrl());
        for (String account : accounts) new AccountDataBase().deleteAccount(account);
        try (Connection conn = DbParam.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM publicAddresses");
            stmt.execute("DELETE FROM dnsHistory");
        }
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/zones/zone1", this::answer);
        server.start();
        CloudflareHttpClient.zonesUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/zones/";
    }

    @Override
    public void close() {
        CloudflareHttpClient.zonesUrl = InternalString.urlVerifyCloudFlare.getValue();
        server.stop(0);
    }

    private void answer(HttpExchange exchange) throws IOException {
        final String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        final String path = exchange.getRequestURI().getPath();
        final String query = exchange.getRequestURI().getQuery();
        JSONObject answer = new JSONObject();
        int status = 200;
        if (outage != 0) {
            status = outage;
        } else if (!("Bearer " + TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
            status = 403;
        } else if (path.endsWith("/zone1")) {
            answer.put("result", new JSONObject().put("name", "exemple.test"));
        } else if (!exchange.getRequestMethod().equals("GET")) {
            attempts.incrementAndGet();
            if (cutsWrites) {
                exchange.close();
                return;
            }
            final JSONObject sent = new JSONObject(body);
            final String kind = exchange.getRequestMethod() + " " + (sent.has("type") ? sent.getString("type") : recordAt(path).getString("type"));
            if (lostRequests.remove(kind)) {
                outage = outageAfterLoss;
                exchange.close();
                return;
            }
            final String write = write(exchange.getRequestMethod(), path, sent);
            if (lostAnswers.remove(kind)) {
                writes.add(write);
                outage = outageAfterLoss;
                exchange.close();
                return;
            }
            if (write == null) {
                status = 400;
                answer = new JSONObject("{\"success\":false,\"errors\":[{\"code\":81058,\"message\":\"refus de test\"}]}");
            } else {
                writes.add(write);
                answer.put("result", new JSONObject());
            }
            await(answersWait);
        } else {
            reads.incrementAndGet();
            final String name = query != null && query.startsWith("name=")
                    ? URLDecoder.decode(query.substring(5), StandardCharsets.UTF_8) : null;
            answer.put("result", new JSONArray(zone.stream()
                    .filter(line -> name == null || line.split(" ")[1].equals(name))
                    .map(this::record)
                    .collect(Collectors.toList())));
        }
        final byte[] bytes = answer.toString().getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static void await(CountDownLatch latch) {
        if (latch == null) return;
        try {
            latch.await(20, TimeUnit.SECONDS);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private JSONObject recordAt(String path) {
        return record(zone.get(Integer.parseInt(path.substring(path.lastIndexOf('/') + 1))));
    }

    private JSONObject record(String line) {
        final String[] parts = line.split(" ");
        return new JSONObject().put("id", String.valueOf(zone.indexOf(line)))
                .put("type", parts[0]).put("name", parts[1]).put("content", parts[2])
                .put("ttl", parts.length > 3 ? Integer.parseInt(parts[3]) : 1)
                .put("proxied", parts.length > 4 && Boolean.parseBoolean(parts[4]));
    }

    /** @return l'écriture faite ; {@code null} si elle est refusée, la zone n'ayant pas changé */
    private String write(String method, String path, JSONObject sent) {
        if (method.equals("POST")) {
            final String line = sent.getString("type") + " " + sent.getString("name") + " " + sent.getString("content")
                    + " " + sent.getInt("ttl") + " " + sent.getBoolean("proxied");
            if (refused.test("POST " + line) || exists(line)) return null;
            zone.add(line);
            return "POST " + line;
        }
        final int index = Integer.parseInt(path.substring(path.lastIndexOf('/') + 1));
        final JSONObject record = record(zone.get(index));
        final String write = "PATCH " + (sent.has("content") ? sent.getString("content")
                : record.getString("type") + " " + sent.getInt("ttl") + " " + sent.getBoolean("proxied"));
        if (refused.test(write)) return null;
        sent.keySet().forEach(key -> record.put(key, sent.get(key)));
        final String line = record.getString("type") + " " + record.getString("name") + " " + record.getString("content")
                + " " + record.getInt("ttl") + " " + record.getBoolean("proxied");
        if (sent.has("content") && exists(line)) return null;
        zone.set(index, line);
        return write;
    }

    /** Cloudflare refuse deux enregistrements du même type, du même nom et de la même adresse. */
    private boolean exists(String line) {
        final List<String> wanted = List.of(line.split(" ")).subList(0, 3);
        return zone.stream().anyMatch(present -> List.of(present.split(" ")).subList(0, 3).equals(wanted));
    }
}
