package com.projectt48.T9.functions;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.logFacility.LogAPI;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les bibliothèques de T9, pour la page « Versions et bibliothèques », sur le modèle de celle de HiF.
 *
 * <p>Aucune version n'est écrite ici : chacune est lue sur le T9 qui tourne. D'abord dans le
 * {@code pom.properties} que Maven met dans un jar ; sinon dans le nom du jar chargé, car Tomcat, H2,
 * WebAuthn4J, Spring Security, Bouncy Castle et zstd n'ont pas ce fichier. Un test compare cette liste et ces
 * versions à {@code pom.xml}.
 */
public final class Dependencies {

    private static final String PROJECT_T48 = "© Project-T48";
    private static final String ASF = "© The Apache Software Foundation";
    private static final String ECLIPSE = "© Eclipse Foundation";
    private static final String RED_GATE = "© Red Gate Software Ltd";
    private static final String VAADIN = "© Vaadin Ltd";
    private static final String APACHE = "Apache License 2.0";
    private static final String EPL_GPL = "EPL 2.0 / GPL 2.0 + Classpath Exception";
    private static final String MANIFEST = "META-INF/MANIFEST.MF";

    /** Toutes celles de {@code pom.xml}, sauf les tests ; celles de Project-T48 d'abord. */
    public static final List<Dependency> ALL = List.of(
            own("T10"),
            own("T10-vaadin"),
            own("vaadinUi"),
            own("globalModel"),
            own("globalEncrypt-vector"),
            own("logFacility"),
            new Dependency("com.vaadin", "vaadin", "Vaadin", VAADIN, APACHE + " / Vaadin Commercial License"),
            new Dependency("com.vaadin", "vaadin-dev", "Vaadin Dev", VAADIN, APACHE + " / Vaadin Commercial License"),
            new Dependency("org.apache.tomcat.embed", "tomcat-embed-core", "Apache Tomcat", ASF, APACHE),
            new Dependency("org.apache.tomcat.embed", "tomcat-embed-websocket", "Apache Tomcat WebSocket", ASF, APACHE),
            new Dependency("org.apache.tomcat.embed", "tomcat-embed-jasper", "Apache Tomcat Jasper", ASF, APACHE),
            new Dependency("org.apache.tomcat.embed", "tomcat-embed-el", "Apache Tomcat EL", ASF, APACHE),
            new Dependency("com.h2database", "h2", "H2 Database", "© H2 Group", "MPL 2.0 / EPL 1.0"),
            new Dependency("com.zaxxer", "HikariCP", "HikariCP", "© Brett Wooldridge", APACHE),
            new Dependency("org.flywaydb", "flyway-core", "Flyway", RED_GATE, APACHE),
            new Dependency("org.flywaydb", "flyway-database-postgresql", "Flyway PostgreSQL", RED_GATE, APACHE),
            new Dependency("com.github.bastiaanjansen", "otp-java", "OTP-Java", "© Bastiaan Jansen", "MIT"),
            new Dependency("com.google.zxing", "javase", "ZXing", "© ZXing authors", APACHE),
            new Dependency("com.webauthn4j", "webauthn4j-core", "WebAuthn4J", "© WebAuthn4J Project", APACHE),
            new Dependency("org.springframework.security", "spring-security-core", "Spring Security",
                    "© the original author or authors (Spring)", APACHE),
            new Dependency("org.bouncycastle", "bcpkix-jdk18on", "Bouncy Castle PKIX",
                    "© The Legion of the Bouncy Castle Inc.", "Bouncy Castle License"),
            new Dependency("com.google.code.gson", "gson", "Gson", "© Google Inc.", APACHE),
            new Dependency("org.json", "json", "JSON-java", "© JSON.org", "Public Domain"),
            new Dependency("org.yaml", "snakeyaml", "SnakeYAML", "© Andrey Somov", APACHE),
            new Dependency("org.apache.commons", "commons-compress", "Apache Commons Compress", ASF, APACHE),
            new Dependency("com.github.luben", "zstd-jni", "zstd-jni", "© Luben Karavelov, © Meta Platforms", "BSD 2-Clause"),
            new Dependency("org.slf4j", "slf4j-api", "SLF4J", "© QOS.ch Sarl", "MIT"),
            new Dependency("jakarta.annotation", "jakarta.annotation-api", "Jakarta Annotations", ECLIPSE, EPL_GPL),
            new Dependency("jakarta.validation", "jakarta.validation-api", "Jakarta Validation", ECLIPSE, APACHE),
            new Dependency("jakarta.servlet", "jakarta.servlet-api", "Jakarta Servlet", ECLIPSE, EPL_GPL),
            new Dependency("jakarta.servlet.jsp.jstl", "jakarta.servlet.jsp.jstl-api", "Jakarta Standard Tag Library API",
                    ECLIPSE, EPL_GPL),
            new Dependency("org.glassfish.web", "jakarta.servlet.jsp.jstl", "Jakarta Standard Tag Library", ECLIPSE, EPL_GPL),
            new Dependency("org.jetbrains", "annotations", "JetBrains Annotations", "© JetBrains s.r.o.", APACHE),
            new Dependency("com.google.guava", "guava", "Guava", "© The Guava Authors", APACHE),
            new Dependency("commons-net", "commons-net", "Apache Commons Net", ASF, APACHE),
            new Dependency("com.github.mwiede", "jsch", "JSch", "© JCraft, Inc.", "BSD / ISC"));

    private Dependencies() {
    }

    /**
     * Une bibliothèque.
     *
     * @param licence sa licence, ou {@code null} si aucune n'est publiée
     */
    public record Dependency(String group, String artifact, String name, String copyright, String licence) {

        /** {@code groupe:artefact}. */
        public String coordinates() {
            return group + ":" + artifact;
        }

        /** La clé du texte qui dit à quoi elle sert dans T9. */
        public String textKey() {
            return "Lib_" + artifact;
        }
    }

    /** Une bibliothèque et la version chargée, {@code null} si elle ne l'est pas. */
    public record Loaded(Dependency dependency, String version) {
    }

    /** Les bibliothèques et leurs versions, lues une seule fois : elles ne changent pas tant que T9 tourne. */
    public static List<Loaded> loaded() {
        return Holder.LOADED;
    }

    static List<Loaded> read(Function<String, InputStream> resources, Collection<String> jars) {
        return ALL.stream().map(dependency -> new Loaded(dependency, version(dependency, resources, jars))).toList();
    }

    static String version(Dependency dependency, Function<String, InputStream> resources, Collection<String> jars) {
        final String written = mavenVersion(dependency, resources);
        return written != null ? written : jarVersion(dependency.artifact(), jars);
    }

    private static String mavenVersion(Dependency dependency, Function<String, InputStream> resources) {
        final String path = "META-INF/maven/" + dependency.group() + "/" + dependency.artifact() + "/pom.properties";
        try (InputStream in = resources.apply(path)) {
            if (in == null) return null;
            final Properties properties = new Properties();
            properties.load(in);
            final String version = properties.getProperty("version", "").trim();
            return version.isEmpty() ? null : version;
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    /** « h2-2.6.260.jar » donne 2.6.260. Le chiffre après le tiret distingue T10 de T10-vaadin. */
    private static String jarVersion(String artifact, Collection<String> jars) {
        final Pattern name = Pattern.compile(Pattern.quote(artifact) + "-(\\d.*)\\.jar");
        return jars.stream().map(name::matcher).filter(Matcher::matches).map(found -> found.group(1)).findFirst().orElse(null);
    }

    /** Les noms des jars chargés : presque tous ont un manifeste, dont l'adresse contient celle du jar. */
    private static Set<String> jars(ClassLoader loader) {
        final Set<String> names = new TreeSet<>();
        try {
            for (URL manifest : Collections.list(loader.getResources(MANIFEST))) {
                final String address = manifest.toString();
                final int end = address.lastIndexOf("!/");
                if (end > 0) names.add(address.substring(address.lastIndexOf('/', end - 1) + 1, end));
            }
        } catch (IOException e) {
            LogAPI.warn(LogChannel.globalLog.getValue(), "jars chargés illisibles : " + e);
        }
        return names;
    }

    private static Dependency own(String artifact) {
        return new Dependency("com.projectt48", artifact, artifact, PROJECT_T48, null);
    }

    private static final class Holder {
        private static final List<Loaded> LOADED = load();

        private static List<Loaded> load() {
            final ClassLoader loader = Dependencies.class.getClassLoader();
            return read(loader::getResourceAsStream, jars(loader));
        }
    }
}
