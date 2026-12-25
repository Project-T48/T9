/*
 *
 */
package com.projectt48.T9.configstore;

import com.projectt48.globalModel.api.GlobalModel;
import com.projectt48.globalModel.enums.ExportFormat;
import com.projectt48.globalModel.models.ParameterExport;
import com.projectt48.globalModel.models.ParameterImport;

import java.io.IOException;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;

/**
 * Lecture et écriture des fichiers du socle : XML par globalModel, écriture atomique, permissions
 * restreintes au propriétaire.
 *
 * <p>Le socle ne dépend que du JDK et de globalModel — ni du journal de l'application ni de ses
 * utilitaires de chemin — pour pouvoir être éprouvé hors serveur et repris tel quel d'une
 * application à l'autre.
 */
final class XmlFileIo {

    private static final System.Logger LOG = System.getLogger(XmlFileIo.class.getName());

    private XmlFileIo() {
    }

    static String toXml(Serializable value) {
        return GlobalModel.exportModel(ParameterExport.builder(value)
                .format(ExportFormat.XML)
                .includeXmlDeclaration(true)
                .build());
    }

    static <T> T fromXml(String xml, Class<T> type) {
        if (xml == null || xml.isBlank()) return null;
        final Object model = GlobalModel.importData(ParameterImport.builder(xml, type).build());
        return type.isInstance(model) ? type.cast(model) : null;
    }

    /** Le contenu du fichier, ou {@code null} s'il n'existe pas. */
    static String read(Path file) throws IOException {
        return Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
    }

    /**
     * Écrit par un fichier temporaire du même répertoire, déplacé sur la cible : le contenu précédent
     * survit à une panne en cours d'écriture.
     */
    static void write(Path file, String content) throws IOException {
        final Path directory = file.getParent();
        if (!Files.isDirectory(directory)) {
            Files.createDirectories(directory);
            restrictToOwner(directory);
        }
        final Path temp = Files.createTempFile(directory, file.getFileName().toString(), ".tmp");
        try {
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            // avant le déplacement : le fichier final n'est jamais lisible par tous, même un instant
            restrictToOwner(temp);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException notAtomic) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static String sha256(String content) {
        if (content == null) return "";
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 absent du JDK", impossible);
        }
    }

    /**
     * Retire tout accès autre que celui du propriétaire. Au mieux possible, jamais fatal : un système
     * de fichiers sans modes POSIX ni ACL rend l'opération impossible, et renoncer à écrire serait
     * pire.
     */
    static void restrictToOwner(Path path) {
        if (path == null || !Files.exists(path)) return;
        try {
            final PosixFileAttributeView posix = Files.getFileAttributeView(path, PosixFileAttributeView.class);
            if (posix != null) {
                posix.setPermissions(Files.isDirectory(path)
                        ? EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE,
                        PosixFilePermission.OWNER_EXECUTE)
                        : EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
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
            LOG.log(System.Logger.Level.WARNING, "permissions restrictives non appliquées sur " + path
                    + " : " + e.getMessage());
        }
    }
}
