package org.jutils.center.core.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SecurityProbeTest {

    @Test
    void cryptEvidenceRequiresCryptType() {
        assertEquals(true, SecurityProbe.hasCryptAncestor("part\ncrypt\ndisk"));
        assertEquals(false, SecurityProbe.hasCryptAncestor("part\nlvm\ndisk"));
        assertEquals(false, SecurityProbe.hasCryptAncestor(""));
    }

    @Test
    void updatesRequireValidExitCode() {
        assertEquals("PASS", SecurityProbe.updatesFrom("", 1, false, false).status());
        assertEquals("PASS", SecurityProbe.updatesFrom("", 0, false, false).status());
        assertEquals("WARN", SecurityProbe.updatesFrom("pkg 1 -> 2", 1, false, false).status());
        assertEquals("UNKNOWN", SecurityProbe.updatesFrom("", 2, false, false).status());
        assertEquals("UNKNOWN", SecurityProbe.updatesFrom("", 1, false, true).status());
    }

    @Test
    void aptUpdatesParsedFailClosed() {
        assertEquals("PASS", SecurityProbe.aptUpdatesFrom("Listing...\n", 0, false, false).status());
        assertEquals("WARN", SecurityProbe.aptUpdatesFrom(
                "a/stable 1.0 upgradable from 0.9\nb/stable 2.0 upgradable from 1.0\n", 0, false, false).status());
        assertEquals("UNKNOWN", SecurityProbe.aptUpdatesFrom("", 1, false, false).status());
        assertEquals("UNKNOWN", SecurityProbe.aptUpdatesFrom("a/stable 1.0 upgradable from 0.9\n", 0, false, true).status());
    }

    @Test
    void dnfUpdatesParsedFailClosed() {
        assertEquals("PASS", SecurityProbe.dnfUpdatesFrom("", 0, false, false).status());
        assertEquals("WARN", SecurityProbe.dnfUpdatesFrom(
                "pkg.x86_64 1.0-1 repo\npkg2.x86_64 2.0-1 repo\n", 100, false, false).status());
        assertEquals("UNKNOWN", SecurityProbe.dnfUpdatesFrom("", 1, false, false).status());
        assertEquals("UNKNOWN", SecurityProbe.dnfUpdatesFrom("garbage\n", 100, false, false).status());
    }

    @Test
    void sshPassRequiresParsedInactiveEvidence() {
        assertEquals("PASS", SecurityProbe.sshFromUnitOutput(
                "inactive\ninactive\ninactive\ninactive\n", false, false, false).status());
        assertEquals("UNKNOWN", SecurityProbe.sshFromUnitOutput(
                "Failed to connect to bus: No such file or directory\n", false, false, false).status());
        assertEquals("UNKNOWN", SecurityProbe.sshFromUnitOutput("", false, false, false).status());
        assertEquals("UNKNOWN", SecurityProbe.sshFromUnitOutput("inactive\n", true, false, false).status());
        assertEquals("WARN", SecurityProbe.sshFromUnitOutput("inactive\n", false, true, false).status());
        assertEquals("WARN", SecurityProbe.sshFromUnitOutput("active\n", false, false, false).status());
    }

    @Test
    void firewallConfigurationAloneIsNotPass() {
        assertEquals("PASS", SecurityProbe.firewallFrom(true, false, true).status());
        assertEquals("WARN", SecurityProbe.firewallFrom(false, true, true).status());
        assertEquals("WARN", SecurityProbe.firewallFrom(false, false, true).status());
    }
}
