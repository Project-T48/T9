package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.configstore.ConfigSection;
import com.projectt48.T9.configstore.RevisionStatus;
import com.projectt48.T9.configstore.SectionDiff;
import com.projectt48.T9.context.I18n;
import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.ProviderIpV4;
import com.projectt48.T9.enums.ProviderIpV6;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.enums.UpdateFrequency;
import com.projectt48.T9.functions.Dependencies;
import com.projectt48.T9.service.BackupService;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.view.ddns.T9Names;
import com.projectt48.T9.view.panel.PanelPeriod;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Aucun texte ne manque dans une langue : une clé absente s'affiche « [T9: clé] ». */
class TextsTest {

    private static final Path SOURCES = Path.of("src", "main", "java");

    private final Properties french = load("T9_fr.properties");
    private final Properties english = load("T9_en.properties");

    @Test
    void theThreeFilesHaveTheSameKeys() {
        assertEquals(french, load("T9.properties"), "T9.properties sert de repli : le même texte que T9_fr");
        assertEquals(new TreeSet<>(french.stringPropertyNames()), new TreeSet<>(english.stringPropertyNames()));
    }

    @Test
    void noFrenchInTheEnglishFile() {
        final Set<String> accented = english.stringPropertyNames().stream()
                .filter(key -> english.getProperty(key).matches("(?s).*[àâçéèêëîïôùûœ«»].*"))
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(Set.of(), accented);
    }

    @Test
    void everyDisplayedValueHasAText() {
        final Set<String> expected = Stream.<Enum<?>[]>of(SyncState.values(), UpdateFrequency.values(), IpSupport.values(),
                        ProviderIpV4.values(), ProviderIpV6.values(), UserServiceStatus.values(), ApplyMode.values(),
                        RevisionStatus.values(), SectionDiff.Kind.values(), PanelPeriod.values(), BackupService.Origin.values())
                .flatMap(Stream::of)
                .map(I18n::labelKey)
                .collect(Collectors.toCollection(TreeSet::new));
        assertPresent(expected);
    }

    @Test
    void everySectionAndEveryWordOfTheAuditHasAName() {
        final Set<String> sections = Stream.<ConfigSection<?>>of(T9ConfigStore.SERVER, T9ConfigStore.DDNS_ENGINE,
                        T9ConfigStore.NETWORK_DETECTOR, T9ConfigStore.IP_PROVIDERS, T9ConfigStore.H2_CONSOLE,
                        T9ConfigStore.BACKUP)
                .map(ConfigSection::id)
                .collect(Collectors.toSet());
        assertTrue(T9Names.WORDS.containsAll(sections), sections + " dans " + T9Names.WORDS);
        assertPresent(T9Names.WORDS.stream().map(word -> "Name_" + word).collect(Collectors.toSet()));
    }

    @Test
    void everyLibrarySaysWhatItIsFor() {
        assertPresent(Dependencies.ALL.stream().map(Dependencies.Dependency::textKey).collect(Collectors.toSet()));
    }

    @Test
    void everyKeyWrittenInTheCodeExists() throws IOException {
        final String code = code();
        final Set<String> keys = found(code, "(?:translate|translateOr|\\bt|line|showResult|go)\\((?:I18n\\.Bundle\\.general, )?\"([A-Za-z0-9_]+)\"[,)]");
        keys.addAll(found(code, "\\blink\\((?:\"\\w+\"|\\w+\\.ROUTE), \"(\\w+)\""));
        keys.addAll(found(code, "[?:] \"((?:theme|otherSnackbar)\\w+)\""));
        keys.addAll(found(code, "\"((?:Cs[A-Z]|T9Panel|settingNoIP)\\w+)\""));
        assertTrue(keys.size() > 150, "le relevé des clés ne trouve presque rien : " + keys.size());
        assertPresent(keys);
    }

    @Test
    void noTextOfTheConsoleIsLeftUnused() throws IOException {
        final Set<String> used = found(code(), "\"((?:Cs[A-Z]|T9Panel)\\w+)\"");
        assertEquals(Set.of(), french.stringPropertyNames().stream()
                .filter(key -> key.matches("(?:Cs[A-Z]|T9Panel)\\w+") && !used.contains(key))
                .collect(Collectors.toCollection(TreeSet::new)));
    }

    @Test
    void everyAuditActionHasAText() throws IOException {
        final String code = code();
        final Set<String> actions = found(code, "\"((?:alert|app|config|ddns|dns|h2|registrar|service|snapshot)(?:\\.[a-zA-Z]+)+)\"");
        actions.addAll(found(code, "bind\\(idUser, \"(\\w+)\"").stream().map(name -> "ddns.setting." + name).toList());
        assertTrue(actions.size() > 30, "le relevé des actions ne trouve presque rien : " + actions);
        assertPresent(actions.stream().map(action -> "Audit_" + action).collect(Collectors.toSet()));
    }

    private void assertPresent(Set<String> keys) {
        for (Properties texts : List.of(french, english)) {
            assertEquals(Set.of(), keys.stream()
                    .filter(key -> texts.getProperty(key, "").isBlank())
                    .collect(Collectors.toCollection(TreeSet::new)));
        }
    }

    private static Set<String> found(String code, String pattern) {
        final Matcher matcher = Pattern.compile(pattern, Pattern.MULTILINE).matcher(code);
        final Set<String> found = new TreeSet<>();
        while (matcher.find()) found.add(matcher.group(1));
        return found;
    }

    private static String code() throws IOException {
        try (Stream<Path> files = Files.walk(SOURCES)) {
            final StringBuilder code = new StringBuilder();
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                code.append(Files.readString(file)).append('\n');
            }
            return code.toString();
        }
    }

    private static Properties load(String file) {
        final Properties texts = new Properties();
        try (Reader reader = new InputStreamReader(Objects.requireNonNull(
                TextsTest.class.getClassLoader().getResourceAsStream(file), file), StandardCharsets.UTF_8)) {
            texts.load(reader);
        } catch (IOException e) {
            throw new IllegalStateException(file, e);
        }
        return texts;
    }
}
