package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Pure decision policy for the sequential install queue.
 * Extracted verbatim from ApkInstallDialogHelper.installStandardOne
 * (session-id matching, single-shot latch, cancel classification,
 * resubmission decision). The class keeps no Android dependencies and
 * imports nothing.
 */
public final class InstallQueuePolicy {

    /** Sentinel for "no PackageInstaller session assigned yet". */
    public static final int NO_SESSION_ID = -1;

    /**
     * Copied from android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED.
     * The constant value travels as a plain int so the domain stays Android-free.
     */
    public static final int STATUS_FAILURE_ABORTED = -3;

    /** What the queue caller must do after a decision. */
    public enum Outcome {
        /** The event is not for this item or a duplicate: do nothing. */
        IGNORE,
        /** The item is complete: record the bucket, then process index + 1. */
        ADVANCE
    }

    /** Result bucket for a completed item. */
    public enum Bucket {
        SUCCEEDED,
        FAILED,
        CANCELLED
    }

    /** Immutable decision returned by the policy methods. */
    public static final class Decision {
        /** IGNORE when the event must be dropped, ADVANCE when the queue moves on. */
        public final Outcome outcome;
        /** Result bucket; null when outcome is IGNORE. */
        public final Bucket bucket;
        /** Failure reason text; non-null only when bucket is FAILED. */
        public final String failureReason;

        private Decision(Outcome outcome, Bucket bucket, String failureReason) {
            this.outcome = outcome;
            this.bucket = bucket;
            this.failureReason = failureReason;
        }
    }

    private InstallQueuePolicy() {
    }

    /**
     * Decides what a broadcast install result means for the current queue item.
     * Mirrors the receiver in ApkInstallDialogHelper.installStandardOne:
     * an event with no expected session is ignored, a broadcast carrying a
     * different session id is ignored, and the single-shot latch rejects a
     * second completion for the same item. Classification order is preserved:
     * cancel request first, then success, then ABORTED status, then failure.
     *
     * @param expectedSessionId session id this item waits for, or NO_SESSION_ID
     * @param receivedSessionId session id carried by the broadcast, or NO_SESSION_ID
     * @param itemCompleted true when the single-shot latch is already taken
     * @param cancelRequested true when the user stopped the queue or paused it
     * @param success install success flag from the broadcast
     * @param status PackageInstaller status code from the broadcast
     * @param message status message from the broadcast, may be null
     * @param failureFallback label shown when the status message is empty
     */
    public static Decision onSessionResult(int expectedSessionId, int receivedSessionId,
                                           boolean itemCompleted, boolean cancelRequested,
                                           boolean success, int status,
                                           String message, String failureFallback) {
        // No session assigned yet, or the broadcast belongs to another item.
        if (expectedSessionId == NO_SESSION_ID) return ignore();
        if (receivedSessionId != NO_SESSION_ID && receivedSessionId != expectedSessionId) {
            return ignore();
        }
        // Single-shot latch: only the first completion of an item decides.
        if (itemCompleted) return ignore();
        Bucket bucket;
        String reason = null;
        if (cancelRequested) {
            bucket = Bucket.CANCELLED;
        } else if (success) {
            bucket = Bucket.SUCCEEDED;
        } else if (status == STATUS_FAILURE_ABORTED) {
            bucket = Bucket.CANCELLED;
        } else {
            bucket = Bucket.FAILED;
            reason = (message != null && !message.isEmpty()) ? message : failureFallback;
        }
        return new Decision(Outcome.ADVANCE, bucket, reason);
    }

    /**
     * Decides the outcome when the standard-install worker throws before any
     * broadcast arrives. Mirrors the catch block in installStandardOne:
     * a stop request, a cancelled progress control, or a cancellation
     * exception classifies as CANCELLED; anything else is FAILED.
     *
     * @param cancelRequested true when the queue was stopped or cancelled
     * @param message exception message, may be null
     * @param failureFallback label shown when the message is empty
     */
    public static Decision onFailure(boolean cancelRequested, String message, String failureFallback) {
        if (cancelRequested) {
            return new Decision(Outcome.ADVANCE, Bucket.CANCELLED, null);
        }
        String reason = (message != null && !message.isEmpty()) ? message : failureFallback;
        return new Decision(Outcome.ADVANCE, Bucket.FAILED, reason);
    }

    private static Decision ignore() {
        return new Decision(Outcome.IGNORE, null, null);
    }
}