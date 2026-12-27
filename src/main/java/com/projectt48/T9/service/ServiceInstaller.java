package com.projectt48.T9.service;

import com.projectt48.T9.enums.CommonDir;
import com.projectt48.T9.projectfiles.ProjectFiles;
import com.projectt48.T9.projectfiles.ProjectFilesException;
import com.projectt48.T9.projectfiles.ProjectRoot;
import com.projectt48.T9.projectfiles.StoredFile;
import com.projectt48.T9.projectfiles.TemporaryFiles;
import com.projectt48.T9.server.Supervisor;
import com.projectt48.T9.server.TomcatServer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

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
 * processus courant : le service relancera T9 comme il tourne, avec un compte limité — voir
 * {@link ServiceAccount}. Sous Windows, l'exécutable WinSW n'est pas fourni ; il se dépose sous
 * {@value #WINSW_EXE} dans {@link #directory()}.
 */
public final class ServiceInstaller {

    public static final String SERVICE_ID = "T9";
    public static final String WINSW_EXE = SERVICE_ID + "-service.exe";
    private static final String WINSW_XML = SERVICE_ID + "-service.xml";
    private static final String SYSTEMD_UNIT = "t9.service";
    /**
     * L'unité est copiée ici, et non plus liée depuis les données de T9 : le compte du service écrit dans ses
     * données, et aurait pu se redonner {@code root} en changeant l'unité.
     */
    private static final Path SYSTEMD_FILE = Path.of("/etc/systemd/system", SYSTEMD_UNIT);
    /** Première ligne de l'unité : la console ne remplace ni ne retire que les siennes. */
    private static final String SYSTEMD_MARK = "# Written by the console of T9.";
    private static final long COMMAND_TIMEOUT_SECONDS = 60;

    /** La sortie d'une commande de gestion du service. */
    public record CommandResult(int exitCode, String output) {
        public boolean succeeded() {
            return exitCode == 0;
        }

        /** Cette commande puis la suivante, qui n'est pas lancée si celle-ci a échoué. */
        CommandResult then(Supplier<CommandResult> next) {
            if (!succeeded()) return this;
            final CommandResult result = next.get();
            return new CommandResult(result.exitCode(), (output.stripTrailing() + "\n" + result.output()).strip());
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

    /** Installe le service avec son compte limité. T9, lui, continue de tourner tel qu'il a été lancé. */
    public static CommandResult install() {
        requireAllowed();
        final String account = account();
        final Optional<String> taken = ServiceAccount.takenByAnother(ServiceAccount.dataFolders(), windows(), account);
        if (taken.isPresent()) {
            return new CommandResult(-1, "Ce dossier de données appartient déjà au service d'une autre application : "
                    + taken.get() + "\nLe donner à " + account + " l'arrêterait. Rien n'a été installé.");
        }
        final Path descriptor = generate();
        return windows() ? installWindows(descriptor) : installLinux(descriptor, account);
    }

    /** Sans droits complets, le service est retiré : il tournerait sinon avec le compte système. */
    private static CommandResult installWindows(Path descriptor) {
        final Path winsw = winswExecutable();
        final CommandResult installed = run(List.of(winsw.toString(), "install", descriptor.toString()));
        if (!installed.succeeded()) return installed;

        CommandResult result = installed.then(() -> run(accountCommand()));
        for (List<String> command : rightsCommands()) result = result.then(() -> run(command));
        if (result.succeeded()) return result;

        final CommandResult removed = run(List.of(winsw.toString(), "uninstall", descriptor.toString()));
        return new CommandResult(result.exitCode(), result.output().strip()
                + "\nLe service n'a pas reçu son compte limité " + ServiceAccount.WINDOWS + " : il est retiré.\n" + removed.output());
    }

    private static CommandResult installLinux(Path descriptor, String account) {
        if (!ServiceAccount.ROOT.equals(System.getProperty("user.name"))) {
            return new CommandResult(-1, "T9 ne tourne pas en root et ne peut pas installer de service. À lancer dans un terminal :\n"
                    + "sudo install -m 644 '" + descriptor + "' " + SYSTEMD_FILE + "\n"
                    + "sudo systemctl daemon-reload\n"
                    + "sudo systemctl enable " + SYSTEMD_UNIT);
        }
        if (Files.exists(SYSTEMD_FILE) && !ours(SYSTEMD_FILE)) {
            return new CommandResult(-1, SYSTEMD_FILE + " existe déjà et ne vient pas de cette console : retirez-le d'abord.");
        }
        CommandResult result = run(List.of("id", "-u", account));
        if (!result.succeeded()) {
            result = run(List.of("useradd", "--system", "--user-group", "--no-create-home",
                    "--home-dir", ProjectRoot.path().toString(), "--shell", "/usr/sbin/nologin", account));
        }
        for (Path needed : List.of(Path.of(workingDirectory()), Path.of(javaExecutable()), Path.of(firstOfClasspath()))) {
            result = result.then(() -> {
                final CommandResult readable = run(List.of("runuser", "-u", account, "--", "test", "-r", needed.toString()));
                return readable.succeeded() ? readable : new CommandResult(readable.exitCode(), "Le compte " + account
                        + " ne peut pas lire " + needed + " : placez T9 et Java dans un dossier ouvert en lecture, /opt/t9 par exemple.");
            });
        }
        return result.then(() -> copy(descriptor, SYSTEMD_FILE))
                .then(() -> run(List.of("systemctl", "daemon-reload")))
                .then(() -> run(List.of("systemctl", "enable", SYSTEMD_UNIT)));
    }

    public static CommandResult uninstall() {
        requireAllowed();
        if (windows()) {
            return run(List.of(winswExecutable().toString(), "uninstall", directory().resolve(WINSW_XML).toString()));
        }
        return run(List.of("systemctl", "disable", SYSTEMD_UNIT)).then(() -> {
            if (!ours(SYSTEMD_FILE)) return new CommandResult(0, "");
            try {
                Files.delete(SYSTEMD_FILE);
            } catch (IOException e) {
                return new CommandResult(-1, SYSTEMD_FILE + " n'a pas pu être retiré : " + e.getMessage());
            }
            return run(List.of("systemctl", "daemon-reload"));
        });
    }

    /** L'état du service, puis le compte sous lequel il tourne : un service d'avant la 1.7.4 a gardé tous les droits. */
    public static CommandResult status() {
        final CommandResult state;
        final CommandResult account;
        if (windows()) {
            final Path exe = directory().resolve(WINSW_EXE);
            if (!Files.isRegularFile(exe)) return new CommandResult(-1, WINSW_EXE + " absent de " + directory());
            state = run(List.of(exe.toString(), "status", directory().resolve(WINSW_XML).toString()));
            account = run(List.of("sc.exe", "qc", SERVICE_ID));
        } else {
            state = run(List.of("systemctl", "is-enabled", SYSTEMD_UNIT));
            account = run(List.of("systemctl", "show", "--property=User,ActiveState,FragmentPath", SYSTEMD_UNIT));
        }
        return new CommandResult(state.exitCode(), state.output().strip() + "\n\n" + account.output().strip());
    }

    /** Le compte du service sur cette machine. */
    private static String account() {
        return windows() ? ServiceAccount.WINDOWS : ServiceAccount.linux(System.getProperty("user.name"));
    }

    /** {@code sc.exe}, et non le fichier de WinSW : la façon d'y écrire un compte change d'une version à l'autre. */
    private static List<String> accountCommand() {
        return List.of("sc.exe", "config", SERVICE_ID, "obj=", ServiceAccount.WINDOWS);
    }

    private static List<List<String>> rightsCommands() {
        final Set<Path> program = new LinkedHashSet<>(List.of(Path.of(workingDirectory())));
        TomcatServer.jarDirectory().ifPresent(program::add);
        return ServiceAccount.windowsRights(ServiceAccount.dataFolders().stream().map(ServiceAccount.DataFolder::path)
                .filter(Files::isDirectory).toList(), List.copyOf(program));
    }

    private static boolean ours(Path unit) {
        try {
            return Files.isRegularFile(unit) && Files.readString(unit).startsWith(SYSTEMD_MARK);
        } catch (IOException unreadable) {
            return false;
        }
    }

    private static CommandResult copy(Path from, Path to) {
        try {
            Files.writeString(to, Files.readString(from));
            return new CommandResult(0, to.toString());
        } catch (IOException e) {
            return new CommandResult(-1, to + " n'a pas pu être écrit : " + e.getMessage());
        }
    }

    static String winswDescriptor() {
        final StringBuilder arguments = new StringBuilder();
        for (String option : jvmOptions()) arguments.append(windowsArgument(option)).append(' ');
        arguments.append("-cp \"").append(classpath()).append("\" ").append(Supervisor.class.getName());
        final StringBuilder variables = new StringBuilder();
        for (ServiceAccount.DataFolder folder : ServiceAccount.dataFolders()) {
            if (folder.given()) variables.append("  <env name=\"").append(folder.variable()).append("\" value=\"")
                    .append(xml(folder.path().toString())).append("\"/>\n");
        }
        return "<service>\n"
                + byHand()
                + "  <id>" + SERVICE_ID + "</id>\n"
                + "  <name>" + SERVICE_ID + "</name>\n"
                + "  <description>T9 — service DDNS supervisé (redémarrage sur code 75)</description>\n"
                + "  <executable>" + xml(javaExecutable()) + "</executable>\n"
                + "  <arguments>" + xml(arguments.toString()) + "</arguments>\n"
                + "  <workingdirectory>" + xml(workingDirectory()) + "</workingdirectory>\n"
                + variables
                + "  <stoptimeout>40 sec</stoptimeout>\n"
                + "  <onfailure action=\"restart\" delay=\"30 sec\"/>\n"
                + "  <onfailure action=\"restart\" delay=\"2 min\"/>\n"
                + "  <resetfailure>1 hour</resetfailure>\n"
                + "  <log mode=\"roll-by-size\"><sizeThreshold>10240</sizeThreshold><keepFiles>8</keepFiles></log>\n"
                + "</service>\n";
    }

    /**
     * Ce que la console fait après {@code install}, pour qui installe le service à la main : sans ces commandes,
     * il tourne avec le compte système.
     */
    private static String byHand() {
        final StringBuilder text = new StringBuilder("  <!-- Installé à la main, ce service demande ensuite, en administrateur :\n");
        final List<List<String>> commands = new ArrayList<>(List.of(accountCommand()));
        commands.addAll(rightsCommands());
        for (List<String> command : commands) {
            text.append("       ").append(command.stream()
                    .map(part -> part.matches("[A-Za-z0-9_.:=/-]+") ? part : "\"" + part + "\"")
                    .collect(Collectors.joining(" "))).append('\n');
        }
        // deux tirets fermeraient le commentaire
        return text.toString().replace("--", "- -").replace("<!- -", "<!--") + "  -->\n";
    }

    static String systemdUnit() {
        final String account = ServiceAccount.linux(System.getProperty("user.name"));
        final List<ServiceAccount.DataFolder> folders = ServiceAccount.dataFolders();
        final String paths = folders.stream().map(folder -> systemdArgument(folder.path().toString()))
                .collect(Collectors.joining(" "));
        final StringBuilder variables = new StringBuilder();
        for (ServiceAccount.DataFolder folder : folders) {
            if (folder.given()) variables.append("Environment=")
                    .append(systemdArgument(folder.variable() + "=" + folder.path())).append('\n');
        }
        return SYSTEMD_MARK + "\n"
                + "[Unit]\n"
                + "Description=T9 - service DDNS supervise\n"
                + "After=network-online.target\n"
                + "Wants=network-online.target\n\n"
                + "[Service]\n"
                + "Type=simple\n"
                + "User=" + account + "\n"
                + "WorkingDirectory=" + workingDirectory().replace("%", "%%") + "\n"
                + variables
                + "# T9 run by hand as root leaves files that belong to root: they are handed over at each start.\n"
                + "ExecStartPre=+/bin/mkdir -p -m 700 " + paths + "\n"
                + "ExecStartPre=+/bin/chown -R --from=" + ServiceAccount.ROOT + " " + account + ": " + paths + "\n"
                + "ExecStart=" + systemdArgument(javaExecutable())
                + jvmOptions().stream().map(option -> " " + systemdArgument(option)).reduce("", String::concat)
                + " -cp " + systemdArgument(classpath()) + " " + Supervisor.class.getName() + "\n"
                + "# 143: the JVM stopped by systemctl stop, which is not a failure.\n"
                + "SuccessExitStatus=143\n"
                + "Restart=on-failure\n"
                + "RestartSec=30\n"
                + "TimeoutStopSec=40\n"
                + "NoNewPrivileges=yes\n"
                + "ProtectSystem=strict\n"
                + "PrivateTmp=yes\n"
                + "ReadWritePaths=" + paths + "\n"
                + "# To listen on a port below 1024, and nothing else.\n"
                + "AmbientCapabilities=CAP_NET_BIND_SERVICE\n"
                + "CapabilityBoundingSet=CAP_NET_BIND_SERVICE\n\n"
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

    private static String firstOfClasspath() {
        return classpath().split(Pattern.quote(File.pathSeparator), 2)[0];
    }

    private static String workingDirectory() {
        return Path.of("").toAbsolutePath().toString();
    }

    private static String xml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
