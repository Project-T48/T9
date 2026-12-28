package com.projectt48.T9.server;

import com.projectt48.T9.context.StartupListener;
import com.projectt48.T9.enums.CommonDir;
import com.projectt48.T9.functions.IpLiteral;
import com.projectt48.T9.interfaces.Server;
import com.projectt48.T9.projectfiles.ProjectFiles;
import com.projectt48.T9.records.InternalSetting;
import org.apache.catalina.Container;
import org.apache.catalina.Context;
import org.apache.catalina.LifecycleException;
import org.apache.catalina.startup.Tomcat;

import java.lang.System.Logger.Level;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.projectt48.T9.service.InternalSettingService.listeningOn;
import static com.projectt48.T9.service.InternalSettingService.loadConfiguration;

public class TomcatServer implements Server {

    /** Celui de Java, comme le superviseur : T9 n'a pas de moteur pour slf4j, dont les messages se perdaient. */
    private static final System.Logger LOGGER = System.getLogger(TomcatServer.class.getName());
    private static final String DEFAULT_HOST = "localhost";
    private static final String DEFAULT_CONTEXT_PATH = "";
    private static final String DOC_BASE = ".";
    private static final String PROPERTY_WEBAPP = "T9.webapp.dir";
    private static final String WEB_APP_MOUNT = "src/main/webapp";

    @Override
    public void run(String[] args) {
        final InternalSetting setting = loadConfiguration();
        final int port = port(args, setting.portServer());
        final InetAddress address = ServerNetwork.usable(address(args, setting.address()), Duration.ofSeconds(30));
        final Tomcat tomcat;
        try {
            tomcat = tomcat(address, port, setting);
            tomcat.start();
            requireStarted(tomcat);
        } catch (IllegalStateException | LifecycleException exception) {
            LOGGER.log(Level.ERROR, "T9 cannot start on " + address.getHostAddress() + ", port " + port
                    + ": " + exception.getMessage(), exception);
            System.exit(1);
            return;
        }

        listeningOn(address, tomcat.getConnector().getLocalPort());
        LOGGER.log(Level.INFO, "Application started. " + ServerNetwork.describe(address, port));
        LOGGER.log(Level.INFO, "Hit Ctrl + D or C to stop it...");
        tomcat.getServer().await();
    }

    /**
     * Quand l'application web échoue, Tomcat le note et continue sans elle : T9 disait avoir démarré, et répondait
     * 404 à toutes les pages.
     *
     * @throws IllegalStateException avec la raison, si elle ne tourne pas
     */
    static void requireStarted(Tomcat tomcat) {
        final Container application = tomcat.getHost().findChild(DEFAULT_CONTEXT_PATH);
        if (application != null && application.getState().isAvailable()) return;
        final Throwable reason = StartupListener.startFailure().orElse(null);
        throw new IllegalStateException(reason == null
                ? "its web application did not start, see the errors above"
                : reason.getMessage(), reason);
    }

    private int port(String[] args, int defaultPort) {
        if (args.length > 0) {
            String port = args[0];
            try {
                final int value = Integer.parseInt(port);
                if (value >= 1 && value <= 65535) return value;
                LOGGER.log(Level.ERROR, "Port argument " + port + " out of range 1-65535, using " + defaultPort);
            } catch (NumberFormatException exception) {
                LOGGER.log(Level.ERROR, "Invalid port number argument " + port + ", using " + defaultPort);
            }
        }

        return defaultPort;
    }

    /** L'adresse donnée au lancement, sinon celle du réglage. Elle rend l'accès à qui s'est trompé de réglage. */
    private InetAddress address(String[] args, String configured) {
        if (args.length > 1) {
            final Optional<InetAddress> given = IpLiteral.of(args[1]);
            if (given.isPresent()) return given.get();
            LOGGER.log(Level.ERROR, "Invalid address argument " + args[1] + ", using " + configured);
        }
        return IpLiteral.of(configured).orElseGet(InetAddress::getLoopbackAddress);
    }

    private Tomcat tomcat(InetAddress address, int port, InternalSetting setting) {
        Tomcat tomcat = new Tomcat();
        // à défaut, Tomcat crée un dossier tomcat.<port> dans le répertoire de lancement, où le compte d'un
        // service n'a pas à écrire
        tomcat.setBaseDir(ProjectFiles.project().createFolder(CommonDir.serverWork).toString());
        tomcat.setHostname(DEFAULT_HOST);
        tomcat.getHost().setAppBase(DOC_BASE);
        tomcat.setPort(port);
        ServerNetwork.listen(tomcat.getConnector(), address);
        ServerNetwork.trust(tomcat.getEngine(), IpLiteral.list(setting.trustedProxies()));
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

    /** Le répertoire du jar de T9, ou celui de ses classes en développement. */
    public static Optional<Path> jarDirectory() {
        try {
            final Path location = Path.of(TomcatServer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Optional.of(Files.isDirectory(location) ? location : location.getParent());
        } catch (Exception unavailable) {
            return Optional.empty();
        }
    }
}
