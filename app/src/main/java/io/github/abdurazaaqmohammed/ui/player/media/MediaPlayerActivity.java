package io.github.abdurazaaqmohammed.ui.player.media;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Typeface;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.util.Rational;
import android.util.TypedValue;
import android.util.Log;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerPlaybackState;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerQueueItem;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerRepeatMode;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionListener;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionPort;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSubtitleTrack;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.BitmapUtils;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager;
import io.github.abdurazaaqmohammed.ui.viewer.SubtitleUtil;

public class MediaPlayerActivity extends BaseActivity implements
        PlayerSessionListener,
        SurfaceHolder.Callback {

    private static final String PREF_ORIENTATION_MODE = "player_orientation_mode";
    private static final int ORIENTATION_FOLLOW = 0;
    private static final int ORIENTATION_LANDSCAPE = 1;
    private static final int ORIENTATION_PORTRAIT = 2;

    private PlayerSessionPort playerSession;
    private SurfaceView surfaceView;
    private FrameLayout videoContainer;
    private LinearLayout artworkContainer, abRepeatBar, controlsContainer;
    private View toolbar;
    private ImageView artworkView;
    private TextView trackTitle, trackArtist, trackAlbum, currentTime, totalTime, speedLabel, errorMessage, bufferingIndicator, subtitleView;
    private ImageButton btnPlayPause, btnNext, btnPrevious, btnRewind, btnFastForward, btnRepeat, btnShuffle, btnMute, btnQueue, btnLock, btnSettings, btnAspect, btnOrientation, btnUnlock, btnMinimize, btnPip;
    private boolean isMinimizing;
    private boolean pipActive;
    private Button btnSetA, btnSetB;
    private ImageButton btnClearAB;
    private SeekBar seekBar, speedSeekBar, volumeSeekBar;
    private RecyclerView queueList;
    private RecyclerView.Adapter<?> queueAdapter;
    private boolean controlsLocked;
    private boolean controlsVisible = true;
    private boolean userIsSeeking;
    private boolean pausedForBackground;
    private boolean codecBusy;
    private PlayerQueueItem codecPromptedItem;
    private ProgressManager codecProgressDialog;
    private volatile java.util.concurrent.Future<?> codecTask;
    private volatile int codecGeneration;
    private int prepareGeneration;
    private PlayerQueueItem pendingSoftwareItem;
    private int videoW;
    private int videoH;
    private int aspectMode;
    // Screen orientation mode: 0 = follow system, 1 = landscape, 2 = portrait
    private int orientationMode;
    private int fitRetryCount;
    private SharedPreferences prefs;
    private GestureDetector gestureDetector;
    private View seekOverlay;
    private TextView seekDeltaText, seekTargetText, speedOverlay;
    private boolean isSwipeSeeking;
    private float touchStartX, touchStartY;
    private int seekStartPosition, seekTargetPosition;
    private boolean temporarySpeedActive;
    private int temporarySpeedIndex;
    private float temporarySpeedStartY;
    private float temporarySpeedOriginal;
    private final float[] temporarySpeeds = {0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 2.5f, 3f};
    private VelocityTracker velocityTracker;
    private final Handler autoHideHandler = AppExecutors.mainHandler();
    private final Runnable autoHideRunnable = this::hideControls;
    private final Runnable autoHideUnlockRunnable = this::hideUnlock;

    public static void open(Activity activity) {
        Intent intent = new Intent(activity, MediaPlayerActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(intent);
    }

    public static void openAndPlay(Activity activity, String filePath) {
        Intent intent = new Intent(activity, MediaPlayerActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra("play_path", filePath);
        activity.startActivity(intent);
    }

    /**
     * The player edge-to-edge and hides the system bars itself; the shared
     * theming layer must not repaint them (its surface color is exactly the
     * light strip the user sees above the video).
     */
    @Override
    protected boolean themeAppliesSystemBars() {
        return false;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Edge-to-edge: let the window draw behind the status/navigation bars.
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_media_player);

        playerSession = ServiceLocator.get().playerSession();
        prefs = PreferenceManager.getDefaultSharedPreferences(this);
        playerSession.addListener(this);

        initViews();
        applyOrientation();
        hideSystemBars();
        setupControls();
        setupSeekBar();
        setupVideoSurface();
        setupQueueList();

        String playPath = getIntent().getStringExtra("play_path");
        if (playPath != null) {
            if (!isCurrentlyLoadedPath(playPath)) {
                playPathWithSiblings(playPath);
            }
        } else if (playerSession.getPlaybackState() == PlayerPlaybackState.IDLE && playerSession.getQueueSnapshot().isEmpty()) {
            finish();
        }

        updateUIForCurrentItem();
        updateControlsState();
        updatePlayPauseIcon();
    }

    private void initViews() {
        surfaceView = findViewById(R.id.surfaceView);
        videoContainer = findViewById(R.id.videoContainer);
        artworkContainer = findViewById(R.id.artworkContainer);
        abRepeatBar = findViewById(R.id.abRepeatBar);
        controlsContainer = findViewById(R.id.controlsContainer);
        artworkView = findViewById(R.id.artworkView);
        trackTitle = findViewById(R.id.trackTitle);
        trackArtist = findViewById(R.id.trackArtist);
        trackAlbum = findViewById(R.id.trackAlbum);
        currentTime = findViewById(R.id.currentTime);
        totalTime = findViewById(R.id.totalTime);
        speedLabel = findViewById(R.id.speedLabel);
        errorMessage = findViewById(R.id.errorMessage);
        bufferingIndicator = findViewById(R.id.bufferingIndicator);
        subtitleView = findViewById(R.id.subtitleView);
        applySubtitleStyle();
        seekOverlay = findViewById(R.id.seekOverlay);
        seekDeltaText = findViewById(R.id.seekDeltaText);
        seekTargetText = findViewById(R.id.seekTargetText);
        speedOverlay = findViewById(R.id.speedOverlay);
        toolbar = findViewById(R.id.toolbar);

        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnNext = findViewById(R.id.btnNext);
        btnPrevious = findViewById(R.id.btnPrevious);
        btnRewind = findViewById(R.id.btnRewind);
        btnFastForward = findViewById(R.id.btnFastForward);
        btnRepeat = findViewById(R.id.btnRepeat);
        btnShuffle = findViewById(R.id.btnShuffle);
        btnMute = findViewById(R.id.btnMute);
        btnQueue = findViewById(R.id.btnQueue);
        btnLock = findViewById(R.id.btnLock);
        btnMinimize = findViewById(R.id.btnMinimize);
        btnSettings = findViewById(R.id.btnSettings);
        btnAspect = findViewById(R.id.btnAspect);
        btnOrientation = findViewById(R.id.btnOrientation);
        btnUnlock = findViewById(R.id.btnUnlock);
        btnPip = findViewById(R.id.btnPip);
        btnSetA = findViewById(R.id.btnSetA);
        btnSetB = findViewById(R.id.btnSetB);
        btnClearAB = findViewById(R.id.btnClearAB);

        seekBar = findViewById(R.id.seekBar);
        speedSeekBar = findViewById(R.id.speedSeekBar);
        volumeSeekBar = findViewById(R.id.volumeSeekBar);
        queueList = findViewById(R.id.queueList);
        videoW = playerSession.getLastVideoWidth();
        videoH = playerSession.getLastVideoHeight();
        aspectMode = prefs.getInt("video_aspect_mode", 0);
        orientationMode = prefs.getInt(PREF_ORIENTATION_MODE, ORIENTATION_FOLLOW);
        videoContainer.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, orr, ob) -> {
            if (r - l != orr - ol || b - t != ob - ot) fitVideo();
        });
        videoContainer.post(this::fitVideo);
    }

    private void setupControls() {
        btnPlayPause.setOnClickListener(v -> playerSession.playPause());
        btnNext.setOnClickListener(v -> { playerSession.next(); showControlsTemporarily(); });
        btnPrevious.setOnClickListener(v -> { playerSession.previous(); showControlsTemporarily(); });
        btnRewind.setOnClickListener(v -> { playerSession.skipBackward(); showControlsTemporarily(); });
        btnFastForward.setOnClickListener(v -> { playerSession.skipForward(); showControlsTemporarily(); });

        btnRepeat.setOnClickListener(v -> {
            PlayerRepeatMode[] modes = PlayerRepeatMode.values();
            int next = (playerSession.getPlayerRepeatMode().ordinal() + 1) % modes.length;
            playerSession.setPlayerRepeatMode(modes[next]);
            updateRepeatIcon();
        });

        btnShuffle.setOnClickListener(v -> {
            playerSession.setShuffle(!playerSession.isShuffle());
            btnShuffle.setAlpha(playerSession.isShuffle() ? 1.0f : 0.4f);
        });

        btnMute.setOnClickListener(v -> {
            playerSession.setMuted(!playerSession.isMuted());
            btnMute.setImageResource(playerSession.isMuted()
                    ? R.drawable.volume_off_24px
                    : R.drawable.volume_up_24px);
        });

        btnLock.setOnClickListener(v -> setLocked(!controlsLocked));

        if (btnMinimize != null) {
            btnMinimize.setOnClickListener(v -> {
                isMinimizing = true;
                finish();
            });
        }

        btnUnlock.setOnClickListener(v -> setLocked(false));

        btnAspect.setOnClickListener(v -> cycleAspectMode());
        btnOrientation.setOnClickListener(v -> cycleOrientation());

        if (btnPip != null) {
            btnPip.setOnClickListener(v -> enterPip());
        }

        btnSettings.setOnClickListener(v -> showPlayerSettings());

        btnQueue.setOnClickListener(v -> toggleQueue());
    }

    private boolean pipSupported() {
        return PipSupport.isSupported(Build.VERSION.SDK_INT,
                getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE));
    }

    private boolean isInPipMode() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
    }

    private void updatePipButton() {
        if (btnPip == null) return;
        PlayerQueueItem item = playerSession.getCurrentQueueItem();
        boolean video = item != null && item.isVideo;
        btnPip.setVisibility(pipSupported() && video ? View.VISIBLE : View.GONE);
    }

    private void enterPip() {
        if (!pipSupported()) return;
        PlayerQueueItem item = playerSession.getCurrentQueueItem();
        if (item == null || !item.isVideo) return;
        try {
            int[] aspect = PipSupport.aspectRatio(videoW, videoH);
            PictureInPictureParams params = new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(aspect[0], aspect[1]))
                    .build();
            // Set the flag before the transition: player callbacks can fire
            // while the system still reports full-screen mode.
            pipActive = true;
            if (enterPictureInPictureMode(params)) {
                setPipUi(true);
            } else {
                pipActive = false;
            }
        } catch (Exception e) {
            pipActive = false;
            Log.w("MediaPlayerPip", "PiP transition failed", e);
        }
    }

    /** Hides the player chrome for the small window, restores it for full screen. */
    private void setPipUi(boolean inPip) {
        pipActive = inPip;
        if (inPip) {
            autoHideHandler.removeCallbacks(autoHideRunnable);
            autoHideHandler.removeCallbacks(autoHideUnlockRunnable);
            toolbar.setVisibility(View.GONE);
            controlsContainer.setVisibility(View.GONE);
            queueList.setVisibility(View.GONE);
            btnUnlock.setVisibility(View.GONE);
        } else {
            updateUIForCurrentItem();
            showControls();
            hideSystemBars();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // System bars can reappear after transient reveal or when returning
        // from another screen; re-apply immersive mode whenever we regain focus.
        if (hasFocus) hideSystemBars();
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        // Home or Recents while a video plays: keep it visible in a small window.
        if (pipSupported() && playerSession.isPlayingVideo()
                && playerSession.getPlaybackState() == PlayerPlaybackState.PLAYING) {
            enterPip();
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inPip, @NonNull Configuration newConfig) {
        super.onPictureInPictureModeChanged(inPip, newConfig);
        setPipUi(inPip);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // The activity handles orientation changes itself (configChanges).
        // Re-apply the requested orientation and immersive bars, then let the
        // surface re-fit to the new container dimensions.
        applyOrientation();
        hideSystemBars();
        if (videoContainer != null) videoContainer.post(this::fitVideo);
    }

    private void setupSeekBar() {
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u) {
                    int dur = playerSession.getDuration();
                    if (dur > 0) currentTime.setText(formatTime((long) p * dur / 1000));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { userIsSeeking = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                int dur = playerSession.getDuration();
                if (dur > 0) playerSession.seekTo(sb.getProgress() * dur / 1000);
                userIsSeeking = false;
                showControlsTemporarily();
            }
        });

        btnSetA.setOnClickListener(v -> {
            int pos = playerSession.getCurrentPosition();
            playerSession.setABRepeat(pos, playerSession.getABRepeatB() >= 0 ? playerSession.getABRepeatB() : pos);
            btnSetA.setText("A:" + formatTime(pos));
            abRepeatBar.setVisibility(View.VISIBLE);
        });
        btnSetB.setOnClickListener(v -> {
            int pos = playerSession.getCurrentPosition();
            int a = playerSession.getABRepeatA() >= 0 ? playerSession.getABRepeatA() : pos;
            playerSession.setABRepeat(a, pos);
            btnSetB.setText("B:" + formatTime(pos));
            abRepeatBar.setVisibility(View.VISIBLE);
        });
        btnClearAB.setOnClickListener(v -> {
            playerSession.clearABRepeat();
            abRepeatBar.setVisibility(View.GONE);
        });

        speedSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u) {
                    float speed = Math.max(0.25f, p / 100f);
                    playerSession.setPlaybackSpeed(speed);
                    speedLabel.setText(String.format("%.1fx", speed));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        volumeSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u) playerSession.setVolume(p / 100f, p / 100f);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        setupGestureControls();
    }

    private void setupGestureControls() {
        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public void onLongPress(@NonNull MotionEvent e) {
                if (!playerSession.isPlayingVideo() || controlsLocked || temporarySpeedActive) return;
                temporarySpeedActive = true;
                temporarySpeedStartY = e.getY();
                temporarySpeedOriginal = playerSession.getPlaybackSpeed();
                float startingSpeed = Math.max(2f, temporarySpeedOriginal);
                temporarySpeedIndex = nearestTemporarySpeedIndex(startingSpeed);
                applyTemporarySpeed();
            }
            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                if (controlsLocked) return false;
                float screenWidth = getWindow().getDecorView().getWidth();
                if (e.getX() < screenWidth / 3f) {
                    playerSession.skipBackward();
                } else if (e.getX() > screenWidth * 2f / 3f) {
                    playerSession.skipForward();
                } else {
                    playerSession.playPause();
                }
                showControlsTemporarily();
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(@NonNull MotionEvent e) {
                if (playerSession.isPlayingVideo()) {
                    if (controlsLocked) {
                        showUnlockOnly();
                        return true;
                    }
                    if (controlsVisible) hideControls();
                    else showControlsTemporarily();
                }
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float vX, float vY) {
                if (controlsLocked) return false;
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dx) > Math.abs(vY * 3) && Math.abs(dx) > 100) {
                    if (dx > 0) playerSession.skipBackward();
                    else playerSession.skipForward();
                    showControlsTemporarily();
                    return true;
                }
                return false;
            }
        });

        videoContainer.setOnTouchListener((v, event) -> {
            if (controlsLocked) {
                gestureDetector.onTouchEvent(event);
                return true;
            }
            if (velocityTracker == null) {
                velocityTracker = VelocityTracker.obtain();
            }
            velocityTracker.addMovement(event);

            int action = event.getActionMasked();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    touchStartX = event.getX();
                    touchStartY = event.getY();
                    seekStartPosition = playerSession.getCurrentPosition();
                    seekTargetPosition = seekStartPosition;
                    isSwipeSeeking = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getX() - touchStartX;
                    float dy = event.getY() - touchStartY;
                    if (temporarySpeedActive) {
                        updateTemporarySpeed(event.getY());
                        return true;
                    }
                    if (!isSwipeSeeking) {
                        float touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
                        if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                            isSwipeSeeking = true;
                            if (controlsVisible) hideControls();
                            if (seekOverlay != null) seekOverlay.setVisibility(View.VISIBLE);
                        }
                    }
                    if (isSwipeSeeking) {
                        velocityTracker.computeCurrentVelocity(1000);
                        float vx = velocityTracker.getXVelocity();
                        float speedFactor = 1.0f + Math.min(Math.abs(vx) / 600f, 4.0f);
                        int duration = playerSession.getDuration();
                        float screenWidth = Math.max(1, v.getWidth());
                        float progressFraction = (dx / screenWidth) * speedFactor;
                        long deltaMs = (long) (progressFraction * Math.min(duration > 0 ? duration : 300000, 180000));
                        int target = (int) Math.max(0, Math.min(duration > 0 ? duration : Integer.MAX_VALUE, seekStartPosition + deltaMs));
                        seekTargetPosition = target;

                        // Seek MediaPlayer in real-time so the frame at the target time renders on screen
                        playerSession.seekTo(target);

                        if (seekOverlay != null) {
                            seekOverlay.setVisibility(View.VISIBLE);
                            long diffMs = target - seekStartPosition;
                            String sign = diffMs >= 0 ? "+" : "-";
                            long absDiff = Math.abs(diffMs);
                            seekDeltaText.setText(sign + formatTime(absDiff));
                            seekTargetText.setText(formatTime(target) + " / " + formatTime(duration));
                        }
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (temporarySpeedActive) {
                        restoreTemporarySpeed();
                        if (velocityTracker != null) { velocityTracker.recycle(); velocityTracker = null; }
                        return true;
                    }
                    if (isSwipeSeeking) {
                        isSwipeSeeking = false;
                        if (seekOverlay != null) seekOverlay.setVisibility(View.GONE);
                        playerSession.seekTo(seekTargetPosition);
                        if (action == MotionEvent.ACTION_UP && playerSession.getPlaybackState() != PlayerPlaybackState.PLAYING) {
                            playerSession.play();
                        }
                        showControlsTemporarily();
                        if (velocityTracker != null) {
                            velocityTracker.recycle();
                            velocityTracker = null;
                        }
                        return true;
                    }
                    if (velocityTracker != null) {
                        velocityTracker.recycle();
                        velocityTracker = null;
                    }
                    break;
            }

            gestureDetector.onTouchEvent(event);
            return true;
        });
        videoContainer.setClickable(true);
        videoContainer.setFocusable(true);
    }

    private int nearestTemporarySpeedIndex(float speed) {
        int best = 0;
        float distance = Float.MAX_VALUE;
        for (int i = 0; i < temporarySpeeds.length; i++) {
            float d = Math.abs(temporarySpeeds[i] - speed);
            if (d < distance) { distance = d; best = i; }
        }
        return best;
    }

    private void updateTemporarySpeed(float y) {
        int next = Math.round((temporarySpeedStartY - y) / (48f * getResources().getDisplayMetrics().density));
        int bounded = Math.max(0, Math.min(temporarySpeeds.length - 1, temporarySpeedIndex + next));
        if (bounded != temporarySpeedIndex) {
            temporarySpeedIndex = bounded;
            temporarySpeedStartY = y;
            applyTemporarySpeed();
        }
    }

    private void applyTemporarySpeed() {
        float speed = temporarySpeeds[temporarySpeedIndex];
        playerSession.setPlaybackSpeed(speed);
        speedOverlay.setText(String.format(Locale.getDefault(), "%.2fx", speed));
        speedOverlay.setVisibility(View.VISIBLE);
        videoContainer.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
    }

    private void restoreTemporarySpeed() {
        temporarySpeedActive = false;
        speedOverlay.setVisibility(View.GONE);
        playerSession.setPlaybackSpeed(temporarySpeedOriginal);
        updateUIForCurrentItem();
    }

    private void showControls() {
        if (controlsLocked || pipActive || isInPipMode()) return;
        controlsVisible = true;
        toolbar.setVisibility(View.VISIBLE);
        controlsContainer.setVisibility(View.VISIBLE);
        if (playerSession.isPlayingVideo()) {
            autoHideHandler.removeCallbacks(autoHideRunnable);
            autoHideHandler.postDelayed(autoHideRunnable, 5000);
        }
    }

    private void hideControls() {
        controlsVisible = false;
        toolbar.setVisibility(View.GONE);
        controlsContainer.setVisibility(View.GONE);
        queueList.setVisibility(View.GONE);
        autoHideHandler.removeCallbacks(autoHideRunnable);
        hideUnlock();
    }

    private void showUnlockOnly() {
        controlsVisible = false;
        toolbar.setVisibility(View.GONE);
        controlsContainer.setVisibility(View.GONE);
        queueList.setVisibility(View.GONE);
        btnUnlock.setVisibility(View.VISIBLE);
        autoHideHandler.removeCallbacks(autoHideRunnable);
        autoHideHandler.removeCallbacks(autoHideUnlockRunnable);
        autoHideHandler.postDelayed(autoHideUnlockRunnable, 3000);
    }

    private void hideUnlock() {
        autoHideHandler.removeCallbacks(autoHideUnlockRunnable);
        if (btnUnlock != null) btnUnlock.setVisibility(View.GONE);
    }

    private void setLocked(boolean locked) {
        controlsLocked = locked;
        hideUnlock();
        btnLock.setImageResource(locked
                ? R.drawable.lock_24px
                : R.drawable.lock_open_24px);
        btnLock.setColorFilter(locked ? 0xFFFF4444 : 0xFFFFFFFF);
        if (locked) hideControls();
        else showControlsTemporarily();
    }

    private void cycleAspectMode() {
        aspectMode = (aspectMode + 1) % 4;
        prefs.edit().putInt("video_aspect_mode", aspectMode).apply();
        fitVideo();
        MpFeedback.show(this, getString(R.string.aspect_mode, aspectName()), null);
        showControlsTemporarily();
    }

    private void cycleOrientation() {
        if (isInPipMode() || pipActive) return;
        orientationMode = (orientationMode + 1) % 3;
        prefs.edit().putInt(PREF_ORIENTATION_MODE, orientationMode).apply();
        applyOrientation();
        int messageRes = orientationMode == ORIENTATION_LANDSCAPE
                ? R.string.orientation_landscape
                : orientationMode == ORIENTATION_PORTRAIT
                        ? R.string.orientation_portrait
                        : R.string.orientation_follow;
        MpFeedback.show(this, getString(messageRes), null);
        showControlsTemporarily();
    }

    private String aspectName() {
        switch (aspectMode) {
            case 1: return getString(R.string.aspect_fill);
            case 2: return "16:9";
            case 3: return "4:3";
            default: return getString(R.string.aspect_fit);
        }
    }

    private void applyOrientation() {
        int requested = orientationMode == ORIENTATION_LANDSCAPE
                ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : orientationMode == ORIENTATION_PORTRAIT
                        ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        setRequestedOrientation(requested);
    }

    /**
     * Immersive playback: hide the status and navigation bars so the video
     * surface fills the entire window. Without this, the bars paint over the
     * screen edges (top and, in landscape, the side) in the light surface
     * color, leaving the "white borders" the user sees around the video.
     * A swipe from the bar edge temporarily reveals them again.
     */
    private void hideSystemBars() {
        if (isFinishing() || isDestroyed() || pipActive || isInPipMode()) return;
        // Paint the bars (and the window behind them) black, never the light
        // surface color. Even if a bar briefly resurfaces it blends with the
        // video letterbox instead of showing a white strip.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(Color.BLACK);
            getWindow().setNavigationBarColor(Color.BLACK);
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        }
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.hide(WindowInsetsCompat.Type.statusBars()
                    | WindowInsetsCompat.Type.navigationBars());
            // Show on swipe but auto-hide again, rather than STICKY which keeps
            // a light bar visible until the next touch.
            controller.setSystemBarsBehavior(
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_BARS_BY_SWIPE);
        }
        clearContentInsetsPadding();
    }

    /**
     * BaseActivity pads the content view by the system-bar insets so normal
     * screens avoid the bars. After hiding the bars, many devices (gesture
     * navigation, transient bars, display cutout) still report non-zero insets,
     * so that padding survives and reveals the light window background as the
     * "white borders". Take over the insets listener here and keep padding at
     * zero for the whole playback session, regardless of what insets report.
     */
    private void clearContentInsetsPadding() {
        View content = getWindow().getDecorView().findViewById(android.R.id.content);
        if (content == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            v.setPadding(0, 0, 0, 0);
            // Consume so no child re-applies the system-bar padding.
            return WindowInsetsCompat.CONSUMED;
        });
        content.setPadding(0, 0, 0, 0);
        ViewCompat.requestApplyInsets(content);
    }

    private void fitVideo() {
        if (videoW <= 0 || videoH <= 0 || surfaceView == null || videoContainer == null) return;
        if (videoContainer.getVisibility() != View.VISIBLE || !playerSession.isPlayingVideo()) return;
        int cw = videoContainer.getWidth();
        int ch = videoContainer.getHeight();
        if (cw <= 0 || ch <= 0) {
            if (fitRetryCount++ < 20) videoContainer.postDelayed(this::fitVideo, 100);
            return;
        }
        fitRetryCount = 0;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) surfaceView.getLayoutParams();
        if (aspectMode == 1) {
            params.width = FrameLayout.LayoutParams.MATCH_PARENT;
            params.height = FrameLayout.LayoutParams.MATCH_PARENT;
        } else {
            float target = aspectMode == 2 ? 16f / 9f : aspectMode == 3 ? 4f / 3f : (float) videoW / videoH;
            float containerRatio = (float) cw / ch;
            if (target > containerRatio) {
                params.width = FrameLayout.LayoutParams.MATCH_PARENT;
                params.height = (int) (cw / target);
            } else {
                params.height = FrameLayout.LayoutParams.MATCH_PARENT;
                params.width = (int) (ch * target);
            }
        }
        surfaceView.setLayoutParams(params);
    }

    private void showControlsTemporarily() {
        showControls();
    }

    private void toggleQueue() {
        if (queueList.getVisibility() == View.VISIBLE) {
            queueList.setVisibility(View.GONE);
            showControlsTemporarily();
        } else {
            queueList.setVisibility(View.VISIBLE);
            if (!controlsVisible) showControlsTemporarily();
        }
    }

    private void updateRepeatIcon() {
        switch (playerSession.getPlayerRepeatMode()) {
            case OFF:
                btnRepeat.setAlpha(0.4f);
                btnRepeat.setImageResource(R.drawable.repeat_24px);
                break;
            case ONE:
                btnRepeat.setAlpha(1.0f);
                btnRepeat.setImageResource(R.drawable.repeat_one_24px);
                break;
            case ALL:
                btnRepeat.setAlpha(1.0f);
                btnRepeat.setImageResource(R.drawable.repeat_on_24px);
                break;
        }
    }

    private void setupVideoSurface() {
        surfaceView.getHolder().addCallback(this);
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        playerSession.setVideoSurface(holder.getSurface());
        if (playerSession.getPlaybackState() == PlayerPlaybackState.ERROR || playerSession.getPlaybackState() == PlayerPlaybackState.STOPPED) {
            playerSession.play();
        }
        surfaceView.post(this::fitVideo);
    }

    @Override public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int width, int height) {
        fitVideo();
    }
    @Override public void surfaceDestroyed(@NonNull SurfaceHolder holder) {
        // The Surface is released even during a configuration change.
        // Keep it and the next play() passes a released Surface to MediaPlayer.
        playerSession.setVideoSurface(null);
    }

    private void setupQueueList() {
        queueList.setLayoutManager(new LinearLayoutManager(this));
        updateQueueAdapter();
        queueList.setVisibility(View.GONE);
    }

    private void updateQueueAdapter() {
        queueAdapter = new QueueSnapshotAdapter(playerSession.getQueueSnapshot(), playerSession.getCurrentIndex(),
                new QueueItemClickListener() {
                    @Override public void onItemClick(int index) {
                        playerSession.addAndPlay(index);
                        queueList.setVisibility(View.GONE);
                        showControlsTemporarily();
                    }
                    @Override public void onRemoveClick(int index) {
                        playerSession.removeFromQueue(index);
                        updateQueueAdapter();
                    }
                });
        queueList.setAdapter(queueAdapter);
    }

    private interface QueueItemClickListener {
        void onItemClick(int index);
        void onRemoveClick(int index);
    }

    private static final class QueueSnapshotAdapter extends RecyclerView.Adapter<QueueSnapshotAdapter.ViewHolder> {
        private final List<PlayerQueueItem> items;
        private final int currentIndex;
        private final QueueItemClickListener listener;

        QueueSnapshotAdapter(List<PlayerQueueItem> items, int currentIndex, QueueItemClickListener listener) {
            this.items = items;
            this.currentIndex = currentIndex;
            this.listener = listener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ViewHolder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_queue, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            PlayerQueueItem item = items.get(position);
            holder.indexView.setText(String.valueOf(position + 1));
            holder.titleView.setText(item.title != null ? item.title : "Unknown");
            holder.artistView.setText(item.artist != null ? item.artist : "");
            long dur = item.duration;
            holder.durationView.setText(dur > 0
                    ? String.format("%d:%02d", dur / 60000, (dur / 1000) % 60) : "--:--");
            holder.itemView.setAlpha(position == currentIndex ? 1.0f : 0.6f);
            holder.btnRemove.setOnClickListener(v -> {
                if (listener != null) listener.onRemoveClick(position);
            });
            holder.itemView.setOnClickListener(v -> {
                if (listener != null) listener.onItemClick(position);
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class ViewHolder extends RecyclerView.ViewHolder {
            final TextView indexView, titleView, artistView, durationView;
            final ImageButton btnRemove;

            ViewHolder(View itemView) {
                super(itemView);
                indexView = itemView.findViewById(R.id.indexView);
                titleView = itemView.findViewById(R.id.titleView);
                artistView = itemView.findViewById(R.id.artistView);
                durationView = itemView.findViewById(R.id.durationView);
                btnRemove = itemView.findViewById(R.id.btnRemove);
            }
        }
    }

    @Override
    public void onStateChanged(PlayerPlaybackState newState) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            updatePlayPauseIcon();
            switch (newState) {
                case PLAYING:
                    errorMessage.setVisibility(View.GONE);
                    bufferingIndicator.setVisibility(View.GONE);
                    showControlsTemporarily();
                    break;
                case PREPARING:
                    bufferingIndicator.setVisibility(View.VISIBLE);
                    break;
                case ERROR:
                    bufferingIndicator.setVisibility(View.GONE);
                    errorMessage.setVisibility(View.VISIBLE);
                    errorMessage.setText(R.string.playback_error);
                    showControls();
                    offerSoftwareDecoder();
                    break;
                case ENDED:
                    break;
                default: break;
            }
            updateQueueAdapter();
        });
    }

    private void updatePlayPauseIcon() {
        PlayerPlaybackState s = playerSession.getPlaybackState();
        btnPlayPause.setImageResource(s == PlayerPlaybackState.PLAYING ? R.drawable.pause_24px : R.drawable.ic_start);
    }

    @Override
    public void onPositionChanged(long positionMs, long durationMs) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            currentTime.setText(formatTime(positionMs));
            totalTime.setText(formatTime(durationMs));
            if (!userIsSeeking && durationMs > 0) {
                seekBar.setProgress((int) (positionMs * 1000 / durationMs));
            }
            if (playerSession.hasABRepeat()) {
                int ab = (int) (positionMs * 1000 / Math.max(durationMs, 1L));
                ((SeekBar) findViewById(R.id.abSeekBar)).setProgress(ab);
            }
        });
    }

    @Override
    public void onTrackChanged(PlayerQueueItem item) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            updateUIForCurrentItem();
            updateQueueAdapter();
            startService(new Intent(this, MusicService.class));
        });
    }

    private void updateUIForCurrentItem() {
        PlayerQueueItem item = playerSession.getCurrentQueueItem();
        if (item == null) return;

        boolean isVideo = item.isVideo;
        videoContainer.setVisibility(isVideo ? View.VISIBLE : View.GONE);
        artworkContainer.setVisibility(isVideo ? View.GONE : View.VISIBLE);
        updatePipButton();

        if (isVideo) {
            showControlsTemporarily();
        } else {
            showControls();
        }

        if (!isVideo) {
            trackTitle.setText(item.title != null ? item.title : getString(R.string.media_unknown));
            trackArtist.setText(item.artist != null ? item.artist : getString(R.string.music_unknown_artist));
            trackAlbum.setText(item.album != null ? item.album : "");

            if (item.path != null) {
                MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                try {
                    mmr.setDataSource(this, android.net.Uri.parse(item.uriString));
                    Bitmap artBmp = BitmapUtils.decodeSampled(mmr.getEmbeddedPicture(), 1024);
                    if (artBmp != null) artworkView.setImageBitmap(artBmp);
                    else artworkView.setImageResource(android.R.drawable.ic_menu_gallery);
                } catch (Exception e) {
                    artworkView.setImageResource(android.R.drawable.ic_menu_gallery);
                } finally {
                    try { mmr.release(); } catch (Exception ignored) {}
                }
            }
        }

        updateKeepScreenOn();
        updateRepeatIcon();
        updatePlayPauseIcon();
        btnShuffle.setAlpha(playerSession.isShuffle() ? 1.0f : 0.4f);

        int vol = Math.round(playerSession.isMuted() ? 0 : 100);
        volumeSeekBar.setProgress(vol);

        float speed = playerSession.getPlaybackSpeed();
        speedSeekBar.setProgress((int) (speed * 100));
        speedLabel.setText(String.format("%.1fx", speed));
    }

    private void updateControlsState() {
        PlayerPlaybackState state = playerSession.getPlaybackState();
        boolean enabled = state != PlayerPlaybackState.IDLE && state != PlayerPlaybackState.STOPPED;
        controlsContainer.setEnabled(enabled);
    }

    private void updateKeepScreenOn() {
        if (playerSession.isPlayingVideo() || playerSession.isKeepScreenOn()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    @Override
    public void onError(String message) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            errorMessage.setVisibility(View.VISIBLE);
            errorMessage.setText(message);
            showControls();
        });
    }

    @Override
    public void onBufferUpdate(int percent) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            if (percent < 100) {
                bufferingIndicator.setVisibility(View.VISIBLE);
                bufferingIndicator.setText(getString(R.string.buffering, percent));
            } else {
                bufferingIndicator.setVisibility(View.GONE);
            }
        });
    }

    @Override
    public void onSoftwareDecoderSuggested(PlayerQueueItem item) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, this::offerSoftwareDecoder);
    }

    @Override
    public void onVideoSizeChanged(int width, int height) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            if (width > 0 && height > 0) {
                videoW = width;
                videoH = height;
                updatePipButton();
                fitVideo();
            }
        });
    }

    @Override
    public void onSubtitleCue(String text) {
        AppExecutors.runOnUiIfAlive(MediaPlayerActivity.this, () -> {
            if (subtitleView == null) return;
            if (text == null || text.isEmpty()) {
                subtitleView.setVisibility(View.GONE);
            } else {
                // Multi-line cues: TextView handles \n natively.
                subtitleView.setText(text);
                subtitleView.setVisibility(View.VISIBLE);
            }
        });
    }

    /** Applies persisted subtitle style (size/color/bold/background). */
    private void applySubtitleStyle() {
        if (subtitleView == null) return;
        int sizeSp = prefs.getInt("subtitle_text_size", 18);
        int color = prefs.getInt("subtitle_text_color", Color.WHITE);
        boolean bold = prefs.getBoolean("subtitle_bold", true);
        int bgMode = prefs.getInt("subtitle_bg", 0);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(10, Math.min(40, sizeSp)));
        subtitleView.setTextColor(color);
        subtitleView.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        subtitleView.setShadowLayer(3f, 1f, 1f, Color.BLACK);
        switch (bgMode) {
            case 1:
                // shortcut: subtitle background scrims, exempt by UI_STANDARD §8 (video scrims).
                subtitleView.setBackgroundColor(0x99000000);
                break;
            case 2:
                subtitleView.setBackgroundColor(0xFF000000);
                break;
            default:
                subtitleView.setBackgroundColor(Color.TRANSPARENT);
                break;
        }
        subtitleView.setPadding(16, 4, 16, 4);
    }

    @Override
    public void onSubtitlesChanged() {
        // Track list is read when the dialog opens; nothing to refresh here.
    }

    private void showSubtitlesDialog() {
        PlayerQueueItem item = playerSession.getCurrentQueueItem();
        if (item == null || !item.isVideo) return;
        List<PlayerSubtitleTrack> tracks = playerSession.sessionSubtitleTracks();
        List<String> labels = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        String active = playerSession.getActiveSubtitleLabel();
        labels.add(getString(R.string.subtitles_off)
                + (!playerSession.isSubtitlesEnabled() || active == null ? " ●" : ""));
        indices.add(-1);
        for (PlayerSubtitleTrack t : tracks) {
            String mark = playerSession.isSubtitlesEnabled() && t.label != null
                    && t.label.equals(active) ? " ●" : "";
            String detail = t.external && t.playerTrackIndex == PlayerSessionPort.EXTERNAL_TRACK_INDEX
                    ? " (" + playerSession.getExternalCueCount() + ")" : "";
            labels.add((t.external ? getString(R.string.subtitle_external_prefix) + " " : "")
                    + t.label + detail + mark);
            indices.add(t.playerTrackIndex);
        }
        labels.add(getString(R.string.load_external_subtitles));
        indices.add(-2);
        labels.add(getString(R.string.subtitle_settings));
        indices.add(-3);
        AlertDialog subtitlesDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.subtitles)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    int idx = indices.get(which);
                    if (idx == -1) {
                        playerSession.setSubtitlesEnabled(false);
                    } else if (idx == -2) {
                        pickExternalSubtitle(item);
                    } else if (idx == -3) {
                        showSubtitleSettings();
                    } else {
                        playerSession.setSubtitlesEnabled(true);
                        playerSession.selectSubtitleTrack(idx);
                    }
                }));
        applyChrome(subtitlesDialog);
    }

    private void showSubtitleSettings() {
        final String[] delayLabel = {getString(
                R.string.subtitle_delay_value, playerSession.getSubtitleDelayMs())};
        final String[] sizeLabel = {getString(
                R.string.subtitle_size_value, prefs.getInt("subtitle_text_size", 18))};
        final String[] colorLabel = {colorName(prefs.getInt("subtitle_text_color", Color.WHITE))};
        final String[] bgLabel = {bgName(prefs.getInt("subtitle_bg", 0))};
        final List<String> labels = new ArrayList<>();
        final List<Integer> actions = new ArrayList<>();
        rebuildSubtitleSettings(labels, actions, delayLabel, sizeLabel, colorLabel, bgLabel);
        final AlertDialog dlg = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.subtitle_settings)
                .setItems(labels.toArray(new String[0]), null));
        applyChrome(dlg);
        dlg.getListView().setOnItemClickListener((parent, view, position, id) -> {
            onSubtitleSettingClicked(actions.get(position), dlg,
                    delayLabel, sizeLabel, colorLabel, bgLabel, labels, actions);
        });
    }

    private void rebuildSubtitleSettings(List<String> labels, List<Integer> actions,
            String[] delayLabel, String[] sizeLabel, String[] colorLabel, String[] bgLabel) {
        labels.clear();
        actions.clear();
        labels.add((playerSession.isSubtitlesEnabled() ? "✓ " : "")
                + getString(R.string.subtitle_enable));
        actions.add(0);
        labels.add((playerSession.isSubtitleAutoLoad() ? "✓ " : "")
                + getString(R.string.subtitle_autoload)
                + " — " + getString(R.string.subtitle_autoload_summary));
        actions.add(1);
        labels.add(getString(R.string.subtitle_delay) + ": " + delayLabel[0]);
        actions.add(2);
        labels.add(getString(R.string.subtitle_size) + ": " + sizeLabel[0]);
        actions.add(5);
        labels.add(getString(R.string.subtitle_color) + ": " + colorLabel[0]);
        actions.add(6);
        labels.add((prefs.getBoolean("subtitle_bold", true) ? "✓ " : "")
                + getString(R.string.subtitle_bold));
        actions.add(7);
        labels.add(getString(R.string.subtitle_background) + ": " + bgLabel[0]);
        actions.add(8);
    }

    private void onSubtitleSettingClicked(int action,
            AlertDialog dlg, String[] delayLabel,
            String[] sizeLabel, String[] colorLabel, String[] bgLabel,
            List<String> labels, List<Integer> actions) {
        if (action == 0) {
            playerSession.setSubtitlesEnabled(!playerSession.isSubtitlesEnabled());
        } else if (action == 1) {
            playerSession.setSubtitleAutoLoad(!playerSession.isSubtitleAutoLoad());
        } else if (action == 2) {
            showDelayPicker(() -> {
                delayLabel[0] = getString(R.string.subtitle_delay_value,
                        playerSession.getSubtitleDelayMs());
                try {
                    if (dlg.isShowing()) dlg.dismiss();
                } catch (Exception ignored) {
                }
                showSubtitleSettings();
            });
            return;
        } else if (action == 5) {
            int[] sizes = {14, 16, 18, 22, 26, 32};
            int cur = prefs.getInt("subtitle_text_size", 18);
            int next = sizes[0];
            for (int i = 0; i < sizes.length; i++) {
                if (sizes[i] == cur) {
                    next = sizes[(i + 1) % sizes.length];
                    break;
                }
            }
            prefs.edit().putInt("subtitle_text_size", next).apply();
            sizeLabel[0] = getString(R.string.subtitle_size_value, next);
            applySubtitleStyle();
        } else if (action == 6) {
            int cur = prefs.getInt("subtitle_text_color", Color.WHITE);
            int next = cur == Color.WHITE ? Color.YELLOW
                    : cur == Color.YELLOW ? Color.CYAN : Color.WHITE;
            prefs.edit().putInt("subtitle_text_color", next).apply();
            colorLabel[0] = colorName(next);
            applySubtitleStyle();
        } else if (action == 7) {
            boolean b = !prefs.getBoolean("subtitle_bold", true);
            prefs.edit().putBoolean("subtitle_bold", b).apply();
            applySubtitleStyle();
        } else if (action == 8) {
            int next = (prefs.getInt("subtitle_bg", 0) + 1) % 3;
            prefs.edit().putInt("subtitle_bg", next).apply();
            bgLabel[0] = bgName(next);
            applySubtitleStyle();
        }
        rebuildSubtitleSettings(labels, actions, delayLabel, sizeLabel, colorLabel, bgLabel);
        delayLabel[0] = getString(R.string.subtitle_delay_value,
                playerSession.getSubtitleDelayMs());
        dlg.getListView().setAdapter(new ArrayAdapter<>(dlg.getContext(),
                android.R.layout.select_dialog_item, labels.toArray(new String[0])));
        applyListChrome(dlg.getListView());
    }

    private String colorName(int color) {
        if (color == Color.YELLOW) return getString(R.string.subtitle_color_yellow);
        if (color == Color.CYAN) return getString(R.string.subtitle_color_cyan);
        return getString(R.string.subtitle_color_white);
    }

    private String bgName(int mode) {
        if (mode == 1) return getString(R.string.subtitle_bg_semi);
        if (mode == 2) return getString(R.string.subtitle_bg_black);
        return getString(R.string.subtitle_bg_none);
    }

    /** Delay stepper dialog (-/+100ms, reset). */
    private void showDelayPicker(Runnable onChanged) {
        String[] items = {getString(R.string.subtitle_delay_minus),
                getString(R.string.subtitle_delay_plus),
                getString(R.string.subtitle_delay_reset)};
        AlertDialog delayDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.subtitle_delay) + ": "
                        + getString(R.string.subtitle_delay_value,
                                playerSession.getSubtitleDelayMs()))
                .setItems(items, (d, which) -> {
                    int cur = playerSession.getSubtitleDelayMs();
                    if (which == 0) playerSession.setSubtitleDelayMs(cur - 100);
                    else if (which == 1) playerSession.setSubtitleDelayMs(cur + 100);
                    else playerSession.setSubtitleDelayMs(0);
                    onChanged.run();
                }));
        applyChrome(delayDialog);
    }

    private void pickExternalSubtitle(PlayerQueueItem item) {
        try {
            FilePickerDialog.Properties props2 = new FilePickerDialog.Properties();
            props2.selection_mode = FilePickerDialog.SINGLE_MODE;
            props2.selection_type = FilePickerDialog.FILE_SELECT;
            String logicalVideo = PrivilegeManager.Staging.originOf(item.path);
            if (logicalVideo == null || !logicalVideo.startsWith("/")) logicalVideo = item.path;
            File videoDir = logicalVideo != null ? new File(logicalVideo).getParentFile() : null;
            File root = Environment.getExternalStorageDirectory();
            props2.root = root;
            boolean elevatedDir = false;
            try {
                elevatedDir = videoDir != null && PrivilegeManager.Files.isDirectory(
                        this, videoDir.getAbsolutePath());
            } catch (Exception ignored) {
            }
            props2.offset = videoDir != null && (videoDir.isDirectory() || elevatedDir)
                    ? videoDir : root;
            props2.extensions = SubtitleUtil.getSupportedExtensions();
            props2.preferenceKey = "media_player_subtitles";
            FilePickerDialog picker = new FilePickerDialog(this, props2);
            picker.setTitle(getString(R.string.load_external_subtitles));
            picker.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;
                if (playerSession.setExternalSubtitle(files[0])) {
                    MpFeedback.show(this, getString(R.string.subtitle_loaded,
                            new File(files[0]).getName()), null);
                    showControlsTemporarily();
                } else {
                    MpFeedback.show(this, getString(R.string.subtitle_unsupported), null);
                }
            });
            picker.show();
        } catch (Exception e) {
            MpFeedback.show(this, getString(R.string.subtitle_unsupported), null);
        }
    }

    // Inflated dialog title/message/buttons/list rows bypass the activity
    // inflater's app-font factory, so apply it explicitly. No-op without
    // a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        if (dialog.getListView() != null) applyListChrome(dialog.getListView());
    }

    private static void applyListChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyListChrome(group.getChildAt(i));
            }
        }
    }

    private void showPlayerSettings() {
        String subState = playerSession.isSubtitlesEnabled()
                && playerSession.getActiveSubtitleLabel() != null
                ? playerSession.getActiveSubtitleLabel() : getString(R.string.subtitles_off_short);
        String[] items = {getString(R.string.keep_screen_on, (playerSession.isKeepScreenOn() ? "ON" : "OFF")),
                getString(R.string.skip_duration_X, (playerSession.getSkipDuration() / 1000)),
                getString(R.string.subtitles_X, subState),
                getString(playerSession.isUsingSoftwareDecoder() ? R.string.codec_use_device : R.string.codec_use_software),
                getString(R.string.close_player)};
        AlertDialog settingsDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.player_settings)
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            playerSession.setKeepScreenOn(!playerSession.isKeepScreenOn());
                            updateKeepScreenOn();
                            break;
                        case 1:
                            int[] durations = {5000, 10000, 15000, 30000};
                            String[] labels = {"5s", "10s", "15s", "30s"};
                            AlertDialog skipDialog = DialogUtil.showHorizontal(
                                    BaseDialog.builder(this)
                                            .setTitle(R.string.skip_duration)
                                            .setSingleChoiceItems(labels, -1, (d2, w) -> {
                                                if (w >= 0 && w < durations.length) {
                                                    playerSession.setSkipDuration(durations[w]);
                                                    d2.dismiss();
                                                }
                                            }));
                            applyChrome(skipDialog);
                            break;
                        case 2: showSubtitlesDialog(); break;
                        case 3:
                            if (playerSession.isUsingSoftwareDecoder()) playerSession.retryWithDeviceDecoder();
                            else showSoftwareDecoderDialog();
                            break;
                        case 4: finish(); break;
                    }
                }));
        applyChrome(settingsDialog);
    }

    private void offerSoftwareDecoder() {
        PlayerQueueItem item = playerSession.getCurrentQueueItem();
        // The session loads cached codecs automatically, including after a
        // process restart. Only a missing pack needs download consent.
        if (playerSession.isCodecPackLoaded() || playerSession.isCodecPackInstalled()) return;
        if (!codecBusy && !pipActive && item != null && !item.equals(codecPromptedItem)
                && playerSession.canRetryWithSoftwareDecoder() && !isFinishing() && !isDestroyed()
                && playerSession.markSoftwareDecoderPrompted(item)) {
            codecPromptedItem = item;
            showSoftwareDecoderDialog();
        }
    }

    private void showSoftwareDecoderDialog() {
        if (codecBusy || playerSession.getCurrentQueueItem() == null) return;
        final PlayerQueueItem offered = playerSession.getCurrentQueueItem();
        final boolean available = playerSession.isCodecPackInstalled() || playerSession.isCodecPackLoaded();
        AlertDialog codecDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.codec_title)
                .setMessage(available ? R.string.codec_installed_message : R.string.codec_download_message)
                .setNeutralButton(R.string.codec_license, (dialog, which) -> showCodecLicense())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(available ? R.string.codec_use_software : R.string.download, (dialog, which) -> {
                    if (offered.equals(playerSession.getCurrentQueueItem())) loadSoftwareDecoder(!available);
                }));
        applyChrome(codecDialog);
    }

    private void showCodecLicense() {
        try (java.io.InputStream input = getAssets().open("LGPL-2.1.txt")) {
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            String notice = "LibVLC 3.7.8 — VideoLAN and VLC authors\n"
                    + "https://code.videolan.org/videolan/libvlcjni\n"
                    + "https://code.videolan.org/videolan/vlc\n\n"
                    + output.toString("UTF-8");
            AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.codec_license).setMessage(notice)
                    .setPositiveButton(android.R.string.ok, null));
            applyChrome(dialog);
            TextView message = dialog.findViewById(android.R.id.message);
            if (message != null) {
                android.text.util.Linkify.addLinks(message, android.text.util.Linkify.WEB_URLS);
                message.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
            }
        } catch (java.io.IOException e) {
            if (e.getMessage() != null) MpFeedback.show(this, e.getMessage(), null);
        }
    }

    private void loadSoftwareDecoder(boolean allowDownload) {
        if (codecBusy) return;
        final PlayerQueueItem requested = playerSession.getCurrentQueueItem();
        if (requested == null) return;
        codecBusy = true;
        final int generation = ++codecGeneration;
        ProgressManager pm = new ProgressManager(this, !allowDownload);
        pm.setOperation(R.string.codec_use_software)
                .setText(getString(allowDownload ? R.string.codec_downloading : R.string.codec_loading))
                .setCancellable(true)
                .setHideable(false);
        pm.onCancel(() -> {
            java.util.concurrent.Future<?> task = codecTask;
            if (task != null) task.cancel(true);
            pm.onFinished();
            pm.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (generation == codecGeneration) {
                    codecGeneration++;
                    codecBusy = false;
                    if (codecProgressDialog == pm) codecProgressDialog = null;
                }
            });
        });
        codecProgressDialog = pm;
        pm.show();
        android.content.Context app = getApplicationContext();
        codecTask = AppExecutors.io().submit(() -> {
            String failure = null;
            try {
                CodecPackManager.ensureLoaded(app, allowDownload, (done, total) -> {
                    if (generation == codecGeneration) {
                        pm.setBytes(done, total);
                        if (total > 0) {
                            int percent = (int) (done * 100 / total);
                            pm.setText(percent >= 100
                                    ? getString(R.string.codec_loading)
                                    : getString(R.string.codec_download_progress, percent));
                        }
                    }
                });
            } catch (Exception | LinkageError e) { failure = Exceptions.briefMessage(e); }
            final String error = failure;
            final boolean cancelled = Thread.currentThread().isInterrupted() || pm.isCancelling();
            pm.onFinished();
            pm.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (generation != codecGeneration) return;
                codecBusy = false;
                if (codecProgressDialog == pm) codecProgressDialog = null;
                if (cancelled) return;
                if (error == null) {
                    // A download may outlive a queue change; never restart a different item.
                    if (requested.equals(playerSession.getCurrentQueueItem())
                            && playerSession.getPlaybackState() != PlayerPlaybackState.STOPPED) {
                        if (playerSession.isUIVisible() || !requested.isVideo || playerSession.isVideoBackgroundPlay()) {
                            playerSession.retryWithSoftwareDecoder();
                        } else pendingSoftwareItem = requested;
                    }
                } else {
                    AlertDialog failedDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(R.string.codec_failed)
                            .setMessage(error)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.codec_download_again, (d, w) -> loadSoftwareDecoder(true)));
                    applyChrome(failedDialog);
                }
            });
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String playPath = intent.getStringExtra("play_path");
        if (playPath != null) {
            playPathWithSiblings(playPath);
        }
    }

    private boolean isCurrentlyLoadedPath(String playPath) {
        if (playPath == null) return false;
        PlayerQueueItem current = playerSession.getCurrentQueueItem();
        if (current == null || playerSession.getPlaybackState() == PlayerPlaybackState.IDLE) return false;
        if (playPath.equals(current.path)) return true;
        String origin = PrivilegeManager.Staging.originOf(current.path);
        return playPath.equals(origin);
    }

    private void playPathWithSiblings(String playPath) {
        if (playPath == null) return;
        File cur = new File(playPath);
        boolean stagingCopy = PrivilegeManager.Staging.isStagingFile(this, cur);
        if (!stagingCopy && PrivilegeManager.Staging.needsReadableCopy(this, cur)
                && PrivilegeManager.Files.fileOpsOn(this)) {
            final int generation = ++prepareGeneration;
            if (bufferingIndicator != null) {
                bufferingIndicator.setText(R.string.loading);
                bufferingIndicator.setVisibility(View.VISIBLE);
            }
            AppExecutors.io().execute(() -> {
                try {
                    File staged = PrivilegeManager.Staging.stageForRead(this, playPath);
                    AppExecutors.runOnUiIfAlive(this, () -> {
                        if (generation != prepareGeneration || isFinishing() || isDestroyed()) return;
                        if (bufferingIndicator != null) bufferingIndicator.setVisibility(View.GONE);
                        playResolvedPath(staged);
                    });
                } catch (Exception e) {
                    AppExecutors.runOnUiIfAlive(this, () -> {
                        if (generation != prepareGeneration || isFinishing() || isDestroyed()) return;
                        if (bufferingIndicator != null) bufferingIndicator.setVisibility(View.GONE);
                        MpFeedback.show(this, Exceptions.briefMessage(e), null);
                        finish();
                    });
                }
            });
            return;
        }
        playResolvedPath(cur);
    }

    private void playResolvedPath(File cur) {
        try {
            if (!PrivilegeManager.Staging.isStagingFile(this, cur)) {
                File dir = cur.getParentFile();
                if (dir != null && dir.isDirectory()) {
                    File[] all = dir.listFiles();
                    if (all != null) {
                        List<File> media = new ArrayList<>();
                        for (File f : all) {
                            if (f == null || !f.isFile()) continue;
                            String n = f.getName().toLowerCase(Locale.ROOT);
                            int dot = n.lastIndexOf('.');
                            if (dot < 0) continue;
                            String ext = n.substring(dot);
                            if (FileUtils.matchExt(ext, FileUtils.AUDIO_EXTS)
                                    || FileUtils.matchExt(ext, FileUtils.VIDEO_EXTS)) media.add(f);
                        }
                        String dirPath = dir.getAbsolutePath();
                        File[] arr = media.toArray(new File[0]);
                        int sortBy = prefs.getInt("sort_by_" + dirPath, prefs.getInt("sort_by", 0));
                        boolean sortReverse = prefs.getBoolean("sort_reverse_" + dirPath,
                                prefs.getBoolean("sort_reverse", false));
                        FileSorting.sortFiles(arr, sortBy, sortReverse,
                                io.github.abdurazaaqmohammed.app.ServiceLocator.get().dirSizeStore(),
                                io.github.abdurazaaqmohammed.app.ServiceLocator.get().elevatedDirSizer());
                        if (arr.length > 0) {
                            List<PlayerQueueItem> q = new ArrayList<>();
                            int start = 0;
                            String curAbs = cur.getAbsolutePath();
                            String curName = cur.getName();
                            for (int i = 0; i < arr.length; i++) {
                                String path = arr[i].getAbsolutePath();
                                if (path.equals(curAbs) || arr[i].getName().equalsIgnoreCase(curName)) {
                                    start = i;
                                    q.add(playerSession.buildItem(path));
                                } else {
                                    q.add(playerSession.buildItemFast(path));
                                }
                            }
                            playerSession.playQueue(q, start);
                            return;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        playerSession.playItem(playerSession.buildItem(cur.getAbsolutePath()));
    }

    @Override
    protected void onResume() {
        super.onResume();
        playerSession.incrementUIVisible();
        if (pipActive && !isInPipMode()) {
            // Some devices do not deliver onPictureInPictureModeChanged; the
            // return to full screen can be detected here instead.
            setPipUi(false);
        }
        if (pendingSoftwareItem != null) {
            if (pendingSoftwareItem.equals(playerSession.getCurrentQueueItem())
                    && playerSession.getPlaybackState() != PlayerPlaybackState.STOPPED) playerSession.retryWithSoftwareDecoder();
            pendingSoftwareItem = null;
        }
        playerSession.addListener(this);
        updateUIForCurrentItem();
        updateControlsState();
        updatePlayPauseIcon();
        if (pausedForBackground) {
            playerSession.play();
            pausedForBackground = false;
        }
        startService(new Intent(this, MusicService.class));
        videoContainer.post(this::fitVideo);
        hideSystemBars();
        if (playerSession.getPlaybackState() == PlayerPlaybackState.ERROR) offerSoftwareDecoder();
    }

    private void stopPlaybackAndService() {
        try {
            playerSession.clearQueue();
        } catch (Exception ignored) {
        }
        try {
            stopService(new Intent(this, MusicService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void finish() {
        if (!isMinimizing) {
            stopPlaybackAndService();
        }
        super.finish();
    }

    @Override
    protected void onPause() {
        super.onPause();
        playerSession.decrementUIVisible();
        autoHideHandler.removeCallbacks(autoHideRunnable);
        if (isFinishing() && !isMinimizing) {
            stopPlaybackAndService();
        } else if (isChangingConfigurations()) {
            playerSession.markSurfaceChanging();
        } else if (!isInPipMode()
                && playerSession.isPlayingVideo() && !playerSession.isVideoBackgroundPlay()
                && playerSession.getPlaybackState() == PlayerPlaybackState.PLAYING) {
            playerSession.pause();
            pausedForBackground = true;
        }
        // Don't (re)start the service here: it is already running whenever
        // something plays, and starting it on every pause kept the app alive
        // in the background after the user left the player.
    }

    @Override
    protected void onDestroy() {
        codecGeneration++;
        if (codecTask != null) codecTask.cancel(true);
        if (codecProgressDialog != null) codecProgressDialog.dismiss();
        playerSession.removeListener(this);
        if (!isChangingConfigurations()) {
            playerSession.setVideoSurface(null);
        }
        autoHideHandler.removeCallbacks(autoHideRunnable);
        if (isFinishing() && !isMinimizing) {
            try {
                playerSession.clearQueue();
            } catch (Exception ignored) {
            }
            try {
                stopService(new Intent(this, MusicService.class));
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }

    private static String formatTime(long ms) {
        long totalSec = ms / 1000;
        return String.format("%d:%02d", totalSec / 60, totalSec % 60);
    }
}
