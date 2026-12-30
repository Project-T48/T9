package com.projectt48.T9.service;

import com.projectt48.T9.db.HistoryDataBase;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.records.PublicAddress;
import com.projectt48.logFacility.LogAPI;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * La mémoire de T9 : les adresses publiques successives de la machine, et ce qui est arrivé aux entrées
 * DNS, pendant un an.
 *
 * <p>Écrire l'historique n'empêche jamais une mise à jour : une base muette laisse une ligne de journal.
 * Le lire, au contraire, lève — un historique vide serait alors un mensonge.
 */
public final class HistoryService {

    private static final Duration KEPT = Duration.ofDays(365);
    private static final HistoryDataBase repository = new HistoryDataBase();

    private HistoryService() {
    }

    /** Un fournisseur vient de donner cette adresse : la même se prolonge, une autre ouvre une ligne. */
    static void addressSeen(boolean ipv4, String address) {
        addressSeen(family(ipv4), address, System.currentTimeMillis());
    }

    // le moteur et plusieurs écrans cherchent l'adresse en même temps : sans verrou, une adresse neuve s'inscrirait deux fois
    static synchronized void addressSeen(IpSupport family, String address, long now) {
        try {
            final Optional<PublicAddress> latest = repository.latestAddress(family);
            if (latest.isPresent() && CloudflareHttpClient.sameAddress(latest.get().address(), address)) {
                repository.extendAddress(family, now);
                return;
            }
            repository.insertAddress(family, address, now);
            repository.purge(now - KEPT.toMillis());
        } catch (SQLException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "adresse publique non inscrite dans l'historique", e);
        }
    }

    static void entryChanged(String idUser, DnsEntry entry, String detail) {
        final long now = System.currentTimeMillis();
        try {
            repository.insertChange(entry.getIdSubDomain(), new EntryChange(idUser, entry.getSubDomainName(),
                    entry.getInternalData().getSyncState(), detail, now));
            repository.purge(now - KEPT.toMillis());
        } catch (SQLException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "changement de " + entry.getSubDomainName() + " non inscrit dans l'historique", e);
        }
    }

    /** La dernière adresse que les fournisseurs ont donnée. */
    public static Optional<PublicAddress> latestAddress(boolean ipv4) {
        return read(() -> repository.latestAddress(family(ipv4)));
    }

    /** Toutes les adresses gardées, la plus récente d'abord. */
    public static List<PublicAddress> addresses() {
        return read(repository::addresses);
    }

    /** Les derniers changements d'entrées, tous comptes confondus, le plus récent d'abord. */
    public static List<EntryChange> changes(int limit) {
        return read(() -> repository.changes(null, limit));
    }

    /** Les derniers changements des entrées d'un seul compte. */
    public static List<EntryChange> changes(String idUser, int limit) {
        Objects.requireNonNull(idUser);
        return read(() -> repository.changes(idUser, limit));
    }

    private static IpSupport family(boolean ipv4) {
        return ipv4 ? IpSupport.IPV4 : IpSupport.IPV6;
    }

    private interface Query<T> {
        T run() throws SQLException;
    }

    private static <T> T read(Query<T> query) {
        try {
            return query.run();
        } catch (SQLException e) {
            throw new IllegalStateException("historique illisible : " + e.getMessage(), e);
        }
    }
}
