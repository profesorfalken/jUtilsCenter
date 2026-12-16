package org.jutils.center.core.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

@EnabledOnOs(OS.LINUX)
class CommandRunnerTest {

    @Test
    void runsSimpleCommand() {
        CommandRunner.Result result = CommandRunner.run(5000, "/bin/echo", "hola");
        assertEquals(0, result.exitCode());
        assertTrue(result.output().contains("hola"));
    }

    @Test
    void timeoutKillsAndReturnsQuickly() {
        long start = System.nanoTime();
        CommandRunner.Result result = CommandRunner.run(400, "/bin/sleep", "10");
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(result.timedOut());
        assertTrue(elapsedMs < 4000, "timeout took " + elapsedMs + "ms");
    }

    @Test
    void grandchildHoldingStdoutDoesNotHang() {
        long start = System.nanoTime();
        CommandRunner.Result result = CommandRunner.run(600, "/bin/sh", "-c", "sleep 4 & echo ready");
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsedMs < 3500, "grandchild pipe took " + elapsedMs + "ms");
        assertTrue(result.exitCode() == 0 || result.exitCode() == -1,
                "unexpected exit " + result.exitCode());
    }
}
