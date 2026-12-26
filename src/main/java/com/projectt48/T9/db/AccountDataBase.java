package com.projectt48.T9.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

import static com.projectt48.T9.db.DbParam.getConnection;

/**
 * L'effacement de tout ce que la base garde d'un compte : jetons des registrars, domaines, entrées DNS,
 * réglages et inscription au service.
 *
 * <p>Une nouvelle table qui porte {@code idUser} s'ajoute ici.
 */
public class AccountDataBase {

    /**
     * Dans cet ordre : un domaine enregistré avant la colonne {@code idUser} ne se rattache au compte que
     * par sa configuration de registrar, effacée ensuite.
     */
    private static final List<String> DELETE_SQL = List.of(
            "DELETE FROM dnsConfigurations WHERE idUser = ?1;",
            """
                    DELETE FROM dnsPrimaryDomains
                    WHERE idUser = ?1
                       OR (idUser IS NULL AND idConf IN (SELECT c.idConf FROM providerConfigurations c WHERE c.idUser = ?1));
                    """,
            "DELETE FROM providerConfigurations WHERE idUser = ?1;",
            "DELETE FROM registerConfigurations WHERE idUser = ?1;",
            "DELETE FROM appSettings WHERE idUser = ?1;",
            "DELETE FROM userService WHERE idUser = ?1;");

    /** Chaque table est créée par sa classe, à sa première utilisation : un effacement peut la précéder. */
    public AccountDataBase() {
        new DnsListDataBase();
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
}
