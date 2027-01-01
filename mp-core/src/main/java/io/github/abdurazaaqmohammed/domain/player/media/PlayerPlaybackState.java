package io.github.abdurazaaqmohammed.domain.player.media;

/** Playback lifecycle states of the shared media session. */
public enum PlayerPlaybackState {
    IDLE,
    PREPARING,
    PLAYING,
    PAUSED,
    STOPPED,
    ENDED,
    ERROR
}
