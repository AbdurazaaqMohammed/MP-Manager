package io.github.abdurazaaqmohammed.feature.system.shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import io.github.abdu.feature.system.shell.ShellScriptOptionHelper.LaunchPlan;
import io.github.abdu.feature.system.shell.ShellScriptOptionHelper.ScriptMode;
import io.github.abdu.feature.system.shell.ShellScriptOptionHelper;

/** Unit tests for interactive shell script option parsing and prompt-readiness detection. */
public class ShellScriptOptionHelperTest {

    @Test
    public void cliArgScriptsKeepPositionalArgsAndDoNotQueueStdin() {
        String cliScript = "#!/bin/sh\nINPUT=\"${1:-}\"\nread -r LINE\n";
        LaunchPlan plan = ShellScriptOptionHelper.planCommand(
                "sh /storage/emulated/0/universal_build.sh 1rt main", cliScript);
        assertEquals(ScriptMode.CLI_ARGS, plan.mode);
        assertEquals("sh /storage/emulated/0/universal_build.sh 1rt main", plan.commandToRun);
        assertFalse(plan.hasQueuedOptions());
    }

    @Test
    public void interactiveOnlyScriptsStripOptionsFromCliAndQueueMultiplePromptsInOrder() {
        String menuScript = "#!/bin/sh\n# Usage example $1 in comment only\necho 'Loading...'\nprintf 'Option: '\nread opt\nprintf 'Confirm (y/n)? '\nread yn\n";
        LaunchPlan plan = ShellScriptOptionHelper.planCommand(
                "sh \"/sdcard/My Scripts/menu.sh\" 1rt y", menuScript);
        assertEquals(ScriptMode.INTERACTIVE_ONLY, plan.mode);
        assertEquals("sh \"/sdcard/My Scripts/menu.sh\"", plan.commandToRun);
        assertEquals(Arrays.asList("1rt", "y"), plan.queuedOptions);
    }

    @Test
    public void unreadableScriptsFallBackCautiouslyWhileIgnoringFlagsPathsAndChains() {
        LaunchPlan unreadable = ShellScriptOptionHelper.planCommand(
                "bash /data/local/tmp/unreadable_menu.sh 2 yes", null);
        assertEquals(ScriptMode.FALLBACK_PROMPT_ONLY, unreadable.mode);
        assertEquals("bash /data/local/tmp/unreadable_menu.sh 2 yes", unreadable.commandToRun);
        assertEquals(Arrays.asList("2", "yes"), unreadable.queuedOptions);

        LaunchPlan withFlag = ShellScriptOptionHelper.planCommand("sh /sdcard/tool.sh --help");
        assertEquals(ScriptMode.NONE, withFlag.mode);
        assertEquals(Collections.emptyList(), withFlag.queuedOptions);

        LaunchPlan withFileArg = ShellScriptOptionHelper.planCommand("sh /sdcard/tool.sh /sdcard/app.apk");
        assertEquals(ScriptMode.NONE, withFileArg.mode);

        LaunchPlan compound = ShellScriptOptionHelper.planCommand("sh /sdcard/menu.sh 1 && echo done");
        assertEquals(ScriptMode.NONE, compound.mode);
    }

    @Test
    public void promptDelayRejectsLoadingLogsAndMatchesSettledPrompts() {
        assertEquals(-1L, ShellScriptOptionHelper.computePromptDelayMs(
                "Downloading payload...", ScriptMode.INTERACTIVE_ONLY));
        assertEquals(-1L, ShellScriptOptionHelper.computePromptDelayMs(
                "Done [OK]", ScriptMode.INTERACTIVE_ONLY));
        assertEquals(-1L, ShellScriptOptionHelper.computePromptDelayMs(
                "[12:34] Still starting up:\n", ScriptMode.INTERACTIVE_ONLY));
        assertEquals(-1L, ShellScriptOptionHelper.computePromptDelayMs(
                "https://github.com/midopop-ux", ScriptMode.INTERACTIVE_ONLY));

        assertTrue(ShellScriptOptionHelper.computePromptDelayMs(
                "\u001B[32m1) Build\u001B[0m\nEnter option (default: 1r): ",
                ScriptMode.INTERACTIVE_ONLY) > 0);
        assertTrue(ShellScriptOptionHelper.computePromptDelayMs(
                "Choose variant:\n", ScriptMode.FALLBACK_PROMPT_ONLY) > 0);
        assertTrue(ShellScriptOptionHelper.computePromptDelayMs(
                "Confirm [y/n]", ScriptMode.INTERACTIVE_ONLY) > 0);
        assertTrue(ShellScriptOptionHelper.computePromptDelayMs(
                "1) Release\n2) Debug\n", ScriptMode.INTERACTIVE_ONLY) > 0);
        assertEquals(-1L, ShellScriptOptionHelper.computePromptDelayMs(
                "1) Release\n2) Debug\n", ScriptMode.FALLBACK_PROMPT_ONLY));
    }

    @Test
    public void commentStrippingIgnoresInlineCommentsWhilePreservingDollarHash() {
        String inlineCommentMenu = "#!/bin/sh\necho 'menu' # example $1 ignored\nread choice\n";
        LaunchPlan menuPlan = ShellScriptOptionHelper.planCommand("sh /tmp/m.sh 2", inlineCommentMenu);
        assertEquals(ScriptMode.INTERACTIVE_ONLY, menuPlan.mode);
        assertEquals(Collections.singletonList("2"), menuPlan.queuedOptions);

        String dollarHashCli = "#!/bin/sh\nif [ $# -gt 0 ]; then echo \"$1\"; fi\n";
        LaunchPlan cliPlan = ShellScriptOptionHelper.planCommand("sh /tmp/cli.sh 1rt", dollarHashCli);
        assertEquals(ScriptMode.CLI_ARGS, cliPlan.mode);
        assertFalse(cliPlan.hasQueuedOptions());
    }
}
