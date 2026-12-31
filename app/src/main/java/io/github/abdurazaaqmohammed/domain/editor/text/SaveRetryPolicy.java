package io.github.abdurazaaqmohammed.domain.editor.text;

/**
 * Pure decision rules for the text-save retry flow.
 *
 * <p>A direct write can fail on a read-only grant or on a volume that denies
 * writes. The policy decides whether to retry through the elevated backend,
 * to give up and show the fallback dialog, or to accept an elevated copy as
 * verified. The activity keeps all save IO, elevation plumbing, and UI.</p>
 */
public final class SaveRetryPolicy {

    /** Result of the escalation decision after a direct write failure. */
    public enum Outcome {
        /** Retry the write through the elevated backend. */
        ESCALATE,
        /** Give up on the direct target; show the fallback dialog. */
        GIVE_UP
    }

    private SaveRetryPolicy() {
    }

    /**
     * Decide the retry path after a direct write failure.
     * Three gates must pass before an escalation. The editor must be alive.
     * The tab must map to a real file. The elevated backend must be on.
     * Check the gates in this order: alive, real file, elevated backend.
     */
    public static Outcome decide(boolean editorAlive, boolean hasRealFile,
            boolean elevatedBackendOn) {
        return editorAlive && hasRealFile && elevatedBackendOn
                ? Outcome.ESCALATE : Outcome.GIVE_UP;
    }

    /** An elevated copy counts as saved only when the target exists. */
    public static boolean copyVerified(boolean targetExistsAfterCopy) {
        return targetExistsAfterCopy;
    }

    /** A provider target without a file path is a read-only provider. */
    public static boolean isReadOnlyProvider(boolean hasNoFilePath, boolean hasUri) {
        return hasNoFilePath && hasUri;
    }
}