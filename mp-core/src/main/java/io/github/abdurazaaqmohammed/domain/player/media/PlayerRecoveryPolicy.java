package io.github.abdurazaaqmohammed.domain.player.media;

/**
 * Pure decisions for software-decoder consent and deferred decoder retry.
 * This class has no Android types. It keeps no state. Callers pass the
 * current facts on every call. The activity keeps playback IO, codec
 * plumbing, dialogs, and lifecycle flags.
 *
 * Ordering rule: the activity resolves a deferred retry before it re-offers
 * consent on error. Both checks run on resume, after PiP reconciliation.
 */
public final class PlayerRecoveryPolicy {

    private PlayerRecoveryPolicy() {
    }

    /** What to do after a codec load or download succeeds. */
    public enum RetryDisposition {
        /** Restart playback with the software decoder now. */
        RETRY_NOW,
        /** The UI is hidden. Retry at the next resume. */
        DEFER,
        /** The queue moved on or playback stopped. Never retry. */
        DROP
    }

    /** What to do with a deferred retry when the activity resumes. */
    public enum ResumeDecision {
        /** No deferred retry is pending. */
        NO_PENDING,
        /** Retry the deferred item now. */
        RETRY,
        /** The deferred item is stale. Drop it without retrying. */
        DROP
    }

    /**
     * True when the consent dialog may be offered for the current item.
     * The session keeps its own prompted-item latch. After this gate passes,
     * call {@link PlayerSessionPort#markSoftwareDecoderPrompted(PlayerQueueItem)}
     * and record the offer only when that call returns true.
     */
    public static boolean shouldOfferConsent(
            boolean codecPackLoaded, boolean codecPackInstalled,
            boolean codecBusy, boolean pipActive,
            PlayerQueueItem currentItem, PlayerQueueItem promptedItem,
            boolean canRetryWithSoftwareDecoder, boolean activityAlive) {
        // The session loads cached codecs automatically, including after a
        // process restart. Only a missing pack needs download consent.
        if (codecPackLoaded || codecPackInstalled) return false;
        return !codecBusy && !pipActive
                && currentItem != null && !currentItem.equals(promptedItem)
                && canRetryWithSoftwareDecoder && activityAlive;
    }

    /** True when the offered item is still the current item. */
    public static boolean offerStillValid(PlayerQueueItem offered, PlayerQueueItem currentItem) {
        return offered != null && offered.equals(currentItem);
    }

    /**
     * Decide what to do after a codec load succeeds for the requested item.
     * A download may outlive a queue change. Never restart a different item.
     */
    public static RetryDisposition afterCodecLoad(
            PlayerQueueItem requested, PlayerQueueItem currentItem,
            PlayerPlaybackState playbackState, boolean uiVisible,
            boolean videoBackgroundPlay) {
        if (!offerStillValid(requested, currentItem)) return RetryDisposition.DROP;
        if (playbackState == PlayerPlaybackState.STOPPED) return RetryDisposition.DROP;
        if (uiVisible || !requested.isVideo || videoBackgroundPlay) return RetryDisposition.RETRY_NOW;
        return RetryDisposition.DEFER;
    }

    /**
     * Decide the resume-time retry for the pending item. The caller clears
     * the pending latch for every result, including RETRY and DROP.
     */
    public static ResumeDecision resumeDeferredRetry(
            PlayerQueueItem pendingItem, PlayerQueueItem currentItem,
            PlayerPlaybackState playbackState) {
        if (pendingItem == null) return ResumeDecision.NO_PENDING;
        if (pendingItem.equals(currentItem) && playbackState != PlayerPlaybackState.STOPPED) {
            return ResumeDecision.RETRY;
        }
        return ResumeDecision.DROP;
    }

    /** True when a resume in this state should re-offer consent. */
    public static boolean shouldOfferOnError(PlayerPlaybackState playbackState) {
        return playbackState == PlayerPlaybackState.ERROR;
    }
}