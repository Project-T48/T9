package com.projectt48.T9.service;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.logFacility.LogAPI;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import static com.projectt48.T9.service.UpdateService.getInstanceUpdateService;

public class NetworkChangeDetector {
    private static final NetworkChangeDetector serviceLocalNetworkDetector = new NetworkChangeDetector();
    // Ajusté à 15 secondes pour laisser le temps au bail DHCP et à la passerelle de s'établir pleinement
    // intervalle et anti-rebond : section networkDetector du socle de configuration, relus à chaque démarrage du détecteur
    private ScheduledExecutorService executor;
    private ScheduledFuture<?> stabilizationTask; // Stocke la tâche d'anti-rebond en attente
    private volatile String lastNetworkFingerprint = "";
    private volatile boolean isRunning = false;

    // Constructeur privé pour valider le contrat du Singleton
    private NetworkChangeDetector() {
    }

    public static NetworkChangeDetector getInstance() {
        return serviceLocalNetworkDetector;
    }

    private static void onNetworkChanged() {
        UpdateService instanceUpdateService = getInstanceUpdateService();
        if (instanceUpdateService.isServiceRunning()) {
            instanceUpdateService.forceImmediateUpdate();
        }
    }

    public synchronized void start() {
        if (isRunning) return;
        // fil démon : un détecteur resté en marche ne retient pas la machine virtuelle à l'arrêt
        executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "network-change-detector");
            thread.setDaemon(true);
            return thread;
        });

        // Surveillance toutes les 10 secondes via une méthode d'instance
        final long poll = T9ConfigStore.store().active(T9ConfigStore.NETWORK_DETECTOR).pollSeconds();
        executor.scheduleAtFixedRate(this::checkLocalNetworkState, poll, poll, TimeUnit.SECONDS);
        isRunning = true;
    }

    /**
     * Arrête proprement la surveillance et libère les threads.
     */
    public synchronized void stop() {
        if (!isRunning) return;

        // Annulation immédiate de la tâche de stabilisation planifiée
        if (stabilizationTask != null) {
            stabilizationTask.cancel(false);
            stabilizationTask = null;
        }

        if (executor != null) {
            executor.shutdownNow();
            try {
                executor.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            executor = null;
        }

        isRunning = false;
    }

    public synchronized void restart() {
        stop();
        start();
    }

    private void checkLocalNetworkState() {
        try {
            String currentFingerprint = generateNetworkFingerprint();
            if (currentFingerprint == null || currentFingerprint.isEmpty()) return;
            if (lastNetworkFingerprint.isEmpty()) {
                lastNetworkFingerprint = currentFingerprint;
                return;
            }

            if (!currentFingerprint.equals(lastNetworkFingerprint)) {
                lastNetworkFingerprint = currentFingerprint;

                LogAPI.infoFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "changement d'interface réseau détecté, anti-rebond en cours");
                triggerStabilizedNetworkChanged();
            }

        } catch (SocketException _) {
        }
    }

    /**
     * Planifie l'événement final après une période de calme plat sur le réseau.
     */
    private synchronized void triggerStabilizedNetworkChanged() {
        if (executor == null || executor.isShutdown()) return;

        // Si une fluctuation s'est produite récemment, on décale à nouveau l'échéance
        if (stabilizationTask != null && !stabilizationTask.isDone()) {
            stabilizationTask.cancel(false);
        }

        // On replanifie l'action à T + 15 secondes de calme
        stabilizationTask = executor.schedule(
                NetworkChangeDetector::onNetworkChanged,
                T9ConfigStore.store().active(T9ConfigStore.NETWORK_DETECTOR).stabilizationSeconds(),
                TimeUnit.SECONDS
        );
    }

    private String generateNetworkFingerprint() throws SocketException {
        StringBuilder sb = new StringBuilder();
        ArrayList<NetworkInterface> interfaces = Collections.list(NetworkInterface.getNetworkInterfaces());
        if (interfaces.isEmpty()) return null;
        for (NetworkInterface nif : interfaces) {
            if (nif.isLoopback() || !nif.isUp()) continue;
            sb.append(nif.getName()).append("[UP]");
            var addresses = Collections.list(nif.getInetAddresses());
            for (InetAddress addr : addresses) {
                sb.append("|").append(addr.getHostAddress());
            }
        }
        return sb.toString();
    }

    public boolean isRunning() {
        return isRunning;
    }
}