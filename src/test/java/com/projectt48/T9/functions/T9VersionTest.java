package com.projectt48.T9.functions;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class T9VersionTest {

    @Test
    void theVersionComesFromTheBuild() {
        assertTrue(T9Version.version().matches("\\d+\\.\\d+\\.\\d+.*"), T9Version.version());
    }
}
