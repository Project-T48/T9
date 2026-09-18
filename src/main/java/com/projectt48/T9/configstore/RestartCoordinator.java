/*
 *
 */
package com.projectt48.T9.configstore;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntConsumer;

/**
 * Le redémarrage demandé depuis l'application.
 *
 * <p>Le processus ne se relance pas lui-même : il se vide — sessions, pools — puis sort avec
 * {@link #EXIT_RESTART}, et c'est le superviseur (service Windows, systemd) qui le relance. Sans
 * superviseur déclaré, la demande est refusée : sortir reviendrait à arrêter l'application.
 *
 * <p>Déclarer la supervision : propriété système ou variable d'environnement à {@code true},
 * posée par le superviseur lui-même.
 */
public final class RestartCoordinator {

    /** {@code EX_TEMPFAIL} : « réessayez », que systemd comme un superviseur Windows savent distinguer d'une panne. */
    public static final int EXIT_RESTART = 75;

    private static final System.Logger LOG = System.getLogger(RestartCoordinator.class.getName());

    private final String property;
    private final String environment;
    private final AuditTrail audit;
    private final IntConsumer exit;
    private final List<Runnable> drainHooks = new CopyOnWriteArrayList<>();
    private final AtomicReference<Instant> requestedAt = new AtomicReference<>();

    public RestartCoordinator(String property, String environment, AuditTrail audit) {
        this(property, environment, audit, System::exit);
    }

    RestartCoordinator(String property, String environment, AuditTrail audit, IntConsumer exit) {
        this.property = property;
        this.environment = environment;
        this.audit = audit;
        this.exit = exit;
    }

    public boolean isSupervised() {
        return truthy(System.getProperty(property)) || truthy(System.getenv(environment));
    }

    /** Exécuté avant la sortie, dans l'ordre d'ajout ; une étape en échec n'arrête pas les suivantes. */
    public void addDrainHook(Runnable hook) {
        drainHooks.add(hook);
    }

    public Optional<Instant> requestedAt() {
        return Optional.ofNullable(requestedAt.get());
    }

    /**
     * @param delay laisse le temps à la page qui a demandé le redémarrage d'afficher la réponse
     * @return faux si l'application n'est pas supervisée, ou si un redémarrage est déjà en cours
     */
    public boolean requestRestart(String actor, String reason, Duration delay) {
        if (!isSupervised()) return false;
        if (!requestedAt.compareAndSet(null, Instant.now())) return false;

        if (audit != null) audit.record(actor, "app.restart", "process", reason);
        Thread.ofPlatform().name("restart-coordinator").daemon(false).start(() -> {
            try {
                Thread.sleep(delay == null ? Duration.ZERO : delay);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            for (Runnable hook : drainHooks) {
                try {
                    hook.run();
                } catch (RuntimeException e) {
                    LOG.log(System.Logger.Level.WARNING, "étape de vidage en échec avant redémarrage", e);
                }
            }
            exit.accept(EXIT_RESTART);
        });
        return true;
    }

    private static boolean truthy(String value) {
        if (value == null) return false;
        final String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.equals("true") || normalized.equals("1") || normalized.equals("yes");
    }
}
