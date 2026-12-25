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
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * La configuration d'une application, section par section, en XML et révisionnée.
 *
 * <h2>Disposition</h2>
 * <pre>
 * &lt;root&gt;/&lt;section&gt;/active.xml      la valeur en service
 * &lt;root&gt;/&lt;section&gt;/pending.xml     la valeur qui attend le prochain démarrage
 * &lt;root&gt;/&lt;section&gt;/manifest.xml    les révisions : numéro, instant, auteur, mode, état, empreinte
 * &lt;root&gt;/&lt;section&gt;/history/rNNNN.xml le contenu de chaque révision, actif ou non
 * </pre>
 *
 * <h2>Réversible</h2>
 * Toute écriture crée une révision et en conserve le contenu ; un retour en arrière est une
 * révision de plus, jamais une réécriture de l'historique. Seule la rétention efface — les plus
 * anciennes révisions qui ne sont ni actives ni en attente.
 *
 * <h2>Ordre des écritures</h2>
 * Historique, puis fichier actif ou en attente, puis manifeste : chaque fichier est écrit
 * atomiquement, et une panne entre deux laisse au pire un fichier dont le manifeste ne connaît pas
 * l'empreinte — ce que {@link #adoptExternalChanges} reconnaît au démarrage suivant, comme une
 * modification faite à la main.
 *
 * <h2>Verrous</h2>
 * Un verrou par répertoire de section, partagé par toutes les instances du processus. Deux
 * processus sur la même racine ne sont pas protégés l'un de l'autre : une racine appartient à une
 * application.
 */
public final class ConfigStore {

    public static final String ACTOR_SYSTEM = "system";
    public static final String ACTOR_BOOT = "boot";
    public static final String ACTOR_FILE = "file";
    public static final int DEFAULT_RETENTION = 50;

    static final String ACTIVE_FILE = "active.xml";
    static final String PENDING_FILE = "pending.xml";
    static final String MANIFEST_FILE = "manifest.xml";
    static final String HISTORY_DIR = "history";

    private static final System.Logger LOG = System.getLogger(ConfigStore.class.getName());
    private static final Pattern HISTORY_FILE = Pattern.compile("r(\\d+)\\.xml");
    private static final ConcurrentHashMap<Path, ReentrantLock> LOCKS = new ConcurrentHashMap<>();

    private final Path root;
    private final ProjectFiles files;
    private final int retention;
    private final AuditTrail audit;
    private final Map<String, ConfigSection<?>> sections = new LinkedHashMap<>();
    private final ConcurrentHashMap<String, Object> cache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, List<Consumer<Object>>> listeners = new ConcurrentHashMap<>();
    private volatile BootReport lastBootReport;

    /**
     * @param root      répertoire racine des sections
     * @param retention nombre de révisions gardées par section, actives et en attente comprises
     * @param audit     journal des écritures ; {@code null} pour n'en tenir aucun
     */
    public ConfigStore(Path root, int retention, AuditTrail audit) {
        this.root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
        this.files = ProjectFiles.at(this.root);
        this.retention = Math.max(2, retention);
        this.audit = audit;
    }

    public Path root() {
        return root;
    }

    /** Le journal d'audit, ou {@code null}. */
    public AuditTrail audit() {
        return audit;
    }

    // ------------------------------------------------------------------ sections

    public <T extends Serializable> ConfigSection<T> register(ConfigSection<T> section) {
        synchronized (sections) {
            final ConfigSection<?> existing = sections.get(section.id());
            if (existing != null && !existing.type().equals(section.type())) {
                throw new IllegalStateException("section déjà déclarée avec un autre type : " + section.id());
            }
            sections.put(section.id(), section);
        }
        return section;
    }

    public List<ConfigSection<?>> sections() {
        synchronized (sections) {
            return List.copyOf(sections.values());
        }
    }

    public Optional<ConfigSection<?>> section(String id) {
        synchronized (sections) {
            return Optional.ofNullable(sections.get(id));
        }
    }

    // ------------------------------------------------------------------ lecture

    /**
     * La valeur en service : le fichier actif, ou les valeurs par défaut s'il n'existe pas ou ne se
     * lit pas. Un fichier illisible n'est jamais remplacé — seulement ignoré, et signalé par
     * {@link #state}.
     */
    public <T extends Serializable> T active(ConfigSection<T> section) {
        final Object cached = cache.get(section.id());
        if (section.type().isInstance(cached)) return section.type().cast(cached);

        return locked(section, () -> {
            final Object again = cache.get(section.id());
            if (section.type().isInstance(again)) return section.type().cast(again);

            T value = fromXmlQuietly(section, activeFile(section).text());
            if (value == null) value = section.defaults().get();
            if (value != null) cache.put(section.id(), value);
            return value;
        });
    }

    public boolean hasActive(ConfigSection<?> section) {
        return activeFile(section).exists();
    }

    public <T extends Serializable> Optional<T> pending(ConfigSection<T> section) {
        return Optional.ofNullable(fromXmlQuietly(section, readRaw(pendingFile(section))));
    }

    public boolean hasPending(ConfigSection<?> section) {
        return pendingFile(section).exists();
    }

    public boolean hasAnyPending() {
        return sections().stream().anyMatch(this::hasPending);
    }

    public String activeXml(ConfigSection<?> section) {
        return readRaw(activeFile(section));
    }

    public String pendingXml(ConfigSection<?> section) {
        return readRaw(pendingFile(section));
    }

    public Optional<String> revisionXml(ConfigSection<?> section, int rev) {
        return Optional.ofNullable(readRaw(historyFile(section, rev)));
    }

    public <T extends Serializable> Optional<T> revisionValue(ConfigSection<T> section, int rev) {
        return revisionXml(section, rev).map(xml -> fromXmlQuietly(section, xml));
    }

    /** Les révisions, de la plus récente à la plus ancienne. */
    public List<Revision> history(ConfigSection<?> section) {
        return locked(section, () -> {
            final List<Revision> revisions = new ArrayList<>(loadManifest(section).getRevisions());
            java.util.Collections.reverse(revisions);
            return List.copyOf(revisions);
        });
    }

    public SectionState state(ConfigSection<?> section) {
        return locked(section, () -> {
            final RevisionManifest manifest = loadManifest(section);
            final String activeXml = activeFile(section).text();
            final Revision active = manifest.withStatus(RevisionStatus.ACTIVE).orElse(null);
            final boolean readable = activeXml == null || fromXmlQuietly(section, activeXml) != null;
            final boolean intact = activeXml == null
                    ? active == null
                    : active != null && active.sha256().equals(StoredText.sha256(activeXml));
            return new SectionState(section.id(), section.mode(),
                    activeXml != null, pendingFile(section).exists(), readable, intact,
                    active,
                    manifest.withStatus(RevisionStatus.PENDING).orElse(null),
                    manifest.withStatus(RevisionStatus.FAILED).orElse(null));
        });
    }

    /** Oublie la valeur gardée en mémoire : la prochaine lecture repart du fichier. */
    public void reload(ConfigSection<?> section) {
        cache.remove(section.id());
    }

    public String toXml(Serializable value) {
        return ObjectText.of(value, FileFormat.XML);
    }

    /** La valeur d'un XML pour cette section, ou {@code null} s'il ne se lit pas. */
    public <T extends Serializable> T fromXml(ConfigSection<T> section, String xml) {
        return fromXmlQuietly(section, xml);
    }

    public BootReport lastBootReport() {
        return lastBootReport;
    }

    void recordBootReport(BootReport report) {
        this.lastBootReport = report;
    }

    // ------------------------------------------------------------------ écriture

    /** Selon le mode : {@link ApplyMode#RESTART} dépose, les autres activent. */
    public <T extends Serializable> Revision write(ConfigSection<T> section, T value, ApplyMode mode,
                                                   String actor, String comment) {
        return mode == ApplyMode.RESTART
                ? stage(section, value, actor, comment)
                : activate(section, value, mode, actor, comment);
    }

    /**
     * Dépose une valeur pour le prochain démarrage. Un dépôt précédent non promu est écarté.
     */
    public <T extends Serializable> Revision stage(ConfigSection<T> section, T value, String actor, String comment) {
        final Prepared<T> prepared = prepare(section, value);

        final Revision revision = changing(section, () -> {
            final RevisionManifest manifest = loadManifest(section);
            manifest.transition(RevisionStatus.PENDING, RevisionStatus.DISCARDED);
            final Revision created = new Revision(manifest.nextRev(), System.currentTimeMillis(), actor,
                    ApplyMode.RESTART, RevisionStatus.PENDING, StoredText.sha256(prepared.xml()), comment);
            historyFile(section, created.rev()).write(prepared.xml());
            pendingFile(section).write(prepared.xml());
            manifest.add(created);
            prune(section, manifest);
            saveManifest(section, manifest);
            return created;
        });
        audit(actor, "config.stage", section.id(), describe(revision));
        return revision;
    }

    /**
     * Rend une valeur active sur-le-champ. Un dépôt en attente n'est pas touché : il sera promu au
     * prochain démarrage, par-dessus.
     */
    public <T extends Serializable> Revision activate(ConfigSection<T> section, T value, ApplyMode mode,
                                                      String actor, String comment) {
        if (mode == ApplyMode.RESTART) return stage(section, value, actor, comment);
        final Prepared<T> prepared = prepare(section, value);

        final Revision revision = changing(section, () -> {
            final RevisionManifest manifest = loadManifest(section);
            manifest.transition(RevisionStatus.ACTIVE, RevisionStatus.ARCHIVED);
            final Revision created = new Revision(manifest.nextRev(), System.currentTimeMillis(), actor,
                    mode, RevisionStatus.ACTIVE, StoredText.sha256(prepared.xml()), comment);
            historyFile(section, created.rev()).write(prepared.xml());
            activeFile(section).write(prepared.xml());
            manifest.add(created);
            prune(section, manifest);
            saveManifest(section, manifest);
            cache.put(section.id(), prepared.value());
            return created;
        });
        audit(actor, "config.activate", section.id(), describe(revision));
        notifyListeners(section, prepared.value());
        return revision;
    }

    /**
     * Fait de la valeur en attente la valeur active. Une valeur illisible ou invalide est refusée :
     * la révision passe {@link RevisionStatus#FAILED}, le fichier en attente est retiré — son contenu
     * reste dans l'historique — et l'actif ne bouge pas.
     */
    public <T extends Serializable> PromotionResult promote(ConfigSection<T> section, String actor) {
        final List<T> promoted = new ArrayList<>(1);

        if (!Files.isDirectory(sectionDir(section))) return PromotionResult.none(section.id());
        final PromotionResult result = changing(section, () -> {
            final String xml = pendingFile(section).text();
            if (xml == null) return PromotionResult.none(section.id());

            final RevisionManifest manifest = loadManifest(section);
            final String sha = StoredText.sha256(xml);
            final Optional<Revision> listed = manifest.withStatus(RevisionStatus.PENDING)
                    .filter(revision -> revision.sha256().equals(sha));
            if (listed.isEmpty()) manifest.transition(RevisionStatus.PENDING, RevisionStatus.DISCARDED);
            final Revision pendingRevision = listed.isPresent()
                    ? listed.get()
                    : adopt(section, manifest, xml, RevisionStatus.PENDING, ApplyMode.RESTART);

            final T value = fromXmlQuietly(section, xml);
            final String error = value == null ? "XML illisible" : section.validate(value);
            if (error != null) {
                manifest.replace(pendingRevision.withStatus(RevisionStatus.FAILED,
                        join(pendingRevision.comment(), error)));
                pendingFile(section).delete();
                saveManifest(section, manifest);
                return PromotionResult.failed(section.id(), pendingRevision.rev(), error);
            }

            manifest.transition(RevisionStatus.ACTIVE, RevisionStatus.ARCHIVED);
            manifest.replace(pendingRevision.withStatus(RevisionStatus.ACTIVE));
            activeFile(section).write(xml);
            pendingFile(section).delete();
            prune(section, manifest);
            saveManifest(section, manifest);
            cache.put(section.id(), value);
            promoted.add(value);
            return PromotionResult.promoted(section.id(), pendingRevision.rev());
        });

        switch (result.outcome()) {
            case PROMOTED -> audit(actor, "config.promote", section.id(), "r" + result.rev());
            case FAILED -> audit(actor, "config.promote.failed", section.id(), "r" + result.rev() + " : " + result.error());
            case NONE -> {
            }
        }
        if (!promoted.isEmpty()) notifyListeners(section, promoted.getFirst());
        return result;
    }

    /** Retire la valeur en attente. @return vrai si quelque chose attendait */
    public boolean discard(ConfigSection<?> section, String actor) {
        if (!Files.isDirectory(sectionDir(section))) return false;
        final boolean removed = changing(section, () -> {
            final boolean existed = pendingFile(section).delete();
            final RevisionManifest manifest = loadManifest(section);
            final boolean listed = manifest.withStatus(RevisionStatus.PENDING).isPresent();
            if (listed) {
                manifest.transition(RevisionStatus.PENDING, RevisionStatus.DISCARDED);
                saveManifest(section, manifest);
            }
            return existed || listed;
        });
        if (removed) audit(actor, "config.discard", section.id(), "");
        return removed;
    }

    /**
     * Réécrit le contenu d'une révision passée, comme une révision nouvelle.
     *
     * @param mode {@link ApplyMode#RESTART} pour le déposer, les autres pour l'activer
     */
    public <T extends Serializable> Revision rollback(ConfigSection<T> section, int rev, ApplyMode mode, String actor) {
        final T value = revisionValue(section, rev).orElseThrow(() ->
                new ConfigStoreException("révision introuvable ou illisible : " + section.id() + " r" + rev));
        return write(section, value, mode, actor, "retour à r" + rev);
    }

    /**
     * Reconnaît les fichiers modifiés hors du socle — à la main, ou par une écriture interrompue — et
     * en fait des révisions, auteur {@value #ACTOR_FILE}. Appelé au démarrage, avant la promotion.
     *
     * @return les révisions créées
     */
    public List<Revision> adoptExternalChanges(ConfigSection<?> section) {
        if (!Files.isDirectory(sectionDir(section))) return List.of();
        final List<Revision> adopted = changing(section, () -> {
            final RevisionManifest manifest = loadManifest(section);
            final List<Revision> created = new ArrayList<>(2);
            boolean changed = false;

            final String activeXml = activeFile(section).text();
            final Optional<Revision> active = manifest.withStatus(RevisionStatus.ACTIVE);
            if (activeXml != null && active.map(r -> !r.sha256().equals(StoredText.sha256(activeXml))).orElse(true)) {
                manifest.transition(RevisionStatus.ACTIVE, RevisionStatus.ARCHIVED);
                created.add(adopt(section, manifest, activeXml, RevisionStatus.ACTIVE, ApplyMode.HOT));
                changed = true;
            } else if (activeXml == null && active.isPresent()) {
                manifest.transition(RevisionStatus.ACTIVE, RevisionStatus.ARCHIVED);
                changed = true;
            }

            final String pendingXml = pendingFile(section).text();
            final Optional<Revision> pending = manifest.withStatus(RevisionStatus.PENDING);
            if (pendingXml != null && pending.map(r -> !r.sha256().equals(StoredText.sha256(pendingXml))).orElse(true)) {
                manifest.transition(RevisionStatus.PENDING, RevisionStatus.DISCARDED);
                created.add(adopt(section, manifest, pendingXml, RevisionStatus.PENDING, ApplyMode.RESTART));
                changed = true;
            } else if (pendingXml == null && pending.isPresent()) {
                manifest.transition(RevisionStatus.PENDING, RevisionStatus.DISCARDED);
                changed = true;
            }

            if (changed) {
                prune(section, manifest);
                saveManifest(section, manifest);
                cache.remove(section.id());
            }
            return created;
        });
        for (Revision revision : adopted) {
            audit(ACTOR_FILE, "config.adopt", section.id(), describe(revision));
        }
        return adopted;
    }

    @SuppressWarnings("unchecked")
    public <T extends Serializable> void onActivate(ConfigSection<T> section, Consumer<? super T> listener) {
        listeners.computeIfAbsent(section.id(), id -> new CopyOnWriteArrayList<>())
                .add(value -> listener.accept((T) value));
    }

    // ------------------------------------------------------------------ interne

    private record Prepared<T>(String xml, T value) {
    }

    /**
     * Valide, sérialise, puis relit : ce qui est gardé en mémoire est ce qui est sur le disque, et
     * une valeur que globalModel ne sait pas relire est refusée avant d'être écrite.
     */
    private <T extends Serializable> Prepared<T> prepare(ConfigSection<T> section, T value) {
        final String error = section.validate(value);
        if (error != null) throw new ConfigStoreException("section " + section.id() + " : " + error);

        final String xml;
        try {
            xml = ObjectText.of(value, FileFormat.XML);
        } catch (RuntimeException e) {
            throw new ConfigStoreException("section " + section.id() + " : sérialisation impossible", e);
        }
        final T reread = fromXmlQuietly(section, xml);
        if (reread == null) throw new ConfigStoreException("section " + section.id() + " : XML non relisible");
        return new Prepared<>(xml, reread);
    }

    private Revision adopt(ConfigSection<?> section, RevisionManifest manifest, String xml,
                           RevisionStatus status, ApplyMode mode) {
        final Revision created = new Revision(manifest.nextRev(), System.currentTimeMillis(), ACTOR_FILE,
                mode, status, StoredText.sha256(xml), "modification externe du fichier");
        historyFile(section, created.rev()).write(xml);
        manifest.add(created);
        return created;
    }

    private void prune(ConfigSection<?> section, RevisionManifest manifest) throws IOException {
        final List<Revision> removable = manifest.getRevisions().stream()
                .filter(r -> r.status() != RevisionStatus.ACTIVE && r.status() != RevisionStatus.PENDING)
                .toList();
        final int excess = manifest.getRevisions().size() - retention;
        for (int index = 0; index < excess && index < removable.size(); index++) {
            final int rev = removable.get(index).rev();
            historyFile(section, rev).delete();
            manifest.remove(rev);
        }
    }

    private RevisionManifest loadManifest(ConfigSection<?> section) throws IOException {
        final StoredFile file = manifestFile(section);
        final String xml = file.text();
        RevisionManifest manifest = null;
        if (xml != null) {
            try {
                manifest = ObjectText.read(xml, FileFormat.XML, RevisionManifest.class);
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.WARNING, "manifeste illisible : " + file + " — " + e.getMessage());
            }
            if (manifest == null) {
                // mis de côté, jamais écrasé : il reste la seule trace des auteurs et des instants
                Files.copy(file.path(), file.path().resolveSibling(MANIFEST_FILE + ".corrupt-" + System.currentTimeMillis()),
                        StandardCopyOption.REPLACE_EXISTING);
            }
        }
        // un manifeste perdu repart après la plus haute révision de l'historique, qu'il n'écrase pas
        return manifest != null ? manifest : new RevisionManifest(section.id(), highestHistoryRev(section));
    }

    private void saveManifest(ConfigSection<?> section, RevisionManifest manifest) {
        manifestFile(section).write(ObjectText.of(manifest, FileFormat.XML));
    }

    private int highestHistoryRev(ConfigSection<?> section) throws IOException {
        final Path directory = sectionDir(section).resolve(HISTORY_DIR);
        if (!Files.isDirectory(directory)) return 0;
        try (var files = Files.list(directory)) {
            return files.map(path -> HISTORY_FILE.matcher(path.getFileName().toString()))
                    .filter(Matcher::matches)
                    .mapToInt(matcher -> Integer.parseInt(matcher.group(1)))
                    .max().orElse(0);
        }
    }

    private <T extends Serializable> T fromXmlQuietly(ConfigSection<T> section, String xml) {
        try {
            return xml == null ? null : ObjectText.read(xml, FileFormat.XML, section.type());
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "section " + section.id() + " illisible : " + e.getMessage());
            return null;
        }
    }

    private String readRaw(StoredFile file) {
        try {
            return file.text();
        } catch (ProjectFilesException e) {
            throw new ConfigStoreException("lecture impossible : " + file, e);
        }
    }

    private void notifyListeners(ConfigSection<?> section, Object value) {
        for (Consumer<Object> listener : listeners.getOrDefault(section.id(), List.of())) {
            try {
                listener.accept(value);
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.WARNING, "écouteur de la section " + section.id() + " en échec", e);
            }
        }
    }

    private void audit(String actor, String action, String target, String details) {
        if (audit != null) audit.record(actor, action, target, details);
    }

    private static String describe(Revision revision) {
        return "r" + revision.rev() + " " + revision.applyMode()
                + (revision.comment().isBlank() ? "" : " — " + revision.comment());
    }

    private static String join(String comment, String error) {
        return comment == null || comment.isBlank() ? error : comment + " — " + error;
    }

    @FunctionalInterface
    private interface IoAction<R> {
        R run() throws IOException;
    }

    private <R> R locked(ConfigSection<?> section, IoAction<R> action) {
        final ReentrantLock lock = LOCKS.computeIfAbsent(sectionDir(section), path -> new ReentrantLock(true));
        lock.lock();
        try {
            return action.run();
        } catch (IOException | UncheckedIOException | ProjectFilesException e) {
            throw new ConfigStoreException("section " + section.id() + " : " + e.getMessage(), e);
        } finally {
            lock.unlock();
        }
    }

    /** Seul sur la section, autres programmes compris : le manifeste est lu, changé et réécrit sans que rien ne s'intercale. */
    private <R> R changing(ConfigSection<?> section, IoAction<R> action) {
        return locked(section, () -> manifestFile(section).alone(() -> {
            try {
                return action.run();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }));
    }

    Path sectionDir(ConfigSection<?> section) {
        return root.resolve(section.id());
    }

    private StoredFile activeFile(ConfigSection<?> section) {
        return files.file(Folder.of(section.id()), ACTIVE_FILE);
    }

    private StoredFile pendingFile(ConfigSection<?> section) {
        return files.file(Folder.of(section.id()), PENDING_FILE);
    }

    private StoredFile manifestFile(ConfigSection<?> section) {
        return files.file(Folder.of(section.id()), MANIFEST_FILE);
    }

    private StoredFile historyFile(ConfigSection<?> section, int rev) {
        return files.file(Folder.of(section.id()).sub(HISTORY_DIR), String.format("r%04d.xml", rev));
    }
}
