package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.TimedText;
import android.net.Uri;
import android.view.Surface;

import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.interfaces.IVLCVout;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Small playback boundary: framework by default, downloaded LibVLC only on retry. */
final class PlaybackEngine {
    interface ErrorListener { boolean onError(PlaybackEngine player, int what, int extra); }
    interface InfoListener { boolean onInfo(PlaybackEngine player, int what, int extra); }
    interface SizeListener { void onSize(PlaybackEngine player, int width, int height); }

    private final MediaPlayer platform;
    private final LibVLC lib;
    private final org.videolan.libvlc.MediaPlayer vlc;
    private Consumer<PlaybackEngine> preparedListener, completionListener;
    private ErrorListener errorListener;
    private InfoListener infoListener;
    private SizeListener sizeListener;
    private BiConsumer<PlaybackEngine, TimedText> textListener;
    private boolean prepared, released;
    private boolean ended;
    private boolean videoSource, preparePending;
    private long pendingSeek = -1;
    private Surface surface;
    private float speed = 1f;
    private android.content.res.AssetFileDescriptor sourceDescriptor;

    PlaybackEngine(Context context, boolean software) {
        if (!software) {
            lib = null;
            vlc = null;
            platform = new MediaPlayer();
            platform.setOnPreparedListener(mp -> { if (!released && preparedListener != null) preparedListener.accept(this); });
            platform.setOnCompletionListener(mp -> { if (!released && completionListener != null) completionListener.accept(this); });
            platform.setOnErrorListener((mp, what, extra) -> !released && errorListener != null && errorListener.onError(this, what, extra));
            platform.setOnInfoListener((mp, what, extra) -> !released && infoListener != null && infoListener.onInfo(this, what, extra));
            platform.setOnVideoSizeChangedListener((mp, w, h) -> { if (!released && sizeListener != null) sizeListener.onSize(this, w, h); });
            platform.setOnTimedTextListener((mp, text) -> { if (!released && textListener != null) textListener.accept(this, text); });
        } else {
            if (!CodecPackManager.isLoaded()) throw new IllegalStateException("Software codecs have not been loaded");
            platform = null;
            lib = new LibVLC(context, new ArrayList<>(Arrays.asList("--no-video-title-show", "--no-snapshot-preview")));
            vlc = new org.videolan.libvlc.MediaPlayer(lib);
            vlc.setVolume(0);
            vlc.setEventListener(event -> {
                if (released) return;
                switch (event.type) {
                    case org.videolan.libvlc.MediaPlayer.Event.Playing:
                        if (pendingSeek >= 0) { vlc.setTime(pendingSeek, false); pendingSeek = -1; }
                        if (!prepared) {
                            prepared = true;
                            // The shared manager performs seek/volume/speed/start here.
                            if (preparedListener != null) preparedListener.accept(this);
                        }
                        reportSize();
                        break;
                    case org.videolan.libvlc.MediaPlayer.Event.EndReached:
                        ended = true;
                        if (completionListener != null) completionListener.accept(this);
                        break;
                    case org.videolan.libvlc.MediaPlayer.Event.EncounteredError:
                        if (errorListener != null) errorListener.onError(this, MediaPlayer.MEDIA_ERROR_UNKNOWN, 0);
                        break;
                    case org.videolan.libvlc.MediaPlayer.Event.Buffering:
                        if (infoListener != null) infoListener.onInfo(this,
                                event.getBuffering() >= 100 ? MediaPlayer.MEDIA_INFO_BUFFERING_END : MediaPlayer.MEDIA_INFO_BUFFERING_START, 0);
                        break;
                    case org.videolan.libvlc.MediaPlayer.Event.Vout:
                    case org.videolan.libvlc.MediaPlayer.Event.ESAdded:
                        reportSize();
                        break;
                    default: break;
                }
            });
        }
    }

    MediaPlayer platformPlayer() { return platform; }
    boolean isSoftware() { return vlc != null; }
    void setOnPreparedListener(Consumer<PlaybackEngine> listener) { preparedListener = listener; }
    void setOnCompletionListener(Consumer<PlaybackEngine> listener) { completionListener = listener; }
    void setOnErrorListener(ErrorListener listener) { errorListener = listener; }
    void setOnInfoListener(InfoListener listener) { infoListener = listener; }
    void setOnVideoSizeChangedListener(SizeListener listener) { sizeListener = listener; }
    void setOnTimedTextListener(BiConsumer<PlaybackEngine, TimedText> listener) { textListener = listener; }

    void setAudioAttributes(AudioAttributes attributes) { if (platform != null) platform.setAudioAttributes(attributes); }

    void setDataSource(Context context, Uri uri) throws IOException {
        if (platform != null) { platform.setDataSource(context, uri); return; }
        if (sourceDescriptor != null) {
            try { sourceDescriptor.close(); } catch (IOException ignored) {}
            sourceDescriptor = null;
        }
        Media media = null;
        try {
            if ("content".equals(uri.getScheme())) {
                sourceDescriptor = context.getContentResolver().openAssetFileDescriptor(uri, "r");
                if (sourceDescriptor == null) throw new IOException("Cannot open media URI");
                media = new Media(lib, sourceDescriptor);
            } else {
                media = new Media(lib, uri);
            }
            media.setHWDecoderEnabled(false, false);
            vlc.setMedia(media);
        } catch (IOException | RuntimeException e) {
            if (sourceDescriptor != null) {
                try { sourceDescriptor.close(); } catch (IOException ignored) {}
                sourceDescriptor = null;
            }
            throw e;
        } finally {
            if (media != null) media.release();
        }
    }

    void setVideoSource(boolean video) { videoSource = video; }

    void prepareAsync() {
        if (platform != null) platform.prepareAsync();
        else {
            // A cached decoder can start during Activity.onCreate, before the
            // new SurfaceView exists. VLC may permanently fail its video output
            // in that case; do not start demux/decoding until output is attached.
            preparePending = true;
            prepareSoftwareWhenReady();
        }
    }

    private void prepareSoftwareWhenReady() {
        if (!released && preparePending && (!videoSource
                || (surface != null && surface.isValid() && vlc.getVLCVout().areViewsAttached()))) {
            preparePending = false;
            vlc.play();
        }
    }
    void start() {
        if (platform != null) platform.start();
        else {
            if (ended) { vlc.stop(); ended = false; }
            vlc.play();
        }
    }
    void pause() { if (platform != null) platform.pause(); else if (vlc.isPlaying()) vlc.pause(); }

    void release() {
        if (released) return;
        released = true;
        if (platform != null) platform.release();
        else {
            vlc.setEventListener(null);
            vlc.setVolume(0);
            vlc.getVLCVout().detachViews();
            final android.content.res.AssetFileDescriptor descriptor = sourceDescriptor;
            sourceDescriptor = null;
            // Native stop can wait for demux/decoder/font-cache workers. Detach
            // the UI first and join those workers away from the main thread.
            io.github.abdurazaaqmohammed.util.misc.AppExecutors.io().execute(() -> {
                try { vlc.stop(); }
                catch (RuntimeException e) { android.util.Log.w("PlaybackEngine", "Cannot stop software decoder", e); }
                finally {
                    try { vlc.release(); }
                    finally {
                        lib.release();
                        if (descriptor != null) try { descriptor.close(); } catch (IOException ignored) {}
                    }
                }
            });
        }
    }

    void seekTo(int position) { if (platform != null) platform.seekTo(position); else seekSoftware(position); }
    void seekTo(long position, int mode) { if (platform != null) platform.seekTo(position, mode); else seekSoftware(position); }
    private void seekSoftware(long position) {
        if (ended) { pendingSeek = position; start(); }
        else vlc.setTime(position, false);
    }
    int getCurrentPosition() { return platform != null ? platform.getCurrentPosition() : milliseconds(vlc.getTime()); }
    int getDuration() { return platform != null ? platform.getDuration() : milliseconds(vlc.getLength()); }
    private static int milliseconds(long value) { return (int) Math.max(0, Math.min(Integer.MAX_VALUE, value)); }

    void setVolume(float left, float right) {
        if (platform != null) platform.setVolume(left, right);
        else vlc.setVolume(Math.round(100 * Math.max(0f, Math.min(1f, (left + right) / 2f))));
    }

    PlaybackParams getPlaybackParams() { return platform != null ? platform.getPlaybackParams() : new PlaybackParams().setSpeed(speed); }
    void setPlaybackParams(PlaybackParams params) {
        speed = params.getSpeed();
        if (platform != null) platform.setPlaybackParams(params); else vlc.setRate(speed);
    }

    void setSurface(Surface next) {
        if (released) return;
        if (next != null && !next.isValid()) next = null;
        if (platform != null) {
            try { platform.setSurface(next); } catch (RuntimeException ignored) {}
            return;
        }
        IVLCVout output = vlc.getVLCVout();
        if (surface == next && next != null && next.isValid() && output.areViewsAttached()) return;
        surface = null;
        output.detachViews();
        if (next != null && next.isValid()) {
            output.setVideoSurface(next, null);
            output.attachViews((vout, width, height, visibleWidth, visibleHeight, sarNum, sarDen) -> {
                if (!released && sizeListener != null) {
                    int w = sarNum > 0 && sarDen > 0 ? (int) ((long) visibleWidth * sarNum / sarDen) : visibleWidth;
                    sizeListener.onSize(this, w, visibleHeight);
                }
            });
            surface = next;
            prepareSoftwareWhenReady();
        }
    }

    private void reportSize() {
        Media.VideoTrack track = vlc.getCurrentVideoTrack();
        if (track != null && sizeListener != null) sizeListener.onSize(this, track.width, track.height);
    }

    MediaPlayer.TrackInfo[] getTrackInfo() { return platform != null ? platform.getTrackInfo() : new MediaPlayer.TrackInfo[0]; }
    void selectTrack(int index) { if (platform != null) platform.selectTrack(index); else vlc.setSpuTrack(index); }
    void deselectTrack(int index) { if (platform != null) platform.deselectTrack(index); else vlc.setSpuTrack(-1); }
    void disableSoftwareSubtitles() { if (vlc != null) vlc.setSpuTrack(-1); }
    void setSubtitleDelay(int millis) { if (vlc != null) vlc.setSpuDelay(millis * 1000L); }

    List<PlayerManager.SubtitleTrack> softwareSubtitleTracks() {
        List<PlayerManager.SubtitleTrack> result = new ArrayList<>();
        if (vlc == null) return result;
        org.videolan.libvlc.MediaPlayer.TrackDescription[] tracks = vlc.getSpuTracks();
        if (tracks != null) for (org.videolan.libvlc.MediaPlayer.TrackDescription track : tracks) {
            if (track.id >= 0) result.add(new PlayerManager.SubtitleTrack(track.id, track.name, false));
        }
        return result;
    }
}
