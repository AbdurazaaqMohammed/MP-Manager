package io.github.abdurazaaqmohammed.data.tools.shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.Rule;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Operational shell-command logic checks executed against the real local /bin/sh
 * so working-directory wrapping and quoting are verified by actual command execution.
 */
public class ShellCommandOperationalLogicTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private static String runSh(String script) throws Exception {
        Process p = new ProcessBuilder("/bin/sh", "-c", script).redirectErrorStream(true).start();
        byte[] raw = p.getInputStream().readAllBytes();
        assertTrue("Shell command timed out", p.waitFor(10, TimeUnit.SECONDS));
        String out = new String(raw, StandardCharsets.UTF_8);
        assertEquals("Shell command failed: " + out, 0, p.exitValue());
        return out;
    }

    @Test
    public void inDirectoryRunsCommandInExactRequestedWorkingDirectory() throws Exception {
        File dir = temp.newFolder("folder with spaces 'quoted'");
        ShellCommandPortImpl port = new ShellCommandPortImpl();
        String wrapped = port.inDirectory("pwd -P", dir.getAbsolutePath());
        String result = runSh(wrapped).trim();
        assertEquals(dir.getCanonicalPath(), result);
    }

    @Test
    public void quoteShellArgNeutralizesShellMetacharacters() throws Exception {
        ShellCommandPortImpl port = new ShellCommandPortImpl();
        String[] samples = {"simple", "two words", "semi;echo INJECTED", "it's quoted", "$HOME * & | >"};
        for (String value : samples) {
            String quoted = port.quoteShellArg(value);
            String echoed = runSh("printf '%s' " + quoted);
            assertEquals(value, echoed);
        }
    }
}
