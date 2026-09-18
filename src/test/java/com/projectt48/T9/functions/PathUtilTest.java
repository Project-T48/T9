package com.projectt48.T9.functions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * La reprise des données de T9 laissées sous la racine de T10 : ce qui appartient à T9 part, ce qui
 * appartient à T10 reste, et rien n'est écrasé.
 */
class PathUtilTest {

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    @Test
    void movesOnlyT9EntriesOutOfT10Root(@TempDir Path temp) throws IOException {
        final Path legacy = temp.resolve("T10");
        final Path root = temp.resolve("T9");
        write(legacy.resolve("H2-file/globalBase.json"), "{}");
        write(legacy.resolve("DB/globalBase.mv.db"), "t9");
        write(legacy.resolve("DB/accounts.mv.db"), "t10");
        write(legacy.resolve("configuration-file/realmConfiguration.xml"), "t10");
        write(legacy.resolve("T9-configstore/server/active.xml"), "<x/>");

        final List<String> moved = PathUtil.migrate(legacy, root);

        assertEquals(3, moved.size());
        assertEquals("t9", Files.readString(root.resolve("DB/globalBase.mv.db")));
        assertFalse(Files.exists(legacy.resolve("DB/globalBase.mv.db")));
        assertTrue(Files.exists(root.resolve("H2-file/globalBase.json")));
        assertTrue(Files.exists(root.resolve("T9-configstore/server/active.xml")));
        // les fichiers de T10, y compris dans le répertoire DB qu'il partage avec T9, ne bougent pas
        assertTrue(Files.exists(legacy.resolve("DB/accounts.mv.db")));
        assertFalse(Files.exists(root.resolve("DB/accounts.mv.db")));
        assertTrue(Files.exists(legacy.resolve("configuration-file/realmConfiguration.xml")));

        assertTrue(PathUtil.migrate(legacy, root).isEmpty());
    }

    @Test
    void neverOverwritesAnEntryAlreadyInTheNewRoot(@TempDir Path temp) throws IOException {
        final Path legacy = temp.resolve("T10");
        final Path root = temp.resolve("T9");
        write(legacy.resolve("H2-file/globalBase.json"), "ancien");
        write(root.resolve("H2-file/globalBase.json"), "actuel");

        assertTrue(PathUtil.migrate(legacy, root).isEmpty());
        assertEquals("actuel", Files.readString(root.resolve("H2-file/globalBase.json")));
        assertEquals("ancien", Files.readString(legacy.resolve("H2-file/globalBase.json")));
    }

    @Test
    void sameRootIsNotMigrated(@TempDir Path temp) throws IOException {
        write(temp.resolve("H2-file/globalBase.json"), "{}");
        assertTrue(PathUtil.migrate(temp, temp).isEmpty());
    }
}
