package com.projectt48.T9.service;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.configstore.AuditTrail;
import com.projectt48.T9.configstore.BootPromoter;
import com.projectt48.T9.configstore.BootReport;
import com.projectt48.T9.configstore.ConfigSection;
import com.projectt48.T9.configstore.ConfigStore;
import com.projectt48.T9.configstore.RestartCoordinator;
import com.projectt48.T9.configstore.SnapshotService;
import com.projectt48.T9.context.AccountContext;
import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.functions.IpLiteral;
import com.projectt48.T9.projectfiles.ProjectFiles;
import com.projectt48.T9.records.BackupSetting;
import com.projectt48.T9.records.DdnsEngineSetting;
import com.projectt48.T9.records.H2ConsoleSetting;
import com.projectt48.T9.records.IpProviderSetting;
import com.projectt48.T9.records.NetworkDetectorSetting;
import com.projectt48.T9.enums.CommonDir;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.realm.T9;
import com.projectt48.T9.records.InternalSetting;
import com.projectt48.logFacility.LogAPI;
import jakarta.servlet.http.HttpSession;

import java.nio.file.Path;

/**
 * Le socle de configuration de T9 : ses sections, son journal d'audit, ses instantanés, son
 * redémarrage supervisé.
 *
 * <h2>Disposition</h2>
 * Sous la racine de T9 ({@code T9_DATA_DIR}, {@code %ProgramData%\project-t48\T9}) : {@code T9-configstore/<section>/},
 * {@code T9-audit/}, {@code T9-snapshots/}.
 *
 * <h2>Démarrage</h2>
 * {@link #boot()} doit précéder toute lecture de la configuration : {@code TomcatServer} y lit son
 * adresse et son port. Il est appelé par {@code StartedEmbed} en embarqué, et par
 * {@code StartupListener} pour un déploiement WAR ; le second appel rend le rapport du premier.
 *
 * <h2>Supervision</h2>
 * {@code -DT9.supervised=true} ou {@code T9_SUPERVISED=true}, posé par le superviseur.
 */
public final class T9ConfigStore {

    public static final String APPLICATION = T9.class.getSimpleName();
    public static final String PROPERTY_SUPERVISED = "T9.supervised";
    public static final String ENV_SUPERVISED = "T9_SUPERVISED";

    private static final int AUDIT_DAYS = 365;

    /** Adresse et port d'écoute, options de service. Lu une fois au démarrage du serveur : promu au suivant. */
    public static final ConfigSection<InternalSetting> SERVER = new ConfigSection<>("server",
            InternalSetting.class, ApplyMode.RESTART, InternalSetting::defaults,
            T9ConfigStore::validateServer);

    /** Seuils de l'horloge du moteur DDNS, relus à chaque seconde. */
    public static final ConfigSection<DdnsEngineSetting> DDNS_ENGINE = new ConfigSection<>("ddnsEngine",
            DdnsEngineSetting.class, ApplyMode.HOT, DdnsEngineSetting::defaults,
            value -> value.preparingSeconds() < 1 || value.freezeSeconds() < value.preparingSeconds() || value.freezeSeconds() > 3600
                    ? "seuils invalides : 1 ≤ préparation ≤ gel ≤ 3600" : null);

    /** Détecteur de réseau local ; un détecteur en marche redémarre à l'activation. */
    public static final ConfigSection<NetworkDetectorSetting> NETWORK_DETECTOR = new ConfigSection<>("networkDetector",
            NetworkDetectorSetting.class, ApplyMode.HOT, NetworkDetectorSetting::defaults,
            value -> value.pollSeconds() < 1 || value.pollSeconds() > 3600 || value.stabilizationSeconds() < 0 || value.stabilizationSeconds() > 600
                    ? "intervalle 1–3600 s, anti-rebond 0–600 s" : null);

    /** Appels aux fournisseurs d'IP publique. */
    public static final ConfigSection<IpProviderSetting> IP_PROVIDERS = new ConfigSection<>("ipProviders",
            IpProviderSetting.class, ApplyMode.HOT, IpProviderSetting::defaults,
            value -> value.timeoutSeconds() < 1 || value.timeoutSeconds() > 60 || value.userAgent().isBlank()
                    ? "délai 1–60 s et User-Agent requis" : null);

    /** Console web H2 ; une console ouverte redémarre à l'activation. */
    public static final ConfigSection<H2ConsoleSetting> H2_CONSOLE = new ConfigSection<>("h2Console",
            H2ConsoleSetting.class, ApplyMode.HOT, H2ConsoleSetting::defaults,
            value -> value.port() < 1 || value.port() > 65535 ? "port hors plage : " + value.port() : null);

    /** Sauvegarde planifiée de la base, relue chaque minute. */
    public static final ConfigSection<BackupSetting> BACKUP = new ConfigSection<>("backup",
            BackupSetting.class, ApplyMode.HOT, BackupSetting::defaults,
            value -> value.everyHours() < 1 || value.everyHours() > 24 * 31 || value.keep() < 1 || value.keep() > 365
                    ? "intervalle 1–744 h, 1 à 365 sauvegardes gardées" : null);

    private record Parts(ConfigStore store, AuditTrail audit, SnapshotService snapshots, RestartCoordinator restart) {
    }

    private static volatile Parts parts;
    private static boolean booted;

    private T9ConfigStore() {
    }

    public static ConfigStore store() {
        return parts().store();
    }

    public static AuditTrail audit() {
        return parts().audit();
    }

    public static SnapshotService snapshots() {
        return parts().snapshots();
    }

    public static RestartCoordinator restart() {
        return parts().restart();
    }

    /**
     * Reconnaît les fichiers modifiés à la main, promeut ce qui
     * attendait. Une fois par processus.
     */
    public static synchronized BootReport boot() {
        if (booted) return store().lastBootReport();
        booted = true;

        final BootReport report = BootPromoter.run(store());
        final String channel = LogChannel.globalLog.getValue();
        report.adopted().forEach(item -> LogAPI.warnFor(LogChannel.APPLICATION, channel, "fichier de configuration modifié hors de T9, repris : " + item));
        report.promoted().forEach(item -> LogAPI.infoFor(LogChannel.APPLICATION, channel, "révision promue au démarrage : " + item));
        report.failed().forEach(item -> LogAPI.errorFor(LogChannel.APPLICATION, channel, "révision refusée au démarrage : " + item));
        report.errors().forEach(item -> LogAPI.errorFor(LogChannel.APPLICATION, channel, "section en erreur au démarrage : " + item));
        return report;
    }

    /** L'utilisateur T10 de la requête en cours, ou {@value ConfigStore#ACTOR_SYSTEM} hors requête. */
    public static String currentActor() {
        try {
            final HttpSession session = AccountContext.getRawSession();
            if (session == null) return ConfigStore.ACTOR_SYSTEM;
            final String idUser = AccountContext.getIdUser(session);
            return idUser == null || idUser.isBlank() ? ConfigStore.ACTOR_SYSTEM : idUser;
        } catch (RuntimeException outsideRequest) {
            return ConfigStore.ACTOR_SYSTEM;
        }
    }

    static String validateServer(InternalSetting setting) {
        if (setting.portServer() < 1 || setting.portServer() > 65535) return "port hors plage : " + setting.portServer();
        if (IpLiteral.of(setting.address()).isEmpty()) return "adresse d'écoute invalide : " + setting.address();
        try {
            IpLiteral.list(setting.trustedProxies());
        } catch (IllegalArgumentException invalid) {
            return "serveur HTTPS de confiance : " + invalid.getMessage();
        }
        return null;
    }

    private static Parts parts() {
        Parts current = parts;
        if (current == null) {
            synchronized (T9ConfigStore.class) {
                if (parts == null) parts = create();
                current = parts;
            }
        }
        return current;
    }

    private static Parts create() {
        final AuditTrail audit = new AuditTrail(directory(CommonDir.auditLog), AUDIT_DAYS);
        final ConfigStore store = new ConfigStore(directory(CommonDir.configStore), ConfigStore.DEFAULT_RETENTION, audit);
        store.register(SERVER);
        store.register(DDNS_ENGINE);
        store.register(NETWORK_DETECTOR);
        store.register(IP_PROVIDERS);
        store.register(H2_CONSOLE);
        store.register(BACKUP);
        // à chaud : ce qui tourne reprend les nouvelles valeurs, ce qui est arrêté les lira au démarrage
        store.onActivate(NETWORK_DETECTOR, value -> {
            if (NetworkChangeDetector.getInstance().isRunning()) NetworkChangeDetector.getInstance().restart();
        });
        store.onActivate(H2_CONSOLE, value -> {
            if (DbParam.isH2ConsoleRunning()) {
                DbParam.stopH2Console();
                DbParam.startH2Console();
            }
        });
        return new Parts(store, audit,
                new SnapshotService(store, APPLICATION, directory(CommonDir.snapshots)),
                new RestartCoordinator(PROPERTY_SUPERVISED, ENV_SUPERVISED, audit));
    }

    private static Path directory(CommonDir directory) {
        return ProjectFiles.project().folder(directory);
    }
}
