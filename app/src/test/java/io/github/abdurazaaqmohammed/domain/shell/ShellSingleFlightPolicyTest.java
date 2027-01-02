package io.github.abdurazaaqmohammed.domain.shell;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.shell.ShellSingleFlightPolicy;

public class ShellSingleFlightPolicyTest {

    private final ShellSingleFlightPolicy policy = new ShellSingleFlightPolicy();

    @Test
    public void beginIfIdle_idlePolicyAndNoProcess_startsCommand() {
        assertTrue(policy.beginIfIdle(false));
    }

    @Test
    public void beginIfIdle_processRunning_refusesCommand() {
        assertFalse(policy.beginIfIdle(true));
    }

    @Test
    public void beginIfIdle_confirmationPending_refusesSecondCommand() {
        assertTrue(policy.beginIfIdle(false));
        assertFalse(policy.beginIfIdle(false));
    }

    @Test
    public void onConfirmationAccepted_releasesWindow_nextCommandStarts() {
        assertTrue(policy.beginIfIdle(false));
        policy.onConfirmationAccepted();
        assertTrue(policy.beginIfIdle(false));
    }

    @Test
    public void onConfirmationRejected_releasesWindow_nextCommandStarts() {
        assertTrue(policy.beginIfIdle(false));
        policy.onConfirmationRejected();
        assertTrue(policy.beginIfIdle(false));
    }

    @Test
    public void releaseWithoutWindow_isIdempotent_andDoesNotOpenWindow() {
        policy.onConfirmationAccepted();
        policy.onConfirmationRejected();
        assertTrue(policy.beginIfIdle(false));
    }

    @Test
    public void rejectThenAccept_staysReleased() {
        assertTrue(policy.beginIfIdle(false));
        policy.onConfirmationRejected();
        policy.onConfirmationAccepted();
        assertTrue(policy.beginIfIdle(false));
    }
}