package io.github.abdu.feature.system.shell;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.system.shell.TerminalKeyMapper;
import io.github.abdu.feature.system.shell.TerminalRunState;

public class TerminalRunStateTest {
    @Test
    public void resetsPreviousExitAndRetainsActualNonzeroExit() {
        TerminalRunState state = new TerminalRunState();
        long first = state.start();
        assertEquals(Integer.valueOf(0), state.finish(first, 0));
        long second = state.start();
        assertNull(state.exitCode());
        assertTrue(state.shouldRun(second));
        assertEquals(Integer.valueOf(127), state.finish(second, 127));
        assertFalse(state.shouldRun(second));
    }

    @Test
    public void earlyLaunchFailuresCannotRetainAnOldSuccess() {
        TerminalRunState state = new TerminalRunState();
        state.finish(state.start(), 0);
        long failed = state.start();
        assertNull(state.exitCode());
        assertEquals(Integer.valueOf(-1), state.finish(failed, null));
        assertEquals(Integer.valueOf(-1), state.exitCode());
    }

    @Test
    public void cancellationBeforeLaunchPreventsLaunchAndWinsOverLaterSuccessOrFailure() {
        for (Integer result : new Integer[]{0, 137, null}) {
            TerminalRunState state = new TerminalRunState();
            long id = state.start();
            assertTrue(state.cancel(id));
            assertFalse(state.shouldRun(id));
            assertFalse(state.cancel(id));
            assertEquals(Integer.valueOf(130), state.exitCode());
            assertEquals(Integer.valueOf(130), state.finish(id, result));
        }
    }

    @Test
    public void staleCompletionAndCancellationCannotAffectANewerRun() {
        TerminalRunState state = new TerminalRunState();
        long old = state.start();
        state.finish(old, 0);
        long current = state.start();
        assertFalse(state.cancel(old));
        assertNull(state.finish(old, 99));
        assertNull(state.exitCode());
        assertTrue(state.shouldRun(current));
        assertEquals(Integer.valueOf(7), state.finish(current, 7));
        assertNull(state.finish(current, 0));
        assertFalse(state.cancel(current));
        assertEquals(Integer.valueOf(7), state.exitCode());
    }

    @Test(expected = IllegalStateException.class)
    public void aCancelledRunMustFinishCleanupBeforeAnotherCanStart() {
        TerminalRunState state = new TerminalRunState();
        state.cancel(state.start());
        state.start();
    }

    @Test(timeout = 15000)
    public void sendsModifiedKeyBytesToAProcessAndReportsItsExit() throws Exception {
        TerminalRunState state = new TerminalRunState();
        long id = state.start();
        Process process = startChild("keys");
        try {
            String keys = TerminalKeyMapper.escapeSequenceFor(TerminalKeyMapper.Key.LEFT, true, true);
            process.getOutputStream().write(keys.getBytes(StandardCharsets.UTF_8));
            process.getOutputStream().close();
            assertTrue("Child process failed to exit", process.waitFor(10, TimeUnit.SECONDS));
            assertEquals(Integer.valueOf(17), state.finish(id, process.exitValue()));
        } finally {
            process.destroy();
        }
    }

    @Test(timeout = 15000)
    public void cancellationOfARunningProcessRemainsCancelledAfterItExits() throws Exception {
        TerminalRunState state = new TerminalRunState();
        long id = state.start();
        Process process = startChild("wait");
        try {
            assertEquals('R', process.getInputStream().read());
            assertTrue(state.cancel(id));
            process.destroy();
            assertTrue("Cancelled child failed to exit", process.waitFor(10, TimeUnit.SECONDS));
            assertEquals(Integer.valueOf(130), state.finish(id, process.exitValue()));
        } finally {
            process.destroy();
        }
    }

    private static Process startChild(String mode) throws Exception {
        String executable = File.separatorChar == '\\' ? "java.exe" : "java";
        // The child uses only JDK classes; avoid Gradle's potentially oversized worker classpath.
        String testClasses = new File(Child.class.getProtectionDomain()
                .getCodeSource().getLocation().toURI()).getPath();
        return new ProcessBuilder(new File(System.getProperty("java.home"), "bin/" + executable).getPath(),
                "-cp", testClasses, Child.class.getName(), mode).start();
    }

    public static class Child {
        public static void main(String[] args) throws Exception {
            if ("wait".equals(args[0])) {
                System.out.write('R');
                System.out.flush();
                System.in.read();
            } else {
                String received = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
                System.exit("\u001B[1;7D".equals(received) ? 17 : 1);
            }
        }
    }
}
