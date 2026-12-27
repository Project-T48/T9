package com.projectt48.T9.service;

import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Les travaux en cours du moteur : cycles, mises à jour demandées, écritures chez un registrar.
 *
 * <p>Deux règles tiennent ici. Un domaine n'a qu'un travail à la fois : à deux, ils créeraient deux fois un
 * enregistrement manquant. Et ce qui remplace ou efface des données — restauration, effacement d'un compte,
 * arrêt de T9 — attend que les travaux en cours finissent, sans qu'un autre commence.
 */
final class EngineWork {

    /** Le temps laissé à un travail coupé pour s'arrêter : il ne lui reste qu'à sortir. */
    private static final Duration AFTER_CUT = Duration.ofSeconds(5);

    /** @param idUser {@code null} pour un travail qui concerne tous les comptes */
    private record Task(@Nullable String idUser, Thread thread) {
    }

    private final Duration patience;
    private final Map<Object, Task> running = new HashMap<>();
    /** Les comptes pour qui rien ne commence ; {@code null} pour tous. */
    private final Set<String> closed = new HashSet<>();

    /** @param patience le temps laissé à un travail pour finir de lui-même, avant d'être coupé */
    EngineWork(Duration patience) {
        this.patience = patience;
    }

    /**
     * @param key ce qui n'a qu'un travail à la fois
     * @return faux si {@code key} a déjà un travail, ou si plus rien ne commence pour ce compte
     */
    synchronized boolean begin(Object key, @Nullable String idUser, Thread thread) {
        return !isClosed(idUser) && running.putIfAbsent(key, new Task(idUser, thread)) == null;
    }

    synchronized void end(Object key) {
        running.remove(key);
        notifyAll();
    }

    synchronized boolean isClosed(@Nullable String idUser) {
        return closed.contains(null) || closed.contains(idUser);
    }

    /**
     * Ne laisse plus rien commencer pour ce compte, ou pour tous, et attend la fin de ce qui est en cours. Un
     * travail trop long est coupé.
     *
     * @return faux si un travail continue malgré tout
     */
    synchronized boolean close(@Nullable String idUser) {
        closed.add(idUser);
        if (awaitEnd(idUser, patience)) return true;
        running.values().stream().filter(task -> concerns(idUser, task)).forEach(task -> task.thread().interrupt());
        return awaitEnd(idUser, AFTER_CUT);
    }

    synchronized void open(@Nullable String idUser) {
        closed.remove(idUser);
    }

    private boolean awaitEnd(@Nullable String idUser, Duration limit) {
        final long end = System.nanoTime() + limit.toNanos();
        boolean interrupted = false;
        try {
            while (running.values().stream().anyMatch(task -> concerns(idUser, task))) {
                final long left = end - System.nanoTime();
                if (left <= 0) return false;
                try {
                    TimeUnit.NANOSECONDS.timedWait(this, left);
                } catch (InterruptedException e) {
                    // renoncer laisserait croire que rien ne tourne : l'attente est courte, elle va à son terme
                    interrupted = true;
                }
            }
            return true;
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private static boolean concerns(@Nullable String idUser, Task task) {
        return idUser == null || idUser.equals(task.idUser());
    }
}
