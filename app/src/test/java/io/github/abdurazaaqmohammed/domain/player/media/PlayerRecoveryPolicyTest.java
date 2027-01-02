package io.github.abdurazaaqmohammed.domain.player.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.player.media.PlayerPlaybackState;
import io.github.abdu.domain.player.media.PlayerQueueItem;
import io.github.abdu.domain.player.media.PlayerRecoveryPolicy;

/** Truth-table tests for the software-decoder consent and retry rules. */
public class PlayerRecoveryPolicyTest {

    private static PlayerQueueItem item(String uri, boolean video) {
        return new PlayerQueueItem(uri, null, "t", null, null, 10_000L, video);
    }

    @Test
    public void consentRequiresMissingPackAndFreshItem() {
        PlayerQueueItem current = item("u1", true);
        PlayerQueueItem prompted = item("u1", true); // value-equal to current
        // Pack already available: no consent path, loaded or installed.
        assertFalse(PlayerRecoveryPolicy.shouldOfferConsent(
                true, false, false, false, current, null, true, true));
        assertFalse(PlayerRecoveryPolicy.shouldOfferConsent(
                false, true, false, false, current, null, true, true));
        // Busy, PiP, null item, prompted latch, no software retry, dead UI.
        assertFalse(PlayerRecoveryPolicy.shouldOfferConsent(
                false, false, true, false, current, null, true, true));
        assertFalse(PlayerRecoveryPolicy.shouldOfferConsent(
                false, false, false, true, current, null, true, true));
        assertFalse(PlayerRecoveryPolicy.shouldOfferConsent(
                false, false, false, false, null, null, true, true));
        assertFalse(PlayerRecoveryPolicy.shouldOfferConsent(
                false, false, false, false, current, prompted, true, true));
        assertFalse(PlayerRecoveryPolicy.shouldOfferConsent(
                false, false, false, false, current, null, false, true));
        assertFalse(PlayerRecoveryPolicy.shouldOfferConsent(
                false, false, false, false, current, null, true, false));
        // Fresh missing pack: offer.
        assertTrue(PlayerRecoveryPolicy.shouldOfferConsent(
                false, false, false, false, current, null, true, true));
        // A different prompted item keeps the offer open.
        assertTrue(PlayerRecoveryPolicy.shouldOfferConsent(
                false, false, false, false, current, item("u2", true), true, true));
    }

    @Test
    public void offerValidityTracksCurrentItem() {
        PlayerQueueItem a = item("u1", true);
        PlayerQueueItem b = item("u2", true);
        assertFalse(PlayerRecoveryPolicy.offerStillValid(null, a));
        assertFalse(PlayerRecoveryPolicy.offerStillValid(a, null));
        assertFalse(PlayerRecoveryPolicy.offerStillValid(a, b));
        assertTrue(PlayerRecoveryPolicy.offerStillValid(a, item("u1", true)));
    }

    @Test
    public void codecLoadDropsStaleOrStoppedCases() {
        PlayerQueueItem requested = item("u1", true);
        assertEquals(PlayerRecoveryPolicy.RetryDisposition.DROP,
                PlayerRecoveryPolicy.afterCodecLoad(requested, item("u2", true),
                        PlayerPlaybackState.PLAYING, true, false));
        assertEquals(PlayerRecoveryPolicy.RetryDisposition.DROP,
                PlayerRecoveryPolicy.afterCodecLoad(requested, requested,
                        PlayerPlaybackState.STOPPED, true, false));
    }

    @Test
    public void codecLoadRetriesVisibleAudioOrBackgroundVideo() {
        PlayerQueueItem requested = item("u1", true);
        // Visible UI: retry now.
        assertEquals(PlayerRecoveryPolicy.RetryDisposition.RETRY_NOW,
                PlayerRecoveryPolicy.afterCodecLoad(requested, requested,
                        PlayerPlaybackState.PAUSED, true, false));
        // Audio item needs no surface: retry even when hidden.
        PlayerQueueItem audio = item("u3", false);
        assertEquals(PlayerRecoveryPolicy.RetryDisposition.RETRY_NOW,
                PlayerRecoveryPolicy.afterCodecLoad(audio, audio,
                        PlayerPlaybackState.PAUSED, false, false));
        // Hidden video with background play enabled: retry now.
        assertEquals(PlayerRecoveryPolicy.RetryDisposition.RETRY_NOW,
                PlayerRecoveryPolicy.afterCodecLoad(requested, requested,
                        PlayerPlaybackState.PAUSED, false, true));
        // Hidden video without background play: defer to resume.
        assertEquals(PlayerRecoveryPolicy.RetryDisposition.DEFER,
                PlayerRecoveryPolicy.afterCodecLoad(requested, requested,
                        PlayerPlaybackState.PAUSED, false, false));
    }

    @Test
    public void deferredRetryResolvesAtResume() {
        PlayerQueueItem pending = item("u1", true);
        assertEquals(PlayerRecoveryPolicy.ResumeDecision.NO_PENDING,
                PlayerRecoveryPolicy.resumeDeferredRetry(null, pending,
                        PlayerPlaybackState.PAUSED));
        assertEquals(PlayerRecoveryPolicy.ResumeDecision.RETRY,
                PlayerRecoveryPolicy.resumeDeferredRetry(pending, item("u1", true),
                        PlayerPlaybackState.PAUSED));
        assertEquals(PlayerRecoveryPolicy.ResumeDecision.DROP,
                PlayerRecoveryPolicy.resumeDeferredRetry(pending, pending,
                        PlayerPlaybackState.STOPPED));
        assertEquals(PlayerRecoveryPolicy.ResumeDecision.DROP,
                PlayerRecoveryPolicy.resumeDeferredRetry(pending, item("u2", true),
                        PlayerPlaybackState.PAUSED));
    }

    @Test
    public void errorStateReoffersConsent() {
        assertTrue(PlayerRecoveryPolicy.shouldOfferOnError(PlayerPlaybackState.ERROR));
        assertFalse(PlayerRecoveryPolicy.shouldOfferOnError(PlayerPlaybackState.PLAYING));
        assertFalse(PlayerRecoveryPolicy.shouldOfferOnError(PlayerPlaybackState.IDLE));
    }
}
