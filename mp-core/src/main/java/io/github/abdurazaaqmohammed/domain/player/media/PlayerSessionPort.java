package io.github.abdurazaaqmohammed.domain.player.media;

import java.util.List;

/**
 * Session port over the shared media playback engine.
 * Obtained through the composition root getter so UI code never touches the concrete manager.
 */
public interface PlayerSessionPort {
    /** Sentinel track index used for in-app rendered external subtitle cues. */
    int EXTERNAL_TRACK_INDEX = PlayerSubtitleTrack.EXTERNAL_TRACK_INDEX;

    // Playback transport
    void play();

    void pause();

    void playPause();

    void stop();

    void next();

    void previous();

    void seekTo(long positionMs);

    void skipForward();

    void skipBackward();

    // Queue management and item construction
    void playItem(PlayerQueueItem item);

    void playQueue(List<PlayerQueueItem> items, int startIndex);

    void addAndPlay(int index);

    void addItemToQueue(PlayerQueueItem item);

    void addItemsToQueue(List<PlayerQueueItem> items);

    void setQueueItems(List<PlayerQueueItem> items, int startIndex);

    void removeFromQueue(int index);

    void clearQueue();

    int getCurrentIndex();

    PlayerQueueItem getCurrentQueueItem();

    List<PlayerQueueItem> getQueueSnapshot();

    /** Builds a queue item with media metadata read for the given file path. */
    PlayerQueueItem buildItem(String filePath);

    /** Builds a queue item from the file path and extension without reading metadata. */
    PlayerQueueItem buildItemFast(String filePath);

    // State queries and modes
    PlayerPlaybackState getPlaybackState();

    boolean isPlaying();

    int getCurrentPosition();

    int getDuration();

    PlayerStateSnapshot getSnapshot();

    PlayerRepeatMode getPlayerRepeatMode();

    void setPlayerRepeatMode(PlayerRepeatMode mode);

    boolean isShuffle();

    void setShuffle(boolean shuffle);

    float getPlaybackSpeed();

    void setPlaybackSpeed(float speed);

    boolean isMuted();

    void setMuted(boolean mute);

    void setVolume(float left, float right);

    boolean isKeepScreenOn();

    void setKeepScreenOn(boolean keep);

    int getSkipDuration();

    void setSkipDuration(int ms);

    // A-B repeat
    boolean hasABRepeat();

    int getABRepeatA();

    int getABRepeatB();

    void setABRepeat(int a, int b);

    void clearABRepeat();

    // Video output and UI visibility
    boolean isPlayingVideo();

    /** Attaches a platform Surface object (or null to detach) for video output. */
    void setVideoSurface(Object surface);

    void markSurfaceChanging();

    int getLastVideoWidth();

    int getLastVideoHeight();

    boolean isVideoBackgroundPlay();

    void setVideoBackgroundPlay(boolean enable);

    void incrementUIVisible();

    void decrementUIVisible();

    boolean isUIVisible();

    // Decoder and codec-pack helpers
    boolean isUsingSoftwareDecoder();

    boolean canRetryWithSoftwareDecoder();

    boolean markSoftwareDecoderPrompted(PlayerQueueItem item);

    void retryWithSoftwareDecoder();

    void retryWithDeviceDecoder();

    boolean isCodecPackLoaded();

    boolean isCodecPackInstalled();

    // Subtitles
    List<PlayerSubtitleTrack> sessionSubtitleTracks();

    boolean isSubtitlesEnabled();

    void setSubtitlesEnabled(boolean enabled);

    boolean isSubtitleAutoLoad();

    void setSubtitleAutoLoad(boolean autoLoad);

    int getSubtitleDelayMs();

    void setSubtitleDelayMs(int delayMs);

    String getActiveSubtitleLabel();

    void selectSubtitleTrack(int playerTrackIndex);

    boolean setExternalSubtitle(String absPath);

    int getExternalCueCount();

    boolean hasExternalCues();

    // Session listener registration
    void addListener(PlayerSessionListener listener);

    void removeListener(PlayerSessionListener listener);
}
