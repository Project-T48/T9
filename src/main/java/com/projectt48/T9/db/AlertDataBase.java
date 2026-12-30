package com.projectt48.T9.db;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.records.AlertSetting;
import com.projectt48.logFacility.LogAPI;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

import static com.projectt48.T9.db.DbParam.getConnection;

/** L'adresse à prévenir en cas d'échec : une seule ligne, celle de l'installation. */
public class AlertDataBase {

    public AlertDataBase() {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS alertSetting (
                        id INT PRIMARY KEY,
                        url VARCHAR(2048) NOT NULL,
                        language VARCHAR(35) NOT NULL
                    );
                    """);
        } catch (SQLException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "table de l'alerte non initialisée", e);
        }
    }

    public Optional<AlertSetting> load() throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement("SELECT url, language FROM alertSetting WHERE id = 1;");
             ResultSet rs = stmt.executeQuery()) {
            return rs.next() ? Optional.of(new AlertSetting(rs.getString("url"), rs.getString("language"))) : Optional.empty();
        }
    }

    public void save(AlertSetting setting) throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement("MERGE INTO alertSetting (id, url, language) KEY (id) VALUES (1, ?, ?);")) {
            stmt.setString(1, setting.url());
            stmt.setString(2, setting.language());
            stmt.executeUpdate();
        }
    }

    public void delete() throws SQLException {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM alertSetting;");
        }
    }
}
