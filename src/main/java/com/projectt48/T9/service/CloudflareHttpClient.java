package com.projectt48.T9.service;

import com.projectt48.T9.functions.IdUtil;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.projectt48.T9.enums.Length;
import com.projectt48.T9.enums.InternalString;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.CloudflareConf;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.records.DnsUpdateResult;
import com.projectt48.T9.records.PublicAddress;
import com.projectt48.T9.records.RecordType;
import jakarta.annotation.Nonnull;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

public class CloudflareHttpClient {

    /** Délai des appels de mise à jour d'un enregistrement. */
    private static final int REQUEST_TIMEOUT_MS = 60 * 1000;
    /** Enregistrements par page de lecture de la zone, et garde-fou contre un nombre de pages aberrant. */
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 10_000;

    /** L'adresse de l'API. Seuls les tests la remplacent, par un serveur local. */
    static String zonesUrl = InternalString.urlVerifyCloudFlare.getValue();

    /**
     * Un client pour tout le processus. Chaque requête créait le sien, jamais fermé : ses fils et son
     * sélecteur restaient en vie jusqu'au passage du ramasse-miettes, sur un service qui peut appeler
     * Cloudflare chaque minute.
     */
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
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

    // ==========================================
    // MÉTHODE DE MISE À JOUR (PATCH / POST)
    // ==========================================

    /**
     * Aligne les enregistrements A et AAAA d'une entrée sur les adresses publiques courantes.
     *
     * <p>Rend un résultat typé et non plus un texte : un refus de Cloudflare (403 jeton révoqué, 429
     * quota, 400 contenu refusé) ou une adresse publique introuvable pour un type que l'entrée doit
     * maintenir sont des échecs. Un nom absent de la zone, ou qui n'y a plus aucun enregistrement du type
     * suivi — remplacé par un CNAME, par exemple —, est une désynchronisation : rien n'y est à jour, et
     * l'entrée passait pour l'être.
     *
     * <p>Quand un nom a plusieurs adresses du même type — un serveur par adresse —, une seule est à cette
     * machine ({@link #ours}). Elles étaient toutes remplacées : celle de l'autre serveur était perdue, et
     * Cloudflare refusait ensuite le doublon à chaque cycle.
     */
    public DnsUpdateResult update(DnsEntry info, CloudflareConf cloudflareConf, boolean createEntry, String ipA, String ipAAAA) throws Exception {
        final String token = cloudflareConf.getTokenAuth();
        final String recordsUrl = zoneUrl(cloudflareConf) + "/dns_records";

        final String dataVerify = sendRequest(recordsUrl + "?name=" + URLEncoder.encode(info.getSubDomainName(), StandardCharsets.UTF_8),
                token, "GET", null, REQUEST_TIMEOUT_MS);
        if (dataVerify.matches("\\d+")) {
            return DnsUpdateResult.failed("recherche de " + info.getSubDomainName() + " refusée : HTTP " + dataVerify,
                    isPassing(Integer.parseInt(dataVerify)));
        }

        final JSONObject result = new JSONObject(dataVerify);
        if (result.isNull("result")) return DnsUpdateResult.failed("réponse Cloudflare sans champ result");

        final JSONArray array = result.getJSONArray("result");
        if (array.isEmpty()) {
            return DnsUpdateResult.desynchronized(info.getSubDomainName() + " n'existe plus chez Cloudflare : recréez l'entrée ou retirez-la du suivi");
        }

        final IpSupport ipSupport = info.getIpSupport();
        final List<String> existingTypes = new ArrayList<>();
        final Set<RecordType> records = new LinkedHashSet<>();
        boolean followedFound = false;
        // un enregistrement ajouté sans proxy à côté d'un autre qui en a un dévoilerait l'adresse cachée
        boolean proxied = info.isProxied();
        final List<String> done = new ArrayList<>();
        final Problems problems = new Problems();
        final Map<String, List<JSONObject>> addressesByType = new LinkedHashMap<>();

        for (int i = 0; i < array.length(); i++) {
            final JSONObject jsonRecord = array.optJSONObject(i);
            if (jsonRecord == null || jsonRecord.isNull("id") || jsonRecord.isNull("content") || jsonRecord.isNull("type")) continue;

            final String remoteType = jsonRecord.getString("type");
            existingTypes.add(remoteType);

            final boolean isA = "A".equals(remoteType);
            final boolean isAAAA = "AAAA".equals(remoteType);
            if (!isA && !isAAAA) continue;
            if (jsonRecord.has("proxied")) proxied = jsonRecord.optBoolean("proxied");

            addressesByType.computeIfAbsent(remoteType, type -> new ArrayList<>()).add(jsonRecord);
        }

        for (Map.Entry<String, List<JSONObject>> family : addressesByType.entrySet()) {
            final String type = family.getKey();
            final boolean isA = "A".equals(type);
            if (!supports(ipSupport, isA ? IpSupport.IPV4 : IpSupport.IPV6)) continue;
            followedFound = true;
            final String targetIp = isA ? ipA : ipAAAA;
            if (targetIp == null || targetIp.isEmpty()) {
                problems.add(type + " : adresse " + (isA ? "IPv4" : "IPv6") + " publique introuvable", true);
                continue;
            }
            final Optional<JSONObject> ours = ours(family.getValue(), targetIp);
            if (ours.isEmpty()) {
                problems.add(type + " : ce nom a " + family.getValue().size() + " adresses, et aucune n'est connue comme celle de cette machine. "
                        + "Mettez " + targetIp + " dans la sienne chez Cloudflare : T9 la suivra ensuite sans toucher aux autres", false);
                continue;
            }
            final JSONObject record = ours.get();
            if (sameAddress(targetIp, record.getString("content"))) continue;
            final Optional<Refusal> refusal = refusal(exchange(recordsUrl + "/" + record.getString("id"), token, "PATCH",
                    new JSONObject().put("content", targetIp).toString(), REQUEST_TIMEOUT_MS));
            if (refusal.isPresent()) {
                problems.add(type + " : mise à jour refusée, " + refusal.get().reason(), refusal.get().passing());
            } else {
                done.add(type + " → " + targetIp);
                record.put("content", targetIp);
            }
        }
        addressesByType.forEach((type, sameType) -> sameType.forEach(record -> records.add(new RecordType(type, record.getString("content")))));

        // Section de création d'entrées manquantes si activé
        if (createEntry) {
            createMissing(existingTypes, "AAAA", ipAAAA, ipSupport, IpSupport.IPV6, info, proxied, cloudflareConf, records, done, problems);
            createMissing(existingTypes, "A", ipA, ipSupport, IpSupport.IPV4, info, proxied, cloudflareConf, records, done, problems);
        }

        final List<RecordType> now = List.copyOf(records);
        if (!problems.reasons.isEmpty()) {
            return DnsUpdateResult.failed(String.join(" ; ", problems.reasons) + (done.isEmpty() ? "" : " (" + String.join(", ", done) + ")"),
                    now, !done.isEmpty(), problems.passing);
        }
        if (!done.isEmpty()) return DnsUpdateResult.updated(String.join(", ", done), now);
        return followedFound ? DnsUpdateResult.unchanged(now)
                : DnsUpdateResult.desynchronized(info.getSubDomainName() + " n'a plus d'enregistrement du type suivi chez Cloudflare : recréez l'entrée ou retirez-la du suivi");
    }

    /** Ce qui a empêché une partie d'une mise à jour, et si l'une de ces raisons peut finir d'elle-même. */
    private static final class Problems {
        private final List<String> reasons = new ArrayList<>();
        private boolean passing;

        private void add(String reason, boolean passing) {
            reasons.add(reason);
            this.passing |= passing;
        }
    }

    /**
     * L'enregistrement de cette machine parmi ceux d'un nom et d'un type : le seul, celui qui a déjà la bonne
     * adresse, ou celui qui porte la plus récente des adresses que la machine a eues.
     *
     * @return vide si rien ne dit lequel est le sien ; les autres mènent à d'autres serveurs
     */
    private static Optional<JSONObject> ours(List<JSONObject> sameType, String current) {
        if (sameType.size() == 1) return Optional.of(sameType.getFirst());
        return Stream.concat(Stream.of(current), HistoryService.addresses().stream().map(PublicAddress::address))
                .flatMap(address -> sameType.stream().filter(record -> sameAddress(address, record.getString("content"))))
                .findFirst();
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

    // Création d'un type d'enregistrement absent (POST)
    private static void createMissing(List<String> existingTypes, String type, String ip, IpSupport currentSupport, IpSupport targetSupport,
                                      DnsEntry info, boolean proxied, CloudflareConf conf, Set<RecordType> records, List<String> done,
                                      Problems problems) throws Exception {
        if (existingTypes.contains(type) || !supports(currentSupport, targetSupport)) return;
        if (ip == null || ip.isEmpty()) {
            problems.add("création " + type + " impossible : adresse publique introuvable", true);
            return;
        }
        final Optional<Refusal> refusal = createRecord(conf, type, info.getSubDomainName(), ip, info.getTtl(), proxied);
        if (refusal.isPresent()) {
            problems.add("création " + type + " refusée : " + refusal.get().reason(), refusal.get().passing());
        } else {
            done.add(type + " créé → " + ip);
            records.add(new RecordType(type, ip));
        }
    }

    // ==========================================
    // ENREGISTREMENTS D'UN NOM, À LA DEMANDE
    // ==========================================

    /** Un enregistrement de la zone. */
    record ZoneRecord(String id, String type, String content) {
    }

    /**
     * Un refus de Cloudflare.
     *
     * @param passing Cloudflare est en panne ou débordé : la même demande peut passer plus tard
     */
    record Refusal(String reason, boolean passing) {
    }

    /** Tous les enregistrements qui portent ce nom, quel que soit leur type. */
    static List<ZoneRecord> recordsNamed(CloudflareConf conf, String name, int timeout) throws Exception {
        final JsonElement result = json(sendRequest(zoneUrl(conf) + "/dns_records?name=" + URLEncoder.encode(name, StandardCharsets.UTF_8),
                conf.getTokenAuth(), "GET", null, timeout)).get("result");
        if (result == null || !result.isJsonArray()) {
            throw new RuntimeException("Réponse Cloudflare invalide : absence du champ 'result'");
        }
        final List<ZoneRecord> records = new ArrayList<>();
        for (JsonElement element : result.getAsJsonArray()) {
            final JsonObject record = element.getAsJsonObject();
            records.add(new ZoneRecord(text(record, "id"), text(record, "type"), text(record, "content")));
        }
        return records;
    }

    /** @return vide si Cloudflare a créé l'enregistrement, sinon la raison de son refus */
    static Optional<Refusal> createRecord(CloudflareConf conf, String type, String name, String address, int ttl, boolean proxied) throws Exception {
        return refusal(exchange(zoneUrl(conf) + "/dns_records", conf.getTokenAuth(), "POST", new JSONObject()
                .put("type", type).put("name", name).put("content", address)
                .put("ttl", cloudflareTtl(ttl, proxied)).put("proxied", proxied).toString(), REQUEST_TIMEOUT_MS));
    }

    /**
     * Règle le TTL et le proxy d'un enregistrement ; son adresse ne change pas.
     *
     * @return vide si Cloudflare a accepté, sinon la raison de son refus
     */
    static Optional<Refusal> changeRecord(CloudflareConf conf, String idRecord, int ttl, boolean proxied) throws Exception {
        return refusal(exchange(zoneUrl(conf) + "/dns_records/" + idRecord, conf.getTokenAuth(), "PATCH", new JSONObject()
                .put("ttl", cloudflareTtl(ttl, proxied)).put("proxied", proxied).toString(), REQUEST_TIMEOUT_MS));
    }

    /** « HTTP 400 — An identical record already exists. » : le code seul ne dit pas quoi corriger. */
    private static Optional<Refusal> refusal(HttpResponse<String> response) {
        if (response.statusCode() >= 200 && response.statusCode() < 300) return Optional.empty();
        String reason = "";
        try {
            final JSONArray errors = new JSONObject(response.body()).optJSONArray("errors");
            if (errors != null && !errors.isEmpty()) reason = errors.getJSONObject(0).optString("message");
        } catch (JSONException notCloudflare) {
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

    private static boolean supports(IpSupport current, IpSupport family) {
        return current == IpSupport.IPV4_AND_IPV6 || current == family;
    }

    private static String zoneUrl(CloudflareConf conf) {
        return zonesUrl + conf.getZoneId();
    }

    private static JsonObject json(String response) {
        if (response == null || response.matches("\\d+")) {
            throw new RuntimeException("Erreur de communication avec Cloudflare. Réponse : " + response);
        }
        return JsonParser.parseString(response).getAsJsonObject();
    }

    private static String text(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }
}
