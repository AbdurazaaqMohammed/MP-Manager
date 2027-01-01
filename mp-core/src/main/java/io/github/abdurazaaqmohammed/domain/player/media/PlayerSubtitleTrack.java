package io.github.abdurazaaqmohammed.domain.player.media;

/** One selectable subtitle track, either embedded in the media or from an external sidecar file. */
public final class PlayerSubtitleTrack {
    /** Sentinel track index for in-app rendered external subtitle cues. */
    public static final int EXTERNAL_TRACK_INDEX = -100;

    /** Index passed back to selectSubtitleTrack(int). */
    public final int playerTrackIndex;
    public final String label;
    public final boolean external;

    public PlayerSubtitleTrack(int playerTrackIndex, String label, boolean external) {
        this.playerTrackIndex = playerTrackIndex;
        this.label = label;
        this.external = external;
    }
}
