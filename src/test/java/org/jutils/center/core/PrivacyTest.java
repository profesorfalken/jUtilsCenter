package org.jutils.center.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PrivacyTest {

    @Test
    void redactsValuesOnlyWhenEnabled() {
        assertEquals("192.168.1.10", Privacy.value("192.168.1.10", false));
        assertEquals("•••", Privacy.value("192.168.1.10", true));
        assertEquals("—", Privacy.value("—", true));
    }

    @Test
    void redactsCommandArguments() {
        assertEquals("/usr/bin/java --token=secret", Privacy.command("/usr/bin/java --token=secret", false));
        assertEquals("java … [redacted]", Privacy.command("/usr/bin/java --token=secret", true));
    }
}
