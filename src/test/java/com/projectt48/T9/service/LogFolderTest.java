package com.projectt48.T9.service;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.interfaces.UpdateServiceListener;
import com.projectt48.logFacility.LogAPI;
import com.projectt48.logFacility.model.LogPayload;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** T9 écrit ses journaux dans son dossier, et non dans celui de T10. */
class LogFolderTest {

    private static List<LogPayload> logs(String application, String word) {
        final List<LogPayload> found = LogAPI.getLogsFor(application, LogChannel.globalLog.getValue(), null, word);
        return found == null ? List.of() : found;
    }

    @Test
    void t9KeepsItsLogsWhenALibraryNamesTheProgram() throws Exception {
        final String before = LogAPI.getIdApp();
        final String mark = UUID.randomUUID().toString();
        LogAPI.setIdApp("T10"); // ce que T10 faisait jusqu'à la 0.0.201
        try {
            UpdateService.getInstanceUpdateService().addListener(new UpdateServiceListener() {
                @Override
                public void onStatusChanged(SyncState newStatus) {
                    throw new IllegalStateException(mark);
                }
            });
            // logFacility écrit depuis un autre fil
            for (int tries = 0; tries < 100 && logs("T9", mark).isEmpty(); tries++) Thread.sleep(50);
            assertEquals(1, logs("T9", mark).size());
            assertEquals(UpdateService.class.getName(), logs("T9", mark).getFirst().className());
            assertTrue(logs("T10", mark).isEmpty());
        } finally {
            LogAPI.setIdApp(before);
        }
    }

    /** Un appel sans nom irait là où une bibliothèque l'a décidé. */
    @Test
    void everyMessageNamesT9() throws IOException {
        final Pattern unnamed = Pattern.compile("LogAPI\\.(info|warn|config|error|getLogs|getLogsRaw)\\(");
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                assertFalse(unnamed.matcher(Files.readString(file)).find(), file.toString());
            }
        }
    }
}
