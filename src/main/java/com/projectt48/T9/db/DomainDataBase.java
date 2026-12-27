package com.projectt48.T9.db;

import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.model.Register;
import org.jetbrains.annotations.Nullable;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import static com.projectt48.T9.db.DbParam.getConnection;

/**
 * Un domaine et tout ce qui va avec — son nom, ses entrées, son jeton, sa place dans la liste du compte —, écrits
 * ensemble ou pas du tout.
 *
 * <p>C'étaient des écritures séparées : une panne entre deux laissait des entrées sans configuration, ou le jeton
 * d'un domaine annoncé comme supprimé.
 */
public class DomainDataBase {

    private interface Work {
        void on(Connection conn) throws SQLException;
    }

    /** Chaque table est créée par sa classe, à sa première utilisation. */
    public DomainDataBase() {
        new DnsListDataBase();
        new RegisterNormalisedDataBase();
        new RegisterDataBase();
    }

    /**
     * @param register la liste des configurations du compte chez ce registrar, celle-ci comprise
     * @throws IllegalStateException si une écriture échoue ; rien n'est alors enregistré
     */
    public <T> void create(String idUser, String idConf, String typeConf, T conf, DnsList dns, Register register) {
        together("domaine " + dns.getNameDomain() + " non enregistré", conn -> {
            saveEntries(conn, idUser, idConf, dns);
            RegisterNormalisedDataBase.saveProviderConfig(conn, idUser, idConf, typeConf, conf);
            RegisterDataBase.saveRegister(conn, idUser, register);
        });
    }

    /**
     * Remplace les entrées d'un domaine par celles-ci.
     *
     * @param newConf la configuration à enregistrer aussi, un nouveau jeton par exemple ; {@code null} pour garder
     *                celle qui est en place
     * @param gone    les entrées à retirer
     * @throws IllegalStateException si une écriture échoue ; rien n'a alors changé
     */
    public <T> void replace(String idUser, String idConf, String typeConf, @Nullable T newConf, DnsList dns, List<DnsEntry> gone) {
        together("domaine " + dns.getNameDomain() + " non rechargé", conn -> {
            for (DnsEntry entry : gone) DnsListDataBase.deleteDns(conn, idUser, idConf, entry.getIdSubDomain());
            saveEntries(conn, idUser, idConf, dns);
            if (newConf != null) RegisterNormalisedDataBase.saveProviderConfig(conn, idUser, idConf, typeConf, newConf);
        });
    }

    /**
     * @param register la liste des configurations du compte chez ce registrar, sans celle-ci
     * @throws IllegalStateException si la suppression échoue ; rien n'est alors supprimé
     */
    public void delete(String idUser, String idConf, Register register) {
        together("domaine " + idConf + " non supprimé", conn -> {
            DnsListDataBase.deleteDomain(conn, idUser, idConf);
            RegisterNormalisedDataBase.deleteProviderConfig(conn, idUser, idConf);
            RegisterDataBase.saveRegister(conn, idUser, register);
        });
    }

    /** Le domaine d'abord : ses entrées y sont rattachées. */
    private static void saveEntries(Connection conn, String idUser, String idConf, DnsList dns) throws SQLException {
        DnsListDataBase.savePrimaryDomain(conn, idUser, idConf, dns.getNameDomain());
        for (DnsEntry entry : dns.getDnsList()) DnsListDataBase.saveDns(conn, idUser, idConf, entry);
    }

    private static void together(String failure, Work work) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                work.on(conn);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(failure + " : " + e.getMessage(), e);
        }
    }
}
