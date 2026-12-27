package com.projectt48.T9.functions;

import com.projectt48.T9.functions.Dependencies.Dependency;
import com.projectt48.T9.functions.Dependencies.Loaded;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La page « Versions et bibliothèques » suit {@code pom.xml} et dit les versions réellement chargées. */
class DependenciesTest {

    private static final Dependency T10 = dependency("T10");
    private static final Dependency H2 = dependency("h2");

    @Test
    void theListIsTheOneOfThePom() throws Exception {
        final Map<String, String> listed = new TreeMap<>();
        for (Dependency dependency : Dependencies.ALL) {
            assertNull(listed.put(dependency.coordinates(), ""), "en double : " + dependency.coordinates());
        }
        assertEquals(pom().keySet(), listed.keySet());
    }

    /** Sur les vrais jars : c'est ici qu'une bibliothèque sans pom.properties, comme Tomcat, se voit. */
    @Test
    void theVersionsReadAreTheOnesOfThePom() throws Exception {
        final Map<String, String> read = new TreeMap<>();
        for (Loaded loaded : Dependencies.loaded()) {
            read.put(loaded.dependency().coordinates(), String.valueOf(loaded.version()));
        }
        final Map<String, String> expected = pom();
        // construit avec -Pproduction, T9 n'a pas les outils de développement de Vaadin
        if (getClass().getResource("/com/vaadin/base/devserver/ServerInfo.class") == null) expected.put("com.vaadin:vaadin-dev", "null");
        assertEquals(expected, read);
    }

    @Test
    void theJarNameIsUsedWhenMavenWroteNothing() {
        final List<String> jars = List.of("T10-vaadin-0.0.9.jar", "T10-0.0.8.jar", "h2-2.6.260.jar", "h2-tools.jar");
        assertEquals("2.6.260", Dependencies.version(H2, path -> null, jars));
        assertEquals("0.0.8", Dependencies.version(T10, path -> null, jars));
    }

    @Test
    void whatMavenWroteComesFirst() {
        assertEquals("1.2", Dependencies.version(H2, path -> text("version=1.2\n"), List.of("h2-9.9.jar")));
    }

    @Test
    void anAbsentLibraryHasNoVersionRatherThanAnInventedOne() {
        assertNull(Dependencies.version(H2, path -> null, List.of()));
        assertNull(Dependencies.version(H2, path -> text("groupId=x\n"), List.of("h2-tools.jar")));
        assertNull(Dependencies.version(H2, path -> {
            throw new IllegalStateException("illisible");
        }, List.of()));
    }

    private static Dependency dependency(String artifact) {
        return Dependencies.ALL.stream().filter(one -> one.artifact().equals(artifact)).findFirst().orElseThrow();
    }

    private static InputStream text(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    /** {@code groupe:artefact} → version, profils compris, sans les tests. */
    private static Map<String, String> pom() throws Exception {
        final Document pom = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(Path.of("pom.xml").toFile());
        final Map<String, String> dependencies = new TreeMap<>();
        final NodeList nodes = pom.getElementsByTagName("dependency");
        for (int index = 0; index < nodes.getLength(); index++) {
            final Element dependency = (Element) nodes.item(index);
            if ("test".equals(child(dependency, "scope"))) continue;
            String version = child(dependency, "version");
            if (version.startsWith("${")) {
                version = pom.getElementsByTagName(version.substring(2, version.length() - 1)).item(0).getTextContent().trim();
            }
            dependencies.put(child(dependency, "groupId") + ":" + child(dependency, "artifactId"), version);
        }
        assertTrue(dependencies.size() > 30, "le pom n'a presque rien donné : " + dependencies);
        return dependencies;
    }

    private static String child(Element parent, String name) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node.getNodeName().equals(name)) return node.getTextContent().trim();
        }
        return "";
    }
}
