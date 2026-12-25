package com.projectt48.T9.service;

import com.projectt48.T9.enums.CommonDir;
import com.projectt48.T9.projectfiles.ProjectFiles;
import com.projectt48.T9.projectfiles.ProjectFilesException;
import com.projectt48.T9.projectfiles.ProjectRoot;
import com.projectt48.T9.projectfiles.StoredFile;
import com.projectt48.T9.projectfiles.TemporaryFiles;
import com.projectt48.T9.server.Supervisor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Le service système de T9 : génération des descripteurs à partir du processus en cours, puis
 * installation, désinstallation et état — WinSW sous Windows, systemd sous Linux.
 *
 * <p>Réservé au réglage {@code server.createService} : installer un service est un geste
 * d'administration de la machine, que la console ne propose que si l'installation l'a autorisé. Les
 * commandes demandent les droits d'administration au processus de T9 ; sans eux, elles échouent et
 * leur sortie le dit.
 *
 * <p>Les descripteurs reprennent l'exécutable Java, le classpath et le répertoire de travail du
 * processus courant : le service relancera T9 exactement comme il tourne. Sous Windows, l'exécutable
 * WinSW n'est pas fourni ; il se dépose sous {@value #WINSW_EXE} dans {@link #directory()}.
 */
public final class ServiceInstaller {

    public static final String SERVICE_ID = "T9";
    public static final String WINSW_EXE = SERVICE_ID + "-service.exe";
    private static final String WINSW_XML = SERVICE_ID + "-service.xml";
    private static final String SYSTEMD_UNIT = "t9.service";
    private static final long COMMAND_TIMEOUT_SECONDS = 60;

    /** La sortie d'une commande de gestion du service. */
    public record CommandResult(int exitCode, String output) {
        public boolean succeeded() {
            return exitCode == 0;
        }
    }

    private ServiceInstaller() {
    }

    public static boolean allowed() {
        return InternalSettingService.loadConfiguration().createService();
    }

    public static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    public static Path directory() {
        return ProjectFiles.project().folder(CommonDir.serviceDir);
    }

    /** Écrit le descripteur de la plateforme courante. @return le fichier écrit */
    public static Path generate() {
        requireAllowed();
        try {
            final StoredFile file = ProjectFiles.project().file(CommonDir.serviceDir, windows() ? WINSW_XML : SYSTEMD_UNIT);
            file.write(windows() ? winswDescriptor() : systemdUnit());
            return file.path();
        } catch (ProjectFilesException e) {
            throw new IllegalStateException("descripteur de service non écrit : " + e.getMessage(), e);
        }
    }

    public static CommandResult install() {
        requireAllowed();
        final Path descriptor = generate();
        return windows()
                ? run(List.of(winswExecutable().toString(), "install", descriptor.toString()))
                : run(List.of("systemctl", "enable", descriptor.toString()));
    }

    public static CommandResult uninstall() {
        requireAllowed();
        return windows()
                ? run(List.of(winswExecutable().toString(), "uninstall", directory().resolve(WINSW_XML).toString()))
                : run(List.of("systemctl", "disable", SYSTEMD_UNIT));
    }

    public static CommandResult status() {
        if (windows()) {
            final Path exe = directory().resolve(WINSW_EXE);
            if (!Files.isRegularFile(exe)) return new CommandResult(-1, WINSW_EXE + " absent de " + directory());
            return run(List.of(exe.toString(), "status", directory().resolve(WINSW_XML).toString()));
        }
        return run(List.of("systemctl", "is-enabled", SYSTEMD_UNIT));
    }

    static String winswDescriptor() {
        final StringBuilder arguments = new StringBuilder();
        for (String option : jvmOptions()) arguments.append(windowsArgument(option)).append(' ');
        arguments.append("-cp \"").append(classpath()).append("\" ").append(Supervisor.class.getName());
        final String dataDir = ProjectRoot.isGiven() ? ProjectRoot.path().toString() : null;
        return "<service>\n"
                + "  <id>" + SERVICE_ID + "</id>\n"
                + "  <name>" + SERVICE_ID + "</name>\n"
                + "  <description>T9 — service DDNS supervisé (redémarrage sur code 75)</description>\n"
                + "  <executable>" + xml(javaExecutable()) + "</executable>\n"
                + "  <arguments>" + xml(arguments.toString()) + "</arguments>\n"
                + "  <workingdirectory>" + xml(workingDirectory()) + "</workingdirectory>\n"
                + (dataDir == null ? "" : "  <env name=\"T9_DATA_DIR\" value=\"" + xml(dataDir) + "\"/>\n")
                + "  <stoptimeout>40 sec</stoptimeout>\n"
                + "  <onfailure action=\"restart\" delay=\"30 sec\"/>\n"
                + "  <onfailure action=\"restart\" delay=\"2 min\"/>\n"
                + "  <resetfailure>1 hour</resetfailure>\n"
                + "  <log mode=\"roll-by-size\"><sizeThreshold>10240</sizeThreshold><keepFiles>8</keepFiles></log>\n"
                + "</service>\n";
    }

    static String systemdUnit() {
        final String dataDir = ProjectRoot.isGiven() ? ProjectRoot.path().toString() : null;
        return "[Unit]\n"
                + "Description=T9 - service DDNS supervise\n"
                + "After=network-online.target\n"
                + "Wants=network-online.target\n\n"
                + "[Service]\n"
                + "Type=simple\n"
                + "WorkingDirectory=" + workingDirectory() + "\n"
                + (dataDir == null ? "" : "Environment=" + systemdArgument("T9_DATA_DIR=" + dataDir) + "\n")
                + "ExecStart=" + systemdArgument(javaExecutable())
                + jvmOptions().stream().map(option -> " " + systemdArgument(option)).reduce("", String::concat)
                + " -cp " + systemdArgument(classpath()) + " " + Supervisor.class.getName() + "\n"
                + "Restart=on-failure\n"
                + "RestartSec=30\n"
                + "TimeoutStopSec=40\n\n"
                + "[Install]\n"
                + "WantedBy=multi-user.target\n";
    }

    private static void requireAllowed() {
        if (!allowed()) {
            throw new IllegalStateException("gestion du service système non autorisée : réglage server.createService");
        }
    }

    private static Path winswExecutable() {
        final Path exe = directory().resolve(WINSW_EXE);
        if (!Files.isRegularFile(exe)) {
            throw new IllegalStateException(WINSW_EXE + " absent : déposez l'exécutable WinSW dans " + directory());
        }
        return exe;
    }

    /**
     * Exécute une commande de gestion du service, sortie dans un fichier temporaire.
     *
     * <p>La sortie était lue avant l'attente : une commande qui ne refermait pas sa sortie bloquait la
     * lecture indéfiniment, et le délai ne s'appliquait jamais.
     */
    private static CommandResult run(List<String> command) {
        Path output = null;
        try {
            output = TemporaryFiles.file("t9-service-", ".log");
            final Process process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(output.toFile())
                    .start();
            final boolean finished = process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) process.destroyForcibly();
            final String text = new String(Files.readAllBytes(output), nativeCharset());
            return finished ? new CommandResult(process.exitValue(), text) : new CommandResult(-1, text + "\n(délai dépassé)");
        } catch (IOException e) {
            return new CommandResult(-1, e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new CommandResult(-1, "interrompu");
        } finally {
            if (output != null) {
                try {
                    Files.deleteIfExists(output);
                } catch (IOException ignored) {
                    // fichier temporaire : le système le nettoiera
                }
            }
        }
    }

    private static java.nio.charset.Charset nativeCharset() {
        try {
            return java.nio.charset.Charset.forName(System.getProperty("native.encoding", "UTF-8"));
        } catch (RuntimeException unknown) {
            return StandardCharsets.UTF_8;
        }
    }

    /** Un argument de ligne de commande Windows : entre guillemets s'il contient un espace. */
    private static String windowsArgument(String value) {
        return value.contains(" ") || value.contains("\t") ? "\"" + value.replace("\"", "\\\"") + "\"" : value;
    }

    /**
     * Un argument de ligne {@code ExecStart} systemd : entre guillemets s'il contient autre chose que
     * des caractères sûrs, {@code %} et {@code $} doublés — systemd les interprète sinon.
     */
    private static String systemdArgument(String value) {
        final String escaped = value.replace("%", "%%").replace("$", "$$");
        return escaped.matches("[A-Za-z0-9_./:=@+,%$-]+") ? escaped
                : "\"" + escaped.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String javaExecutable() {
        return ProcessHandle.current().info().command()
                .orElse(Path.of(System.getProperty("java.home"), "bin", windows() ? "java.exe" : "java").toString());
    }

    /** Les options de la machine virtuelle courante, sans débogueur ni propriété de supervision. */
    private static List<String> jvmOptions() {
        final List<String> options = new ArrayList<>();
        for (String option : java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            if (option.startsWith("-agentlib:jdwp") || option.startsWith("-Xrunjdwp")
                    || option.startsWith("-D" + T9ConfigStore.PROPERTY_SUPERVISED + "=")) continue;
            options.add(option);
        }
        return options;
    }

    private static String classpath() {
        return System.getProperty("java.class.path");
    }

    private static String workingDirectory() {
        return Path.of("").toAbsolutePath().toString();
    }

    private static String xml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
