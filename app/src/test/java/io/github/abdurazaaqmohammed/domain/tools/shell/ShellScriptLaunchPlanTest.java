package io.github.abdurazaaqmohammed.domain.tools.shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import io.github.abdu.domain.tools.shell.ShellScriptLaunchPlan;
import io.github.abdu.domain.tools.shell.ShellScriptMode;

public class ShellScriptLaunchPlanTest {

    @Test
    public void null_mode_and_options_normalize() {
        ShellScriptLaunchPlan p = new ShellScriptLaunchPlan("run.sh", null, null, false);
        assertEquals(ShellScriptMode.NONE, p.mode);
        assertTrue(p.queuedOptions.isEmpty());
        assertEquals("run.sh", p.commandToRun);
        assertTrue(!p.hasQueuedOptions);
        assertThrows(UnsupportedOperationException.class, () -> p.queuedOptions.add("-x"));
        ShellScriptLaunchPlan empty = new ShellScriptLaunchPlan("a",
                ShellScriptMode.NONE, Collections.emptyList(), false);
        assertEquals(ShellScriptMode.NONE, empty.mode);
    }

    @Test
    public void queued_options_are_defensively_copied() {
        ArrayList<String> src = new ArrayList<>(Arrays.asList("-i", "--debug"));
        ShellScriptLaunchPlan p = new ShellScriptLaunchPlan("s.sh",
                ShellScriptMode.CLI_ARGS, src, true);
        assertEquals(ShellScriptMode.CLI_ARGS, p.mode);
        assertEquals(Arrays.asList("-i", "--debug"), p.queuedOptions);
        assertTrue(p.hasQueuedOptions);
        src.add("-extra");
        assertEquals(2, p.queuedOptions.size());
        assertThrows(UnsupportedOperationException.class, () -> p.queuedOptions.add("-z"));
    }
}