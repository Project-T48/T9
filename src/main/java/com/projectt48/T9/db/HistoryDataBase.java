package com.projectt48.T9.db;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.records.PublicAddress;
import com.projectt48.logFacility.LogAPI;

import org.jetbrains.annotations.Nullable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.projectt48.T9.db.DbParam.getConnection;

/**
 * Les adresses publiques successives de la machine, et ce qui est arrivé aux entrées DNS.
 *
 * <p>Une adresse est celle de la machine, pas d'un compte : sa table n'a pas de {@code idUser}. Celle des
 * entrées en a un, et s'efface et s'exporte avec le compte ({@link AccountDataBase}).
 */
public class HistoryDataBase {

    public HistoryDataBase() {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS publicAddresses (
                        id INT AUTO_INCREMENT PRIMARY KEY,
                        family VARCHAR(20) NOT NULL,
                        address VARCHAR(45) NOT NULL,
                        since BIGINT NOT NULL,
                        lastSeen BIGINT NOT NULL
                    );
                    """);
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS dnsHistory (
                        id INT AUTO_INCREMENT PRIMARY KEY,
                        idUser VARCHAR(100) NOT NULL,
                        subDomainName VARCHAR(255) NOT NULL,
                        syncState VARCHAR(50) NOT NULL,
                        detail CLOB,
                        changedAt BIGINT NOT NULL
                    );
                    """);
        } catch (SQLException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "tables de l'historique non initialisées", e);
        }
    }

    public void insertAddress(IpSupport family, String address, long now) throws SQLException {
        execute("INSERT INTO publicAddresses (family, address, since, lastSeen) VALUES (?, ?, ?, ?);",
                family.name(), address, now, now);
    }

    /** Prolonge la dernière adresse connue de cette famille. */
    public void extendAddress(IpSupport family, long now) throws SQLException {
        execute("UPDATE publicAddresses SET lastSeen = ? WHERE id = (SELECT MAX(id) FROM publicAddresses WHERE family = ?);",
                now, family.name());
    }

    /**
     * Inscrit un changement si l'entrée est encore dans T9. Retirée pendant sa mise à jour — ou effacée avec son
     * compte —, elle y laissait une ligne que rien n'effaçait avant un an.
     */
    public void insertChange(String idSubDomain, EntryChange change) throws SQLException {
        execute("""
                INSERT INTO dnsHistory (idUser, subDomainName, syncState, detail, changedAt)
                SELECT dns.idUser, CAST(? AS VARCHAR(255)), CAST(? AS VARCHAR(50)), CAST(? AS CLOB), CAST(? AS BIGINT)
                FROM dnsConfigurations dns WHERE dns.idUser = ? AND dns.idSubDomain = ? LIMIT 1;
                """, change.name(), change.state().name(), change.detail(), change.at(), change.idUser(), idSubDomain);
    }

    /** Inscrit ce qui arrive à un compte entier, dans la transaction qui le change. */
    static void insertAccountChange(Connection conn, String idUser, SyncState state, long now) throws SQLException {
        try (PreparedStatement stmt = prepare(conn,
                "INSERT INTO dnsHistory (idUser, subDomainName, syncState, changedAt) VALUES (?, ?, ?, ?);",
                idUser, EntryChange.WHOLE_ACCOUNT, state.name(), now)) {
            stmt.executeUpdate();
        }
    }

    /** Oublie ce qui a pris fin avant {@code limit}. */
    public void purge(long limit) throws SQLException {
        execute("DELETE FROM publicAddresses WHERE lastSeen < ?;", limit);
        execute("DELETE FROM dnsHistory WHERE changedAt < ?;", limit);
    }

    /** La dernière adresse connue de cette famille. */
    public Optional<PublicAddress> latestAddress(IpSupport family) throws SQLException {
        return addresses("WHERE family = ? ORDER BY id DESC LIMIT 1", family.name()).stream().findFirst();
    }

    /** Toutes les adresses gardées, la plus récente d'abord. */
    public List<PublicAddress> addresses() throws SQLException {
        return addresses("ORDER BY id DESC");
    }

    private List<PublicAddress> addresses(String clause, Object... values) throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement stmt = prepare(conn, "SELECT family, address, since, lastSeen FROM publicAddresses " + clause + ";", values);
             ResultSet rs = stmt.executeQuery()) {
            final List<PublicAddress> addresses = new ArrayList<>();
            while (rs.next()) {
                addresses.add(new PublicAddress(IpSupport.valueOf(rs.getString("family")), rs.getString("address"),
                        rs.getLong("since"), rs.getLong("lastSeen")));
            }
            return addresses;
        }
    }

    /**
     * Les derniers changements d'entrées d'un compte, le plus récent d'abord.
     *
     * @param idUser {@code null} pour tous les comptes
     */
    public List<EntryChange> changes(@Nullable String idUser, int limit) throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement stmt = prepare(conn, """
                     SELECT idUser, subDomainName, syncState, detail, changedAt FROM dnsHistory
                     WHERE idUser = COALESCE(?, idUser)
                     ORDER BY changedAt DESC, id DESC LIMIT ?;
                     """, idUser, limit);
             ResultSet rs = stmt.executeQuery()) {
            final List<EntryChange> changes = new ArrayList<>();
            while (rs.next()) {
                changes.add(new EntryChange(rs.getString("idUser"), rs.getString("subDomainName"),
                        SyncState.valueOf(rs.getString("syncState")), rs.getString("detail"), rs.getLong("changedAt")));
            }
            return changes;
        }
    }

    private static void execute(String sql, Object... values) throws SQLException {
        try (Connection conn = getConnection(); PreparedStatement stmt = prepare(conn, sql, values)) {
            stmt.executeUpdate();
        }
    }

    private static PreparedStatement prepare(Connection conn, String sql, Object... values) throws SQLException {
        final PreparedStatement stmt = conn.prepareStatement(sql);
        for (int i = 0; i < values.length; i++) stmt.setObject(i + 1, values[i]);
        return stmt;
    }
}
