package com.projectt48.T9.db;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * La reprise d'une table créée par une version précédente, avec {@code idUser} unique, sur une base
 * H2 en mémoire : jamais sur la base réelle.
 */
class RegisterNormalisedDataBaseTest {

    private static final String INSERT = "INSERT INTO providerConfigurations (idUser, idConf, typeConf, jsonConf) VALUES ('%s', '%s', 'CloudFlare', '{}')";

    @Test
    void legacyUserUniqueConstraintIsDropped() throws SQLException {
        try (Connection conn = DriverManager.getConnection("jdbc:h2:mem:providers;DB_CLOSE_DELAY=-1")) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("""
                        CREATE TABLE providerConfigurations (
                            id INT AUTO_INCREMENT PRIMARY KEY,
                            idUser VARCHAR(100) UNIQUE NOT NULL,
                            idConf VARCHAR(100) UNIQUE NOT NULL,
                            typeConf VARCHAR(255) NOT NULL,
                            jsonConf CLOB NOT NULL)
                        """);
                stmt.execute(INSERT.formatted("alice", "zone-1"));
                assertThrows(SQLException.class, () -> stmt.execute(INSERT.formatted("alice", "zone-2")));
            }

            assertEquals(1, RegisterNormalisedDataBase.dropUserUniqueConstraint(conn));
            assertEquals(0, RegisterNormalisedDataBase.dropUserUniqueConstraint(conn));

            try (Statement stmt = conn.createStatement()) {
                stmt.execute(INSERT.formatted("alice", "zone-2"));
                // l'identifiant de configuration, lui, reste unique
                assertThrows(SQLException.class, () -> stmt.execute(INSERT.formatted("bob", "zone-2")));
            }
        }
    }
}
