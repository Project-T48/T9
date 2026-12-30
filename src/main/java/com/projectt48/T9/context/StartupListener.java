package com.projectt48.T9.context;

import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.service.BackupScheduler;
import com.projectt48.T9.service.InternalSettingService;
import com.projectt48.T9.service.NetworkChangeDetector;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.logFacility.LogAPI;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.util.Optional;

import static com.projectt48.T9.service.UpdateService.getInstanceUpdateService;

@WebListener
public class StartupListener implements ServletContextListener {

    private static volatile Throwable startFailure;

    /** Pourquoi T9 n'a pas démarré. Tomcat ne donne cette raison qu'à son journal, au milieu du reste. */
    public static Optional<Throwable> startFailure() {
        return Optional.ofNullable(startFailure);
    }

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        startFailure = null;
        try {
            start();
        } catch (RuntimeException | Error failure) {
            startFailure = failure;
            throw failure;
        }
    }

    private static void start() {
        // ce qu'une bibliothèque écrit sans dire son nom va aussi dans les journaux de T9
        LogAPI.setIdApp(LogChannel.APPLICATION);
        // déjà fait par StartedEmbed en embarqué ; nécessaire en déploiement WAR
        T9ConfigStore.boot();
        // un redémarrage demandé depuis la console arrête ce qui tourne avant de sortir
        T9ConfigStore.restart().addDrainHook(StartupListener::stopBackgroundServices);
        AccountBootstrap.register();
        // réglage server.runServiceInStartupApp : le moteur DDNS démarre avec le serveur, pour les
        // utilisateurs actifs et leurs domaines
        if (InternalSettingService.loadConfiguration().runServiceInStartupApp()) {
            getInstanceUpdateService().startForEnabledUsers();
            LogAPI.infoFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "moteur DDNS démarré avec le serveur");
        }
        // réglage networkDetector.runAtStartup : il ne démarrait que depuis la console, et restait donc
        // arrêté après chaque redémarrage de T9
        if (T9ConfigStore.store().active(T9ConfigStore.NETWORK_DETECTOR).runAtStartup()) {
            NetworkChangeDetector.getInstance().start();
            LogAPI.infoFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "détecteur de réseau démarré avec le serveur");
        }
        // toujours en marche : la section backup dit chaque minute s'il y a une sauvegarde à faire
        BackupScheduler.start();
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        stopBackgroundServices();
        AccountBootstrap.unregister();
    }

    /**
     * Arrête tout ce que T9 fait tourner en arrière-plan.
     *
     * <p>Le détecteur de réseau n'était jamais arrêté : son fil pouvait retenir la machine virtuelle à
     * l'arrêt du serveur, et survivait à un redéploiement. L'ordonnanceur que l'arrêt tentait de fermer,
     * lui, n'était jamais créé.
     *
     * <p>Une mise à jour en cours se termine, dix secondes au plus ; ensuite plus rien ne commence.
     */
    static void stopBackgroundServices() {
        BackupScheduler.stop();
        NetworkChangeDetector.getInstance().stop();
        getInstanceUpdateService().shutDown();
        DbParam.stopH2Console();
    }
}
