package com.projectt48.T9.records;

import com.projectt48.T9.enums.UpdateFrequency;
import com.projectt48.T9.projectfiles.FileFormat;
import com.projectt48.T9.projectfiles.ObjectText;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EngineAndDetectorSettingTest {

    @Test
    void noCycleStaysFrozenAllTheTime() {
        for (int freeze : new int[]{1, 60, 3600}) {
            final DdnsEngineSetting setting = new DdnsEngineSetting(1, freeze);
            for (UpdateFrequency frequency : UpdateFrequency.values()) {
                assertTrue(setting.freezeSecondsFor(frequency.getDelay()) <= frequency.getDelay() / 2,
                        frequency + " avec un gel de " + freeze + " s");
            }
        }
    }

    @Test
    void aLongCycleKeepsTheConfiguredThreshold() {
        assertEquals(30, DdnsEngineSetting.defaults().freezeSecondsFor(60));
        assertEquals(60, DdnsEngineSetting.defaults().freezeSecondsFor(300));
        assertEquals(60, DdnsEngineSetting.defaults().freezeSecondsFor(3600));
    }

    @Test
    void theStartupChoiceIsKept() {
        for (boolean choice : new boolean[]{true, false}) {
            final NetworkDetectorSetting setting = new NetworkDetectorSetting(20, 5, choice);
            assertEquals(setting, reread(ObjectText.of(setting, FileFormat.XML)));
        }
    }

    @Test
    void aSectionStoredBeforeTheStartupChoiceStartsTheDetector() {
        final String xml = ObjectText.of(new NetworkDetectorSetting(20, 5, false), FileFormat.XML);
        final String before = xml.replaceAll("\\s*<entry key=\"runAtStartup\">.*?</entry>", "");
        assertNotEquals(xml, before, xml);
        assertFalse(before.contains("runAtStartup"), before);

        assertEquals(new NetworkDetectorSetting(20, 5, true), reread(before));
    }

    private static NetworkDetectorSetting reread(String xml) {
        return ObjectText.read(xml, FileFormat.XML, NetworkDetectorSetting.class);
    }
}
