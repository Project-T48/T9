package com.projectt48.T9.functions;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.logFacility.LogAPI;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * La version de T9, écrite par Maven dans {@code T9-version.properties} à la construction : l'accueil et
 * les pages d'erreur affichaient une constante, restée à 1.0.0.
 *
 * <p>Pas {@code app.properties}, le nom choisi par T10 : les deux jars partagent le même classpath, et T10
 * lirait la version de T9.
 */
public final class T9Version {

    private static final String RESOURCE = "/T9-version.properties";
    private static final String VERSION = load();

    private T9Version() {
    }

    public static String version() {
        return VERSION;
    }

    private static String load() {
        final Properties properties = new Properties();
        try (InputStream in = T9Version.class.getResourceAsStream(RESOURCE)) {
            if (in != null) properties.load(in);
        } catch (IOException e) {
            LogAPI.warnFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "version de T9 illisible : " + e);
        }
        final String version = properties.getProperty("version", "");
        // lancé sans Maven, le fichier porte encore ${project.version}
        return version.isBlank() || version.startsWith("${") ? "—" : version;
    }
}
