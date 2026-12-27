package com.projectt48.T9.db;

import java.sql.*;
import java.util.HashMap;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.logFacility.LogAPI;

import static com.projectt48.T9.db.DbParam.getConnection;

public class ServiceUserDataBase {

    private static final String CHANNEL = LogChannel.globalLog.getValue();

    public ServiceUserDataBase() {
        initDatabase();
    }

    private void initDatabase() {
        String createTableSQL = """
                    CREATE TABLE IF NOT EXISTS userService (
                        id INT AUTO_INCREMENT PRIMARY KEY,
                        idUser VARCHAR(100) UNIQUE NOT NULL,
                        dateExpire BIGINT NOT NULL,
                        statusUser VARCHAR(255) NOT NULL 
                    );
                """;
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(createTableSQL);
            // le dernier palier de l'échéance déjà annoncé : un redémarrage ne répète pas l'alerte
            stmt.execute("ALTER TABLE userService ADD COLUMN IF NOT EXISTS lastNotice BIGINT NOT NULL DEFAULT 0;");
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "utilisateurs du service : opération en échec", e);
        }
    }

    /** @throws IllegalStateException si l'écriture échoue : une suspension passait pour faite */
    public void saveOrUpdateUser(String idUser, long dateExpire, UserServiceStatus serviceStatus) {
        String upsertSQL = """
                    MERGE INTO userService (idUser, dateExpire, statusUser)  
                    KEY(idUser) 
                    VALUES (?, ?, ?);
                """;
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(upsertSQL)) {
            stmt.setString(1, idUser);
            stmt.setLong(2, dateExpire);
            stmt.setString(3, serviceStatus.name());
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("compte " + idUser + " non enregistré dans le service : " + e.getMessage(), e);
        }
    }

    /**
     * Pure Lecture : Retourne les utilisateurs filtrés par un statut précis.
     *
     * @throws IllegalStateException si la lecture échoue — jamais une liste vide à la place : le moteur y
     *                               lisait qu'il n'avait plus personne à suivre
     */
    public HashMap<String, Long> loadAllUserByStatus(UserServiceStatus serviceStatus) {
        HashMap<String, Long> map = new HashMap<>();
        String selectSQL = "SELECT idUser, dateExpire FROM userService WHERE statusUser = ? ;";

        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(selectSQL)) {
            stmt.setString(1, serviceStatus.name());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    map.putIfAbsent(rs.getString("idUser"), rs.getLong("dateExpire"));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("utilisateurs du service illisibles : " + e.getMessage(), e);
        }
        return map;
    }

    /**
     * Arrête un compte dont l'échéance est passée et l'inscrit dans l'historique, ensemble ou pas du tout.
     *
     * @return faux s'il n'y a plus rien à arrêter : prolongé, suspendu ou effacé entre-temps
     * @throws IllegalStateException si la base refuse ; rien n'a alors changé
     */
    public boolean stopExpired(String idUser, long now) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement stmt = conn.prepareStatement(
                    "UPDATE userService SET statusUser = ? WHERE idUser = ? AND statusUser = ? AND dateExpire <= ?;")) {
                stmt.setString(1, UserServiceStatus.userDisabledDelay.name());
                stmt.setString(2, idUser);
                stmt.setString(3, UserServiceStatus.userEnabled.name());
                stmt.setLong(4, now);
                if (stmt.executeUpdate() == 0) return false;
                HistoryDataBase.insertAccountChange(conn, idUser, SyncState.STOPPED, now);
                conn.commit();
                return true;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("arrêt du compte " + idUser + " non enregistré : " + e.getMessage(), e);
        }
    }

    /**
     * Retient qu'un palier de l'échéance est annoncé.
     *
     * @param notice le moment de ce palier ; il avance avec l'échéance, et un compte prolongé sera donc prévenu
     *               de nouveau
     * @return faux s'il l'était déjà
     * @throws IllegalStateException si la base refuse
     */
    public boolean markNotice(String idUser, long dateExpire, long notice) {
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "UPDATE userService SET lastNotice = ? WHERE idUser = ? AND dateExpire = ? AND lastNotice < ?;")) {
            stmt.setLong(1, notice);
            stmt.setString(2, idUser);
            stmt.setLong(3, dateExpire);
            stmt.setLong(4, notice);
            return stmt.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new IllegalStateException("annonce de l'échéance de " + idUser + " non enregistrée : " + e.getMessage(), e);
        }
    }

    /**
     * L'état d'un compte ; {@code null} s'il n'est pas inscrit au service.
     *
     * @throws IllegalStateException si la base ne répond pas : à la connexion, un compte suspendu par un
     *                               administrateur passait pour nouveau et redevenait actif
     */
    public UserServiceStatus loadStatusByUser(String idUser) {
        String selectSQL = "SELECT statusUser FROM userService WHERE  idUser = ? ;";

        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(selectSQL)) {
            stmt.setString(1, idUser);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return UserServiceStatus.valueOf(rs.getString("statusUser"));
                } else return null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("état du compte " + idUser + " illisible : " + e.getMessage(), e);
        }
    }

    public HashMap<String, Long> loadExpiredUsers(long maintenantEnMs) {
        HashMap<String, Long> map = new HashMap<>();
        String selectSQL = """
                    SELECT idUser, dateExpire 
                    FROM userService 
                    WHERE statusUser = ? AND dateExpire < ?;
                """;

        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(selectSQL)) {
            stmt.setString(1, UserServiceStatus.userEnabled.name());
            stmt.setLong(2, maintenantEnMs);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    map.putIfAbsent(rs.getString("idUser"), rs.getLong("dateExpire"));
                }
            }
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "utilisateurs du service : opération en échec", e);
        }
        return map;
    }

    public enum UserServiceStatus {
        userDisabledManual, userEnabled, userDisabledDelay
    }
}