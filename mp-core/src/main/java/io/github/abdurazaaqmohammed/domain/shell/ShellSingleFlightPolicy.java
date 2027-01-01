package io.github.abdurazaaqmohammed.domain.shell;

/**
 * Single-flight gate for interactive shell commands.
 *
 * <p>Rule: at most one command is in flight while a process runs or a safety
 * confirmation is pending. A second command may start only when no process
 * runs and no confirmation window is open.</p>
 *
 * <p>The confirmation window has no time-based expiry. The safety dialog owns
 * release through accept or reject. The UI drives all transitions. This class
 * holds no Android types.</p>
 */
public final class ShellSingleFlightPolicy {

    private boolean confirmationPending;

    /**
     * Decides whether a new command may start, then opens its confirmation
     * window. Returns false when a process runs or a confirmation is pending.
     *
     * @param processRunning true when a shell process is still running
     */
    public synchronized boolean beginIfIdle(boolean processRunning) {
        if (processRunning || confirmationPending) {
            return false;
        }
        confirmationPending = true;
        return true;
    }

    /** Releases the window after the user accepts execution. */
    public synchronized void onConfirmationAccepted() {
        confirmationPending = false;
    }

    /** Releases the window after the user rejects or dismisses execution. */
    public synchronized void onConfirmationRejected() {
        confirmationPending = false;
    }
}