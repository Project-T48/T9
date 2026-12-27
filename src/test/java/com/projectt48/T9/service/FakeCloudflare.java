package com.projectt48.T9.service;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.projectt48.T9.db.AccountDataBase;
import com.projectt48.T9.db.DbParam;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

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
import java.util.stream.Stream;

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
        CloudflareHttpClient.zonesUrl = CloudflareHttpClient.ZONES_URL;
        server.stop(0);
    }

    private void answer(HttpExchange exchange) throws IOException {
        final String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        final String path = exchange.getRequestURI().getPath();
        final String query = exchange.getRequestURI().getQuery();
        JsonObject answer = new JsonObject();
        int status = 200;
        if (outage != 0) {
            status = outage;
        } else if (!("Bearer " + TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
            status = 403;
        } else if (path.endsWith("/zone1")) {
            final JsonObject named = new JsonObject();
            named.addProperty("name", "exemple.test");
            answer.add("result", named);
        } else if (!exchange.getRequestMethod().equals("GET")) {
            attempts.incrementAndGet();
            if (cutsWrites) {
                exchange.close();
                return;
            }
            final JsonObject sent = JsonParser.parseString(body).getAsJsonObject();
            final String kind = exchange.getRequestMethod() + " " + (sent.has("type") ? text(sent, "type") : text(recordAt(path), "type"));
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
                answer = JsonParser.parseString("{\"success\":false,\"errors\":[{\"code\":81058,\"message\":\"refus de test\"}]}").getAsJsonObject();
            } else {
                writes.add(write);
                answer.add("result", new JsonObject());
            }
            await(answersWait);
        } else {
            reads.incrementAndGet();
            final String name = query != null && query.startsWith("name=")
                    ? URLDecoder.decode(query.substring(5), StandardCharsets.UTF_8) : null;
            final JsonArray records = new JsonArray();
            zone.stream().filter(line -> name == null || line.split(" ")[1].equals(name)).map(this::record).forEach(records::add);
            answer.add("result", records);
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

    private JsonObject recordAt(String path) {
        return record(zone.get(Integer.parseInt(path.substring(path.lastIndexOf('/') + 1))));
    }

    private JsonObject record(String line) {
        final String[] parts = line.split(" ");
        final JsonObject record = new JsonObject();
        record.addProperty("id", String.valueOf(zone.indexOf(line)));
        record.addProperty("type", parts[0]);
        record.addProperty("name", parts[1]);
        record.addProperty("content", parts[2]);
        record.addProperty("ttl", parts.length > 3 ? Integer.parseInt(parts[3]) : 1);
        record.addProperty("proxied", parts.length > 4 && Boolean.parseBoolean(parts[4]));
        return record;
    }

    /** @return l'écriture faite ; {@code null} si elle est refusée, la zone n'ayant pas changé */
    private String write(String method, String path, JsonObject sent) {
        if (method.equals("POST")) {
            final String line = line(sent);
            if (refused.test("POST " + line) || exists(line)) return null;
            zone.add(line);
            return "POST " + line;
        }
        final int index = Integer.parseInt(path.substring(path.lastIndexOf('/') + 1));
        final JsonObject record = record(zone.get(index));
        final String write = "PATCH " + (sent.has("content") ? text(sent, "content")
                : text(record, "type") + " " + text(sent, "ttl") + " " + text(sent, "proxied"));
        if (refused.test(write)) return null;
        sent.keySet().forEach(key -> record.add(key, sent.get(key)));
        final String line = line(record);
        if (sent.has("content") && exists(line)) return null;
        zone.set(index, line);
        return write;
    }

    private static String line(JsonObject record) {
        return Stream.of("type", "name", "content", "ttl", "proxied").map(key -> text(record, key)).collect(Collectors.joining(" "));
    }

    private static String text(JsonObject record, String key) {
        return record.get(key).getAsString();
    }

    /** Cloudflare refuse deux enregistrements du même type, du même nom et de la même adresse. */
    private boolean exists(String line) {
        final List<String> wanted = List.of(line.split(" ")).subList(0, 3);
        return zone.stream().anyMatch(present -> List.of(present.split(" ")).subList(0, 3).equals(wanted));
    }
}
