package io.github.abdurazaaqmohammed.domain.player.media;

/** Receives playback, queue, video size, decoder hint, and subtitle notifications. */
public interface PlayerSessionListener {
    default void onStateChanged(PlayerPlaybackState newState) {}

    default void onPositionChanged(long positionMs, long durationMs) {}

    default void onTrackChanged(PlayerQueueItem item) {}

    default void onError(String message) {}

    default void onBufferUpdate(int percent) {}

    default void onSoftwareDecoderSuggested(PlayerQueueItem item) {}

    default void onVideoSizeChanged(int width, int height) {}

    /** Receives the active subtitle cue text; null or empty clears the cue. */
    default void onSubtitleCue(String text) {}

    /** Fires when the available subtitle track list changes. */
    default void onSubtitlesChanged() {}
}
