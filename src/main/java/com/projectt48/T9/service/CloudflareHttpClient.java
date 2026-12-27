package com.projectt48.T9.service;

import com.projectt48.T9.functions.IdUtil;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.projectt48.T9.enums.Length;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.CloudflareConf;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.records.RecordType;
import jakarta.annotation.Nonnull;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class CloudflareHttpClient {

    /**
     * L'attente la plus longue d'un appel fait par une mise à jour. Une minute par entrée : un Cloudflare muet
     * arrêtait tous les comptes, qui passent l'un après l'autre.
     */
    static final int UPDATE_TIMEOUT_MS = 15_000;
    /** Enregistrements par page de lecture de la zone, et garde-fou contre un nombre de pages aberrant. */
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 10_000;

    static final String ZONES_URL = "https://api.cloudflare.com/client/v4/zones/";
    /** L'adresse de l'API. Seuls les tests la remplacent, par un serveur local. */
    static String zonesUrl = ZONES_URL;

    /**
     * Un client pour tout le processus. Chaque requête créait le sien, jamais fermé : ses fils et son
     * sélecteur restaient en vie jusqu'au passage du ramasse-miettes, sur un service qui peut appeler
     * Cloudflare chaque minute.
     */
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    // ==========================================
    // MOTEUR HTTP UNIQUE (Java 11+ HttpClient)
    // ==========================================
    private static HttpResponse<String> exchange(String url, String token, String method, @Nullable String body, int timeout)
            throws IOException, InterruptedException {
        final HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(timeout))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .method(method, body != null
                        ? HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)
                        : HttpRequest.BodyPublishers.noBody())
                .build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    /** Le corps d'une réponse 2xx, ou le code HTTP en texte. */
    private static String sendRequest(String url, String token, String method, @Nullable String body, int timeout) throws Exception {
        final HttpResponse<String> response = exchange(url, token, method, body, timeout);
        final int statusCode = response.statusCode();
        return (statusCode >= 200 && statusCode <= 299) ? response.body() : String.valueOf(statusCode);
    }

    // ==========================================
    // MÉTHODES DE VÉRIFICATION ET LECTURE
    // ==========================================

    /** Le code HTTP de la lecture de la zone : 2xx si le jeton y donne accès. */
    public static int verifyCloudFlare(@Nonnull String token, @Nonnull String zoneId, int timeout) throws Exception {
        return exchange(zonesUrl + zoneId, token, "GET", null, timeout).statusCode();
    }

    public static DnsList getInfoCloudFlare(IpSupport type, boolean domainOnly, @NotNull CloudflareConf cloudflareConf, int timeout) throws Exception {
        final String zoneName = zoneName(cloudflareConf, timeout);
        if (domainOnly) {
            final DnsList dnsList = new DnsList();
            dnsList.setNameDomain(zoneName);
            return dnsList;
        }
        // le nom de la zone faute de mieux, et non plus l'identifiant du registrar
        return parseRecords(type, records(cloudflareConf, timeout), zoneName.isEmpty() ? cloudflareConf.getZoneId() : zoneName);
    }

    /** Le nom de domaine de la zone ; vide si Cloudflare ne le donne pas. */
    static String zoneName(CloudflareConf conf, int timeout) {
        try {
            final JsonElement result = json(sendRequest(zoneUrl(conf), conf.getTokenAuth(), "GET", null, timeout)).get("result");
            return result != null && result.isJsonObject() ? text(result.getAsJsonObject(), "name") : "";
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return "";
        } catch (Exception unavailable) {
            return "";
        }
    }

    /**
     * Tous les enregistrements de la zone, page après page. Une seule page était lue : au-delà de cent
     * enregistrements, le reste de la zone était ignoré sans un mot.
     */
    static JsonArray records(CloudflareConf conf, int timeout) throws Exception {
        final JsonArray all = new JsonArray();
        int page = 1;
        int totalPages;
        do {
            final JsonObject answer = json(sendRequest(zoneUrl(conf) + "/dns_records?per_page=" + PAGE_SIZE + "&page=" + page,
                    conf.getTokenAuth(), "GET", null, timeout));
            final JsonElement result = answer.get("result");
            if (result == null || !result.isJsonArray()) {
                throw new RuntimeException("Réponse Cloudflare invalide : absence du champ 'result'");
            }
            all.addAll(result.getAsJsonArray());
            final JsonElement info = answer.get("result_info");
            totalPages = info != null && info.isJsonObject() && info.getAsJsonObject().has("total_pages")
                    ? info.getAsJsonObject().get("total_pages").getAsInt()
                    : page;
            page++;
        } while (page <= totalPages && page <= MAX_PAGES);
        return all;
    }

    /**
     * Les entrées DNS d'une zone : une par nom, avec ses enregistrements A et AAAA.
     * <ul>
     *   <li>chaque enregistrement n'ajoute que son propre type — il en ajoutait deux, l'un vide, et
     *       {@code proxied} à chaque fois ;</li>
     *   <li>le type d'adresse suivi découle de ce qui existe dans la zone, dans la limite de ce qui est
     *       demandé : un nom qui n'avait qu'un A était suivi en IPv4 et IPv6, et la création d'entrée
     *       lui aurait ajouté un AAAA jamais voulu ;</li>
     *   <li>identifiant et date sont posés une fois par nom, et plusieurs A pour un même nom donnent
     *       une seule entrée.</li>
     * </ul>
     */
    static DnsList parseRecords(IpSupport wanted, JsonArray records, String zoneName) {
        final Map<String, DnsEntry> byName = new LinkedHashMap<>();
        final Map<String, EnumSet<IpSupport>> families = new HashMap<>();

        for (JsonElement element : records) {
            if (element == null || !element.isJsonObject()) continue;
            final JsonObject record = element.getAsJsonObject();
            final String type = text(record, "type");
            final boolean isA = "A".equals(type);
            final boolean isAAAA = "AAAA".equals(type);
            if (!(isA && supports(wanted, IpSupport.IPV4)) && !(isAAAA && supports(wanted, IpSupport.IPV6))) continue;
            final String name = text(record, "name");
            if (name.isEmpty()) continue;

            final DnsEntry entry = byName.computeIfAbsent(name, key -> {
                final DnsEntry created = new DnsEntry();
                created.setIdSubDomain(IdUtil.generate(Length.idShort));
                created.setSubDomainName(key);
                created.setDateCreated(System.currentTimeMillis());
                created.setRecordTypeList(new ArrayList<>());
                created.setExtraFeatures(new ArrayList<>());
                return created;
            });
            entry.addRecordType(new RecordType(type, text(record, "content")));
            if (record.has("ttl") && !record.get("ttl").isJsonNull()) entry.setTtl(record.get("ttl").getAsInt());
            if (record.has("proxied") && !record.get("proxied").isJsonNull()
                    && entry.getExtraFeatures().stream().noneMatch(feature -> DnsEntry.PROXIED.equals(feature.getFeatureName()))) {
                entry.setProxied(record.get("proxied").getAsBoolean());
            }
            families.computeIfAbsent(name, key -> EnumSet.noneOf(IpSupport.class)).add(isA ? IpSupport.IPV4 : IpSupport.IPV6);
        }

        final DnsList dnsList = new DnsList();
        dnsList.setNameDomain(zoneName);
        byName.forEach((name, entry) -> {
            final EnumSet<IpSupport> seen = families.get(name);
            entry.setIpSupport(seen.size() == 2 ? IpSupport.IPV4_AND_IPV6 : seen.iterator().next());
            dnsList.addDNS(entry);
        });
        return dnsList;
    }

    /**
     * Traduit le TTL du modèle vers la convention Cloudflare.
     * <p>
     * {@code infoDNS.ttl} vaut 0 tant que personne ne l'a renseigné, et ce 0 reste volontairement
     * neutre : c'est « non précisé », pas « automatique ». Chaque registrar exprime l'automatique à
     * sa façon, et faire porter la convention de l'un d'eux au modèle la rendrait fausse pour tous
     * les autres. La traduction appartient donc à cet adaptateur, et à lui seul.
     * <p>
     * Chez Cloudflare, l'automatique s'écrit {@code 1} ; envoyer {@code 0} fait rejeter la création
     * de l'enregistrement.
     */
    private static int cloudflareTtl(int ttl, boolean proxied) {
        // derrière le proxy, Cloudflare n'accepte que l'automatique
        return ttl > 0 && !proxied ? ttl : 1;
    }

    // ==========================================
    // ENREGISTREMENTS, UN PAR UN
    // ==========================================

    /**
     * Un enregistrement de la zone.
     *
     * @param proxied {@code null} pour un type que le proxy ne sert pas
     */
    record ZoneRecord(String id, String type, String name, String content, @Nullable Boolean proxied) {

        private static ZoneRecord of(JsonObject record) {
            return new ZoneRecord(text(record, "id"), text(record, "type"), text(record, "name"), text(record, "content"),
                    record.has("proxied") && !record.get("proxied").isJsonNull() ? record.get("proxied").getAsBoolean() : null);
        }
    }

    /**
     * Un refus de Cloudflare.
     *
     * @param passing Cloudflare est en panne ou débordé : la même demande peut passer plus tard
     */
    record Refusal(String reason, boolean passing) {
    }

    /** Cloudflare a refusé une lecture. */
    static final class RefusedException extends RuntimeException {
        private final int status;

        private RefusedException(int status) {
            super("Erreur de communication avec Cloudflare. Réponse : " + status);
            this.status = status;
        }

        int status() {
            return status;
        }

        boolean isPassing() {
            return CloudflareHttpClient.isPassing(status);
        }
    }

    /** Toute la zone. */
    static List<ZoneRecord> zoneRecords(CloudflareConf conf, int timeout) throws Exception {
        final List<ZoneRecord> records = new ArrayList<>();
        for (JsonElement element : records(conf, timeout)) records.add(ZoneRecord.of(element.getAsJsonObject()));
        return records;
    }

    /** Tous les enregistrements qui portent ce nom, quel que soit leur type. */
    static List<ZoneRecord> recordsNamed(CloudflareConf conf, String name, int timeout) throws Exception {
        final JsonElement result = json(sendRequest(zoneUrl(conf) + "/dns_records?name=" + URLEncoder.encode(name, StandardCharsets.UTF_8),
                conf.getTokenAuth(), "GET", null, timeout)).get("result");
        if (result == null || !result.isJsonArray()) {
            throw new RuntimeException("Réponse Cloudflare invalide : absence du champ 'result'");
        }
        final List<ZoneRecord> records = new ArrayList<>();
        for (JsonElement element : result.getAsJsonArray()) records.add(ZoneRecord.of(element.getAsJsonObject()));
        return records;
    }

    /** @return vide si Cloudflare a créé l'enregistrement, sinon la raison de son refus */
    static Optional<Refusal> createRecord(CloudflareConf conf, String type, String name, String address, int ttl, boolean proxied) throws Exception {
        final JsonObject record = settings(ttl, proxied);
        record.addProperty("type", type);
        record.addProperty("name", name);
        record.addProperty("content", address);
        return refusal(exchange(zoneUrl(conf) + "/dns_records", conf.getTokenAuth(), "POST", record.toString(), UPDATE_TIMEOUT_MS));
    }

    /** @return vide si Cloudflare a accepté l'adresse, sinon la raison de son refus */
    static Optional<Refusal> changeAddress(CloudflareConf conf, String idRecord, String address) throws Exception {
        final JsonObject record = new JsonObject();
        record.addProperty("content", address);
        return patch(conf, idRecord, record);
    }

    /**
     * Règle le TTL et le proxy d'un enregistrement ; son adresse ne change pas.
     *
     * @return vide si Cloudflare a accepté, sinon la raison de son refus
     */
    static Optional<Refusal> changeRecord(CloudflareConf conf, String idRecord, int ttl, boolean proxied) throws Exception {
        return patch(conf, idRecord, settings(ttl, proxied));
    }

    private static JsonObject settings(int ttl, boolean proxied) {
        final JsonObject record = new JsonObject();
        record.addProperty("ttl", cloudflareTtl(ttl, proxied));
        record.addProperty("proxied", proxied);
        return record;
    }

    private static Optional<Refusal> patch(CloudflareConf conf, String idRecord, JsonObject changes) throws Exception {
        return refusal(exchange(zoneUrl(conf) + "/dns_records/" + idRecord, conf.getTokenAuth(), "PATCH", changes.toString(), UPDATE_TIMEOUT_MS));
    }

    /** « HTTP 400 — An identical record already exists. » : le code seul ne dit pas quoi corriger. */
    private static Optional<Refusal> refusal(HttpResponse<String> response) {
        if (response.statusCode() >= 200 && response.statusCode() < 300) return Optional.empty();
        String reason = "";
        try {
            final JsonArray errors = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("errors");
            if (errors != null && !errors.isEmpty()) reason = text(errors.get(0).getAsJsonObject(), "message");
        } catch (RuntimeException notCloudflare) {
            // un relais a répondu à sa place : le code suffit
        }
        return Optional.of(new Refusal("HTTP " + response.statusCode() + (reason.isBlank() ? "" : " — " + reason.substring(0, Math.min(reason.length(), 200))),
                isPassing(response.statusCode())));
    }

    private static boolean isPassing(int status) {
        return status == 408 || status == 429 || status >= 500;
    }

    /**
     * Deux écritures de la même adresse ? Une adresse IPv6 s'écrit de plusieurs façons — zéros
     * abrégés ou non, casse — et la comparaison du texte déclenchait une mise à jour à chaque cycle.
     * Pour une chaîne contenant « : », l'analyseur du JDK ne fait aucune résolution DNS.
     */
    static boolean sameAddress(String first, String second) {
        if (first.equals(second)) return true;
        if (first.indexOf(':') < 0 || second.indexOf(':') < 0) return false;
        try {
            return Arrays.equals(InetAddress.getByName(first).getAddress(), InetAddress.getByName(second).getAddress());
        } catch (UnknownHostException invalid) {
            return false;
        }
    }

    static boolean supports(IpSupport current, IpSupport family) {
        return current == IpSupport.IPV4_AND_IPV6 || current == family;
    }

    private static String zoneUrl(CloudflareConf conf) {
        return zonesUrl + conf.getZoneId();
    }

    private static JsonObject json(String response) {
        if (response.matches("\\d+")) throw new RefusedException(Integer.parseInt(response));
        return JsonParser.parseString(response).getAsJsonObject();
    }

    private static String text(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }
}
