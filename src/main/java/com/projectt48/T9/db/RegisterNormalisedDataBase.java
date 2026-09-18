package com.projectt48.T9.db;

import com.google.gson.Gson;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.logFacility.LogAPI;

import static com.projectt48.T9.db.DbParam.getConnection;

public class RegisterNormalisedDataBase {

    private static final String CHANNEL = LogChannel.globalLog.getValue();

    private static final Gson gson = new Gson();

    public RegisterNormalisedDataBase() {
        initDatabase();
    }


    private void initDatabase() {
        // Table avec tes conventions de nommage : typeConf, idConf, jsonConf. idUser n'est pas unique :
        // un utilisateur a une configuration par zone, et peut en avoir plusieurs
        String createTableSQL = """
                    CREATE TABLE IF NOT EXISTS providerConfigurations (
                        id INT AUTO_INCREMENT PRIMARY KEY,
                        idUser VARCHAR(100) NOT NULL,
                        idConf VARCHAR(100) UNIQUE NOT NULL,
                        typeConf VARCHAR(255) NOT NULL,
                        jsonConf CLOB NOT NULL
                    );
                """;
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(createTableSQL);
            dropUserUniqueConstraint(conn);
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "configurations de registrar : opération en échec", e);
        }
    }

    /**
     * Retire la contrainte d'unicité que les versions précédentes posaient sur {@code idUser}.
     *
     * <p>Elle limitait chaque utilisateur à une seule configuration de registrar : l'enregistrement de
     * la deuxième zone échouait — erreur avalée — pendant que son identifiant était tout de même ajouté
     * au registre, laissant une configuration sans jeton que le moteur ignorait. H2 nomme la
     * contrainte lui-même : elle est retrouvée dans {@code INFORMATION_SCHEMA}. Sans effet une fois
     * retirée.
     *
     * @return le nombre de contraintes retirées
     */
    static int dropUserUniqueConstraint(Connection conn) throws SQLException {
        final String findSQL = """
                SELECT tc.CONSTRAINT_NAME
                FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS tc
                JOIN INFORMATION_SCHEMA.KEY_COLUMN_USAGE k
                  ON k.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA AND k.CONSTRAINT_NAME = tc.CONSTRAINT_NAME
                WHERE tc.TABLE_NAME = 'PROVIDERCONFIGURATIONS' AND tc.CONSTRAINT_TYPE = 'UNIQUE'
                GROUP BY tc.CONSTRAINT_NAME
                HAVING COUNT(*) = 1 AND MAX(k.COLUMN_NAME) = 'IDUSER'
                """;
        final List<String> names = new ArrayList<>();
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(findSQL)) {
            while (rs.next()) names.add(rs.getString(1));
        }
        for (String name : names) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("ALTER TABLE providerConfigurations DROP CONSTRAINT \"" + name.replace("\"", "\"\"") + "\"");
            }
        }
        return names.size();
    }

    /**
     * Sauvegarde générique de la configuration d'un fournisseur.
     *
     * @throws IllegalStateException si l'écriture échoue : l'appelant ne doit pas rattacher au registre
     *                               une configuration qui n'a pas été enregistrée
     */
    public <T> void saveProviderConfig(String idUser, String idConf, String typeConf, T conf) {
        String upsertSQL = """
                    MERGE INTO providerConfigurations (idUser,idConf,typeConf, jsonConf)
                    KEY(idConf)
                    VALUES (?, ?, ?, ?);
                """;
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(upsertSQL)) {
            stmt.setString(1, idUser);
            stmt.setString(2, idConf);
            stmt.setString(3, typeConf);
            stmt.setString(4, gson.toJson(conf));
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("configuration " + idConf + " non enregistrée : " + e.getMessage(), e);
        }
    }

    // Récupération et désérialisation dynamique selon la classe cible <T>
    public <T> T getProviderConfig(String idUser, String idConf, Class<T> classType) {
        String selectSQL = "SELECT jsonConf FROM providerConfigurations WHERE idConf = ? AND idUser =?;";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(selectSQL)) {
            stmt.setString(1, idConf);
            stmt.setString(2, idUser);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    String json = rs.getString("jsonConf");
                    return gson.fromJson(json, classType);
                }
            }
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "configurations de registrar : opération en échec", e);
        }
        return null;
    }

    // Suppression d'une configuration par son ID
    public void deleteProviderConfig(String idUser, String idConf) {
        String deleteSQL = "DELETE FROM providerConfigurations WHERE idConf = ? AND idUser =?;";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(deleteSQL)) {
            stmt.setString(1, idConf);
            stmt.setString(2, idUser);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "configurations de registrar : opération en échec", e);
        }
    }

    /**
     * Supprime toutes les configurations d'un type de fournisseur pour un utilisateur.
     *
     * <p>Filtrait sur le seul type : purger les configurations Cloudflare d'un utilisateur effaçait
     * celles de tous les utilisateurs.
     */
    public void purgeProviders(String idUser, String typeConf) {
        String deleteSQL = "DELETE FROM providerConfigurations WHERE idUser = ? AND typeConf = ?;";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(deleteSQL)) {
            stmt.setString(1, idUser);
            stmt.setString(2, typeConf);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "configurations de registrar : opération en échec", e);
        }
    }
}
