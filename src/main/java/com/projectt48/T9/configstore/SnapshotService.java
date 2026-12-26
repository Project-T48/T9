/*
 *
 */
package com.projectt48.T9.configstore;

import com.projectt48.T9.projectfiles.FileFormat;
import com.projectt48.T9.projectfiles.Folder;
import com.projectt48.T9.projectfiles.ObjectText;
import com.projectt48.T9.projectfiles.ProjectFiles;
import com.projectt48.T9.projectfiles.ProjectFilesException;
import com.projectt48.T9.projectfiles.StoredFile;

import java.io.IOException;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Export et import de toute la configuration, avec aperçu avant restauration.
 *
 * <p>Restaurer n'écrase rien : chaque section modifiée reçoit une révision nouvelle, appliquée selon
 * le mode de sa section — une section {@link ApplyMode#RESTART} est déposée, pas activée. Et l'état
 * courant est exporté juste avant, si bien qu'une restauration se défait par la restauration de
 * l'instantané qu'elle a laissé.
 */
public final class SnapshotService {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final ConfigStore store;
    private final String application;
    private final Path directory;

    public SnapshotService(ConfigStore store, String application, Path directory) {
        this.store = Objects.requireNonNull(store, "store");
        this.application = Objects.requireNonNull(application, "application");
        this.directory = directory.toAbsolutePath().normalize();
    }

    public Path directory() {
        return directory;
    }

    public Snapshot capture(String actor) {
        final Snapshot snapshot = new Snapshot(application, System.currentTimeMillis(), actor);
        for (ConfigSection<?> section : store.sections()) {
            if (!store.hasActive(section)) continue;
            final Revision active = store.state(section).active();
            snapshot.add(new Snapshot.SnapshotSection(section.id(), active == null ? 0 : active.rev(),
                    store.toXml(store.active(section))));
        }
        return snapshot;
    }

    public String exportXml(String actor) {
        final Snapshot snapshot = capture(actor);
        audit(actor, "snapshot.export", snapshot.getSections().size() + " section(s)");
        return ObjectText.of(snapshot, FileFormat.XML);
    }

    /**
     * Écrit un instantané dans le répertoire des instantanés.
     *
     * @param label suffixe du nom de fichier, réduit à {@code [A-Za-z0-9_-]} ; {@code null} pour aucun
     */
    public Path exportToFile(String actor, String label) {
        return write(label, exportXml(actor));
    }

    /** Un nom libre : deux instantanés de la même seconde ne s'écrasent pas. */
    private synchronized Path write(String label, String xml) {
        final String suffix = label == null ? "" : "-" + label.replaceAll("[^A-Za-z0-9_-]", "");
        LocalDateTime at = LocalDateTime.now();
        StoredFile file;
        do {
            file = ProjectFiles.at(directory).file(Folder.ROOT, "snapshot-" + at.format(STAMP) + suffix + ".xml");
            at = at.plusSeconds(1);
        } while (file.exists());
        try {
            file.write(xml);
            return file.path();
        } catch (ProjectFilesException e) {
            throw new ConfigStoreException("instantané non écrit : " + file, e);
        }
    }

    /** Les instantanés enregistrés, du plus récent au plus ancien. */
    public List<Path> list() {
        if (!Files.isDirectory(directory)) return List.of();
        try (var files = Files.list(directory)) {
            return files.filter(path -> path.getFileName().toString().matches("snapshot-.*\\.xml"))
                    .sorted(Comparator.comparing((Path path) -> path.getFileName().toString()).reversed())
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** Le contenu d'un instantané enregistré ; refuse tout chemin hors du répertoire des instantanés. */
    public String read(Path file) {
        try {
            final String xml = StoredFile.at(inside(file)).text();
            if (xml == null) throw new ConfigStoreException("instantané introuvable : " + file.getFileName());
            return xml;
        } catch (ProjectFilesException e) {
            throw new ConfigStoreException("instantané illisible : " + file.getFileName(), e);
        }
    }

    /** Le contenu d'un instantané, à remettre à la personne qui le télécharge. */
    public String download(Path file, String actor) {
        final String xml = read(file);
        audit(actor, "snapshot.download", file.getFileName().toString());
        return xml;
    }

    /**
     * Range un instantané reçu avec les autres, sans rien restaurer.
     *
     * @throws ConfigStoreException s'il est illisible, ou s'il vient d'une autre application
     */
    public Path importXml(String xml, String actor) {
        parse(xml);
        final Path file = write("import", xml);
        audit(actor, "snapshot.import", file.getFileName().toString());
        return file;
    }

    /** Refuse tout chemin hors du répertoire des instantanés. */
    public void delete(Path file, String actor) {
        try {
            if (!StoredFile.at(inside(file)).delete()) throw new ConfigStoreException("instantané introuvable : " + file.getFileName());
        } catch (ProjectFilesException e) {
            throw new ConfigStoreException("instantané non supprimé : " + file.getFileName(), e);
        }
        audit(actor, "snapshot.delete", file.getFileName().toString());
    }

    private Path inside(Path file) {
        final Path normalized = directory.resolve(file.getFileName().toString()).normalize();
        if (!normalized.getParent().equals(directory)) throw new ConfigStoreException("instantané hors répertoire : " + file);
        return normalized;
    }

    public Snapshot parse(String xml) {
        final Snapshot snapshot;
        try {
            snapshot = ObjectText.read(xml, FileFormat.XML, Snapshot.class);
        } catch (RuntimeException e) {
            throw new ConfigStoreException("instantané illisible", e);
        }
        if (snapshot == null) throw new ConfigStoreException("instantané illisible");
        if (!application.equals(snapshot.getApplication())) {
            throw new ConfigStoreException("instantané de « " + snapshot.getApplication()
                    + " », attendu « " + application + " »");
        }
        return snapshot;
    }

    /** Ce que ferait la restauration, sans rien écrire. */
    public List<SectionDiff> preview(String xml) {
        final List<SectionDiff> diffs = new ArrayList<>();
        for (Snapshot.SnapshotSection incoming : parse(xml).getSections()) {
            diffs.add(store.section(incoming.id())
                    .map(section -> diff(section, incoming.xml()))
                    .orElseGet(() -> new SectionDiff(incoming.id(), SectionDiff.Kind.UNKNOWN, null, null, null,
                            "section inconnue")));
        }
        return diffs;
    }

    /**
     * Restaure les sections qui diffèrent, après avoir exporté l'état courant.
     *
     * @return le détail par section ; les sections {@link ApplyMode#REDEPLOY} appliquées demandent à
     * l'application de se redéployer
     */
    public List<SectionDiff> restore(String xml, String actor) {
        final Snapshot snapshot = parse(xml);
        final List<SectionDiff> diffs = preview(xml);
        if (diffs.stream().noneMatch(SectionDiff::applicable)) return diffs;

        final Path backup = exportToFile(actor, "before-restore");
        for (SectionDiff diff : diffs) {
            if (!diff.applicable()) continue;
            final Snapshot.SnapshotSection incoming = snapshot.getSections().stream()
                    .filter(section -> section.id().equals(diff.id())).findFirst().orElseThrow();
            apply(store.section(diff.id()).orElseThrow(), incoming.xml(), actor);
        }
        audit(actor, "snapshot.restore", diffs.stream().filter(SectionDiff::applicable).count()
                + " section(s) ; état précédent : " + backup.getFileName());
        return diffs;
    }

    private <T extends Serializable> SectionDiff diff(ConfigSection<T> section, String raw) {
        final T incoming = store.fromXml(section, raw);
        if (incoming == null) {
            return new SectionDiff(section.id(), SectionDiff.Kind.INVALID, section.mode(), null, null, "XML illisible");
        }
        final String current = store.hasActive(section) ? store.toXml(store.active(section)) : null;
        final String normalized = store.toXml(incoming);
        final String error = section.validate(incoming);
        if (error != null) {
            return new SectionDiff(section.id(), SectionDiff.Kind.INVALID, section.mode(), current, normalized, error);
        }
        final SectionDiff.Kind kind = current == null
                ? SectionDiff.Kind.ADDED
                : current.equals(normalized) ? SectionDiff.Kind.UNCHANGED : SectionDiff.Kind.CHANGED;
        return new SectionDiff(section.id(), kind, section.mode(), current, normalized, "");
    }

    private <T extends Serializable> void apply(ConfigSection<T> section, String raw, String actor) {
        store.write(section, store.fromXml(section, raw), section.mode(), actor, "restauration d'instantané");
    }

    private void audit(String actor, String action, String details) {
        if (store.audit() != null) store.audit().record(actor, action, application, details);
    }
}
