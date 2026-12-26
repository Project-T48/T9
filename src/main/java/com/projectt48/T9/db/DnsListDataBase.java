package com.projectt48.T9.db;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.ExtraFeature;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.records.DnsSummary;
import com.projectt48.T9.records.RecordType;
import com.projectt48.logFacility.LogAPI;

import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Type;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

import static com.projectt48.T9.db.DbParam.getConnection;

public class DnsListDataBase {

    private static final Gson gson = new Gson();
    private static final String CHANNEL = LogChannel.globalLog.getValue();

    private static final Type RECORD_TYPE_LIST_TOKEN = new TypeToken<ArrayList<RecordType>>() {}.getType();
    private static final Type EXTRA_FEATURE_LIST_TOKEN = new TypeToken<ArrayList<ExtraFeature>>() {}.getType();

    public DnsListDataBase() {
        initDatabase();
    }

    private void initDatabase() {
        // 1. Table parente contenant le domaine principal, et désormais son utilisateur
        String createPrimaryDomainTableSQL = """
                    CREATE TABLE IF NOT EXISTS dnsPrimaryDomains (
                        idConf VARCHAR(100) PRIMARY KEY,
                        idUser VARCHAR(100),
                        namePrimaryDomain VARCHAR(255) NOT NULL
                    );
                """;

        // 2. Table des sous-domaines (liée à la première via idDomain -> idConf)
        String createDnsTableSQL = """
                    CREATE TABLE IF NOT EXISTS dnsConfigurations (
                        id INT AUTO_INCREMENT PRIMARY KEY,
                        idUser VARCHAR(100) NOT NULL,
                        idDomain VARCHAR(100) NOT NULL,
                        idSubDomain VARCHAR(100) NOT NULL,
                        subDomainName VARCHAR(255) NOT NULL,
                        ipSupport VARCHAR(255) NOT NULL,
                        domainVerified BOOLEAN NOT NULL,
                        dateCreated BIGINT NOT NULL,
                        recordTypeList CLOB,
                        extraFeatures CLOB,
                        ttl INT NOT NULL DEFAULT 0,
                        syncState VARCHAR(50),
                        lastModified BIGINT NOT NULL DEFAULT 0,
                        lastSyncAt BIGINT NOT NULL DEFAULT 0,
                        lastError CLOB,
                        CONSTRAINT UNIQUE_DOMAIN_SUB UNIQUE (idDomain, idSubDomain),
                        FOREIGN KEY (idDomain) REFERENCES dnsPrimaryDomains(idConf) ON DELETE CASCADE
                    );
                """;

        String[] alterSQL = {
                "ALTER TABLE dnsConfigurations ADD COLUMN IF NOT EXISTS ttl INT NOT NULL DEFAULT 0;",
                "ALTER TABLE dnsConfigurations ADD COLUMN IF NOT EXISTS syncState VARCHAR(50);",
                "ALTER TABLE dnsConfigurations ADD COLUMN IF NOT EXISTS lastModified BIGINT NOT NULL DEFAULT 0;",
                "ALTER TABLE dnsConfigurations ADD COLUMN IF NOT EXISTS lastSyncAt BIGINT NOT NULL DEFAULT 0;",
                "ALTER TABLE dnsConfigurations ADD COLUMN IF NOT EXISTS lastError CLOB;",
                // le domaine principal ne portait pas d'utilisateur : son nom se lisait avec l'identifiant de
                // configuration de n'importe qui. Les domaines existants héritent de celui de leurs entrées
                "ALTER TABLE dnsPrimaryDomains ADD COLUMN IF NOT EXISTS idUser VARCHAR(100);",
                "UPDATE dnsPrimaryDomains p SET idUser = (SELECT MIN(d.idUser) FROM dnsConfigurations d WHERE d.idDomain = p.idConf) WHERE p.idUser IS NULL;"
        };

        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            // On crée d'abord la table principale, puis la table enfant
            stmt.execute(createPrimaryDomainTableSQL);
            stmt.execute(createDnsTableSQL);
            for (String sql : alterSQL) {
                stmt.execute(sql);
            }
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "tables DNS non initialisées", e);
        }
    }

    /**
     * Enregistre ou met à jour le domaine principal d'une configuration, avec son utilisateur.
     *
     * @throws IllegalStateException si l'écriture échoue
     */
    public void savePrimaryDomain(String idUser, String idConf, String namePrimaryDomain) {
        String upsertSQL = """
                    MERGE INTO dnsPrimaryDomains (idConf, idUser, namePrimaryDomain)
                    KEY(idConf)
                    VALUES (?, ?, ?);
                """;
        try (Connection conn = getConnection(); PreparedStatement pstmt = conn.prepareStatement(upsertSQL)) {
            pstmt.setString(1, idConf);
            pstmt.setString(2, idUser);
            pstmt.setString(3, namePrimaryDomain);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("domaine " + idConf + " non enregistré : " + e.getMessage(), e);
        }
    }

    /**
     * Enregistre un sous-domaine
     * <p>
     * Le TTL et les quatre champs d'internalData (état, horodatages, dernière erreur) sont écrits
     * ici comme le reste : le moteur les pose à chaque cycle avant d'appeler cette méthode, et le
     * client Cloudflare renvoie le TTL tel quel lors d'une création d'enregistrement.
     *
     * @throws IllegalStateException si l'écriture échoue : elle passait pour faite, avec une ligne de journal
     */
    public void saveDns(String idUser, String idDomain, DnsEntry dns) {
        String upsertSQL = """
                    MERGE INTO dnsConfigurations
                    (idUser, idDomain, idSubDomain, subDomainName, ipSupport, domainVerified, dateCreated, recordTypeList, extraFeatures, ttl, syncState, lastModified, lastSyncAt, lastError)
                    KEY(idDomain, idSubDomain)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;

        try (Connection conn = getConnection(); PreparedStatement pstmt = conn.prepareStatement(upsertSQL)) {
            pstmt.setString(1, idUser);
            pstmt.setString(2, idDomain);
            pstmt.setString(3, dns.idSubDomain);
            pstmt.setString(4, dns.subDomainName);
            pstmt.setString(5, dns.ipSupport.name());
            pstmt.setBoolean(6, dns.domainVerified);
            pstmt.setLong(7, dns.dateCreated);
            pstmt.setString(8, dns.getRecordTypeList() != null ? gson.toJson(dns.getRecordTypeList()) : null);
            pstmt.setString(9, dns.extraFeatures != null ? gson.toJson(dns.extraFeatures) : null);
            pstmt.setInt(10, dns.getTtl());

            // internalData n'est jamais nul sur une entrée neuve, mais un modèle désérialisé par
            // Gson depuis un document où le champ manquait peut l'avoir laissé à null.
            if (dns.getInternalData() != null) {
                pstmt.setString(11, dns.getInternalData().getSyncState() != null
                        ? dns.getInternalData().getSyncState().name() : null);
                pstmt.setLong(12, dns.getInternalData().getLastModified());
                pstmt.setLong(13, dns.getInternalData().getLastSyncAt());
                pstmt.setString(14, dns.getInternalData().getLastError());
            } else {
                pstmt.setString(11, null);
                pstmt.setLong(12, 0L);
                pstmt.setLong(13, 0L);
                pstmt.setString(14, null);
            }

            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("entrée " + dns.subDomainName + " non enregistrée : " + e.getMessage(), e);
        }
    }

    /**
     * Écrit le TTL et le proxy d'une entrée, et rien d'autre : le moteur a pu changer son état pendant l'appel
     * au registrar.
     *
     * @throws IllegalStateException si l'écriture échoue
     */
    public void saveSettings(String idUser, String idDomain, DnsEntry dns) {
        final String updateSQL = "UPDATE dnsConfigurations SET ttl = ?, extraFeatures = ? WHERE idDomain = ? AND idSubDomain = ? AND idUser = ?;";
        try (Connection conn = getConnection(); PreparedStatement pstmt = conn.prepareStatement(updateSQL)) {
            pstmt.setInt(1, dns.getTtl());
            pstmt.setString(2, gson.toJson(dns.getExtraFeatures()));
            pstmt.setString(3, idDomain);
            pstmt.setString(4, dns.idSubDomain);
            pstmt.setString(5, idUser);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("réglages de " + dns.subDomainName + " non enregistrés : " + e.getMessage(), e);
        }
    }

    /**
     * Écrit ce que le moteur sait d'une entrée — son état et ses enregistrements — et rien d'autre.
     *
     * <p>Il écrivait l'entrée entière, telle qu'il l'avait lue avant d'appeler le registrar : une case
     * décochée entre-temps se recochait, et une entrée retirée revenait.
     */
    public void saveState(String idUser, String idDomain, DnsEntry dns) {
        final String updateSQL = """
                    UPDATE dnsConfigurations
                    SET recordTypeList = ?, syncState = ?, lastModified = ?, lastSyncAt = ?, lastError = ?
                    WHERE idDomain = ? AND idSubDomain = ? AND idUser = ?;
                """;
        try (Connection conn = getConnection(); PreparedStatement pstmt = conn.prepareStatement(updateSQL)) {
            pstmt.setString(1, dns.getRecordTypeList() != null ? gson.toJson(dns.getRecordTypeList()) : null);
            pstmt.setString(2, dns.getInternalData().getSyncState().name());
            pstmt.setLong(3, dns.getInternalData().getLastModified());
            pstmt.setLong(4, dns.getInternalData().getLastSyncAt());
            pstmt.setString(5, dns.getInternalData().getLastError());
            pstmt.setString(6, idDomain);
            pstmt.setString(7, dns.idSubDomain);
            pstmt.setString(8, idUser);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "état de l'entrée " + dns.idSubDomain + " du domaine " + idDomain + " non enregistré", e);
        }
    }

    /**
     * Récupère la liste des sous-domaines ET injecte le nom du domaine principal grâce à un LEFT JOIN.
     * Le domaine doit appartenir à l'utilisateur ; un domaine enregistré avant la colonne {@code idUser}
     * et sans entrée pour en hériter reste lisible.
     */
    public DnsList getDnsListByDomain(String idUser, String idDomain) {
        ArrayList<DnsEntry> list = new ArrayList<>();
        DnsList dnsListContainer = new DnsList();

        String selectSQL = """
                SELECT p.namePrimaryDomain, d.* FROM dnsPrimaryDomains p
                LEFT JOIN dnsConfigurations d
                       ON p.idConf = d.idDomain AND d.idUser = ?
                WHERE p.idConf = ? AND (p.idUser = ? OR p.idUser IS NULL);
            """;

        try (Connection conn = getConnection(); PreparedStatement pstmt = conn.prepareStatement(selectSQL)) {
            pstmt.setString(1, idUser);
            pstmt.setString(2, idDomain);
            pstmt.setString(3, idUser);

            try (ResultSet rs = pstmt.executeQuery()) {
                boolean isDomainNameSet = false;

                while (rs.next()) {
                    // On extrait le nom du domaine principal une seule fois
                    if (!isDomainNameSet) {
                        dnsListContainer.setNameDomain(rs.getString("namePrimaryDomain"));
                        isDomainNameSet = true;
                    }

                    // IMPORTANT : Puisqu'on utilise un LEFT JOIN depuis le parent,
                    // si le domaine n'a pas de sous-domaine, les colonnes 'd.*' seront NULL.
                    String idSubDomain = rs.getString("idSubDomain");

                    if (idSubDomain != null) {
                        DnsEntry dns = new DnsEntry();
                        dns.idSubDomain = idSubDomain;
                        dns.subDomainName = rs.getString("subDomainName");

                        // Sécurité pour éviter un NullPointerException sur le valueOf
                        String ipSupportStr = rs.getString("ipSupport");
                        if (ipSupportStr != null) {
                            dns.ipSupport = IpSupport.valueOf(ipSupportStr);
                        }

                        dns.domainVerified = rs.getBoolean("domainVerified");
                        dns.dateCreated = rs.getLong("dateCreated");
                        dns.setTtl(rs.getInt("ttl"));

                        // Désérialisation JSON
                        String recordTypeJson = rs.getString("recordTypeList");
                        if (recordTypeJson != null) {
                            dns.setRecordTypeList(gson.fromJson(recordTypeJson, RECORD_TYPE_LIST_TOKEN));
                        }

                        String extraFeaturesJson = rs.getString("extraFeatures");
                        if (extraFeaturesJson != null) {
                            dns.extraFeatures = gson.fromJson(extraFeaturesJson, EXTRA_FEATURE_LIST_TOKEN);
                        }

                        readInternalData(rs, dns);

                        list.add(dns);
                    }
                }
            }
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "domaine " + idDomain + " illisible", e);
        }

        dnsListContainer.setDnsList(list);
        return dnsListContainer;
    }

    /**
     * L'état des entrées d'un compte.
     *
     * @param idUser {@code null} pour tous les comptes
     * @throws IllegalStateException si la base ne répond pas : « aucune erreur » serait alors un mensonge
     */
    public DnsSummary summary(@Nullable String idUser) {
        final String countSQL = """
                    SELECT COUNT(CASE WHEN domainVerified THEN 1 END) AS followed,
                           COUNT(CASE WHEN NOT domainVerified THEN 1 END) AS ignored,
                           COALESCE(MAX(lastSyncAt), 0) AS lastSuccess
                    FROM dnsConfigurations
                    WHERE idUser = COALESCE(?, idUser);
                """;
        final String failingSQL = """
                    SELECT idUser, subDomainName, syncState, lastError FROM dnsConfigurations
                    WHERE domainVerified AND syncState IN (?, ?) AND idUser = COALESCE(?, idUser)
                    ORDER BY lastModified DESC;
                """;
        try (Connection conn = getConnection();
             PreparedStatement counts = conn.prepareStatement(countSQL);
             PreparedStatement failures = conn.prepareStatement(failingSQL)) {
            counts.setString(1, idUser);
            failures.setString(1, SyncState.ERROR.name());
            failures.setString(2, SyncState.DESYNC.name());
            failures.setString(3, idUser);
            final List<DnsSummary.Failing> failing = new ArrayList<>();
            try (ResultSet rs = failures.executeQuery()) {
                while (rs.next()) {
                    failing.add(new DnsSummary.Failing(rs.getString("idUser"), rs.getString("subDomainName"),
                            SyncState.valueOf(rs.getString("syncState")), rs.getString("lastError")));
                }
            }
            try (ResultSet rs = counts.executeQuery()) {
                rs.next();
                return new DnsSummary(rs.getInt("followed"), rs.getInt("ignored"), rs.getLong("lastSuccess"), failing);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("état des entrées DNS illisible : " + e.getMessage(), e);
        }
    }

    /**
     * Relit l'état de synchronisation d'une ligne.
     * <p>
     * Une valeur d'énumération absente de SyncState — colonne écrite par une version qui en
     * connaissait une de plus, ou renommage — laisse l'état par défaut plutôt que de faire échouer
     * la lecture de tout le domaine : c'est une information d'affichage, elle sera réécrite au
     * prochain cycle.
     */
    private void readInternalData(ResultSet rs, DnsEntry dns) throws SQLException {
        if (dns.getInternalData() == null) return;

        String syncStateStr = rs.getString("syncState");
        if (syncStateStr != null) {
            try {
                dns.getInternalData().setSyncState(SyncState.valueOf(syncStateStr));
            } catch (IllegalArgumentException _) {
                // On conserve la valeur par défaut du modèle
            }
        }

        dns.getInternalData().setLastModified(rs.getLong("lastModified"));
        dns.getInternalData().setLastSyncAt(rs.getLong("lastSyncAt"));
        dns.getInternalData().setLastError(rs.getString("lastError"));
    }

    /**
     * Supprime une configuration de domaine entière : toutes ses entrées pour l'utilisateur, puis le
     * domaine principal s'il n'en porte plus aucune, dans une même transaction.
     *
     * @throws IllegalStateException si la suppression échoue ; rien n'est alors supprimé
     */
    public void deleteDomain(String idUser, String idDomain) {
        final String deleteEntriesSQL = "DELETE FROM dnsConfigurations WHERE idDomain = ? AND idUser = ?;";
        final String countSQL = "SELECT COUNT(*) FROM dnsConfigurations WHERE idDomain = ?;";
        final String deletePrimarySQL = "DELETE FROM dnsPrimaryDomains WHERE idConf = ?;";

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement stmt = conn.prepareStatement(deleteEntriesSQL)) {
                    stmt.setString(1, idDomain);
                    stmt.setString(2, idUser);
                    stmt.executeUpdate();
                }
                boolean remaining = true;
                try (PreparedStatement stmt = conn.prepareStatement(countSQL)) {
                    stmt.setString(1, idDomain);
                    try (ResultSet rs = stmt.executeQuery()) {
                        remaining = rs.next() && rs.getInt(1) > 0;
                    }
                }
                if (!remaining) {
                    try (PreparedStatement stmt = conn.prepareStatement(deletePrimarySQL)) {
                        stmt.setString(1, idDomain);
                        stmt.executeUpdate();
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("domaine " + idDomain + " non supprimé : " + e.getMessage(), e);
        }
    }

    /**
     * Supprime un sous-domaine. Le domaine principal reste, même sans aucune entrée : sa configuration existe
     * toujours, et il perdait son nom à l'écran.
     *
     * @throws IllegalStateException si la suppression échoue
     */
    public void deleteDns(String idUser, String idDomain, String idSubDomain) {
        final String deleteSQL = "DELETE FROM dnsConfigurations WHERE idDomain = ? AND idSubDomain = ? AND idUser = ?;";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(deleteSQL)) {
            stmt.setString(1, idDomain);
            stmt.setString(2, idSubDomain);
            stmt.setString(3, idUser);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("entrée " + idSubDomain + " non supprimée : " + e.getMessage(), e);
        }
    }
}
