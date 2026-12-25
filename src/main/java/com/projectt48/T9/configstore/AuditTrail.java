/*
 *
 */
package com.projectt48.T9.configstore;

import com.projectt48.T9.projectfiles.ProjectFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Le journal des actions d'administration : un fichier XML par jour, en ajout seul.
 *
 * <p>Au mieux possible : une entrée qui ne s'écrit pas est signalée au journal du JDK, jamais
 * remontée à l'appelant — une action d'administration réussie ne doit pas échouer parce que son
 * audit n'a pas pu être écrit. Le volume visé est celui d'actions humaines, pas de requêtes : chaque
 * entrée réécrit le fichier du jour.
 */
public final class AuditTrail {

    private static final System.Logger LOG = System.getLogger(AuditTrail.class.getName());
    private static final Pattern DAY_FILE = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})\\.xml");

    private final Path directory;
    private final int retentionDays;
    private final ZoneId zone = ZoneId.systemDefault();

    private LocalDate cachedDay;
    private AuditDay cached;

    /**
     * @param retentionDays jours gardés ; 0 ou moins pour tout garder
     */
    public AuditTrail(Path directory, int retentionDays) {
        this.directory = directory.toAbsolutePath().normalize();
        this.retentionDays = retentionDays;
    }

    public Path directory() {
        return directory;
    }

    public synchronized void record(String actor, String action, String target, String details) {
        final long now = System.currentTimeMillis();
        final LocalDate day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        try {
            final AuditDay current = load(day);
            current.add(new AuditEntry(now, actor, action, target, details));
            ProjectFiles.writeText(fileOf(day), ProjectFiles.toText(current, ProjectFiles.Format.XML));
            if (!day.equals(cachedDay)) prune(day);
            cachedDay = day;
            cached = current;
        } catch (IOException | RuntimeException e) {
            // le cache n'est plus sûr : la prochaine écriture repart du fichier
            cachedDay = null;
            cached = null;
            LOG.log(System.Logger.Level.WARNING, "audit non écrit : " + action + " " + target + " — " + e.getMessage());
        }
    }

    /** Les entrées d'un jour, dans l'ordre d'écriture. */
    public synchronized List<AuditEntry> read(LocalDate day) {
        try {
            return List.copyOf(load(day).getEntries());
        } catch (IOException | RuntimeException e) {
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

    private AuditDay load(LocalDate day) throws IOException {
        if (day.equals(cachedDay) && cached != null) return cached;

        final Path file = fileOf(day);
        final String xml = ProjectFiles.readText(file);
        if (xml == null) return new AuditDay(day.toString());

        AuditDay parsed = null;
        try {
            parsed = ProjectFiles.fromText(xml, ProjectFiles.Format.XML, AuditDay.class);
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "journal d'audit illisible : " + file + " — " + e.getMessage());
        }
        if (parsed == null) {
            // mis de côté : la prochaine écriture repart d'un fichier neuf sans effacer celui-ci
            Files.move(file, file.resolveSibling(file.getFileName() + ".corrupt-" + System.currentTimeMillis()),
                    StandardCopyOption.REPLACE_EXISTING);
            return new AuditDay(day.toString());
        }
        return parsed;
    }

    private void prune(LocalDate today) {
        if (retentionDays <= 0) return;
        final LocalDate cutoff = today.minusDays(retentionDays);
        for (LocalDate day : days()) {
            if (!day.isBefore(cutoff)) continue;
            try {
                Files.deleteIfExists(fileOf(day));
            } catch (IOException e) {
                LOG.log(System.Logger.Level.WARNING, "audit non purgé : " + day + " — " + e.getMessage());
            }
        }
    }

    private Path fileOf(LocalDate day) {
        return directory.resolve(day + ".xml");
    }
}
