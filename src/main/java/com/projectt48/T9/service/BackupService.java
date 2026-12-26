package com.projectt48.T9.service;

import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.projectfiles.AccessRights;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Les sauvegardes chiffrées de la base, un fichier chacune : faites à la main, planifiées, laissées par une
 * restauration, ou déposées depuis un autre disque. Leur nom dit leur date et leur origine.
 *
 * <p>Restaurer vide la base avant de lire le fichier. Un fichier est donc relu en entier dans une base en
 * mémoire avant de toucher à la vraie, et l'état courant est sauvegardé juste avant : si la restauration
 * échoue malgré tout, il est remis.
 */
public final class BackupService {

    /** D'où vient une sauvegarde. Seules les planifiées s'effacent d'elles-mêmes. */
    public enum Origin {
        MANUAL(""), SCHEDULED("-auto"), BEFORE_RESTORE("-before-restore"), IMPORTED("-import");

        private final String suffix;

        Origin(String suffix) {
            this.suffix = suffix;
        }
    }

    public record Backup(Path file, LocalDateTime at, Origin origin, long size) {
        public String name() {
            return file.getFileName().toString();
        }
    }

    /** Le fichier n'est pas une sauvegarde de cette installation, ou il est abîmé. */
    public static final class UnreadableBackupException extends RuntimeException {
        private UnreadableBackupException(Path file, SQLException cause) {
            super("sauvegarde illisible : " + file.getFileName(), cause);
        }
    }

    public static final String EXTENSION = ".h2script";

    private static final String PARTIAL = ".part";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final Pattern NAME = Pattern.compile("db-(\\d{8}-\\d{6})(-[a-z-]+)?\\.h2script");
    private static final String TARGET = "database";

    private BackupService() {
    }

    public static Path directory() {
        return T9ConfigStore.snapshots().directory().resolve("database");
    }

    /** Toutes les sauvegardes du répertoire, la plus récente d'abord. */
    public static List<Backup> list() {
        if (!Files.isDirectory(directory())) return List.of();
        try (Stream<Path> files = Files.list(directory())) {
            return files.map(BackupService::describe).flatMap(Optional::stream)
                    .sorted(Comparator.comparing(Backup::at).thenComparing(Backup::name).reversed())
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException("répertoire des sauvegardes illisible : " + e.getMessage(), e);
        }
    }

    public static Path create(Origin origin, String actor) {
        return create(origin, actor, LocalDateTime.now());
    }

    /** Écrite sous un nom provisoire : une sauvegarde interrompue ne passe pas pour une bonne. */
    static synchronized Path create(Origin origin, String actor, LocalDateTime now) {
        AccessRights.createFolder(directory());
        final Path file = free(origin, now);
        final Path partial = file.resolveSibling(file.getFileName() + PARTIAL);
        try {
            DbParam.backupTo(partial);
            Files.move(partial, file, StandardCopyOption.ATOMIC_MOVE);
        } catch (SQLException | IOException e) {
            discard(partial);
            throw new IllegalStateException("sauvegarde impossible : " + e.getMessage(), e);
        }
        audit(actor, "h2.backup", file.getFileName().toString());
        return file;
    }

    /** Le contenu d'une sauvegarde, à remettre à la personne qui la télécharge. */
    public static byte[] download(Path file, String actor) throws IOException {
        final byte[] content = Files.readAllBytes(known(file));
        audit(actor, "h2.backup.download", file.getFileName().toString());
        return content;
    }

    /**
     * Range un fichier reçu avec les autres, sans le restaurer.
     *
     * @param name son nom d'origine : s'il est de T9, la date de la sauvegarde y est lue et gardée
     * @throws UnreadableBackupException si ce T9 ne saurait pas le restaurer
     */
    public static synchronized Path importFrom(Path received, String name, String actor) {
        check(received);
        AccessRights.createFolder(directory());
        final Matcher ours = NAME.matcher(name);
        final Path file = free(Origin.IMPORTED, ours.matches() ? LocalDateTime.parse(ours.group(1), STAMP) : LocalDateTime.now());
        final Path partial = file.resolveSibling(file.getFileName() + PARTIAL);
        try {
            Files.copy(received, partial, StandardCopyOption.REPLACE_EXISTING);
            Files.move(partial, file, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            discard(partial);
            throw new IllegalStateException("sauvegarde non enregistrée : " + e.getMessage(), e);
        }
        audit(actor, "h2.backup.import", file.getFileName().toString());
        return file;
    }

    /**
     * Remplace tout le contenu de la base. Le moteur DDNS s'arrête pendant l'opération et repart s'il tournait.
     *
     * @throws UnreadableBackupException si le fichier ne se relit pas ; la base n'a alors pas été touchée
     */
    public static synchronized void restore(Path file, String actor) {
        final Path source = known(file);
        check(source);
        final Path before = create(Origin.BEFORE_RESTORE, actor);
        final UpdateService engine = UpdateService.getInstanceUpdateService();
        final boolean running = engine.isServiceRunning();
        if (running) engine.stop();
        try {
            DbParam.restoreFrom(source);
        } catch (SQLException e) {
            throw new IllegalStateException(e.getMessage() + " — " + undo(before), e);
        } finally {
            if (running) engine.startForEnabledUsers();
        }
        audit(actor, "h2.restore", source.getFileName() + " ; état précédent : " + before.getFileName());
    }

    public static synchronized void delete(Path file, String actor) {
        try {
            Files.delete(known(file));
        } catch (IOException e) {
            throw new IllegalStateException("sauvegarde non supprimée : " + e.getMessage(), e);
        }
        audit(actor, "h2.backup.delete", file.getFileName().toString());
    }

    /** Efface les plus anciennes sauvegardes planifiées au-delà de {@code keep}, et elles seules. */
    static synchronized void prune(int keep, String actor) {
        scheduled().skip(keep).forEach(backup -> delete(backup.file(), actor));
    }

    /** La date de la dernière sauvegarde planifiée : lue dans son nom, elle survit à un redémarrage de T9. */
    public static Optional<LocalDateTime> lastScheduled() {
        return scheduled().map(Backup::at).findFirst();
    }

    private static Stream<Backup> scheduled() {
        return list().stream().filter(backup -> backup.origin() == Origin.SCHEDULED);
    }

    // ----------------------------------------------------------------

    private static void check(Path file) {
        try {
            DbParam.checkBackup(file);
        } catch (SQLException e) {
            throw new UnreadableBackupException(file, e);
        }
    }

    private static String undo(Path before) {
        try {
            DbParam.restoreFrom(before);
            return "l'état précédent est remis";
        } catch (SQLException e) {
            return "l'état précédent est dans " + before.getFileName();
        }
    }

    /** Un nom libre : deux sauvegardes de la même seconde ne s'écrasent pas. */
    private static Path free(Origin origin, LocalDateTime at) {
        Path file;
        do {
            file = directory().resolve("db-" + at.format(STAMP) + origin.suffix + EXTENSION);
            at = at.plusSeconds(1);
        } while (Files.exists(file));
        return file;
    }

    /** Refuse tout chemin hors du répertoire des sauvegardes. */
    private static Path known(Path file) {
        final Path inside = directory().resolve(file.getFileName().toString());
        if (!inside.equals(file.toAbsolutePath().normalize()) || describe(inside).isEmpty()) {
            throw new IllegalStateException("sauvegarde introuvable : " + file.getFileName());
        }
        return inside;
    }

    /** Un fichier copié à la main sous un autre nom reste proposé, à la date de sa dernière écriture. */
    private static Optional<Backup> describe(Path file) {
        final String name = file.getFileName().toString();
        if (!name.endsWith(EXTENSION)) return Optional.empty();
        try {
            final long size = Files.size(file);
            final Matcher ours = NAME.matcher(name);
            if (ours.matches()) {
                final String suffix = ours.group(2) == null ? "" : ours.group(2);
                final Origin origin = Stream.of(Origin.values()).filter(value -> value.suffix.equals(suffix))
                        .findFirst().orElse(Origin.IMPORTED);
                return Optional.of(new Backup(file, LocalDateTime.parse(ours.group(1), STAMP), origin, size));
            }
            return Optional.of(new Backup(file, LocalDateTime.ofInstant(Files.getLastModifiedTime(file).toInstant(),
                    ZoneId.systemDefault()), Origin.IMPORTED, size));
        } catch (IOException | java.time.DateTimeException removedOrOdd) {
            return Optional.empty();
        }
    }

    private static void discard(Path partial) {
        try {
            Files.deleteIfExists(partial);
        } catch (IOException left) {
            // un reste sans l'extension d'une sauvegarde : jamais proposé
        }
    }

    private static void audit(String actor, String action, String details) {
        T9ConfigStore.audit().record(actor, action, TARGET, details);
    }
}
