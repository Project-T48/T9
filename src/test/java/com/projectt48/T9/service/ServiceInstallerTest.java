package com.projectt48.T9.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclFileAttributeView;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Le service ne tourne ni en {@code root}, ni avec le compte système. Rien n'est installé ici. */
class ServiceInstallerTest {

    private static Set<String> lines(String text) {
        return text.lines().collect(Collectors.toSet());
    }

    @Test
    void theLinuxServiceIsLimited() {
        final String unit = ServiceInstaller.systemdUnit();
        final String account = ServiceAccount.linux(System.getProperty("user.name"));
        final Set<String> lines = lines(unit);
        for (String wanted : List.of("User=" + account, "NoNewPrivileges=yes", "ProtectSystem=strict", "PrivateTmp=yes",
                "SuccessExitStatus=143", "CapabilityBoundingSet=CAP_NET_BIND_SERVICE")) {
            assertTrue(lines.contains(wanted), "manque : " + wanted + "\n" + unit);
        }
        // les trois dossiers de données, créés, donnés au compte, et les seuls où il écrit
        for (String start : List.of("ExecStartPre=+/bin/mkdir ", "ExecStartPre=+/bin/chown -R --from=root " + account + ": ", "ReadWritePaths=")) {
            final String line = unit.lines().filter(each -> each.startsWith(start)).findFirst().orElseThrow();
            for (String folder : List.of("T9", "T10", "logFacility")) assertTrue(line.matches(".*project-t48.{1,2}" + folder + "[\" ].*|.*project-t48.{1,2}" + folder), line);
        }
    }

    /** Ses journaux restent dans project-t48/T9 : sans ce dossier, le service n'aurait pas le droit d'y écrire. */
    @Test
    void theServiceWritesItsLogsEvenWhenItsDataIsElsewhere(@TempDir Path elsewhere) {
        final Predicate<ServiceAccount.DataFolder> logs = folder -> folder.path().endsWith(Path.of("project-t48", "T9", "logFacility"));
        assertTrue(ServiceAccount.dataFolders().stream().noneMatch(logs), "déjà dans le dossier de T9");
        System.setProperty("T9_DATA_DIR", elsewhere.toString());
        try {
            assertTrue(ServiceAccount.dataFolders().stream().anyMatch(logs), ServiceAccount.dataFolders().toString());
        } finally {
            System.clearProperty("T9_DATA_DIR");
        }
    }

    /** Le fichier fourni et celui de la console protègent autant l'un que l'autre. */
    @Test
    void theSuppliedLinuxFileIsAsLimited() throws Exception {
        final Set<String> supplied = lines(Files.readString(Path.of("src/main/dist/service/t9.service")));
        for (String line : lines(ServiceInstaller.systemdUnit())) {
            final String key = line.split("=")[0];
            if (!line.contains("=") || Set.of("User", "WorkingDirectory", "Environment", "ExecStart", "ExecStartPre", "ReadWritePaths").contains(key)
                    || line.startsWith("#")) continue;
            assertTrue(supplied.contains(line), "le fichier fourni n'a pas : " + line);
        }
        assertTrue(supplied.contains("User=t9"));
    }

    @Test
    void theLinuxAccountIsNeverRoot() {
        assertEquals("t9", ServiceAccount.linux("root"));
        assertEquals("t9", ServiceAccount.linux(""));
        assertEquals("bob", ServiceAccount.linux("bob"));
    }

    @Test
    void theWindowsFileSaysHowToLimitTheAccount() throws Exception {
        final String xml = ServiceInstaller.winswDescriptor();
        final Element service = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).getDocumentElement();
        assertEquals("service", service.getTagName());
        assertEquals("T9", service.getElementsByTagName("id").item(0).getTextContent());
        assertTrue(xml.contains("sc.exe config T9 obj= \"NT SERVICE\\T9\""), xml);
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(Path.of("src/main/dist/service/T9-service.xml").toFile());
    }

    @Test
    void doesNotTakeTheFoldersOfAnotherService() {
        assertTrue(ServiceAccount.takenByAnother("NT SERVICE\\HiF", true, ServiceAccount.WINDOWS));
        assertFalse(ServiceAccount.takenByAnother("nt service\\t9", true, ServiceAccount.WINDOWS));
        assertFalse(ServiceAccount.takenByAnother("BUILTIN\\Administrators", true, ServiceAccount.WINDOWS));
        assertTrue(ServiceAccount.takenByAnother("hif", false, "t9"));
        assertFalse(ServiceAccount.takenByAnother("root", false, "t9"));
        assertFalse(ServiceAccount.takenByAnother("t9", false, "t9"));
    }

    @Test
    void stopsAtTheFirstCommandThatFails() {
        final ServiceInstaller.CommandResult failed = new ServiceInstaller.CommandResult(5, "non");
        assertSame(failed, failed.then(() -> fail("lancée malgré l'échec")));
        assertEquals(new ServiceInstaller.CommandResult(0, "un\ndeux"),
                new ServiceInstaller.CommandResult(0, "un\n").then(() -> new ServiceInstaller.CommandResult(0, "deux")));
    }

    /**
     * Les vraies commandes, sur un dossier jetable, pour un service que tout Windows possède : celui de T9
     * n'existe pas ici.
     */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void theRightsReachWhatIsAlreadyThere(@TempDir Path folder) throws Exception {
        final String standIn = "NT SERVICE\\TrustedInstaller";
        final Path file = Files.writeString(Files.createDirectories(folder.resolve("DB")).resolve("base.db"), "x");
        for (List<String> command : ServiceAccount.windowsRights(List.of(folder), List.of())) {
            if (command.contains("/setowner")) continue; // demande des droits d'administrateur
            final List<String> tried = command.stream().map(part -> part.replace(ServiceAccount.WINDOWS, standIn)).toList();
            final Process process = new ProcessBuilder(tried).redirectErrorStream(true).start();
            final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
            assertEquals(0, process.waitFor(), output);
        }
        for (Path path : List.of(folder, folder.resolve("DB"), file)) {
            final Set<AclEntryPermission> given = EnumSet.noneOf(AclEntryPermission.class);
            final Set<AclEntryFlag> flags = EnumSet.noneOf(AclEntryFlag.class);
            for (AclEntry entry : Files.getFileAttributeView(path, AclFileAttributeView.class).getAcl()) {
                if (!entry.principal().getName().equalsIgnoreCase(standIn)) continue;
                given.addAll(entry.permissions());
                flags.addAll(entry.flags());
            }
            assertEquals(EnumSet.allOf(AclEntryPermission.class), given, path.toString());
            if (Files.isDirectory(path)) assertTrue(flags.containsAll(EnumSet.of(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT)), path.toString());
        }
    }
}
