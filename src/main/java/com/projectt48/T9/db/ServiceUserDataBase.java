package com.projectt48.T9.db;

import java.sql.*;
import java.util.HashMap;

import com.projectt48.T9.enums.LogChannel;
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
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "utilisateurs du service : opération en échec", e);
        }
    }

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
            LogAPI.error(CHANNEL, "utilisateurs du service : opération en échec", e);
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
            LogAPI.error(CHANNEL, "utilisateurs du service : opération en échec", e);
            return null;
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