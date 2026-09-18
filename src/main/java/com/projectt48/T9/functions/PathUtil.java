package com.projectt48.T9.functions;

import com.projectt48.T9.enums.CommonDir;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/**
 * Où T9 range ses données.
 *
 * <h2>Sa propre racine</h2>
 * T9 écrivait sous la racine de T10 ({@code T10_DATA_DIR}, {@code %ProgramData%\T10}), dans des
 * répertoires dont certains portent le même nom que ceux de T10 ({@code DB}) : deux applications mêlées
 * dans les mêmes dossiers, qu'on ne peut ni sauvegarder, ni protéger, ni supprimer l'une sans l'autre.
 * T9 a désormais la sienne : propriété {@code T9.data.dir}, variable {@code T9_DATA_DIR}, sinon
 * {@code %ProgramData%\T9} ou {@code /var/lib/t9}.
 *
 * <h2>Reprise des installations existantes</h2>
 * {@link #migrateFromT10Root()} déplace une fois ce qui appartient à T9 — et seulement cela : des
 * fichiers et répertoires nommés, jamais un répertoire commun. Rien n'est écrasé : une entrée déjà
 * présente dans la nouvelle racine est laissée telle quelle des deux côtés.
 */
public final class PathUtil {

    private static final System.Logger LOG = System.getLogger(PathUtil.class.getName());

    private static final String PROPERTY_DATA_DIR = "T9.data.dir";
    private static final String ENV_DATA_DIR = "T9_DATA_DIR";
    private static final String LEGACY_ENV_DATA_DIR = "T10_DATA_DIR";
    private static final String MOVED_SUFFIX = ".moved-to-T9";

    /** Ce qui, sous la racine de T10, appartient à T9 : chemins relatifs, fichiers ou répertoires. */
    private static final List<String> OWNED_ENTRIES = List.of(
            CommonDir.configurationDb.getValue() + "/" + CommonDir.T9global.getValue() + ".json",
            CommonDir.userDbConf.getValue() + "/" + CommonDir.T9global.getValue() + ".mv.db",
            CommonDir.userDbConf.getValue() + "/" + CommonDir.T9global.getValue() + ".trace.db",
            CommonDir.resourceDir.getValue() + "/" + CommonDir.internalConf.getValue() + ".json",
            CommonDir.resourceDir.getValue() + "/" + CommonDir.internalConf.getValue() + ".json.migrated",
            CommonDir.configStore.getValue(),
            CommonDir.auditLog.getValue(),
            CommonDir.snapshots.getValue(),
            CommonDir.serviceDir.getValue());

    /** Le propriétaire lit et écrit — et traverse, s'il s'agit d'un répertoire ; personne d'autre n'a rien. */
    private static final EnumSet<PosixFilePermission> OWNER_ONLY_FILE =
            EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
    private static final EnumSet<PosixFilePermission> OWNER_ONLY_DIRECTORY =
            EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE);

    private PathUtil() {
    }

    /** La racine des données de T9 : propriété système, variable d'environnement, puis l'emplacement du système. */
    public static Path appRoot() {
        final String property = System.getProperty(PROPERTY_DATA_DIR);
        if (property != null && !property.isBlank()) return Path.of(property);
        final String environment = System.getenv(ENV_DATA_DIR);
        if (environment != null && !environment.isBlank()) return Path.of(environment);
        return systemRoot("T9", "/var/lib/t9");
    }

    public static String getPath(CommonDir pathEnum, @Nullable String nameFile) {
        if (nameFile == null) nameFile = "";
        return appRoot().resolve(pathEnum.getValue()).resolve(nameFile).toAbsolutePath().normalize().toString();
    }

    /** Déplace les données de T9 laissées sous la racine de T10. @return les entrées reprises */
    public static List<String> migrateFromT10Root() {
        return migrate(legacyT10Root(), appRoot());
    }

    static List<String> migrate(Path legacyRoot, Path newRoot) {
        final List<String> moved = new ArrayList<>();
        final Path from = legacyRoot.toAbsolutePath().normalize();
        final Path to = newRoot.toAbsolutePath().normalize();
        if (from.equals(to) || !Files.isDirectory(from)) return moved;

        for (String entry : OWNED_ENTRIES) {
            final Path source = from.resolve(entry);
            final Path target = to.resolve(entry);
            if (!Files.exists(source) || Files.exists(target)) continue;
            try {
                createDirectories(target.getParent());
                moveOrCopy(source, target);
                restrictToOwner(target);
                moved.add(entry);
            } catch (IOException e) {
                LOG.log(System.Logger.Level.WARNING, "reprise de " + source + " impossible : " + e.getMessage());
            }
        }
        return moved;
    }

    /**
     * Crée un répertoire et ceux qui lui manquent, chacun restreint à son propriétaire.
     */
    public static Path createDirectories(Path directory) throws IOException {
        final List<Path> created = new ArrayList<>();
        for (Path current = directory.toAbsolutePath().normalize(); current != null && !Files.exists(current); current = current.getParent()) {
            created.add(current);
        }
        Files.createDirectories(directory);
        for (Path path : created) restrictToOwner(path);
        return directory;
    }

    /**
     * Retire à un fichier ou à un répertoire tout accès autre que celui de son propriétaire.
     *
     * <p>{@code %ProgramData%} accorde par défaut la lecture à tous les comptes de la machine : le
     * fichier des identifiants de la base y était lisible par n'importe quel compte local. Au mieux
     * possible, jamais fatal : un système de fichiers sans modes POSIX ni ACL rend l'opération
     * impossible, et renoncer à écrire serait pire.
     */
    public static void restrictToOwner(Path path) {
        if (path == null || !Files.exists(path)) return;
        try {
            final PosixFileAttributeView posix = Files.getFileAttributeView(path, PosixFileAttributeView.class);
            if (posix != null) {
                posix.setPermissions(Files.isDirectory(path) ? OWNER_ONLY_DIRECTORY : OWNER_ONLY_FILE);
                return;
            }
            final AclFileAttributeView acl = Files.getFileAttributeView(path, AclFileAttributeView.class);
            if (acl == null) return;
            acl.setAcl(List.of(AclEntry.newBuilder()
                    .setType(AclEntryType.ALLOW)
                    .setPrincipal(Files.getOwner(path))
                    .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                    .build()));
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            LOG.log(System.Logger.Level.WARNING, "permissions restrictives non appliquées sur " + path + " : " + e.getMessage());
        }
    }

    static Path legacyT10Root() {
        final String environment = System.getenv(LEGACY_ENV_DATA_DIR);
        if (environment != null && !environment.isBlank()) return Path.of(environment);
        return systemRoot("T10", "/var/lib/t10");
    }

    private static Path systemRoot(String windowsFolder, String linuxRoot) {
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            final String programData = System.getenv("ProgramData");
            return programData == null || programData.isBlank()
                    ? Path.of(System.getProperty("user.home"), "." + windowsFolder)
                    : Path.of(programData, windowsFolder);
        }
        return Path.of(linuxRoot);
    }

    /** Un renommage sur le même volume ; sinon une copie, et la source mise de côté sans être supprimée. */
    private static void moveOrCopy(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException notSameVolume) {
            copyTree(source, target);
            Files.move(source, source.resolveSibling(source.getFileName() + MOVED_SUFFIX), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void copyTree(Path source, Path target) throws IOException {
        try (var entries = Files.walk(source)) {
            for (Path entry : entries.sorted(Comparator.naturalOrder()).toList()) {
                final Path destination = target.resolve(source.relativize(entry).toString());
                if (Files.isDirectory(entry)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(entry, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
}
