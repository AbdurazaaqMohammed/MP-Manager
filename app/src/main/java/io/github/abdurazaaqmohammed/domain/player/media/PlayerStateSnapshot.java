package io.github.abdurazaaqmohammed.domain.player.media;

/** Immutable snapshot of the playback session state for UI rendering. */
public final class PlayerStateSnapshot {
    public final PlayerPlaybackState state;
    public final int positionMs;
    public final int durationMs;
    public final int currentIndex;
    public final int queueSize;
    public final PlayerQueueItem currentItem;
    public final boolean playingVideo;
    public final boolean shuffle;
    public final PlayerRepeatMode repeatMode;
    public final float playbackSpeed;

    public PlayerStateSnapshot(PlayerPlaybackState state, int positionMs, int durationMs,
                               int currentIndex, int queueSize, PlayerQueueItem currentItem,
                               boolean playingVideo, boolean shuffle,
                               PlayerRepeatMode repeatMode, float playbackSpeed) {
        this.state = state;
        this.positionMs = positionMs;
        this.durationMs = durationMs;
        this.currentIndex = currentIndex;
        this.queueSize = queueSize;
        this.currentItem = currentItem;
        this.playingVideo = playingVideo;
        this.shuffle = shuffle;
        this.repeatMode = repeatMode;
        this.playbackSpeed = playbackSpeed;
    }
}
