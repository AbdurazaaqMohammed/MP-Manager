package io.github.abdurazaaqmohammed.ui.player.media;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;

import androidx.core.app.NotificationCompat;

import java.io.File;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerPlaybackState;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerQueueItem;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionListener;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionPort;
import io.github.abdurazaaqmohammed.util.misc.BitmapUtils;

public class MusicService extends Service implements PlayerSessionListener {

    private static final String CHANNEL_ID = "music_playback";
    private static final int NOTIF_ID = 1001;
    public static final String ACTION_PLAY_PAUSE = "io.github.abdurazaaqmohammed.ui.viewer.PLAY_PAUSE";
    public static final String ACTION_NEXT = "io.github.abdurazaaqmohammed.ui.viewer.NEXT";
    public static final String ACTION_PREV = "io.github.abdurazaaqmohammed.ui.viewer.PREV";
    public static final String ACTION_STOP = "io.github.abdurazaaqmohammed.ui.viewer.STOP";
    public static final String ACTION_CLOSE = "io.github.abdurazaaqmohammed.ui.viewer.CLOSE";
    public static final String ACTION_REFRESH = "io.github.abdurazaaqmohammed.ui.viewer.REFRESH";

    private NotificationManager notifManager;
    private MediaSessionCompat mediaSession;
    private PlayerSessionPort playerSession;
    private boolean isForeground;
    private final Object sessionLock = new Object();

    @Override
    public void onCreate() {
        super.onCreate();
        playerSession = ServiceLocator.get().playerSession();
        playerSession.addListener(this);
        notifManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        createNotificationChannel();

        mediaSession = new MediaSessionCompat(this, "MusicService");
        mediaSession.setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS | MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS);
        mediaSession.setCallback(new MediaSessionCompat.Callback() {
            @Override public void onPlay() { playerSession.play(); }
            @Override public void onPause() { playerSession.pause(); }



            @Override public void onSkipToNext() { playerSession.next(); }
            @Override public void onSkipToPrevious() { playerSession.previous(); }
            @Override public void onSeekTo(long pos) { playerSession.seekTo(pos); }
        });
        mediaSession.setActive(true);

        if (Build.VERSION.SDK_INT > 32) {
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_PLAY_PAUSE), Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_NEXT), Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_PREV), Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_STOP), Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_CLOSE), Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_REFRESH), Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_PLAY_PAUSE));
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_NEXT));
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_PREV));
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_STOP));
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_CLOSE));
            registerReceiver(notificationReceiver, new IntentFilter(ACTION_REFRESH));
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            switch (intent.getAction()) {
                case ACTION_PLAY_PAUSE: playerSession.playPause(); break;
                case ACTION_NEXT: playerSession.next(); break;
                case ACTION_PREV: playerSession.previous(); break;
                case ACTION_STOP: playerSession.clearQueue(); break;
                case ACTION_CLOSE: playerSession.clearQueue(); stopSelf(); break;
                default: updateNotification(); break;
            }
        } else {
            updateNotification();
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        playerSession.removeListener(this);
        try { unregisterReceiver(notificationReceiver); } catch (Exception ignored) {}
        if (mediaSession != null) {
            mediaSession.setActive(false);
            mediaSession.release();
        }
        stopForeground(true);
        super.onDestroy();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel_music), NotificationManager.IMPORTANCE_LOW);
            channel.setDescription(getString(R.string.notif_music_desc));
            channel.setShowBadge(false);
            notifManager.createNotificationChannel(channel);
        }
    }

    @SuppressWarnings("deprecation")
    private void updateNotification() {
        PlayerQueueItem item = playerSession.getCurrentQueueItem();
        if (item == null) { if (isForeground) { stopForeground(true); isForeground = false; } stopSelf(); return; }

        boolean playing = playerSession.isPlaying();
        int position = playerSession.getCurrentPosition();
        int duration = playerSession.getDuration();

        PendingIntent openIntent = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        PendingIntent playPauseIntent = PendingIntent.getBroadcast(this, 1,
                new Intent(ACTION_PLAY_PAUSE), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent nextIntent = PendingIntent.getBroadcast(this, 2,
                new Intent(ACTION_NEXT), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent prevIntent = PendingIntent.getBroadcast(this, 3,
                new Intent(ACTION_PREV), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent closeIntent = PendingIntent.getBroadcast(this, 4,
                new Intent(ACTION_CLOSE), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Bitmap artwork = loadArtwork(item);

        long stateActions = PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PLAY_PAUSE
                | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS | PlaybackStateCompat.ACTION_SKIP_TO_NEXT
                | PlaybackStateCompat.ACTION_SEEK_TO | PlaybackStateCompat.ACTION_STOP;

        PlaybackStateCompat.Builder psb = new PlaybackStateCompat.Builder();
        psb.setState(playing ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED,
                position, playing ? 1f : 0f);
        psb.setActions(stateActions);
        synchronized (sessionLock) {
            mediaSession.setPlaybackState(psb.build());
        }

        androidx.media.app.NotificationCompat.MediaStyle mediaStyle = new androidx.media.app.NotificationCompat.MediaStyle()
                .setMediaSession(mediaSession.getSessionToken())
                .setShowActionsInCompactView(0, 1, 2)
                .setShowCancelButton(true)
                .setCancelButtonIntent(closeIntent);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(playing ? android.R.drawable.ic_media_play : android.R.drawable.ic_media_pause)
                .setContentTitle(item.title)
                .setContentText(item.artist != null ? item.artist : getString(R.string.music_unknown_artist))
                .setSubText(item.album)
                .setLargeIcon(artwork)
                .setContentIntent(openIntent)
                .setOngoing(playing)
                .setShowWhen(false)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setStyle(mediaStyle)
                .addAction(new NotificationCompat.Action(
                        android.R.drawable.ic_media_previous, getString(R.string.music_previous), prevIntent))
                .addAction(new NotificationCompat.Action(
                        playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                        playing ? getString(R.string.music_pause) : getString(R.string.music_play), playPauseIntent))
                .addAction(new NotificationCompat.Action(
                        android.R.drawable.ic_media_next, getString(R.string.music_next), nextIntent));

        Notification notification = builder.build();

        synchronized (sessionLock) {
            MediaMetadataCompat.Builder mmBuilder = new MediaMetadataCompat.Builder();
            mmBuilder.putString(MediaMetadataCompat.METADATA_KEY_TITLE, item.title);
            mmBuilder.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, item.artist);
            mmBuilder.putString(MediaMetadataCompat.METADATA_KEY_ALBUM, item.album);
            mmBuilder.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration);
            if (artwork != null) mmBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork);
            try {
                mediaSession.setMetadata(mmBuilder.build());
            } catch (RuntimeException binderTooLarge) {
                if (artwork != null) {
                    mmBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, null);
                    try {
                        mediaSession.setMetadata(mmBuilder.build());
                    } catch (RuntimeException ignored) {
                    }
                }
            }
        }

        if (!isForeground) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, notification);
            }
            isForeground = true;
        } else {
            notifManager.notify(NOTIF_ID, notification);
        }
    }

    private Bitmap loadArtwork(PlayerQueueItem item) {
        // Videos rarely carry cover art. Parsing a very large MP4 on every
        // notification update costs memory and I/O for no visible benefit.
        if (item == null || item.isVideo) return null;
        Uri uri = item.uriString != null ? Uri.parse(item.uriString)
                : (item.path != null ? Uri.fromFile(new File(item.path)) : null);
        if (uri == null) return null;
        String key = uri.toString() + "|" + item.title;
        if (key.equals(lastArtworkKey)) return lastArtwork;
        lastArtworkKey = key;
        lastArtwork = null;
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(this, uri);
            lastArtwork = BitmapUtils.decodeSampled(mmr.getEmbeddedPicture(), 512);
            return lastArtwork;
        } catch (Exception ignored) {
            return null;
        } finally {
            try { mmr.release(); } catch (Exception ignored) {}
        }
    }

    private String lastArtworkKey;
    private Bitmap lastArtwork;

    private final BroadcastReceiver notificationReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (ACTION_PLAY_PAUSE.equals(action)) playerSession.playPause();
            else if (ACTION_NEXT.equals(action)) playerSession.next();
            else if (ACTION_PREV.equals(action)) playerSession.previous();
            else if (ACTION_STOP.equals(action) || ACTION_CLOSE.equals(action)) { playerSession.clearQueue(); stopSelf(); }
            else if (ACTION_REFRESH.equals(action)) updateNotification();
        }
    };

    @Override
    public void onStateChanged(PlayerPlaybackState newState) {
        if (newState == PlayerPlaybackState.PLAYING || newState == PlayerPlaybackState.PAUSED) {
            updateNotification();
        } else if (newState == PlayerPlaybackState.ENDED && playerSession.getQueueSnapshot().isEmpty()) {
            stopSelf();
        } else if (newState == PlayerPlaybackState.STOPPED
                || newState == PlayerPlaybackState.ERROR
                || newState == PlayerPlaybackState.IDLE) {
            // Nothing to show and nothing playing: don't linger in background.
            try {
                stopForeground(true);
            } catch (Exception ignored) {
            }
            isForeground = false;
            stopSelf();
        }
    }

    @Override
    public void onPositionChanged(long positionMs, long durationMs) {
        if (isForeground) {
            PlaybackStateCompat.Builder psb = new PlaybackStateCompat.Builder();
            boolean playing = playerSession.isPlaying();
            psb.setState(playing ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED,
                    positionMs, playing ? 1f : 0f);
            psb.setActions(PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PLAY_PAUSE
                    | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS | PlaybackStateCompat.ACTION_SKIP_TO_NEXT
                    | PlaybackStateCompat.ACTION_SEEK_TO | PlaybackStateCompat.ACTION_STOP);
            synchronized (sessionLock) {
                mediaSession.setPlaybackState(psb.build());
            }
            PlayerQueueItem item = playerSession.getCurrentQueueItem();
            if (item != null && durationMs > 0) {
                MediaMetadataCompat.Builder mmBuilder = new MediaMetadataCompat.Builder();
                mmBuilder.putString(MediaMetadataCompat.METADATA_KEY_TITLE, item.title);
                mmBuilder.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, item.artist);
                mmBuilder.putString(MediaMetadataCompat.METADATA_KEY_ALBUM, item.album);
                mmBuilder.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationMs);
                synchronized (sessionLock) {
                    mediaSession.setMetadata(mmBuilder.build());
                }
            }
        }
    }

    @Override public void onTrackChanged(PlayerQueueItem item) { updateNotification(); }
    @Override public void onError(String message) {}
    @Override public void onBufferUpdate(int percent) {}
}
