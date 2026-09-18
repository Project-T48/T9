package com.projectt48.T9.db;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.model.Register;
import com.projectt48.logFacility.LogAPI;

import java.lang.reflect.Type;
import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;

import static com.projectt48.T9.db.DbParam.getConnection;

/**
 * Les registrars de chaque utilisateur et la liste de leurs configurations.
 *
 * <p>Les erreurs de lecture et d'écriture remontent au lieu d'être avalées : une lecture échouée
 * rendait une liste vide, prise pour « aucun registrar », et l'ajout d'une configuration écrasait alors
 * toutes celles de l'utilisateur.
 */
public class RegisterDataBase {

    private static final String CHANNEL = LogChannel.globalLog.getValue();

    private static final Gson gson = new Gson();

    private static final Type STRING_LIST_TOKEN = new TypeToken<ArrayList<String>>() {
    }.getType();

    public RegisterDataBase() {
        initDatabase();
    }


    private void initDatabase() {
        String createTableSQL = """
                    CREATE TABLE IF NOT EXISTS registerConfigurations (
                        id INT AUTO_INCREMENT PRIMARY KEY,
                        idUser VARCHAR(100)  NOT NULL,
                        idRegister VARCHAR(100)  NOT NULL,
                        listIdConf CLOB,
                        CONSTRAINT UK_user_register UNIQUE (idUser, idRegister)
                    );
                """;
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(createTableSQL);
        } catch (SQLException e) {
            LogAPI.error(CHANNEL, "table des registrars non initialisée", e);
        }
    }

    /** @throws IllegalStateException si l'écriture échoue */
    public void saveRegister(String idUser, Register register) {
        String upsertSQL = """
                    MERGE INTO registerConfigurations (idUser, idRegister, listIdConf)
                    KEY(idUser, idRegister)
                    VALUES (?, ?, ?);
                """;
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(upsertSQL)) {
            stmt.setString(1, idUser);
            stmt.setString(2, register.getIdRegister());
            stmt.setString(3, gson.toJson(register.getListIdConf()));
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("registrar " + register.getIdRegister() + " de " + idUser + " non enregistré : " + e.getMessage(), e);
        }
    }

    /** @throws IllegalStateException si la lecture échoue — jamais une liste vide à la place */
    public HashMap<String, Register> loadAllRegisters(String idUser) {
        HashMap<String, Register> map = new HashMap<>();
        String selectSQL = "SELECT * FROM registerConfigurations WHERE idUser = ?;";

        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(selectSQL)) {
            stmt.setString(1, idUser);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    Register register = new Register();
                    register.setIdRegister(rs.getString("idRegister"));
                    String jsonList = rs.getString("listIdConf");
                    if (jsonList != null) {
                        register.setListIdConf(gson.fromJson(jsonList, STRING_LIST_TOKEN));
                    }

                    map.put(register.getIdRegister(), register);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("registrars de " + idUser + " illisibles : " + e.getMessage(), e);
        }
        return map;
    }

    /** @throws IllegalStateException si la suppression échoue */
    public void deleteRegister(String idUser, String idRegister) {
        String deleteSQL = "DELETE FROM registerConfigurations WHERE idRegister = ? AND idUser = ?;";
        try (Connection conn = getConnection(); PreparedStatement pstmt = conn.prepareStatement(deleteSQL)) {
            pstmt.setString(1, idRegister);
            pstmt.setString(2, idUser);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("registrar " + idRegister + " de " + idUser + " non supprimé : " + e.getMessage(), e);
        }
    }
}
