package com.projectt48.T9.configstore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Le fils de {@link ProcessSupervisorTest} : sort avec 75, puis 3, puis 0, au fil des lancements,
 * et note la propriété de supervision reçue.
 */
public final class ExitSequenceMain {

    public static void main(String[] args) throws Exception {
        final Path counter = Path.of(args[0]);
        final int launch = Files.exists(counter) ? Integer.parseInt(Files.readString(counter).trim()) : 0;
        Files.writeString(counter, Integer.toString(launch + 1), StandardCharsets.UTF_8);
        Files.writeString(counter.resolveSibling("supervised.txt"), String.valueOf(System.getProperty(args[1])),
                StandardCharsets.UTF_8);
        System.exit(switch (launch) {
            case 0 -> RestartCoordinator.EXIT_RESTART;
            case 1 -> 3;
            default -> 0;
        });
    }
}
