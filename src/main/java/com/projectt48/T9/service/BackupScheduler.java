package com.projectt48.T9.service;

import com.projectt48.T9.configstore.ConfigStore;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.records.BackupSetting;
import com.projectt48.T9.service.BackupService.Origin;
import com.projectt48.logFacility.LogAPI;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * La sauvegarde planifiée. L'échéance se compte depuis la dernière sauvegarde planifiée présente sur le
 * disque : redémarrer T9 ne la repousse pas, et une échéance passée pendant un arrêt est rattrapée.
 */
public final class BackupScheduler {

    /** Un disque plein le reste un moment : inutile d'échouer chaque minute. */
    private static final Duration RETRY = Duration.ofHours(1);

    private static ScheduledExecutorService executor;
    private static LocalDateTime notBefore;
    private static volatile String failure;

    private BackupScheduler() {
    }

    public static synchronized void start() {
        if (executor != null) return;
        executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "scheduled-backup");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(() -> tick(LocalDateTime.now()), 1, 1, TimeUnit.MINUTES);
    }

    public static synchronized void stop() {
        if (executor == null) return;
        executor.shutdown();
        executor = null;
    }

    static synchronized void tick(LocalDateTime now) {
        try {
            final BackupSetting setting = setting();
            if (!setting.enabled()) {
                failure = null;
                notBefore = null;
                return;
            }
            if (now.isBefore(next(setting).orElse(now)) || notBefore != null && now.isBefore(notBefore)) return;
            BackupService.create(Origin.SCHEDULED, ConfigStore.ACTOR_SYSTEM, now);
            BackupService.prune(setting.keep(), ConfigStore.ACTOR_SYSTEM);
            if (failure != null) AlertService.backupRecovered();
            failure = null;
            notBefore = null;
        } catch (RuntimeException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "sauvegarde planifiée en échec", e);
            if (failure == null) AlertService.backupFailed(e.getMessage());
            failure = String.valueOf(e.getMessage());
            notBefore = now.plus(RETRY);
        }
    }

    /** L'échéance suivante ; vide s'il n'y en a jamais eu : la première part à la minute suivante. */
    public static Optional<LocalDateTime> next(BackupSetting setting) {
        return BackupService.lastScheduled().map(last -> last.plusHours(setting.everyHours()));
    }

    /** Pourquoi la dernière sauvegarde planifiée a échoué ; vide si elle a réussi. */
    public static Optional<String> failure() {
        return Optional.ofNullable(failure);
    }

    public static BackupSetting setting() {
        return T9ConfigStore.store().active(T9ConfigStore.BACKUP);
    }
}
