package com.projectt48.T9.service;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.projectt48.T9.context.I18n;
import com.projectt48.T9.db.AlertDataBase;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.AlertSetting;
import com.projectt48.T9.records.ServiceUser;
import com.projectt48.logFacility.LogAPI;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * Prévient hors de T9, par un appel à l'adresse choisie (webhook), quand une entrée DNS ou la sauvegarde
 * planifiée se met à échouer, et quand elle se rétablit ; et quand un compte va s'arrêter, faute de connexion.
 *
 * <p>Un message par domaine et par passage du moteur, pas un par entrée : un jeton révoqué fait échouer
 * toute une zone d'un coup. Une panne qui dure ne se répète pas.
 *
 * <p>Prévenir ne ralentit ni n'empêche jamais une mise à jour : l'envoi se fait à part, et son échec
 * s'écrit au journal. L'adresse n'y paraît pas, seulement son hôte.
 */
public final class AlertService {

    /** Ce qu'est devenu un envoi. {@code detail} : « HTTP 204 », ou la nature de la panne. */
    public record Delivery(long at, boolean accepted, String detail) {
    }

    private record News(String name, SyncState state, String detail) {
    }

    private static final String CHANNEL = LogChannel.globalLog.getValue();
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_URL = 2048;
    /** Au-delà, le message dit combien il en reste : certains services refusent un texte long. */
    private static final int LISTED = 10;
    private static final int MAX_TEXT = 1900;

    /** Une panne d'Internet fait échouer la mise à jour et l'alerte ensemble : l'envoi se retente. Remplacé par les tests. */
    static List<Duration> retries = List.of(Duration.ofSeconds(30), Duration.ofMinutes(5));
    /** Les textes viennent de T10, absent des tests. */
    static BiFunction<String, Locale, String> texts = (key, locale) -> I18n.translate(I18n.Bundle.general, key, locale);
    /** Les noms des comptes aussi. */
    static UnaryOperator<String> accountNames = UserLifecycleService::username;

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(TIMEOUT).build();
    private static final AlertDataBase repository = new AlertDataBase();
    private static final Map<String, List<News>> news = new ConcurrentHashMap<>();
    private static volatile Delivery last;

    private AlertService() {
    }

    // ---------------------------------------------------------------- réglage

    /** Vide si personne n'est à prévenir. */
    public static Optional<AlertSetting> setting() {
        try {
            return repository.load();
        } catch (SQLException e) {
            throw new IllegalStateException("adresse d'alerte illisible : " + e.getMessage(), e);
        }
    }

    /** Une adresse web complète ; http est accepté, pour un service du réseau local. */
    public static boolean isValid(String url) {
        if (url == null || url.length() > MAX_URL) return false;
        try {
            final URI uri = URI.create(url);
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException notAnAddress) {
            return false;
        }
    }

    public static void save(AlertSetting setting) {
        if (!isValid(setting.url())) throw new IllegalArgumentException("adresse d'alerte invalide");
        try {
            repository.save(setting);
            last = null;
        } catch (SQLException e) {
            throw new IllegalStateException("adresse d'alerte non enregistrée : " + e.getMessage(), e);
        }
    }

    public static void remove() {
        try {
            repository.delete();
            last = null;
        } catch (SQLException e) {
            throw new IllegalStateException("adresse d'alerte non retirée : " + e.getMessage(), e);
        }
    }

    /** Le dernier envoi depuis le démarrage de T9. */
    public static Optional<Delivery> lastDelivery() {
        return Optional.ofNullable(last);
    }

    // ---------------------------------------------------------------- ce qui se signale

    /** Retient une panne qui commence ou qui finit, jusqu'à la fin du domaine. */
    static void entryChanged(String idConf, DnsEntry entry, SyncState before, String detail) {
        final SyncState after = entry.getInternalData().getSyncState();
        if (InstantUpdate.isFailing(before) == InstantUpdate.isFailing(after)) return;
        news.computeIfAbsent(idConf, key -> new CopyOnWriteArrayList<>()).add(new News(entry.getSubDomainName(), after, detail));
    }

    static void domainFinished(String idConf) {
        final List<News> all = news.remove(idConf);
        if (all == null) return;
        final List<News> failed = all.stream().filter(one -> InstantUpdate.isFailing(one.state())).toList();
        final List<News> recovered = all.stream().filter(one -> !InstantUpdate.isFailing(one.state())).toList();
        announce(locale -> {
            final List<String> lines = new ArrayList<>();
            if (!failed.isEmpty()) {
                lines.add(text("T9PanelAlertTextFailed", locale).formatted(failed.size()));
                failed.stream().limit(LISTED).forEach(one -> lines.add("- " + one.name() + " : "
                        + text(I18n.labelKey(one.state()), locale) + (one.detail() == null ? "" : " — " + one.detail())));
                if (failed.size() > LISTED) lines.add(text("T9PanelAlertTextMore", locale).formatted(failed.size() - LISTED));
            }
            if (!recovered.isEmpty()) {
                lines.add(text("T9PanelAlertTextRecovered", locale).formatted(recovered.size()));
                recovered.stream().limit(LISTED).forEach(one -> lines.add("- " + one.name()));
                if (recovered.size() > LISTED) lines.add(text("T9PanelAlertTextMore", locale).formatted(recovered.size() - LISTED));
            }
            final JsonObject message = message("dns", String.join("\n", lines));
            message.add("failed", describe(failed));
            message.add("recovered", describe(recovered));
            return message;
        });
    }

    /** Des comptes vont s'arrêter, ou viennent de le faire, parce que personne ne s'y connecte plus. */
    static void accountsExpiring(List<ServiceUser> expiring, List<ServiceUser> stopped) {
        if (expiring.isEmpty() && stopped.isEmpty()) return;
        announce(locale -> {
            final DateTimeFormatter date = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).withZone(ZoneId.systemDefault());
            final List<String> lines = new ArrayList<>();
            addAccounts(lines, expiring, "T9PanelAlertTextExpiring", "T9PanelAlertTextExpiringHelp", locale, date);
            addAccounts(lines, stopped, "T9PanelAlertTextStopped", "T9PanelAlertTextStoppedHelp", locale, date);
            final JsonObject message = message("accounts", String.join("\n", lines));
            message.add("expiring", describeAccounts(expiring));
            message.add("stopped", describeAccounts(stopped));
            return message;
        });
    }

    private static void addAccounts(List<String> lines, List<ServiceUser> users, String title, String help, Locale locale, DateTimeFormatter date) {
        if (users.isEmpty()) return;
        lines.add(text(title, locale).formatted(users.size()));
        users.stream().sorted(Comparator.comparing(ServiceUser::expiresAt)).limit(LISTED)
                .forEach(user -> lines.add("- " + accountNames.apply(user.idUser()) + " : " + date.format(Instant.ofEpochMilli(user.expiresAt()))));
        if (users.size() > LISTED) lines.add(text("T9PanelAlertTextMore", locale).formatted(users.size() - LISTED));
        lines.add(text(help, locale));
    }

    static void backupFailed(String reason) {
        announce(locale -> message("backup.failed", text("T9PanelAlertTextBackupFailed", locale) + (reason == null ? "" : " — " + reason)));
    }

    static void backupRecovered() {
        announce(locale -> message("backup.recovered", text("T9PanelAlertTextBackupRecovered", locale)));
    }

    /** Un seul envoi, à l'adresse enregistrée ; le résultat arrive hors du fil de l'appelant. */
    public static void test(Consumer<Delivery> result) {
        final AlertSetting setting = setting().orElseThrow(() -> new IllegalStateException("aucune adresse d'alerte"));
        final JsonObject message = message("test", text("T9PanelAlertTextTest", Locale.forLanguageTag(setting.language())));
        Thread.ofVirtual().name("alert-test").start(() -> result.accept(post(setting, message)));
    }

    // ---------------------------------------------------------------- l'envoi

    private interface Message {
        JsonObject in(Locale locale);
    }

    private static void announce(Message message) {
        try {
            final AlertSetting setting = setting().orElse(null);
            if (setting == null) return;
            final JsonObject content = message.in(Locale.forLanguageTag(setting.language()));
            Thread.ofVirtual().name("alert").start(() -> deliver(content));
        } catch (RuntimeException e) {
            // celui qui signale est en plein travail : son cycle ou sa sauvegarde continue
            LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "alerte non préparée", e);
        }
    }

    /** Relit l'adresse à chaque essai : changée ou retirée entre-temps, l'ancienne ne reçoit plus rien. */
    private static void deliver(JsonObject message) {
        try {
            for (int attempt = 0; ; attempt++) {
                final AlertSetting setting = setting().orElse(null);
                if (setting == null) return;
                final Delivery delivery = post(setting, message);
                if (delivery.accepted()) return;
                final boolean over = attempt >= retries.size() || isFinal(delivery);
                LogAPI.warnFor(LogChannel.APPLICATION, CHANNEL, "alerte non reçue par " + setting.host() + " : " + delivery.detail() + (over ? ", abandon" : ", nouvel essai prévu"));
                if (over) return;
                Thread.sleep(retries.get(attempt));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "alerte non envoyée", e);
        }
    }

    private static Delivery post(AlertSetting setting, JsonObject message) {
        String detail;
        boolean accepted = false;
        try {
            final HttpRequest request = HttpRequest.newBuilder(URI.create(setting.url())).timeout(TIMEOUT)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("User-Agent", "Project-t48/T9")
                    .POST(HttpRequest.BodyPublishers.ofString(message.toString())).build();
            final int status = CLIENT.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            accepted = status / 100 == 2;
            detail = "HTTP " + status;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            detail = "InterruptedException";
        } catch (IOException | RuntimeException e) {
            // sa nature seulement : son message peut citer l'adresse
            detail = e.getClass().getSimpleName();
        }
        last = new Delivery(System.currentTimeMillis(), accepted, detail);
        return last;
    }

    /** Un refus net — adresse périmée, message refusé — ne changera pas en attendant. */
    private static boolean isFinal(Delivery delivery) {
        return delivery.detail().matches("HTTP [34]\\d\\d") && !delivery.detail().matches("HTTP 4(08|29)");
    }

    /** {@code text} et {@code content} portent le même message : l'un ou l'autre selon le service qui le reçoit. */
    private static JsonObject message(String event, String text) {
        final String shown = text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) + "…" : text;
        final JsonObject message = new JsonObject();
        message.addProperty("application", T9ConfigStore.APPLICATION);
        message.addProperty("event", event);
        message.addProperty("text", shown);
        message.addProperty("content", shown);
        return message;
    }

    private static JsonArray describe(List<News> entries) {
        final JsonArray array = new JsonArray();
        for (News one : entries) {
            final JsonObject entry = new JsonObject();
            entry.addProperty("name", one.name());
            entry.addProperty("state", one.state().name());
            entry.addProperty("detail", one.detail() == null ? "" : one.detail());
            array.add(entry);
        }
        return array;
    }

    private static JsonArray describeAccounts(List<ServiceUser> users) {
        final JsonArray array = new JsonArray();
        for (ServiceUser user : users) {
            final JsonObject account = new JsonObject();
            account.addProperty("name", accountNames.apply(user.idUser()));
            account.addProperty("expiresAt", Instant.ofEpochMilli(user.expiresAt()).toString());
            array.add(account);
        }
        return array;
    }

    private static String text(String key, Locale locale) {
        return texts.apply(key, locale);
    }
}
