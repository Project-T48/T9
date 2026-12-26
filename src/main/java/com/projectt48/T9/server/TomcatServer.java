package com.projectt48.T9.server;

import com.projectt48.T9.interfaces.Server;
import org.apache.catalina.Context;
import org.apache.catalina.LifecycleException;
import org.apache.catalina.startup.Tomcat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.projectt48.T9.service.InternalSettingService.listeningOn;
import static com.projectt48.T9.service.InternalSettingService.loadConfiguration;

public class TomcatServer implements Server {

    private static final Logger LOGGER = LoggerFactory.getLogger(TomcatServer.class);
    private static final String DEFAULT_HOST = "localhost";
    private static final int DEFAULT_PORT = loadConfiguration().portServer();
    private static final String DEFAULT_CONTEXT_PATH = "";
    private static final String DOC_BASE = ".";
    private static final String PROPERTY_WEBAPP = "T9.webapp.dir";
    private static final String WEB_APP_MOUNT = "src/main/webapp";

    @Override
    public void run(String[] args) {
        int port = port(args);
        final Tomcat tomcat;
        try {
            tomcat = tomcat(port);
            tomcat.start();
        } catch (IllegalStateException | LifecycleException exception) {
            LOGGER.error("{}", exception.getMessage());
            LOGGER.error("Exit...");
            System.exit(1);
            return;
        }

        listeningOn(tomcat.getConnector().getLocalPort());
        LOGGER.info("Application started with URL {}.", DEFAULT_HOST + ":" + port + DEFAULT_CONTEXT_PATH);
        LOGGER.info("Hit Ctrl + D or C to stop it...");
        tomcat.getServer().await();
    }

    private int port(String[] args) {
        if (args.length > 0) {
            String port = args[0];
            try {
                final int value = Integer.parseInt(port);
                if (value >= 1 && value <= 65535) return value;
                LOGGER.error("Port argument {} out of range 1-65535, using {}", port, DEFAULT_PORT);
            } catch (NumberFormatException exception) {
                LOGGER.error("Invalid port number argument {}", port, exception);
            }
        }

        return DEFAULT_PORT;
    }

    private Tomcat tomcat(int port) {
        Tomcat tomcat = new Tomcat();
        tomcat.setHostname(DEFAULT_HOST);
        tomcat.getHost().setAppBase(DOC_BASE);
        tomcat.setPort(port);
        tomcat.getConnector();
        context(tomcat);

        return tomcat;
    }

    private Context context(Tomcat tomcat) {
        // 1. On récupère la référence du contexte créé par Tomcat
        Context context = tomcat.addWebapp(DEFAULT_CONTEXT_PATH, webappDirectory().toString());

        // 2. On force le paramètre d'initialisation de Vaadin à "true"
        context.addParameter("vaadin.productionMode", "true");

        return context;
    }

    /**
     * Le répertoire servi comme application web : celui qui porte {@code WEB-INF/web.xml}, cherché dans
     * la propriété {@code T9.webapp.dir}, puis dans {@code src/main/webapp} depuis le répertoire courant,
     * puis dans {@code webapp} à côté du jar.
     *
     * <p>Il n'était cherché que relativement au répertoire courant : lancé d'ailleurs — un service —,
     * Tomcat recevait un répertoire inexistant et l'erreur ne disait pas quoi faire.
     *
     * @throws IllegalStateException si aucun candidat ne convient, avec les chemins essayés
     */
    static Path webappDirectory() {
        final List<Path> candidates = new ArrayList<>();
        final String property = System.getProperty(PROPERTY_WEBAPP);
        if (property != null && !property.isBlank()) candidates.add(Path.of(property));
        candidates.add(Path.of(WEB_APP_MOUNT));
        jarDirectory().ifPresent(directory -> candidates.add(directory.resolve("webapp")));

        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate.resolve("WEB-INF").resolve("web.xml"))) {
                return candidate.toAbsolutePath().normalize();
            }
        }
        throw new IllegalStateException("application web introuvable : aucun WEB-INF/web.xml dans "
                + candidates.stream().map(path -> path.toAbsolutePath().normalize().toString()).toList()
                + " — lancez T9 depuis son répertoire ou indiquez -D" + PROPERTY_WEBAPP);
    }

    private static Optional<Path> jarDirectory() {
        try {
            final Path location = Path.of(TomcatServer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Optional.of(Files.isDirectory(location) ? location : location.getParent());
        } catch (Exception unavailable) {
            return Optional.empty();
        }
    }
}
