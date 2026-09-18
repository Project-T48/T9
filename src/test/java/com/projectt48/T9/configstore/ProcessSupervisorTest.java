package com.projectt48.T9.configstore;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Le superviseur relance sur 75, relance après une panne, s'arrête sur 0 — avec de vrais processus.
 */
public class ProcessSupervisorTest {

    @Test
    public void restartsOnExitCodeAndCrashThenStopsOnZero() throws Exception {
        final Path directory = Files.createTempDirectory("supervisor");
        final Path counter = directory.resolve("launches.txt");
        final String property = "supervisor.test.supervised";

        final ProcessSupervisor supervisor = new ProcessSupervisor(ExitSequenceMain.class.getName(), property,
                List.of(), System.getProperty("java.class.path"), 5, Duration.ofMinutes(1),
                Duration.ofMillis(50), Duration.ofMillis(100));

        assertEquals(0, supervisor.run(new String[]{counter.toString(), property}));
        assertEquals("3", Files.readString(counter).trim());
        assertEquals("true", Files.readString(directory.resolve("supervised.txt")).trim());
    }

    @Test
    public void givesUpAfterRepeatedCrashes() throws Exception {
        final Path directory = Files.createTempDirectory("supervisor");
        final Path counter = directory.resolve("launches.txt");
        // le compteur démarre à 1 : chaque lancement sort en panne (3)… jusqu'au 2e, qui sort à 0 —
        // avec un plafond d'une panne, le superviseur abandonne dès la première
        Files.writeString(counter, "1");

        final ProcessSupervisor supervisor = new ProcessSupervisor(ExitSequenceMain.class.getName(), "p",
                List.of(), System.getProperty("java.class.path"), 1, Duration.ofMinutes(1),
                Duration.ofMillis(10), Duration.ofMillis(10));

        assertEquals(3, supervisor.run(new String[]{counter.toString(), "p"}));
        assertEquals("2", Files.readString(counter).trim());
    }
}
