package io.github.abdurazaaqmohammed.domain.network;

/**
 * Pure rules for one FTP data transfer: settle event recording, the wait
 * bound, and the post-transfer integrity check.
 *
 * Keep FTP client IO, the wait itself, and all view binding in ui/.
 */
public final class FtpTransferPolicy {

    /** Maximum seconds a settle wait may run before it must give up. */
    public static final long SETTLE_TIMEOUT_SECONDS = 60L;

    /** Outcome of one settle wait. */
    public enum Outcome {
        /** The transfer reported success within the bound. */
        COMPLETED,
        /** The wait reached the bound without any settle result. */
        TIMED_OUT,
        /** A settle result arrived but it was a failure. */
        FAILED
    }

    /**
     * Records settle events for one transfer. Only a completed state marks
     * success. An error result only carries a message. A late error result
     * does not clear a completed state.
     */
    public static final class Completion {
        private boolean completed;
        private String failureMessage;

        /** Mark the transfer as finished with a completed state. */
        public void markCompleted() {
            completed = true;
        }

        /** Record the message an error result carried. */
        public void markFailed(String message) {
            failureMessage = message;
        }

        /** True when a completed state arrived. */
        public boolean isCompleted() {
            return completed;
        }

        /** The failure message, or null when no error arrived. */
        public String failureMessage() {
            return failureMessage;
        }
    }

    private FtpTransferPolicy() {}

    /**
     * Decide the outcome of one settle wait. A timed-out wait wins over any
     * recorded result.
     *
     * @param timedOut true when the wait reached {@link #SETTLE_TIMEOUT_SECONDS}
     *     without a settle result.
     * @param succeeded true when the transfer reported success.
     */
    public static Outcome decideSettle(boolean timedOut, boolean succeeded) {
        if (timedOut) return Outcome.TIMED_OUT;
        return succeeded ? Outcome.COMPLETED : Outcome.FAILED;
    }

    /**
     * True when a downloaded file is intact. It must exist as a file.
     * Its byte size must equal the expected remote size.
     */
    public static boolean isIntact(boolean outputIsFile, long outputLength, long expectedLength) {
        return outputIsFile && outputLength == expectedLength;
    }
}