package com.projectt48.T9.service;

import com.projectt48.T9.projectfiles.FileFormat;
import com.projectt48.T9.projectfiles.ObjectText;
import com.projectt48.T9.records.InternalSetting;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Le réglage du serveur : ce que devient celui d'une version précédente, et ce qui est refusé. */
class ServerSettingTest {

    private static InternalSetting with(String address, String proxies) {
        return new InternalSetting(5080, false, true, address, proxies);
    }

    /** Sans quoi le port choisi serait perdu avec le reste, et T9 repartirait sur 5080. */
    @Test
    void aSettingFromBeforeKeepsItsPortAndClosesToOthers() {
        final String now = ObjectText.of(new InternalSetting(5095, true, false, "0.0.0.0", "10.0.0.2"), FileFormat.XML);
        final String before = now.lines()
                .filter(line -> !line.contains("0.0.0.0") && !line.contains("10.0.0.2"))
                .reduce("", (text, line) -> text + line + "\n");
        assertNotEquals(now.lines().count(), before.lines().count(), now);

        final InternalSetting read = ObjectText.read(before, FileFormat.XML, InternalSetting.class);
        assertEquals(new InternalSetting(5095, true, false, "127.0.0.1", ""), read, before);
    }

    @Test
    void refusesWhatIsNotAnAddress() {
        assertNull(T9ConfigStore.validateServer(InternalSetting.defaults()));
        assertNull(T9ConfigStore.validateServer(with("::1", "127.0.0.1, 10.0.0.2")));
        assertEquals("adresse d'écoute invalide : localhost", T9ConfigStore.validateServer(with("localhost", "")));
        assertEquals("serveur HTTPS de confiance : adresse IP invalide : proxy", T9ConfigStore.validateServer(with("127.0.0.1", "proxy")));
        assertNotNull(T9ConfigStore.validateServer(new InternalSetting(0, false, true, "127.0.0.1", "")));
    }
}
