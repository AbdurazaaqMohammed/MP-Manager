package io.github.abdurazaaqmohammed.feature.system.shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import io.github.abdu.feature.system.shell.ShellExecutionCommand;

public class ShellExecutionCommandTest {
    @Test
    public void quotesTheCapturedAuditDirectoryBeforeTheWholeCommand() {
        String command = ShellExecutionCommand.inDirectory("printf first; printf second", "/sdcard/a'b;$(printf x)");
        assertTrue(command.startsWith("cd '/sdcard/a'\\''b;$(printf x)' || exit $?\n"));
        assertTrue(command.endsWith("printf first; printf second"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownWorkingDirectory() {
        ShellExecutionCommand.inDirectory("printf harmless", null);
    }

    @Test
    public void failedCdPreventsEveryCommandInASequence() throws Exception {
        String shell = shell();
        Assume.assumeNotNull(shell);
        Process process = new ProcessBuilder(shell, "-c", ShellExecutionCommand.inDirectory(
                "printf MUTATION_ONE; printf MUTATION_TWO", "/mp-manager-no-such-safety-directory-72513"))
                .redirectErrorStream(true).start();
        assertTrue(process.waitFor(10, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertFalse(output, output.contains("MUTATION_ONE"));
        assertFalse(output, output.contains("MUTATION_TWO"));
        assertTrue(process.exitValue() != 0);
    }

    @Test
    public void successfulCdExecutesInTheAuditedDirectory() throws Exception {
        String shell = shell();
        Assume.assumeNotNull(shell);
        Process process = new ProcessBuilder(shell, "-c", ShellExecutionCommand.inDirectory("pwd -P", "/"))
                .redirectErrorStream(true).start();
        assertTrue(process.waitFor(10, TimeUnit.SECONDS));
        assertEquals(0, process.exitValue());
        assertEquals("/", new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim());
    }

    private static String shell() {
        for (String candidate : new String[]{"C:/Program Files/Git/bin/sh.exe", "/bin/sh"}) {
            if (new File(candidate).isFile()) return candidate;
        }
        return null;
    }
}
