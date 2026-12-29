package io.github.abdurazaaqmohammed.data.tools.shell;
import io.github.abdurazaaqmohammed.feature.tools.shell.ShellCommandPortImpl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;
import static org.junit.Assume.assumeTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Operational shell-command logic checks executed against a real local POSIX shell.
 * The tests skip when the host does not provide a compatible shell.
 */
public class ShellCommandOperationalLogicTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private static String shell() {
        for (String candidate : new String[] {"C:/Program Files/Git/bin/sh.exe", "/bin/sh"}) {
            if (new File(candidate).isFile()) return candidate;
        }
        return null;
    }

    private static String runSh(String script) throws Exception {
        String shell = shell();
        assumeNotNull(shell);
        Process p = new ProcessBuilder(shell, "-c", script).redirectErrorStream(true).start();
        assertTrue("Shell command timed out", p.waitFor(10, TimeUnit.SECONDS));
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals("Shell command failed: " + out, 0, p.exitValue());
        return out;
    }

    @Test
    public void inDirectoryRunsCommandInExactRequestedWorkingDirectory() throws Exception {
        File dir = temp.newFolder("folder with spaces 'quoted'");
        assumeTrue("POSIX host path required", dir.getAbsolutePath().startsWith("/"));
        ShellCommandPortImpl port = new ShellCommandPortImpl();
        String wrapped = port.inDirectory("pwd -P", dir.getAbsolutePath());
        String result = runSh(wrapped).trim();
        assertEquals(dir.getCanonicalPath(), result);
    }

    @Test
    public void quoteShellArgNeutralizesShellMetacharacters() throws Exception {
        String shell = shell();
        assumeNotNull(shell);
        ShellCommandPortImpl port = new ShellCommandPortImpl();
        String[] samples = {"simple", "two words", "semi;echo INJECTED", "it's quoted", "$HOME * & | >"};
        for (String value : samples) {
            String quoted = port.quoteShellArg(value);
            Process p = new ProcessBuilder(shell, "-c", "printf '%s' " + quoted)
                    .redirectErrorStream(true).start();
            assertTrue("Shell command timed out", p.waitFor(10, TimeUnit.SECONDS));
            String echoed = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertEquals("Shell command failed for " + value, 0, p.exitValue());
            assertEquals(value, echoed);
        }
    }
}
