/*
 *
 */
package com.projectt48.T9.configstore;

import com.projectt48.T9.projectfiles.FileFormat;
import com.projectt48.T9.projectfiles.Folder;
import com.projectt48.T9.projectfiles.Journal;
import com.projectt48.T9.projectfiles.ObjectText;
import com.projectt48.T9.projectfiles.ProjectFiles;
import com.projectt48.T9.projectfiles.ProjectFilesException;
import com.projectt48.T9.projectfiles.StoredFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Le journal des actions d'administration : un fichier par jour, une ligne par entrée, ajoutée à la fin.
 *
 * <p>Au mieux possible : une entrée qui ne s'écrit pas est signalée au journal du JDK, jamais
 * remontée à l'appelant — une action d'administration réussie ne doit pas échouer parce que son
 * audit n'a pas pu être écrit.
 *
 * <p>Les jours écrits en XML par les versions précédentes se lisent encore, et partent avec les autres
 * une fois la durée de conservation passée.
 */
public final class AuditTrail {

    private static final System.Logger LOG = System.getLogger(AuditTrail.class.getName());
    private static final Pattern DAY_FILE = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})\\.(?:log|xml)");

    private final Path directory;
    private final ProjectFiles files;
    private final int retentionDays;
    private final ZoneId zone = ZoneId.systemDefault();

    private LocalDate prunedOn;

    /**
     * @param retentionDays jours gardés ; 0 ou moins pour tout garder
     */
    public AuditTrail(Path directory, int retentionDays) {
        this.directory = directory.toAbsolutePath().normalize();
        this.files = ProjectFiles.at(this.directory);
        this.retentionDays = retentionDays;
    }

    public Path directory() {
        return directory;
    }

    public synchronized void record(String actor, String action, String target, String details) {
        final long now = System.currentTimeMillis();
        final LocalDate day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        try {
            final AuditEntry entry = new AuditEntry(now, actor, action, target, details);
            journal(day).append(Journal.join(Long.toString(entry.timestamp()), entry.actor(), entry.action(),
                    entry.target(), entry.details()));
            if (!day.equals(prunedOn)) prune(day);
            prunedOn = day;
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "audit non écrit : " + action + " " + target + " — " + e.getMessage());
        }
    }

    /** Les entrées d'un jour, dans l'ordre d'écriture. */
    public List<AuditEntry> read(LocalDate day) {
        try {
            final List<AuditEntry> entries = new ArrayList<>(former(day));
            for (String line : journal(day).lines()) entryOf(line).ifPresent(entries::add);
            return List.copyOf(entries);
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "audit illisible : " + day + " — " + e.getMessage());
            return List.of();
        }
    }

    /** Les jours journalisés, du plus récent au plus ancien. */
    public List<LocalDate> days() {
        if (!Files.isDirectory(directory)) return List.of();
        try (var files = Files.list(directory)) {
            return files.map(path -> DAY_FILE.matcher(path.getFileName().toString()))
                    .filter(Matcher::matches)
                    .map(matcher -> LocalDate.parse(matcher.group(1)))
                    .distinct()
                    .sorted(Comparator.reverseOrder())
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** Les {@code max} entrées les plus récentes, de la plus récente à la plus ancienne. */
    public List<AuditEntry> recent(int max) {
        final List<AuditEntry> result = new ArrayList<>();
        for (LocalDate day : days()) {
            final List<AuditEntry> entries = read(day);
            for (int index = entries.size() - 1; index >= 0 && result.size() < max; index--) {
                result.add(entries.get(index));
            }
            if (result.size() >= max) break;
        }
        return result;
    }

    /** Les entrées de ce jour écrites en XML par une version précédente. */
    private List<AuditEntry> former(LocalDate day) {
        final String xml = formerFile(day).text();
        return xml == null ? List.of() : ObjectText.read(xml, FileFormat.XML, AuditDay.class).getEntries();
    }

    /** Vide pour une ligne coupée par un arrêt brutal. */
    private static Optional<AuditEntry> entryOf(String line) {
        final List<String> fields = Journal.split(line);
        if (fields.size() != 5) return Optional.empty();
        try {
            return Optional.of(new AuditEntry(Long.parseLong(fields.get(0)), fields.get(1), fields.get(2), fields.get(3),
                    fields.get(4)));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private void prune(LocalDate today) {
        if (retentionDays <= 0) return;
        final LocalDate cutoff = today.minusDays(retentionDays);
        for (LocalDate day : days()) {
            if (!day.isBefore(cutoff)) continue;
            try {
                formerFile(day).delete();
                files.file(Folder.ROOT, day + ".log").delete();
            } catch (ProjectFilesException e) {
                LOG.log(System.Logger.Level.WARNING, "audit non purgé : " + day + " — " + e.getMessage());
            }
        }
    }

    private Journal journal(LocalDate day) {
        return files.journal(Folder.ROOT, day + ".log");
    }

    private StoredFile formerFile(LocalDate day) {
        return files.file(Folder.ROOT, day + ".xml");
    }
}
