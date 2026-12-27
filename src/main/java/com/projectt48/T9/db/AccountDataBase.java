package com.projectt48.T9.db;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.projectt48.T9.db.DbParam.getConnection;

/**
 * Tout ce que la base garde d'un compte — jetons des registrars, domaines, entrées DNS, réglages et
 * inscription au service —, à effacer ou à remettre à son titulaire.
 *
 * <p>Une nouvelle table qui porte {@code idUser} s'ajoute ici, dans les deux listes.
 */
public class AccountDataBase {

    /**
     * Dans cet ordre. L'inscription au service d'abord : l'arrêt d'un compte à son échéance la modifie avant
     * d'écrire dans l'historique, et l'un attend donc l'autre. Un domaine enregistré avant la colonne
     * {@code idUser} ne se rattache au compte que par sa configuration de registrar, effacée ensuite.
     */
    private static final List<String> DELETE_SQL = List.of(
            "DELETE FROM userService WHERE idUser = ?1;",
            "DELETE FROM dnsHistory WHERE idUser = ?1;",
            "DELETE FROM dnsConfigurations WHERE idUser = ?1;",
            """
                    DELETE FROM dnsPrimaryDomains
                    WHERE idUser = ?1
                       OR (idUser IS NULL AND idConf IN (SELECT c.idConf FROM providerConfigurations c WHERE c.idUser = ?1));
                    """,
            "DELETE FROM providerConfigurations WHERE idUser = ?1;",
            "DELETE FROM registerConfigurations WHERE idUser = ?1;",
            "DELETE FROM appSettings WHERE idUser = ?1;");

    /** Ce que l'export lit, une partie par table. Une colonne « …At » est un instant. */
    private static final List<Part> PARTS = List.of(
            new Part("service", """
                    SELECT statusUser AS "status", dateExpire AS "expiresAt" FROM userService WHERE idUser = ?1;
                    """),
            new Part("settings", """
                    SELECT nameVar AS "name", valueVar AS "value" FROM appSettings WHERE idUser = ?1 ORDER BY nameVar;
                    """),
            new Part("registrars", """
                    SELECT idRegister AS "registrar", listIdConf AS "configurations"
                    FROM registerConfigurations WHERE idUser = ?1 ORDER BY idRegister;
                    """),
            new Part("configurations", """
                    SELECT idConf AS "configuration", typeConf AS "registrar", jsonConf AS "details"
                    FROM providerConfigurations WHERE idUser = ?1 ORDER BY idConf;
                    """),
            new Part("domains", """
                    SELECT idConf AS "configuration", namePrimaryDomain AS "name" FROM dnsPrimaryDomains
                    WHERE idUser = ?1
                       OR (idUser IS NULL AND idConf IN (SELECT c.idConf FROM providerConfigurations c WHERE c.idUser = ?1))
                    ORDER BY namePrimaryDomain;
                    """),
            new Part("entries", """
                    SELECT idDomain AS "configuration", subDomainName AS "name", ipSupport AS "addressType",
                           domainVerified AS "followed", recordTypeList AS "records", extraFeatures AS "features",
                           ttl AS "ttl", syncState AS "state", lastError AS "lastError", dateCreated AS "createdAt",
                           lastModified AS "lastModifiedAt", lastSyncAt AS "lastSyncAt"
                    FROM dnsConfigurations WHERE idUser = ?1 ORDER BY idDomain, subDomainName;
                    """),
            new Part("history", """
                    SELECT subDomainName AS "name", syncState AS "state", detail AS "detail", changedAt AS "changedAt"
                    FROM dnsHistory WHERE idUser = ?1 ORDER BY changedAt DESC, id DESC;
                    """));

    private static final Set<String> JSON_COLUMNS = Set.of("configurations", "details", "records", "features");

    /** Ce que l'export montre d'une configuration de registrar. Le reste — un jeton est un secret — n'y est que nommé. */
    private static final Set<String> SHOWN_DETAILS = Set.of("zoneId", "idRegister");

    private record Part(String name, String sql) {
    }

    /** Chaque table est créée par sa classe, à sa première utilisation : un effacement peut la précéder. */
    public AccountDataBase() {
        new DnsListDataBase();
        new HistoryDataBase();
        new RegisterDataBase();
        new RegisterNormalisedDataBase();
        new ServiceUserDataBase();
        new SettingDataBase("");
    }

    /**
     * Efface le compte dans une seule transaction.
     *
     * @return le nombre de lignes effacées
     * @throws IllegalStateException si l'effacement échoue ; rien n'est alors effacé
     */
    public int deleteAccount(String idUser) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                int deleted = 0;
                for (String sql : DELETE_SQL) {
                    try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                        stmt.setString(1, idUser);
                        deleted += stmt.executeUpdate();
                    }
                }
                conn.commit();
                return deleted;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("données de " + idUser + " non effacées : " + e.getMessage(), e);
        }
    }

    /**
     * Tout ce que la base garde du compte, une partie par table, sans aucun secret.
     *
     * @throws RuntimeException si une donnée est illisible — jamais un résultat incomplet à la place
     */
    public JsonObject readAccount(String idUser) {
        final JsonObject account = new JsonObject();
        try (Connection conn = getConnection()) {
            for (Part part : PARTS) {
                try (PreparedStatement stmt = conn.prepareStatement(part.sql())) {
                    stmt.setString(1, idUser);
                    try (ResultSet rs = stmt.executeQuery()) {
                        final JsonArray rows = new JsonArray();
                        while (rs.next()) rows.add(row(rs));
                        account.add(part.name(), rows);
                    }
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("données de " + idUser + " illisibles : " + e.getMessage(), e);
        }
        return account;
    }

    private static JsonObject row(ResultSet rs) throws SQLException {
        final JsonObject row = new JsonObject();
        for (int column = 1; column <= rs.getMetaData().getColumnCount(); column++) {
            final String name = rs.getMetaData().getColumnLabel(column);
            row.add(name, value(rs, column, name));
        }
        return row;
    }

    private static JsonElement value(ResultSet rs, int column, String name) throws SQLException {
        if (name.endsWith("At")) {
            final long millis = rs.getLong(column);
            return millis <= 0 ? JsonNull.INSTANCE : new JsonPrimitive(Instant.ofEpochMilli(millis).toString());
        }
        final Object raw = rs.getObject(column);
        if (raw == null) return JsonNull.INSTANCE;
        if (raw instanceof Boolean bool) return new JsonPrimitive(bool);
        if (raw instanceof Number number) return new JsonPrimitive(number);
        final String text = rs.getString(column);
        if (!JSON_COLUMNS.contains(name)) return new JsonPrimitive(text);
        final JsonElement json = JsonParser.parseString(text);
        return name.equals("details") ? withoutSecrets(json.getAsJsonObject()) : json;
    }

    private static JsonObject withoutSecrets(JsonObject details) {
        final JsonObject shown = new JsonObject();
        final JsonArray withheld = new JsonArray();
        for (Map.Entry<String, JsonElement> detail : details.entrySet()) {
            if (SHOWN_DETAILS.contains(detail.getKey())) shown.add(detail.getKey(), detail.getValue());
            else withheld.add(detail.getKey());
        }
        shown.add("withheld", withheld);
        return shown;
    }
}
