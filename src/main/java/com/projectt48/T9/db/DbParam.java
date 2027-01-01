package com.projectt48.T9.db;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.functions.DbCredentialFile;
import com.projectt48.T9.projectfiles.AccessRights;
import com.projectt48.T9.projectfiles.ProjectFiles;
import com.projectt48.T9.projectfiles.ProjectFilesException;
import com.projectt48.logFacility.LogAPI;

import com.projectt48.T9.records.DbCredentials;
import com.projectt48.T9.records.H2ConnectionInfo;
import com.projectt48.T9.records.H2ConsoleSetting;
import com.projectt48.T9.service.T9ConfigStore;
import org.h2.tools.Server;

import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static com.projectt48.T9.enums.CommonDir.*;

public class DbParam {

    private static final String DB_DIR = ProjectFiles.project().getPath(userDbConf, null);
    private static final String DB_NAME = T9global.getValue();
    private static final String USER = "sa";
    private static final String CHANNEL = LogChannel.globalLog.getValue();
    private static final String DRIVER = "org.h2.Driver";
    /** H2 chiffre en AES-128 : il n'a pas d'autre AES, quoi que dise ce nom. Il reste celui des bases déjà créées. */
    private static final String URL = "jdbc:h2:" + DB_DIR + File.separator + DB_NAME + ";CIPHER=AES256;DB_CLOSE_DELAY=-1;";

    // Instance du serveur web H2 pour la console
    private static Server h2ConsoleServer;

    /**
     * Démarre la console H2. Port et ouverture au réseau : section {@code h2Console} — ouverte aux
     * autres machines par défaut jusqu'ici, la console ne l'est plus que sur demande explicite.
     */
    public static synchronized void startH2Console() {
        if (h2ConsoleServer != null && h2ConsoleServer.isRunning(true)) {
            LogAPI.infoFor(LogChannel.APPLICATION, CHANNEL, "console H2 déjà démarrée");
            return;
        }
        try {
            final H2ConsoleSetting setting = T9ConfigStore.store().active(T9ConfigStore.H2_CONSOLE);
            final List<String> arguments = new ArrayList<>(List.of("-webPort", String.valueOf(setting.port())));
            if (setting.allowOthers()) arguments.add("-webAllowOthers");
            h2ConsoleServer = Server.createWebServer(arguments.toArray(String[]::new)).start();
            LogAPI.infoFor(LogChannel.APPLICATION, CHANNEL, "console H2 démarrée : " + h2ConsoleServer.getURL());
        } catch (SQLException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, CHANNEL, "console H2 non démarrée", e);
        }
    }

    /**
     * Arrête proprement la console H2 (À appeler à la fermeture de l'application)
     */
    public static synchronized void stopH2Console() {
        if (h2ConsoleServer != null && h2ConsoleServer.isRunning(true)) {
            h2ConsoleServer.stop();
            LogAPI.infoFor(LogChannel.APPLICATION, CHANNEL, "console H2 arrêtée");
        }
    }

    public static synchronized boolean isH2ConsoleRunning() {
        return h2ConsoleServer != null && h2ConsoleServer.isRunning(false);
    }

    public static synchronized String h2ConsoleUrl() {
        return isH2ConsoleRunning() ? h2ConsoleServer.getURL() : null;
    }

    /** L'adresse JDBC, sans mot de passe : de quoi reconnaître la base, pas de quoi l'ouvrir. */
    public static String jdbcUrl() {
        return URL;
    }

    public static String user() {
        return USER;
    }

    /**
     * Tout ce que la console web H2 demande pour ouvrir la base, mot de passe compris. Remplace
     * l'ancien affichage sur la sortie standard, que personne n'appelait : c'est la console de
     * développement qui le présente désormais, après confirmation.
     */
    public static H2ConnectionInfo connectionInfo() {
        final int port = T9ConfigStore.store().active(T9ConfigStore.H2_CONSOLE).port();
        return new H2ConnectionInfo("http://localhost:" + port, DRIVER, URL, USER, password());
    }

    /**
     * Sauvegarde complète de la base en script SQL compressé et chiffré.
     *
     * <p>Chiffré parce que la base porte les jetons des registrars : un script en clair les exposerait
     * à quiconque lit le répertoire des sauvegardes. Le mot de passe est celui de la base, si bien
     * qu'une sauvegarde se restaure sur l'installation qui l'a produite.
     */
    public static void backupTo(Path file) throws SQLException {
        try (Connection connection = getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("SCRIPT TO " + literal(file.toAbsolutePath().toString())
                    + " COMPRESSION DEFLATE CIPHER AES PASSWORD " + literal(backupPassword()));
        }
    }

    /**
     * Remplace tout le contenu de la base par une sauvegarde. L'appelant sauvegarde l'état courant avant.
     *
     * <p>Une sauvegarde d'une version antérieure n'a pas les tables ajoutées depuis : elles sont recréées
     * aussitôt, sans attendre le prochain démarrage.
     */
    public static void restoreFrom(Path file) throws SQLException {
        try (Connection connection = getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("DROP ALL OBJECTS");
            statement.execute("RUNSCRIPT FROM " + literal(file.toAbsolutePath().toString())
                    + " COMPRESSION DEFLATE CIPHER AES PASSWORD " + literal(backupPassword()));
        }
        new AccountDataBase();
        new AlertDataBase();
    }

    /**
     * Relit une sauvegarde en entier dans une base en mémoire, oubliée aussitôt : {@link #restoreFrom} vide la
     * vraie avant de lire le fichier, et n'aurait plus rien à rendre devant un fichier abîmé.
     *
     * @throws SQLException si elle ne se relit pas, ou si elle ne contient aucune table
     */
    public static void checkBackup(Path file) throws SQLException {
        try (Connection memory = DriverManager.getConnection("jdbc:h2:mem:", USER, ""); Statement statement = memory.createStatement()) {
            statement.execute("RUNSCRIPT FROM " + literal(file.toAbsolutePath().toString())
                    + " COMPRESSION DEFLATE CIPHER AES PASSWORD " + literal(backupPassword()));
            try (ResultSet tables = statement.executeQuery("SELECT 1 FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC'")) {
                if (!tables.next()) throw new SQLException("sauvegarde sans aucune table");
            }
        } catch (RuntimeException e) {
            // H2 en lève aussi devant un fichier qui n'est pas de lui
            throw new SQLException(e.getMessage(), e);
        }
    }

    public static Connection getConnection() throws SQLException {
        try {
            AccessRights.createFolder(Path.of(DB_DIR));
        } catch (ProjectFilesException e) {
            throw new SQLException("répertoire de la base inaccessible : " + DB_DIR, e);
        }
        final Properties props = new Properties();
        props.setProperty("user", USER);
        // la console web doit recevoir exactement cette chaîne : mot de passe du fichier, espace, mot de passe utilisateur
        props.setProperty("password", password());
        return DriverManager.getConnection(URL, props);
    }

    private static String password() {
        final DbCredentials credentials = DbCredentialFile.ensure(configurationDb, DB_NAME);
        return credentials.filePasswordHex() + " " + credentials.userPassword();
    }

    private static String backupPassword() {
        return String.valueOf(DbCredentialFile.ensure(configurationDb, DB_NAME).userPassword());
    }

    private static String literal(String value) {
        return "'" + value.replace("'", "''") + "'";
    }
}
