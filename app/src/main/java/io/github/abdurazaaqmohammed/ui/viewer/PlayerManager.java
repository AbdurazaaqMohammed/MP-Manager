package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.view.Surface;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerPlaybackState;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerQueueItem;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerRepeatMode;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionListener;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionPort;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerStateSnapshot;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSubtitleTrack;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.settings.main.ListPrefsPort;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.ui.player.media.MusicService;

public class PlayerManager implements PlayerSessionPort {

    public enum RepeatMode { OFF, ONE, ALL }
    public enum PlayState { IDLE, PREPARING, PLAYING, PAUSED, STOPPED, ENDED, ERROR }

    private static PlayerManager instance;

    private final Context appContext;
    private PlaybackEngine mediaPlayer;
    private final java.util.Set<String> softwarePaths = new java.util.HashSet<>();
    private boolean softwareRetryAvailable;
    private String softwarePromptedPath;
    private int playGeneration;
    private int softwareLoadGeneration = -1;
    private PlayState state = PlayState.IDLE;
    private List<MediaItem> queue = new ArrayList<>();
    private int currentIndex = -1;
    private RepeatMode repeatMode = RepeatMode.OFF;
    private boolean shuffle;
    private boolean keepScreenOn = true;
    private float playbackSpeed = 1f;
    private float volumeLeft = 1f;
    private float volumeRight = 1f;
    private boolean isMuted;
    private int skipDuration = 10000;
    private Surface videoSurface;
    private long lastSurfaceChangeMs;
    private long playbackStartedMs;
    private boolean isVideo;
    private int lastVideoWidth;
    private int lastVideoHeight;
    private int resumePosition;
    private boolean videoBackgroundPlay;
    private int uiVisibleCount;

    private int abRepeatA = -1;
    private int abRepeatB = -1;

    private final AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private boolean hasAudioFocus;

    private final Handler handler = AppExecutors.mainHandler();
    private final List<PlaybackCallback> callbacks = new ArrayList<>();
    private final List<PlayerSessionListener> sessionListeners = new ArrayList<>();
    private final Random random = new Random();
    private List<Integer> shuffleOrder;

    public interface PlaybackCallback {
        void onStateChanged(PlayState newState);
        void onProgress(int position, int duration);
        void onMediaItemChanged(MediaItem item);
        void onError(String message);
        void onBufferUpdate(int percent);
        default void onSoftwareDecoderSuggested(MediaItem item) {}
    }

    /** One selectable subtitle track (embedded or external sidecar). */
    public static class SubtitleTrack {
        /** Index for {@link PlayerManager#selectSubtitleTrack(int)}. */
        public final int playerTrackIndex;
        public final String label;
        public final boolean external;

        public SubtitleTrack(int playerTrackIndex, String label, boolean external) {
            this.playerTrackIndex = playerTrackIndex;
            this.label = label;
            this.external = external;
        }
    }

    /** Receives subtitle cues (null/empty clears) and track-list changes. */
    public interface SubtitleListener {
        void onSubtitleCue(String text);
        void onSubtitleTracksChanged();
    }

    /** Sentinel track index used for in-app rendered external cues. */
    public static final int EXTERNAL_TRACK_INDEX = -100;

    private final List<SubtitleListener> subtitleListeners = new ArrayList<>();
    private final List<SubtitleTrack> subtitleTracks = new ArrayList<>();
    private boolean subtitlesEnabled = true;
    private boolean subtitleAutoLoad = true;
    private int subtitleDelayMs;
    private int selectedSubtitleTrack = -1;
    private String manualExternalSubtitle;
    private String manualExternalForPath;
    private String activeExternalLabel;
    private List<SubtitleUtil.Cue> externalCues = new ArrayList<>();
    private String externalCuesForPath;
    private String lastExternalCue;
    private int externalParseGen;

    public void registerSubtitleListener(SubtitleListener l) {
        if (l != null && !subtitleListeners.contains(l)) subtitleListeners.add(l);
    }

    public void unregisterSubtitleListener(SubtitleListener l) {
        subtitleListeners.remove(l);
    }

    private void notifySubtitleCue(String text) {
        for (SubtitleListener l : new ArrayList<>(subtitleListeners)) {
            try {
                l.onSubtitleCue(text);
            } catch (Exception ignored) {
            }
        }
        for (PlayerSessionListener l : new ArrayList<>(sessionListeners)) {
            try {
                l.onSubtitleCue(text);
            } catch (Exception ignored) {
            }
        }
    }

    private void notifySubtitleTracksChanged() {
        for (SubtitleListener l : new ArrayList<>(subtitleListeners)) {
            try {
                l.onSubtitleTracksChanged();
            } catch (Exception ignored) {
            }
        }
        for (PlayerSessionListener l : new ArrayList<>(sessionListeners)) {
            try {
                l.onSubtitlesChanged();
            } catch (Exception ignored) {
            }
        }
    }

    public List<SubtitleTrack> getSubtitleTracks() {
        if (mediaPlayer != null && mediaPlayer.isSoftware()) refreshSubtitleTracks(mediaPlayer, -1, null);
        return new ArrayList<>(subtitleTracks);
    }

    public boolean isSubtitlesEnabled() {
        return subtitlesEnabled;
    }

    public void setSubtitlesEnabled(boolean enabled) {
        subtitlesEnabled = enabled;
        if (!enabled && mediaPlayer != null) mediaPlayer.disableSoftwareSubtitles();
        saveSettings();
        if (!enabled) {
            lastExternalCue = null;
            notifySubtitleCue(null);
        } else {
            updateExternalCue(true);
        }
    }

    public boolean isSubtitleAutoLoad() {
        return subtitleAutoLoad;
    }

    public void setSubtitleAutoLoad(boolean autoLoad) {
        subtitleAutoLoad = autoLoad;
        saveSettings();
        if (autoLoad) {
            MediaItem item = getCurrentItem();
            PlaybackEngine mp = mediaPlayer;
            if (item != null && item.isVideo && mp != null
                    && (state == PlayState.PLAYING || state == PlayState.PAUSED
                        || state == PlayState.PREPARING)) {
                maybeAutoLoadExternal(item);
            }
        }
    }

    public int getSubtitleDelayMs() {
        return subtitleDelayMs;
    }

    public void setSubtitleDelayMs(int delayMs) {
        subtitleDelayMs = Math.max(-5000, Math.min(5000, delayMs));
        if (mediaPlayer != null) mediaPlayer.setSubtitleDelay(subtitleDelayMs);
        saveSettings();
        updateExternalCue(true);
    }

    public String getActiveSubtitleLabel() {
        for (SubtitleTrack t : subtitleTracks) {
            if (t.playerTrackIndex == selectedSubtitleTrack) return t.label;
        }
        return null;
    }

    /** Selects an embedded track, or {@link #EXTERNAL_TRACK_INDEX} for sidecar. */
    public void selectSubtitleTrack(int playerTrackIndex) {
        if (playerTrackIndex == EXTERNAL_TRACK_INDEX) {
            if (hasExternalCues()) {
                selectedSubtitleTrack = EXTERNAL_TRACK_INDEX;
                subtitlesEnabled = true;
                saveSettings();
                deselectEmbeddedTracks();
                updateExternalCue(true);
                notifySubtitleTracksChanged();
            }
            return;
        }
        selectedSubtitleTrack = playerTrackIndex;
        subtitlesEnabled = true;
        saveSettings();
        PlaybackEngine mp = mediaPlayer;
        if (mp != null && playerTrackIndex >= 0) {
            try {
                mp.selectTrack(playerTrackIndex);
            } catch (Exception ignored) {
            }
        }
        if (playerTrackIndex >= 0) {
            lastExternalCue = null;
        }
        updateExternalCue(true);
    }

    /** Deselects framework subtitle tracks so external cues render alone. */
    private void deselectEmbeddedTracks() {
        PlaybackEngine mp = mediaPlayer;
        if (mp == null) return;
        mp.disableSoftwareSubtitles();
        try {
            MediaPlayer.TrackInfo[] infos = mp.getTrackInfo();
            if (infos == null) return;
            for (int i = 0; i < infos.length; i++) {
                int type = infos[i].getTrackType();
                if (type == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT
                        || type == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE) {
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                            mp.deselectTrack(i);
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Uses an external subtitle file for the current video. Cues are parsed
     * in-app and rendered against the playback clock (SRT/VTT/ASS/SSA/SUB).
     * Returns false when the file can't be used. The parsed cue count is
     * reported via {@link #getExternalCueCount()}.
     */
    public boolean setExternalSubtitle(String absPath) {
        MediaItem item = getCurrentItem();
        if (item == null || !item.isVideo || absPath == null) return false;
        if (!canUseSubtitlePath(absPath)) return false;
        File f = new File(absPath);
        manualExternalSubtitle = absPath;
        manualExternalForPath = item.path;
        activeExternalLabel = f.getName();
        subtitlesEnabled = true;
        saveSettings();
        loadExternalCuesAsync(absPath, true);
        return true;
    }

    private String logicalPathFor(String path) {
        if (path == null) return null;
        try {
            String origin = PrivilegeManager.Staging.originOf(path);
            if (origin != null && !origin.isEmpty()) return origin;
        } catch (Exception ignored) {
        }
        return path;
    }

    private boolean canUseSubtitlePath(String absPath) {
        if (absPath == null) return false;
        File f = new File(absPath);
        if (!SubtitleUtil.isSupportedExternal(f.getName())) return false;
        if (PrivilegeManager.Staging.canReadDirectly(f)) return true;
        if (PrivilegeManager.Staging.isStagingPath(appContext, absPath)) return true;
        try {
            if (PrivilegeManager.Files.fileOpsOn(appContext)) {
                return PrivilegeManager.Files.isFile(appContext, absPath);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /** Number of parsed external cues for the current file (0 when none). */
    public int getExternalCueCount() {
        synchronized (this) {
            return externalCues == null ? 0 : externalCues.size();
        }
    }

    public boolean hasExternalCues() {
        return getExternalCueCount() > 0;
    }

    /** Parses external cues off the calling thread, then activates them. */
    private void loadExternalCuesAsync(final String absPath, final boolean select) {
        final int gen = ++externalParseGen;
        AppExecutors.io().execute(() -> {
            List<SubtitleUtil.Cue> cues = new ArrayList<>();
            try {
                File readable = PrivilegeManager.Staging.ensureReadable(appContext, new File(absPath));
                if (readable != null && readable.isFile() && readable.canRead()) {
                    cues = SubtitleUtil.parse(readable);
                }
            } catch (Exception e) {
                cues = new ArrayList<>();
            }
            final List<SubtitleUtil.Cue> parsed = cues;
            handler.post(() -> {
                if (gen != externalParseGen) return;
                synchronized (PlayerManager.this) {
                    externalCues = new ArrayList<>(parsed);
                    externalCuesForPath = absPath;
                }
                lastExternalCue = null;
                if (select && !parsed.isEmpty()) {
                    selectedSubtitleTrack = EXTERNAL_TRACK_INDEX;
                    subtitlesEnabled = true;
                    saveSettings();
                    deselectEmbeddedTracks();
                }
                PlaybackEngine mp = mediaPlayer;
                if (mp != null) refreshSubtitleTracks(mp, -1, null);
                else notifySubtitleTracksChanged();
                updateExternalCue(true);
            });
        });
    }

    /** Rebuilds the track list; external sidecar is always listed first. */
    private void refreshSubtitleTracks(PlaybackEngine mp, int externalIndex, String externalLabel) {
        List<SubtitleTrack> tracks = new ArrayList<>();
        String extLabel = externalLabel != null ? externalLabel : activeExternalLabel;
        if (hasExternalCues() && extLabel != null) {
            tracks.add(new SubtitleTrack(EXTERNAL_TRACK_INDEX, extLabel, true));
        }
        tracks.addAll(mp.softwareSubtitleTracks());
        try {
            MediaPlayer.TrackInfo[] infos = mp.getTrackInfo();
            if (infos != null) {
                for (int i = 0; i < infos.length; i++) {
                    int type = infos[i].getTrackType();
                    if (type != MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT
                            && type != MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE) {
                        continue;
                    }
                    boolean isExt = i == externalIndex;
                    String label = null;
                    if (label == null) {
                        String lang = null;
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                            try {
                                lang = infos[i].getLanguage();
                            } catch (Exception ignored) {
                            }
                        }
                        label = (lang == null || lang.isEmpty() || "und".equals(lang))
                                ? "Track " + (tracks.size() + 1) : lang;
                    }
                    tracks.add(new SubtitleTrack(i, label, isExt));
                }
            }
        } catch (Exception ignored) {
        }
        subtitleTracks.clear();
        subtitleTracks.addAll(tracks);
        boolean selectionValid = selectedSubtitleTrack == EXTERNAL_TRACK_INDEX
                ? hasExternalCues() : selectedSubtitleTrack < 0;
        for (SubtitleTrack t : tracks) {
            if (t.playerTrackIndex == selectedSubtitleTrack) {
                selectionValid = true;
                break;
            }
        }
        if (!selectionValid) selectedSubtitleTrack = -1;
        notifySubtitleTracksChanged();
    }

    private void resetSubtitlesForNewItem() {
        subtitleTracks.clear();
        selectedSubtitleTrack = -1;
        activeExternalLabel = null;
        lastExternalCue = null;
        externalParseGen++;
        synchronized (this) {
            externalCues = new ArrayList<>();
            externalCuesForPath = null;
        }
        handler.post(() -> notifySubtitleCue(null));
        notifySubtitleTracksChanged();
    }

    /** Renders the external cue for the current clock (no-op when inactive). */
    private void updateExternalCue(boolean force) {
        if (!subtitlesEnabled || selectedSubtitleTrack != EXTERNAL_TRACK_INDEX
                || !hasExternalCues()) {
            if (force && lastExternalCue != null) {
                lastExternalCue = null;
                handler.post(() -> notifySubtitleCue(null));
            } else if (force && selectedSubtitleTrack != EXTERNAL_TRACK_INDEX
                    && subtitlesEnabled) {
                // Embedded path drives cues via the timed-text listener.
            }
            return;
        }
        List<SubtitleUtil.Cue> cues;
        synchronized (this) {
            cues = new ArrayList<>(externalCues);
        }
        int pos = getCurrentPosition();
        String cue = SubtitleUtil.cueAt(cues, pos, subtitleDelayMs);
        if (cue == null ? lastExternalCue != null
                : !cue.equals(lastExternalCue)) {
            lastExternalCue = cue;
            final String out = cue;
            handler.post(() -> notifySubtitleCue(out));
        }
    }

    /**
     * Loads the manual pick (for this video) or the best same-name sidecar.
     * Called once the player is prepared so the track list is complete.
     */
    private void maybeAutoLoadExternal(MediaItem item) {
        if (item == null || !item.isVideo || item.path == null) return;
        String manual = null;
        if (manualExternalSubtitle != null && item.path.equals(manualExternalForPath)) {
            if (canUseSubtitlePath(manualExternalSubtitle)) {
                manual = manualExternalSubtitle;
            }
        }
        if (manual != null) {
            synchronized (this) {
                if (!manual.equals(externalCuesForPath) || !hasExternalCues()) {
                    activeExternalLabel = new File(manual).getName();
                    loadExternalCuesAsync(manual, true);
                }
            }
            return;
        }
        if (!subtitleAutoLoad) return;
        synchronized (this) {
            if (hasExternalCues() && externalCuesForPath != null) return;
        }
        // Scan the video directory off the main thread.
        final String videoPath = item.path;
        final String logicalVideoPath = logicalPathFor(videoPath);
        final int gen = externalParseGen;
        AppExecutors.io().execute(() -> {
            List<File> sidecars;
            if (logicalVideoPath != null && !logicalVideoPath.equals(videoPath)) {
                File logicalVideo = new File(logicalVideoPath);
                File dir = logicalVideo.getParentFile();
                File[] siblings = null;
                try {
                    if (dir != null && PrivilegeManager.Files.fileOpsOn(appContext)) {
                        siblings = PrivilegeManager.Files.listWithStat(appContext, dir.getAbsolutePath());
                    }
                } catch (Exception ignored) {
                }
                sidecars = SubtitleUtil.findSidecars(logicalVideo.getName(), siblings);
            } else {
                sidecars = SubtitleUtil.findSidecars(videoPath);
            }
            handler.post(() -> {
                if (gen != externalParseGen) return;
                MediaItem cur = getCurrentItem();
                if (cur == null || !videoPath.equals(cur.path)) return;
                if (!subtitleAutoLoad || hasExternalCues()) return;
                if (manualExternalSubtitle != null
                        && videoPath.equals(manualExternalForPath)) return;
                if (sidecars.isEmpty()) return;
                File best = sidecars.get(0);
                manualExternalSubtitle = null;
                manualExternalForPath = null;
                activeExternalLabel = best.getName();
                loadExternalCuesAsync(best.getAbsolutePath(), true);
            });
        });
    }

    public static synchronized PlayerManager getInstance(Context context) {
        if (instance == null) {
            instance = new PlayerManager(context.getApplicationContext());
        }
        return instance;
    }

    private PlayerManager(Context context) {
        this.appContext = context;
        this.audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        loadSettings();
    }

    public MediaPlayer getMediaPlayer() {
        return mediaPlayer == null ? null : mediaPlayer.platformPlayer();
    }

    public boolean isUsingSoftwareDecoder() { return mediaPlayer != null && mediaPlayer.isSoftware(); }
    public boolean canRetryWithSoftwareDecoder() { return softwareRetryAvailable; }

    /**
     * Returns true only once for the current item so activity recreation or
     * a transient error does not show the same codec dialog again.
     */
    public boolean markSoftwareDecoderPrompted(MediaItem item) {
        if (item == null || item.path == null) return false;
        if (item.path.equals(softwarePromptedPath)) return false;
        softwarePromptedPath = item.path;
        return true;
    }

    /** Called after explicit user consent and successful off-thread native loading. */
    public void retryWithSoftwareDecoder() {
        MediaItem item = getCurrentItem();
        if (item == null || !CodecPackManager.isLoaded()) return;
        resumePosition = Math.max(resumePosition, getCurrentPosition());
        softwarePaths.add(item.uri.toString());
        playCurrent();
    }

    public void retryWithDeviceDecoder() {
        MediaItem item = getCurrentItem();
        if (item == null) return;
        resumePosition = getCurrentPosition();
        softwarePaths.remove(item.uri.toString());
        playCurrent();
    }

    public PlayState getState() { return state; }

    public List<MediaItem> getQueue() { return queue; }

    public int getCurrentIndex() { return currentIndex; }

    public MediaItem getCurrentItem() {
        if (currentIndex >= 0 && currentIndex < queue.size()) return queue.get(currentIndex);
        return null;
    }

    public RepeatMode getRepeatMode() { return repeatMode; }
    public void setRepeatMode(RepeatMode mode) {
        this.repeatMode = mode;
        saveSettings();
    }

    public boolean isShuffle() { return shuffle; }

    public float getPlaybackSpeed() { return playbackSpeed; }
    public boolean isKeepScreenOn() { return keepScreenOn; }
    public void setKeepScreenOn(boolean keep) { this.keepScreenOn = keep; saveSettings(); }
    public boolean isMuted() { return isMuted; }
    public int getSkipDuration() { return skipDuration; }
    public void setSkipDuration(int ms) { this.skipDuration = ms; saveSettings(); }

    public boolean hasABRepeat() { return abRepeatA >= 0 && abRepeatB >= 0; }
    public int getABRepeatA() { return abRepeatA; }
    public int getABRepeatB() { return abRepeatB; }

    public boolean isVideoBackgroundPlay() { return videoBackgroundPlay; }
    public void setVideoBackgroundPlay(boolean enable) { this.videoBackgroundPlay = enable; saveSettings(); }

    public void incrementUIVisible() { uiVisibleCount++; }
    public void decrementUIVisible() { if (uiVisibleCount > 0) uiVisibleCount--; }
    public boolean isUIVisible() { return uiVisibleCount > 0; }

    public void registerCallback(PlaybackCallback cb) { if (!callbacks.contains(cb)) callbacks.add(cb); }
    public void unregisterCallback(PlaybackCallback cb) { callbacks.remove(cb); }

    private void notifyState(PlayState s) {
        state = s;
        for (PlaybackCallback cb : callbacks) cb.onStateChanged(s);
        PlayerPlaybackState sessionState = toPlaybackState(s);
        for (PlayerSessionListener l : new ArrayList<>(sessionListeners)) {
            try {
                l.onStateChanged(sessionState);
            } catch (Exception ignored) {
            }
        }
    }

    private void notifyProgress(int pos, int dur) {
        for (PlaybackCallback cb : callbacks) cb.onProgress(pos, dur);
        for (PlayerSessionListener l : new ArrayList<>(sessionListeners)) {
            try {
                l.onPositionChanged(pos, dur);
            } catch (Exception ignored) {
            }
        }
    }

    private void notifyMediaItem(MediaItem item) {
        for (PlaybackCallback cb : callbacks) cb.onMediaItemChanged(item);
        PlayerQueueItem queueItem = fromMediaItem(item);
        for (PlayerSessionListener l : new ArrayList<>(sessionListeners)) {
            try {
                l.onTrackChanged(queueItem);
            } catch (Exception ignored) {
            }
        }
    }

    private void notifyError(String msg) {
        for (PlaybackCallback cb : callbacks) cb.onError(msg);
        for (PlayerSessionListener l : new ArrayList<>(sessionListeners)) {
            try {
                l.onError(msg);
            } catch (Exception ignored) {
            }
        }
    }

    private void notifyBuffer(int pct) {
        for (PlaybackCallback cb : callbacks) cb.onBufferUpdate(pct);
        for (PlayerSessionListener l : new ArrayList<>(sessionListeners)) {
            try {
                l.onBufferUpdate(pct);
            } catch (Exception ignored) {
            }
        }
    }

    public void play(List<MediaItem> items, int startIndex) {
        if (items == null || items.isEmpty()) return;
        List<MediaItem> previous = queue;
        queue = new ArrayList<>(items);
        currentIndex = startIndex;
        if (shuffle) buildShuffleOrder();
        playCurrent();
        cleanupStagedItems(previous, queue);
    }

    public void play(MediaItem item) {
        List<MediaItem> single = new ArrayList<>();
        single.add(item);
        play(single, 0);
    }

    public void addAndPlay(int index) {
        if (index >= 0 && index < queue.size()) {
            currentIndex = index;
            playCurrent();
        }
    }

    public void addToQueue(MediaItem item) {
        queue.add(item);
        if (currentIndex < 0) { currentIndex = 0; playCurrent(); }
    }

    public void addToQueue(List<MediaItem> items) {
        queue.addAll(items);
        if (currentIndex < 0 && !queue.isEmpty()) { currentIndex = 0; playCurrent(); }
    }

    public void removeFromQueue(int index) {
        if (index >= 0 && index < queue.size()) {
            MediaItem removed = queue.remove(index);
            if (index < currentIndex) currentIndex--;
            else if (index == currentIndex) {
                if (queue.isEmpty()) { stop(); currentIndex = -1; }
                else playCurrent();
            }
            cleanupStagedItems(Collections.singletonList(removed), queue);
        }
    }

    public void clearQueue() {
        List<MediaItem> previous = new ArrayList<>(queue);
        stop();
        queue.clear();
        currentIndex = -1;
        shuffleOrder = null;
        cleanupStagedItems(previous, null);
    }

    public synchronized void setQueue(List<MediaItem> newQueue, int newIndex) {
        if (newQueue == null || newQueue.isEmpty()) return;
        List<MediaItem> previous = this.queue;
        this.queue = new ArrayList<>(newQueue);
        this.currentIndex = Math.max(0, Math.min(newIndex, queue.size() - 1));
        if (shuffle) buildShuffleOrder();
        cleanupStagedItems(previous, this.queue);
    }

    private void cleanupStagedItems(List<MediaItem> candidates, List<MediaItem> activeQueue) {
        if (candidates == null || candidates.isEmpty()) return;
        java.util.Set<String> activePaths = new java.util.HashSet<>();
        if (activeQueue != null) {
            for (MediaItem item : activeQueue) {
                if (item != null && item.path != null) {
                    activePaths.add(item.path);
                }
            }
        }
        List<File> toDelete = new ArrayList<>();
        for (MediaItem item : candidates) {
            if (item == null || item.path == null || activePaths.contains(item.path)) continue;
            if (PrivilegeManager.Staging.isStagingPath(appContext, item.path)) {
                toDelete.add(new File(item.path));
            }
        }
        if (toDelete.isEmpty()) return;
        AppExecutors.io().execute(() -> {
            for (File f : toDelete) {
                try {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                } catch (Exception ignored) {
                }
            }
        });
    }

    public void next() {
        if (queue.isEmpty()) return;
        if (repeatMode == RepeatMode.ONE) { replayCurrent(); return; }
        int next = getNextIndex();
        if (next >= 0) { currentIndex = next; playCurrent(); }
        else { stop(); notifyState(PlayState.ENDED); }
    }

    public void previous() {
        if (queue.isEmpty()) return;
        int pos = getCurrentPosition();
        if (pos > 3000) { seekTo(0); return; }
        int prev = getPrevIndex();
        if (prev >= 0) { currentIndex = prev; playCurrent(); }
    }

    public void setShuffle(boolean s) {
        shuffle = s;
        if (s) buildShuffleOrder();
        else shuffleOrder = null;
        saveSettings();
    }

    private void buildShuffleOrder() {
        shuffleOrder = new ArrayList<>();
        for (int i = 0; i < queue.size(); i++) shuffleOrder.add(i);
        Collections.shuffle(shuffleOrder, random);
    }

    private static boolean isMediaName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        if (dot < 0) return false;
        String ext = n.substring(dot);
        return FileUtils.matchExt(ext, FileUtils.AUDIO_EXTS)
                || FileUtils.matchExt(ext, FileUtils.VIDEO_EXTS);
    }

    private List<File> sortedMediaSiblings(File currentFile) {
        if (currentFile == null || PrivilegeManager.Staging.isStagingFile(appContext, currentFile)) return null;
        File dir = currentFile.getParentFile();
        if (dir == null || !dir.isDirectory()) return null;
        File[] files = dir.listFiles();
        if (files == null) return null;
        List<File> out = new ArrayList<>();
        for (File f : files) {
            try {
                if (f != null && f.isFile() && isMediaName(f.getName())) out.add(f);
            } catch (Exception ignored) {}
        }
        try {
            ListPrefsPort lp = io.github.abdurazaaqmohammed.app.ServiceLocator.get().listPrefs();
            String dirPath = dir.getAbsolutePath();
            File[] arr = out.toArray(new File[0]);
            FileSorting.sortFiles(arr, lp.sortBy(dirPath), lp.sortReverse(dirPath),
                    io.github.abdurazaaqmohammed.app.ServiceLocator.get().dirSizeStore(),
                    io.github.abdurazaaqmohammed.app.ServiceLocator.get().elevatedDirSizer());
            out = new ArrayList<>(Arrays.asList(arr));
        } catch (Exception ignored) {
            try {
                Collections.sort(out, (a, b) -> FileSorting.compareNaturalIgnoreCase(a.getName(), b.getName()));
            } catch (Exception ignoredInner) {}
        }
        return out;
    }

    private boolean expandQueueFromFolder() {
        if (currentIndex < 0 || currentIndex >= queue.size()) return false;
        MediaItem current = queue.get(currentIndex);
        if (current == null || current.path == null) return false;
        File currentFile;
        try { currentFile = new File(current.path); } catch (Exception ignored) { return false; }
        List<File> siblings = sortedMediaSiblings(currentFile);
        if (siblings == null || siblings.isEmpty()) return false;
        String curName = currentFile.getName();
        String curAbs = currentFile.getAbsolutePath();
        int posInSiblings = -1;
        for (int i = 0; i < siblings.size(); i++) {
            File s = siblings.get(i);
            try {
                if (s.getAbsolutePath().equals(curAbs) || s.getName().equalsIgnoreCase(curName)) { posInSiblings = i; break; }
            } catch (Exception ignored) {}
        }
        if (posInSiblings < 0) return false;
        boolean changed = false;
        if (queue.size() == 1) {
            List<MediaItem> full = new ArrayList<>();
            for (File s : siblings) full.add(buildMediaItemFast(s.getAbsolutePath()));
            queue = full;
            currentIndex = posInSiblings;
            if (shuffle) buildShuffleOrder();
            changed = true;
        } else if (currentIndex + 1 >= queue.size() && posInSiblings + 1 < siblings.size()) {
            for (int i = posInSiblings + 1; i < siblings.size(); i++) {
                boolean already = false;
                String ap = siblings.get(i).getAbsolutePath();
                for (MediaItem m : queue) {
                    if (m != null && ap.equals(m.path)) { already = true; break; }
                }
                if (!already) { queue.add(buildMediaItemFast(ap)); changed = true; }
            }
        }
        return changed;
    }

    private int getNextIndex() {
        if (shuffle && shuffleOrder != null) {
            int idx = shuffleOrder.indexOf(currentIndex);
            if (idx >= 0 && idx + 1 < shuffleOrder.size()) return shuffleOrder.get(idx + 1);
            if (repeatMode == RepeatMode.ALL) {
                expandQueueFromFolder();
                buildShuffleOrder();
                if (!shuffleOrder.isEmpty()) return shuffleOrder.get(0);
                return 0;
            }
            expandQueueFromFolder();
            int idx2 = shuffleOrder.indexOf(currentIndex);
            if (idx2 >= 0 && idx2 + 1 < shuffleOrder.size()) return shuffleOrder.get(idx2 + 1);
            return -1;
        }
        if (currentIndex + 1 < queue.size()) return currentIndex + 1;
        if (repeatMode == RepeatMode.ALL && !queue.isEmpty()) {
            expandQueueFromFolder();
            return 0;
        }
        expandQueueFromFolder();
        if (currentIndex + 1 < queue.size()) return currentIndex + 1;
        return -1;
    }

    private int getPrevIndex() {
        if (shuffle && shuffleOrder != null) {
            int idx = shuffleOrder.indexOf(currentIndex);
            if (idx > 0) return shuffleOrder.get(idx - 1);
            return currentIndex;
        }
        if (currentIndex > 0) return currentIndex - 1;
        if (currentIndex == 0 && currentIndex < queue.size()) {
            MediaItem current = queue.get(currentIndex);
            if (current != null && current.path != null) {
                try {
                    File currentFile = new File(current.path);
                    List<File> siblings = sortedMediaSiblings(currentFile);
                    if (siblings != null && !siblings.isEmpty()) {
                        String curAbs = currentFile.getAbsolutePath();
                        int pos = -1;
                        for (int i = 0; i < siblings.size(); i++) {
                            if (siblings.get(i).getAbsolutePath().equals(curAbs)) { pos = i; break; }
                        }
                        if (pos > 0) {
                            File prev = siblings.get(pos - 1);
                            queue.add(0, buildMediaItemFast(prev.getAbsolutePath()));
                            return 0;
                        }
                    }
                } catch (Exception ignored) {}
            }
        }
        return currentIndex;
    }

    public void playPause() {
        if (state == PlayState.PLAYING) pause();
        else if (state == PlayState.PAUSED || state == PlayState.IDLE || state == PlayState.ENDED) play();
    }

    public void play() {
        if (mediaPlayer == null && currentIndex >= 0) { playCurrent(); return; }
        if (mediaPlayer != null && (state == PlayState.PAUSED || state == PlayState.IDLE || state == PlayState.ENDED)) {
            requestAudioFocus();
            mediaPlayer.start();
            notifyState(PlayState.PLAYING);
            startProgressUpdater();
            saveResumePosition();
        }
    }

    public void pause() {
        if (mediaPlayer != null && state == PlayState.PLAYING) {
            mediaPlayer.pause();
            notifyState(PlayState.PAUSED);
            stopProgressUpdater();
            saveResumePosition();
        }
    }

    public void stop() {
        ++playGeneration;
        softwareRetryAvailable = false;
        stopProgressUpdater();
        if (mediaPlayer != null) {
            releasePlayer(mediaPlayer);
            mediaPlayer = null;
        }
        abandonAudioFocus();
        isVideo = false;
        notifyState(PlayState.STOPPED);
    }

    public void seekTo(int msec) {
        if (mediaPlayer != null) {
            msec = Math.max(0, msec);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    mediaPlayer.seekTo(msec, MediaPlayer.SEEK_CLOSEST);
                } else {
                    mediaPlayer.seekTo(msec);
                }
            } catch (Exception ignored) {}
        }
    }

    /**
     * Restart the current item from the beginning and resume playback. A plain
     * seekTo(0) is not enough: after completion the platform MediaPlayer enters
     * the prepared state and stays paused until start() is called again. The
     * software (libvlc) engine already resumes inside seekTo(), so only the
     * platform path needs an explicit start().
     */
    private void replayCurrent() {
        PlaybackEngine mp = mediaPlayer;
        if (mp == null) return;
        seekTo(0);
        if (mp.platformPlayer() != null) {
            requestAudioFocus();
            mp.start();
        }
        playbackStartedMs = SystemClock.elapsedRealtime();
        notifyState(PlayState.PLAYING);
        startProgressUpdater();
    }

    public void skipForward() { seekTo(getCurrentPosition() + skipDuration); }
    public void skipBackward() { seekTo(getCurrentPosition() - skipDuration); }

    public int getCurrentPosition() {
        if (mediaPlayer != null) try { return mediaPlayer.getCurrentPosition(); } catch (Exception ignored) {}
        return 0;
    }

    public int getDuration() {
        if (mediaPlayer != null) try { return mediaPlayer.getDuration(); } catch (Exception ignored) {}
        return 0;
    }

    public void setVolume(float left, float right) {
        volumeLeft = left;
        volumeRight = right;
        isMuted = false;
        if (mediaPlayer != null) mediaPlayer.setVolume(left, right);
    }

    public void setMuted(boolean mute) {
        isMuted = mute;
        if (mediaPlayer != null) mediaPlayer.setVolume(mute ? 0 : volumeLeft, mute ? 0 : volumeRight);
    }

    public void setPlaybackSpeed(float speed) {
        this.playbackSpeed = speed;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && mediaPlayer != null) {
            try {
                mediaPlayer.setPlaybackParams(mediaPlayer.getPlaybackParams().setSpeed(speed));
            } catch (Exception ignored) {}
        }
    }

    public void markSurfaceChanging() {
        lastSurfaceChangeMs = SystemClock.elapsedRealtime();
    }

    public void setSurface(Surface surface) {
        // A Surface from a destroyed SurfaceView is released and unusable.
        // Treat it as no surface so MediaPlayer never throws.
        if (surface != null && !surface.isValid()) surface = null;
        boolean changed = surface != videoSurface;
        this.videoSurface = surface;
        if (changed) lastSurfaceChangeMs = SystemClock.elapsedRealtime();
        if (mediaPlayer != null) {
            try {
                mediaPlayer.setSurface(surface);
            } catch (Exception ignored) {}
        }
    }

    public boolean isPlayingVideo() { return isVideo; }

    public void setABRepeat(int a, int b) {
        abRepeatA = Math.min(a, b);
        abRepeatB = Math.max(a, b);
    }

    public void clearABRepeat() { abRepeatA = -1; abRepeatB = -1; }

    private void playCurrent() {
        if (currentIndex < 0 || currentIndex >= queue.size()) return;
        MediaItem item = queue.get(currentIndex);
        isVideo = item.isVideo;
        softwareRetryAvailable = false;
        softwarePromptedPath = null;
        lastVideoWidth = lastVideoHeight = 0;
        int generation = ++playGeneration;

        if (item.isVideo) probeDevicePlayability(item, generation);

        stopProgressUpdater();
        abandonAudioFocus();

        // Create new player BEFORE releasing the old one
        PlaybackEngine newPlayer;
        try {
            newPlayer = new PlaybackEngine(appContext, CodecPackManager.isLoaded()
                    && softwarePaths.contains(item.uri.toString()));
        } catch (RuntimeException | LinkageError e) {
            notifyError("Cannot initialize decoder: " + e.getMessage());
            notifyState(PlayState.ERROR);
            return;
        }
        PlaybackEngine oldPlayer = mediaPlayer;
        mediaPlayer = newPlayer;

        if (oldPlayer != null) {
            releasePlayer(oldPlayer);
        }
        notifyState(PlayState.STOPPED);

        newPlayer.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(item.isVideo ? AudioAttributes.CONTENT_TYPE_MOVIE : AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());

        newPlayer.setVideoSource(isVideo);
        if (videoSurface != null && videoSurface.isValid() && isVideo) newPlayer.setSurface(videoSurface);

        resetSubtitlesForNewItem();
        newPlayer.setOnTimedTextListener((mp, text) -> {
            if (mp != mediaPlayer) return;
            // External cues are rendered in-app; ignore framework text then.
            if (selectedSubtitleTrack == EXTERNAL_TRACK_INDEX && hasExternalCues()) return;
            final String cue = (text == null || text.getText() == null) ? null
                    : SubtitleUtil.cleanCue(text.getText());
            handler.post(() -> {
                if (selectedSubtitleTrack == EXTERNAL_TRACK_INDEX && hasExternalCues()) return;
                if (subtitlesEnabled) notifySubtitleCue(cue == null || cue.isEmpty() ? null : cue);
            });
        });

        newPlayer.setOnPreparedListener(mp -> {
            if (mp != mediaPlayer || softwareLoadGeneration == playGeneration) return;
            if (resumePosition > 0 && resumePosition < mp.getDuration()) mp.seekTo(resumePosition);
            resumePosition = 0;
            if (isVideo) {
                refreshSubtitleTracks(mp, -1, null);
                maybeAutoLoadExternal(item);
            }
            if (!subtitlesEnabled) mp.disableSoftwareSubtitles();
            mp.setSubtitleDelay(subtitleDelayMs);
            requestAudioFocus();
            mp.setVolume(isMuted ? 0 : volumeLeft, isMuted ? 0 : volumeRight);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && playbackSpeed != 1f) {
                try { mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(playbackSpeed)); } catch (Exception ignored) {}
            }
            mp.start();
            playbackStartedMs = SystemClock.elapsedRealtime();
            notifyState(PlayState.PLAYING);
            startProgressUpdater();
            try { appContext.startService(new Intent(appContext, MusicService.class)); } catch (Exception ignored) {}
        });
        newPlayer.setOnCompletionListener(mp -> {
            if (mp != mediaPlayer) return;
            stopProgressUpdater();
            if (abRepeatA >= 0 && abRepeatB >= 0) {
                seekTo(abRepeatA);
                return;
            }
            if (repeatMode == RepeatMode.ONE) { replayCurrent(); return; }
            int next = getNextIndex();
            if (next >= 0) { currentIndex = next; playCurrent(); }
            else {
                saveResumePosition();
                notifyState(PlayState.ENDED);
            }
        });
        newPlayer.setOnErrorListener((mp, what, extra) -> {
            if (mp != mediaPlayer) return true;
            handleDecoderFailure(mp, isCodecFailure(what));
            return true;
        });
        newPlayer.setOnInfoListener((mp, what, extra) -> {
            if (mp != mediaPlayer) return false;
            if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) notifyBuffer(0);
            else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END) notifyBuffer(100);
            else if (what == MediaPlayer.MEDIA_INFO_VIDEO_NOT_PLAYING) onVideoNotPlaying(mp);
            return false;
        });
        newPlayer.setOnVideoSizeChangedListener((mp, w, h) -> {
            if (mp != mediaPlayer) return;
            lastVideoWidth = w;
            lastVideoHeight = h;
            if (videoSizeChangedListener != null) videoSizeChangedListener.onVideoSizeChanged(w, h);
            for (PlayerSessionListener l : new ArrayList<>(sessionListeners)) {
                try {
                    l.onVideoSizeChanged(w, h);
                } catch (Exception ignored) {
                }
            }
        });

        try {
            notifyState(PlayState.PREPARING);
            notifyMediaItem(item);
            newPlayer.setDataSource(appContext, item.uri);
            newPlayer.prepareAsync();
        } catch (IOException | IllegalStateException e) {
            if (newPlayer == mediaPlayer) {
                notifyError("Cannot play file: " + e.getMessage());
                handleDecoderFailure(newPlayer, false);
            }
        }
    }

    /** Probe the video track off-thread so unsupported formats can be offered before playback fails. */
    private void probeDevicePlayability(MediaItem item, int generation) {
        AppExecutors.io().execute(() -> {
            if (!needsSoftwareDecoder(item)) return;
            handler.post(() -> {
                if (generation != playGeneration || item != getCurrentItem()
                        || mediaPlayer == null || mediaPlayer.isSoftware()) return;
                softwareRetryAvailable = true;
                useInstalledSoftwareDecoderOrSuggest();
            });
        });
    }

    /** Installed codecs are reused without network access or another consent dialog. */
    private void useInstalledSoftwareDecoderOrSuggest() {
        if (softwareLoadGeneration == playGeneration) return;
        if (CodecPackManager.isLoaded()) {
            retryWithSoftwareDecoder();
            return;
        }
        if (!CodecPackManager.isInstalled(appContext)) {
            for (PlaybackCallback cb : new ArrayList<>(callbacks)) cb.onSoftwareDecoderSuggested(getCurrentItem());
            notifySessionSoftwareDecoderSuggested(getCurrentItem());
            return;
        }
        final int generation = playGeneration;
        softwareLoadGeneration = generation;
        stopProgressUpdater();
        if (state == PlayState.PLAYING) {
            resumePosition = Math.max(resumePosition, getCurrentPosition());
            mediaPlayer.pause();
        }
        notifyState(PlayState.PREPARING);
        AppExecutors.io().execute(() -> {
            String error = null;
            try { CodecPackManager.ensureLoaded(appContext, false, null); }
            catch (Exception | LinkageError e) { error = e.getMessage(); }
            final String failure = error;
            handler.post(() -> {
                if (generation != playGeneration) return;
                softwareLoadGeneration = -1;
                if (CodecPackManager.isLoaded()) retryWithSoftwareDecoder();
                else {
                    notifyError(failure != null ? failure : "Cannot load installed software codecs");
                    notifyState(PlayState.ERROR);
                }
            });
        });
    }

    private boolean needsSoftwareDecoder(MediaItem item) {
        MediaExtractor extractor = new MediaExtractor();
        boolean foundVideoTrack = false;
        boolean foundUnknownTrack = false;
        try {
            if (item.path != null) extractor.setDataSource(item.path);
            else extractor.setDataSource(appContext, item.uri, null);
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    foundVideoTrack = true;
                    if (new MediaCodecList(MediaCodecList.ALL_CODECS).findDecoderForFormat(format) == null) return true;
                } else if ("application/octet-stream".equals(mime)) {
                    // Some older extractors expose an unsupported video sample
                    // entry as an opaque track instead of reporting video/av01.
                    foundUnknownTrack = true;
                }
            }
        } catch (Exception ignored) {
            // Let the normal player expose inaccessible, corrupt or unknown media errors.
        } finally {
            extractor.release();
        }
        return item.isVideo && !foundVideoTrack && foundUnknownTrack;
    }

    /** Lists embedded tracks; external sidecars load via maybeAutoLoadExternal. */
    private void setupSubtitles(PlaybackEngine mp, MediaItem item) {
        refreshSubtitleTracks(mp, -1, null);
        maybeAutoLoadExternal(item);
    }

    private static boolean isCodecFailure(int what) {
        return what == MediaPlayer.MEDIA_ERROR_MALFORMED
                || what == MediaPlayer.MEDIA_ERROR_UNSUPPORTED
                || what == MediaPlayer.MEDIA_ERROR_UNKNOWN;
    }

    /**
     * MEDIA_INFO_VIDEO_NOT_PLAYING also fires while a surface is detached or
     * reattached. Only treat it as a codec hint when playback is stable.
     */
    private void onVideoNotPlaying(PlaybackEngine mp) {
        if (mp != mediaPlayer || mp.isSoftware() || state != PlayState.PLAYING) return;
        long now = SystemClock.elapsedRealtime();
        if (videoSurface == null || !videoSurface.isValid()) return;
        if (now - lastSurfaceChangeMs < 2500L || now - playbackStartedMs < 1500L) return;
        int duration = getDuration();
        if (duration > 0 && getCurrentPosition() >= duration - 500) return;
        softwareRetryAvailable = true;
        handler.post(() -> {
            if (mp != mediaPlayer || state != PlayState.PLAYING) return;
            MediaItem item = getCurrentItem();
            if (item == null) return;
            for (PlaybackCallback cb : new ArrayList<>(callbacks)) {
                cb.onSoftwareDecoderSuggested(item);
            }
            notifySessionSoftwareDecoderSuggested(item);
        });
    }

    private void handleDecoderFailure(PlaybackEngine failed, boolean codecFailure) {
        if (failed != mediaPlayer || softwareLoadGeneration == playGeneration
                || state == PlayState.ERROR) return;
        stopProgressUpdater();
        resumePosition = Math.max(resumePosition, getCurrentPosition());
        abandonAudioFocus();
        softwareRetryAvailable = codecFailure && !failed.isSoftware();
        notifyState(PlayState.ERROR);
        if (softwareRetryAvailable) {
            // Leave the failed framework callback before replacing its player.
            handler.post(() -> { if (failed == mediaPlayer) useInstalledSoftwareDecoderOrSuggest(); });
        }
    }

    private void releasePlayer(PlaybackEngine player) {
        try { player.release(); } catch (RuntimeException ignored) {}
    }

    private void requestAudioFocus() {
        if (hasAudioFocus) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setOnAudioFocusChangeListener(focusChange -> {
                        if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
                            pause();
                            hasAudioFocus = false;
                        } else if (focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                            pause();
                        } else if (focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                            if (mediaPlayer != null) mediaPlayer.setVolume(0.3f, 0.3f);
                        } else if (focusChange == AudioManager.AUDIOFOCUS_GAIN) {
                            if (mediaPlayer != null) mediaPlayer.setVolume(isMuted ? 0 : volumeLeft, isMuted ? 0 : volumeRight);
                        }
                    })
                    .build();
            int res = audioManager.requestAudioFocus(audioFocusRequest);
            hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        } else {
            int res = audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        }
    }

    private void abandonAudioFocus() {
        if (!hasAudioFocus) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
            audioManager.abandonAudioFocusRequest(audioFocusRequest);
        } else {
            audioManager.abandonAudioFocus(null);
        }
        hasAudioFocus = false;
    }

    private final Runnable progressUpdater = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && (state == PlayState.PLAYING || state == PlayState.PAUSED)) {
                try {
                    int pos = mediaPlayer.getCurrentPosition();
                    int dur = mediaPlayer.getDuration();
                    notifyProgress(pos, dur);
                    updateExternalCue(false);
                    if (abRepeatA >= 0 && abRepeatB >= 0 && pos >= abRepeatB) {
                        seekTo(abRepeatA);
                    }
                } catch (Exception ignored) {}
                handler.postDelayed(this, 250);
            }
        }
    };

    private void startProgressUpdater() { handler.removeCallbacks(progressUpdater); handler.post(progressUpdater); }
    private void stopProgressUpdater() { handler.removeCallbacks(progressUpdater); }

    private void saveResumePosition() {
        MediaItem item = getCurrentItem();
        if (item != null && state == PlayState.PAUSED) {
            int pos = getCurrentPosition();
            ServiceLocator.get().uiStore()
                    .open(appContext.getPackageName() + "_preferences")
                    .edit().putInt("resume_pos_" + item.path, pos).apply();
        }
    }

    private void loadSettings() {
        UiStorePort.Store prefs = ServiceLocator.get().uiStore()
                .open(appContext.getPackageName() + "_preferences");
        try { repeatMode = RepeatMode.values()[prefs.getInt("player_repeat", 0)]; } catch (Exception e) { repeatMode = RepeatMode.OFF; }
        shuffle = prefs.getBoolean("player_shuffle", false);
        keepScreenOn = prefs.getBoolean("player_keep_screen_on", true);
        skipDuration = prefs.getInt("player_skip_duration", 10000);
        playbackSpeed = prefs.getFloat("player_speed", 1f);
        videoBackgroundPlay = prefs.getBoolean("player_video_background", false);
        subtitlesEnabled = prefs.getBoolean("player_sub_enabled", true);
        subtitleAutoLoad = prefs.getBoolean("player_sub_autoload", true);
        subtitleDelayMs = prefs.getInt("player_sub_delay", 0);
    }

    private void saveSettings() {
        ServiceLocator.get().uiStore()
                .open(appContext.getPackageName() + "_preferences")
                .edit()
                .putInt("player_repeat", repeatMode.ordinal())
                .putBoolean("player_shuffle", shuffle)
                .putBoolean("player_keep_screen_on", keepScreenOn)
                .putInt("player_skip_duration", skipDuration)
                .putFloat("player_speed", playbackSpeed)
                .putBoolean("player_video_background", videoBackgroundPlay)
                .putBoolean("player_sub_enabled", subtitlesEnabled)
                .putBoolean("player_sub_autoload", subtitleAutoLoad)
                .putInt("player_sub_delay", subtitleDelayMs)
                .apply();
    }

    private VideoSizeChangedListener videoSizeChangedListener;
    public void setVideoSizeChangedListener(VideoSizeChangedListener l) { this.videoSizeChangedListener = l; }
    public interface VideoSizeChangedListener { void onVideoSizeChanged(int width, int height); }
    public int getLastVideoWidth() { return lastVideoWidth; }
    public int getLastVideoHeight() { return lastVideoHeight; }

    private static boolean isVideoPath(String path) {
        String lower = path == null ? "" : path.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        return dot >= 0 && FileUtils.matchExt(lower.substring(dot), FileUtils.VIDEO_EXTS);
    }

    private static String logicalNameFor(String filePath) {
        try {
            String origin = PrivilegeManager.Staging.originOf(filePath);
            if (origin != null && origin.startsWith("/")) return new File(origin).getName();
        } catch (Exception ignored) {
        }
        String name = filePath.substring(filePath.lastIndexOf('/') + 1);
        return filePath.lastIndexOf('\\') >= 0 ? filePath.substring(filePath.lastIndexOf('\\') + 1) : name;
    }

    public static MediaItem buildMediaItemFast(String filePath) {
        Uri uri = Uri.fromFile(new File(filePath));
        String title = logicalNameFor(filePath);
        boolean isVideo = isVideoPath(filePath);
        return new MediaItem(uri, filePath, title, null, null, 0, isVideo);
    }

    public static MediaItem buildMediaItem(Context context, String filePath) {
        Uri uri = Uri.fromFile(new File(filePath));
        String title = null, artist = null, album = null;
        long duration = 0;
        boolean isVideo = isVideoPath(filePath);
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(context, uri);
            String t = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            if (t != null) title = t;
            String a = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            if (a != null) artist = a;
            String al = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
            if (al != null) album = al;
            String d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (d != null) try { duration = Long.parseLong(d); } catch (NumberFormatException ignored) {}
            String mime = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE);
            // Android 7 reports some unsupported video sample entries (AV1 in
            // MP4 is one example) as application/octet-stream. Do not erase
            // the reliable video-extension classification in that case.
            if (mime != null && mime.startsWith("video/")) isVideo = true;
            mmr.release();
        } catch (Exception ignored) { try { mmr.release(); } catch (Exception ignored2) {} }
        if (title == null || title.isEmpty()) {
            title = logicalNameFor(filePath);
        }
        return new MediaItem(uri, filePath, title, artist, album, duration, isVideo);
    }

    // --- PlayerSessionPort domain adapters ---

    @Override
    public void seekTo(long positionMs) {
        long clamped = Math.max(0L, Math.min(Integer.MAX_VALUE, positionMs));
        seekTo((int) clamped);
    }

    @Override
    public void playItem(PlayerQueueItem item) {
        MediaItem mediaItem = toMediaItem(item);
        if (mediaItem != null) play(mediaItem);
    }

    @Override
    public void playQueue(List<PlayerQueueItem> items, int startIndex) {
        List<MediaItem> mapped = toMediaItemList(items);
        if (mapped.isEmpty()) return;
        int safeIndex = Math.max(0, Math.min(startIndex, mapped.size() - 1));
        play(mapped, safeIndex);
    }

    @Override
    public void addItemToQueue(PlayerQueueItem item) {
        MediaItem mediaItem = toMediaItem(item);
        if (mediaItem != null) addToQueue(mediaItem);
    }

    @Override
    public void addItemsToQueue(List<PlayerQueueItem> items) {
        List<MediaItem> mapped = toMediaItemList(items);
        if (!mapped.isEmpty()) addToQueue(mapped);
    }

    @Override
    public void setQueueItems(List<PlayerQueueItem> items, int startIndex) {
        List<MediaItem> mapped = toMediaItemList(items);
        if (!mapped.isEmpty()) setQueue(mapped, startIndex);
    }

    @Override
    public PlayerQueueItem buildItem(String filePath) {
        return fromMediaItem(buildMediaItem(appContext, filePath));
    }

    @Override
    public PlayerQueueItem buildItemFast(String filePath) {
        return fromMediaItem(buildMediaItemFast(filePath));
    }

    @Override
    public PlayerPlaybackState getPlaybackState() {
        return toPlaybackState(state);
    }

    @Override
    public boolean isPlaying() {
        return state == PlayState.PLAYING;
    }

    @Override
    public List<PlayerQueueItem> getQueueSnapshot() {
        List<PlayerQueueItem> out = new ArrayList<>(queue.size());
        for (MediaItem item : queue) out.add(fromMediaItem(item));
        return out;
    }

    @Override
    public PlayerQueueItem getCurrentQueueItem() {
        return fromMediaItem(getCurrentItem());
    }

    @Override
    public PlayerStateSnapshot getSnapshot() {
        return new PlayerStateSnapshot(getPlaybackState(), getCurrentPosition(), getDuration(),
                currentIndex, queue.size(), getCurrentQueueItem(), isVideo, shuffle,
                getPlayerRepeatMode(), playbackSpeed);
    }

    @Override
    public PlayerRepeatMode getPlayerRepeatMode() {
        return PlayerRepeatMode.valueOf(repeatMode.name());
    }

    @Override
    public void setPlayerRepeatMode(PlayerRepeatMode mode) {
        if (mode != null) setRepeatMode(RepeatMode.valueOf(mode.name()));
    }

    @Override
    public void setVideoSurface(Object surface) {
        if (surface == null || surface instanceof Surface) setSurface((Surface) surface);
    }

    @Override
    public boolean markSoftwareDecoderPrompted(PlayerQueueItem item) {
        return markSoftwareDecoderPrompted(toMediaItem(item));
    }

    @Override
    public boolean isCodecPackLoaded() {
        return CodecPackManager.isLoaded();
    }

    @Override
    public boolean isCodecPackInstalled() {
        return CodecPackManager.isInstalled(appContext);
    }

    @Override
    public List<PlayerSubtitleTrack> sessionSubtitleTracks() {
        List<SubtitleTrack> tracks = getSubtitleTracks();
        List<PlayerSubtitleTrack> out = new ArrayList<>(tracks.size());
        for (SubtitleTrack t : tracks) {
            if (t != null) out.add(new PlayerSubtitleTrack(t.playerTrackIndex, t.label, t.external));
        }
        return out;
    }

    @Override
    public void addListener(PlayerSessionListener listener) {
        if (listener != null && !sessionListeners.contains(listener)) sessionListeners.add(listener);
    }

    @Override
    public void removeListener(PlayerSessionListener listener) {
        sessionListeners.remove(listener);
    }

    private void notifySessionSoftwareDecoderSuggested(MediaItem item) {
        PlayerQueueItem queueItem = fromMediaItem(item);
        for (PlayerSessionListener l : new ArrayList<>(sessionListeners)) {
            try {
                l.onSoftwareDecoderSuggested(queueItem);
            } catch (Exception ignored) {
            }
        }
    }

    private static PlayerPlaybackState toPlaybackState(PlayState s) {
        return s == null ? PlayerPlaybackState.IDLE : PlayerPlaybackState.valueOf(s.name());
    }

    private static PlayerQueueItem fromMediaItem(MediaItem item) {
        if (item == null) return null;
        return new PlayerQueueItem(item.uri != null ? item.uri.toString() : null, item.path,
                item.title, item.artist, item.album, item.duration, item.isVideo);
    }

    private static MediaItem toMediaItem(PlayerQueueItem item) {
        if (item == null) return null;
        Uri uri = null;
        if (item.uriString != null && !item.uriString.isEmpty()) {
            try {
                uri = Uri.parse(item.uriString);
            } catch (Exception ignored) {
            }
        }
        if (uri == null && item.path != null) uri = Uri.fromFile(new File(item.path));
        if (uri == null) return null;
        return new MediaItem(uri, item.path, item.title, item.artist, item.album,
                item.duration, item.isVideo);
    }

    private static List<MediaItem> toMediaItemList(List<PlayerQueueItem> items) {
        List<MediaItem> out = new ArrayList<>();
        if (items == null) return out;
        for (PlayerQueueItem item : items) {
            MediaItem mapped = toMediaItem(item);
            if (mapped != null) out.add(mapped);
        }
        return out;
    }
}
