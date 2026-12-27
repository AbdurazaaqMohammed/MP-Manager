package io.github.abdurazaaqmohammed.ui.player.media;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerPlaybackState;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerQueueItem;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionListener;
import io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionPort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

public class MiniPlayerDialog {

    private final Activity activity;
    private Dialog dialog;
    private TextView titleView, artistView, currentTime, totalTime;
    private ImageButton btnPlayPause, btnNext, btnExpand, btnMinimize;
    private SeekBar seekBar;
    private final PlayerSessionPort playerSession;
    private boolean isShowing;
    private boolean isMinimizing;
    private boolean isExpanding;

    private final PlayerSessionListener callback = new PlayerSessionListener() {
        @Override public void onStateChanged(PlayerPlaybackState newState) {
            if (dialog != null && dialog.isShowing()) {
                btnPlayPause.setImageResource(newState == PlayerPlaybackState.PLAYING ? R.drawable.pause_24px : R.drawable.ic_start);
            }
        }
        @Override public void onPositionChanged(long positionMs, long durationMs) {
            if (dialog != null && dialog.isShowing() && durationMs > 0) {
                seekBar.setProgress((int) (positionMs * 1000 / durationMs));
                currentTime.setText(formatTime(positionMs));
                totalTime.setText(formatTime(durationMs));
            }
        }
        @Override public void onTrackChanged(PlayerQueueItem item) {
            if (dialog != null && dialog.isShowing()) updateUI(item);
        }
        @Override public void onError(String message) {
            if (activity != null && !activity.isFinishing() && message != null) {
                MpFeedback.show(activity, message, null);
            }
        }
        @Override public void onBufferUpdate(int percent) {}
    };

    public MiniPlayerDialog(Activity activity) {
        this.activity = activity;
        this.playerSession = ServiceLocator.get().playerSession();
    }

    public void show() {
        if (isShowing) return;
        isShowing = true;
        isMinimizing = false;
        isExpanding = false;
        playerSession.incrementUIVisible();
        playerSession.addListener(callback);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        View view = BaseDialog.inflate(dialogContext, R.layout.dialog_mini_player);
        // Inflated through the dialog context, the body bypasses the
        // activity inflater's app-font factory; apply it explicitly.
        applyBodyChrome(view);

        titleView = view.findViewById(R.id.trackTitle);
        artistView = view.findViewById(R.id.trackArtist);
        currentTime = view.findViewById(R.id.currentTime);
        totalTime = view.findViewById(R.id.totalTime);
        btnPlayPause = view.findViewById(R.id.btnPlayPause);
        btnNext = view.findViewById(R.id.btnNext);
        btnExpand = view.findViewById(R.id.btnExpand);
        btnMinimize = view.findViewById(R.id.btnMinimize);
        seekBar = view.findViewById(R.id.seekBar);

        btnPlayPause.setOnClickListener(v1 -> playerSession.playPause());
        btnNext.setOnClickListener(v1 -> playerSession.next());
        btnExpand.setOnClickListener(v1 -> {
            isExpanding = true;
            dismiss();
            MediaPlayerActivity.open(activity);
        });
        btnMinimize.setOnClickListener(v1 -> {
            isMinimizing = true;
            dismiss();
        });
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) {
                    int dur = playerSession.getDuration();
                    if (dur > 0) playerSession.seekTo((long) progress * dur / 1000);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        dialog = DialogUtil.showHorizontal(builder
                .setView(view)
                .setOnDismissListener(d -> {
                    isShowing = false;
                    playerSession.removeListener(callback);
                    playerSession.decrementUIVisible();
                    if (!isMinimizing && !isExpanding) {
                        playerSession.clearQueue();
                    }
                    isMinimizing = false;
                    isExpanding = false;
                }));

        PlayerQueueItem current = playerSession.getCurrentQueueItem();
        if (current != null) {
            updateUI(current);
            currentTime.setText(formatTime(playerSession.getCurrentPosition()));
            totalTime.setText(formatTime(playerSession.getDuration()));
        }
        PlayerPlaybackState state = playerSession.getPlaybackState();
        btnPlayPause.setImageResource(state == PlayerPlaybackState.PLAYING ? R.drawable.pause_24px : R.drawable.ic_start);
    }

    public void dismiss() {
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
    }

    public boolean isShowing() { return isShowing; }

    private static String formatTime(long ms) {
        long totalSec = ms / 1000;
        return String.format("%d:%02d", totalSec / 60, totalSec % 60);
    }

    private static void applyBodyChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyBodyChrome(group.getChildAt(i));
            }
        }
    }

    private void updateUI(PlayerQueueItem item) {
        titleView.setText(item.title != null ? item.title : activity.getString(R.string.media_unknown));
        artistView.setText(item.artist != null ? item.artist : activity.getString(R.string.music_unknown_artist));
    }
}
