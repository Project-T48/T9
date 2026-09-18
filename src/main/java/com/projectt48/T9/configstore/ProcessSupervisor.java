/*
 *
 */
package com.projectt48.T9.configstore;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Le superviseur : un processus qui lance l'application dans un processus fils et la relance.
 *
 * <ul>
 *   <li>sortie {@link RestartCoordinator#EXIT_RESTART} : redémarrage demandé, relance immédiate ;</li>
 *   <li>sortie 0 : arrêt voulu, le superviseur s'arrête aussi ;</li>
 *   <li>toute autre sortie : panne, relance après un délai doublé à chaque panne, abandon au-delà
 *       de {@code maxCrashes} pannes dans la fenêtre — une application qui ne démarre plus ne doit
 *       pas boucler indéfiniment.</li>
 * </ul>
 *
 * <p>Le fils reçoit les options de la machine virtuelle du superviseur (débogueur excepté : deux
 * processus ne peuvent écouter le même port), son classpath, et la propriété de supervision à
 * {@code true} — c'est elle qui autorise {@link RestartCoordinator} à sortir.
 *
 * <p>Destiné à être lui-même lancé par le gestionnaire de services — WinSW sous Windows, systemd sous
 * Linux — qui le démarre avec la machine et le relance s'il abandonne. Arrêter le service arrête le
 * fils : sous Windows, cet arrêt est immédiat, la plateforme n'offrant pas de signal de fin propre.
 */
public final class ProcessSupervisor {

    private static final System.Logger LOG = System.getLogger(ProcessSupervisor.class.getName());

    private final String mainClass;
    private final String supervisedProperty;
    private final List<String> jvmOptions;
    private final String classpath;
    private final int maxCrashes;
    private final Duration crashWindow;
    private final Duration initialBackoff;
    private final Duration maxBackoff;

    private volatile Process current;
    private volatile boolean stopping;

    public ProcessSupervisor(String mainClass, String supervisedProperty) {
        this(mainClass, supervisedProperty, inheritedJvmOptions(), System.getProperty("java.class.path"),
                5, Duration.ofMinutes(10), Duration.ofSeconds(1), Duration.ofSeconds(60));
    }

    ProcessSupervisor(String mainClass, String supervisedProperty, List<String> jvmOptions, String classpath,
                      int maxCrashes, Duration crashWindow, Duration initialBackoff, Duration maxBackoff) {
        this.mainClass = mainClass;
        this.supervisedProperty = supervisedProperty;
        this.jvmOptions = List.copyOf(jvmOptions);
        this.classpath = classpath;
        this.maxCrashes = Math.max(1, maxCrashes);
        this.crashWindow = crashWindow;
        this.initialBackoff = initialBackoff;
        this.maxBackoff = maxBackoff;
    }

    /** Arrêter le superviseur arrête le fils, au lieu de le laisser orphelin. */
    public ProcessSupervisor installShutdownHook() {
        Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().name("supervisor-shutdown").unstarted(this::stop));
        return this;
    }

    /**
     * Lance et relance jusqu'à un arrêt voulu ou un abandon.
     *
     * @return le code de sortie à rendre au gestionnaire de services
     */
    public int run(String[] args) throws IOException, InterruptedException {
        final Deque<Instant> crashes = new ArrayDeque<>();
        Duration backoff = initialBackoff;

        while (!stopping) {
            final Process process = start(args);
            current = process;
            final int code = process.waitFor();
            current = null;
            if (stopping) return code;

            if (code == RestartCoordinator.EXIT_RESTART) {
                LOG.log(System.Logger.Level.INFO, mainClass + " : redémarrage demandé, relance");
                backoff = initialBackoff;
                continue;
            }
            if (code == 0) {
                LOG.log(System.Logger.Level.INFO, mainClass + " : arrêt normal");
                return 0;
            }

            final Instant now = Instant.now();
            crashes.addLast(now);
            while (!crashes.isEmpty() && crashes.peekFirst().isBefore(now.minus(crashWindow))) crashes.removeFirst();
            if (crashes.size() >= maxCrashes) {
                LOG.log(System.Logger.Level.ERROR, mainClass + " : " + crashes.size() + " pannes en " + crashWindow
                        + ", abandon — dernier code " + code);
                return code;
            }
            LOG.log(System.Logger.Level.WARNING, mainClass + " : sortie " + code + ", relance dans " + backoff);
            Thread.sleep(backoff.toMillis());
            backoff = backoff.multipliedBy(2).compareTo(maxBackoff) > 0 ? maxBackoff : backoff.multipliedBy(2);
        }
        return 0;
    }

    public void stop() {
        stopping = true;
        final Process process = current;
        if (process == null) return;
        process.destroy();
        try {
            if (!process.waitFor(30, TimeUnit.SECONDS)) process.destroyForcibly();
        } catch (InterruptedException interrupted) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
        }
    }

    private Process start(String[] args) throws IOException {
        final List<String> command = new ArrayList<>();
        command.add(javaExecutable());
        command.addAll(jvmOptions);
        command.add("-D" + supervisedProperty + "=true");
        command.add("-cp");
        command.add(classpath);
        command.add(mainClass);
        command.addAll(List.of(args));
        return new ProcessBuilder(command).inheritIO().start();
    }

    static String javaExecutable() {
        return ProcessHandle.current().info().command()
                .orElse(Path.of(System.getProperty("java.home"), "bin", "java").toString());
    }

    static List<String> inheritedJvmOptions() {
        return ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                .filter(option -> !option.startsWith("-agentlib:jdwp") && !option.startsWith("-Xrunjdwp"))
                .toList();
    }
}
