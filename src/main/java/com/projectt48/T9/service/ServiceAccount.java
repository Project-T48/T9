package com.projectt48.T9.service;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.projectfiles.ProjectRoot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Le compte sous lequel tourne le service, et les dossiers où il écrit.
 *
 * <p>Le service tournait avec tous les droits : {@code root} sous Linux, le compte système sous Windows. Une
 * faille de T9 aurait donné toute la machine.
 *
 * <ul>
 *   <li>Windows : le compte virtuel {@value #WINDOWS}, que Windows crée avec le service. Il n'a pas de mot de
 *       passe et ne sert à rien d'autre.</li>
 *   <li>Linux : le compte qui fait tourner T9, ou {@value #LINUX} si c'est {@code root}.</li>
 * </ul>
 */
final class ServiceAccount {

    static final String WINDOWS = "NT SERVICE\\" + ServiceInstaller.SERVICE_ID;
    static final String LINUX = "t9";
    static final String ROOT = "root";

    /**
     * Un dossier de données : le sien, ou celui d'une bibliothèque de T9.
     *
     * @param variable la variable d'environnement qui le nomme
     * @param given    si elle est posée ; le service doit alors la recevoir aussi
     */
    record DataFolder(String variable, Path path, boolean given) {
    }

    private ServiceAccount() {
    }

    static List<DataFolder> dataFolders() {
        final List<DataFolder> folders = new ArrayList<>(List.of(
                new DataFolder("T9_DATA_DIR", ProjectRoot.path(), ProjectRoot.isGiven()),
                new DataFolder("T10_DATA_DIR", com.projectt48.T10.projectfiles.ProjectRoot.path(),
                        com.projectt48.T10.projectfiles.ProjectRoot.isGiven()),
                new DataFolder("LOGFACILITY_DATA_DIR", com.projectt48.logFacility.projectfiles.ProjectRoot.path(),
                        com.projectt48.logFacility.projectfiles.ProjectRoot.isGiven())));
        // T9_DATA_DIR ne déplace pas les journaux de T9 : le service y écrit aussi
        if (ProjectRoot.isGiven() && !com.projectt48.logFacility.projectfiles.ProjectRoot.isGiven()) {
            folders.add(new DataFolder("LOGFACILITY_DATA_DIR",
                    com.projectt48.logFacility.projectfiles.ProjectRoot.common().resolve(LogChannel.APPLICATION).resolve("logFacility"), false));
        }
        return List.copyOf(folders);
    }

    /** Le compte Linux du service, selon celui qui fait tourner T9. */
    static String linux(String running) {
        return running == null || running.isBlank() || ROOT.equals(running) ? LINUX : running;
    }

    /**
     * Le premier de ces dossiers qui appartient déjà au service d'une autre application, avec son propriétaire.
     * T10 et logFacility sont communs à plusieurs applications : le prendre arrêterait l'autre.
     */
    static Optional<String> takenByAnother(List<DataFolder> folders, boolean windows, String account) {
        for (DataFolder folder : folders) {
            if (!Files.isDirectory(folder.path())) continue;
            try {
                final String owner = Files.getOwner(folder.path()).getName();
                if (takenByAnother(owner, windows, account)) return Optional.of(folder.path() + " → " + owner);
            } catch (IOException | UnsupportedOperationException unknown) {
                // sans propriétaire lisible, la commande qui donne les droits dira ce qui manque
            }
        }
        return Optional.empty();
    }

    static boolean takenByAnother(String owner, boolean windows, String account) {
        if (owner.equalsIgnoreCase(account)) return false;
        // sous Windows, un administrateur garde toujours son accès : seul un autre service serait enfermé dehors
        return windows ? owner.toUpperCase(Locale.ROOT).startsWith("NT SERVICE\\") : !ROOT.equals(owner);
    }

    /**
     * Les commandes qui donnent au compte Windows ses dossiers de données, et la lecture du programme.
     *
     * <p>Il devient propriétaire de ses données : T9 lancé à la main par un administrateur reconnaît alors les
     * droits du service et les laisse en place.
     */
    static List<List<String>> windowsRights(List<Path> data, List<Path> program) {
        final List<List<String>> commands = new ArrayList<>();
        for (Path folder : data) {
            commands.add(List.of("icacls.exe", folder.toString(), "/grant", WINDOWS + ":(OI)(CI)F", "/T", "/C", "/Q"));
            commands.add(List.of("icacls.exe", folder.toString(), "/setowner", WINDOWS, "/T", "/C", "/Q"));
        }
        for (Path folder : program) {
            commands.add(List.of("icacls.exe", folder.toString(), "/grant", WINDOWS + ":(OI)(CI)RX", "/Q"));
        }
        return List.copyOf(commands);
    }
}
