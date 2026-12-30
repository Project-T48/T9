package com.projectt48.T9.db;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.logFacility.LogAPI;

import java.sql.*;
import java.util.HashMap;
import java.util.Map;

import static com.projectt48.T9.db.DbParam.getConnection;

/**
 * Les réglages de chaque utilisateur, une ligne par variable.
 *
 * <p>Toutes les erreurs SQL étaient avalées, création de la table comprise : un réglage non enregistré
 * passait pour enregistré, et une lecture échouée rendait les valeurs par défaut sans que rien ne le
 * signale. Les écritures et les lectures lèvent désormais.
 */
public class SettingDataBase {

    private static final String CHANNEL = LogChannel.globalLog.getValue();

    private final String idUser;

    public SettingDataBase(String idUser) {
        this.idUser = idUser;
        initDatabase();
    }

    private void initDatabase() {
        // Correction 1 : Type de idUser fixé à VARCHAR(100)
        // Correction 2 : Ajout d'une contrainte UNIQUE composite (idUser, nameVar) pour le fonctionnement du MERGE
        String createTableSQL = """
                    CREATE TABLE IF NOT EXISTS appSettings (
                        id INT AUTO_INCREMENT PRIMARY KEY,
                        idUser VARCHAR(100) NOT NULL,
                        nameVar VARCHAR(100) NOT NULL,
                        valueVar VARCHAR(255) NOT NULL,
                        CONSTRAINT UQ_USER_SETTING UNIQUE (idUser, nameVar)
                    );
                """;
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(createTableSQL);
        } catch (SQLException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "table des réglages non initialisée", e);
        }
    }

    /**
     * Sauvegarde ou mise à jour d'une variable par utilisateur.
     *
     * @throws IllegalStateException si l'écriture échoue
     */
    public void saveVariable(String nameVar, String valueVar) {
        // En spécifiant KEY(idUser, nameVar), H2 sait qu'il doit écraser la valeur
        // uniquement si le couple utilisateur + variable existe déjà.
        String upsertSQL = """
                    MERGE INTO appSettings (idUser, nameVar, valueVar)
                    KEY(idUser, nameVar)
                    VALUES (?, ?, ?);
                """;
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(upsertSQL)) {
            stmt.setString(1, idUser);
            stmt.setString(2, nameVar);
            stmt.setString(3, valueVar);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("réglage " + nameVar + " de " + idUser + " non enregistré : " + e.getMessage(), e);
        }
    }

    /**
     * Récupère toutes les variables d'un coup pour l'utilisateur instancié.
     *
     * @throws IllegalStateException si la lecture échoue — jamais une liste vide à la place
     */
    public Map<String, String> loadAllVariables() {
        Map<String, String> settingsMap = new HashMap<>();
        String selectSQL = "SELECT nameVar, valueVar FROM appSettings WHERE idUser = ?;";

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(selectSQL)) {
            stmt.setString(1, idUser);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    settingsMap.put(rs.getString("nameVar"), rs.getString("valueVar"));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("réglages de " + idUser + " illisibles : " + e.getMessage(), e);
        }
        return settingsMap;
    }
}
