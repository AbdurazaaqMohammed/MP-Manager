package io.github.abdurazaaqmohammed.ui.apk;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.format.Formatter;
import android.util.Base64;
import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;

/** Media summary/preview/audio playback extracted from ApkOverlayTools (W-13 pass 3). */
final class ApkOverlayMediaOps {

    private final ApkOverlayTools shell;
    private final ApkOverlayTools.Host host;

    android.media.MediaPlayer audioPreviewPlayer;

    ApkOverlayMediaOps(ApkOverlayTools shell) {
        this.shell = shell;
        this.host = shell.host;
    }

    private void feedback(CharSequence message) {
        shell.feedback(message);
    }

    private void feedback(int resId) {
        shell.feedback(resId);
    }
    private String formatVideoSummary(String path) {
        if (path == null || path.isEmpty()) return "";
        File f = new File(path);
        String size = Formatter.formatFileSize(host.hostContext(), f.isFile() ? f.length() : 0L);
        return host.rss().getString(R.string.video_selected_format, f.getName(), size);
    }

    void syncMediaUi(OverlayForm f) {
        if (f == null || f.mediaTv == null) return;
        String mode = OverlayForm.textOf(f.mediaTv);
        String picLabel = host.rss().getString(R.string.media_picture);
        String vidLabel = host.rss().getString(R.string.media_video);
        String audLabel = host.rss().getString(R.string.media_audio);
        boolean isPic = picLabel.equals(mode);
        boolean isVid = vidLabel.equals(mode);
        boolean isAud = audLabel.equals(mode);
        if (f.mediaBox != null) f.mediaBox.setVisibility((isPic || isVid || isAud) ? View.VISIBLE : View.GONE);
        if (f.pickMediaBtn != null) {
            f.pickMediaBtn.setText(isVid ? R.string.choose_video
                    : isAud ? R.string.choose_audio : R.string.dialog_image);
        }
        if (f.videoWarnTv != null) f.videoWarnTv.setVisibility(isVid ? View.VISIBLE : View.GONE);
        if (f.videoSummaryTv != null) {
            String summary = isVid ? formatVideoSummary(shell.overlayVideoPath) : "";
            f.videoSummaryTv.setText(summary);
            f.videoSummaryTv.setVisibility(!summary.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (shell.overlayImagePreviewView != null && !isPic) {
            shell.overlayImagePreviewView.setImageBitmap(null);
            shell.overlayImagePreviewView.setVisibility(View.GONE);
        }
        syncAudioUi(f);
    }

    private String formatAudioSummary(String path) {
        if (path == null || path.isEmpty()) return "";
        File f = new File(path);
        String size = Formatter.formatShortFileSize(host.hostContext(), f.isFile() ? f.length() : 0L);
        return host.rss().getString(R.string.audio_selected_format, f.getName(), size);
    }

    void stopAudioPreview(OverlayForm f) {
        android.media.MediaPlayer p = audioPreviewPlayer;
        audioPreviewPlayer = null;
        if (p != null) {
            try {
                p.stop();
            } catch (Exception ignored) {
            }
            try {
                p.release();
            } catch (Exception ignored) {
            }
        }
        if (f != null && f.previewAudioBtn != null) {
            f.previewAudioBtn.setText(R.string.preview);
        }
        if (f != null && f.advPreviewAudioBtn != null) {
            f.advPreviewAudioBtn.setText(R.string.preview);
        }
    }

    void toggleAudioPreview(OverlayForm f) {
        if (audioPreviewPlayer != null) {
            stopAudioPreview(f);
            return;
        }
        if (shell.overlayAudioPath == null || shell.overlayAudioPath.isEmpty()) return;
        File src = new File(shell.overlayAudioPath);
        if (!src.isFile() || src.length() <= 0) {
            feedback(R.string.choose_audio_required);
            return;
        }
        android.media.MediaPlayer mp = new android.media.MediaPlayer();
        audioPreviewPlayer = mp;
        if (f != null && f.previewAudioBtn != null) {
            f.previewAudioBtn.setText(R.string.stop);
        }
        if (f != null && f.advPreviewAudioBtn != null) {
            f.advPreviewAudioBtn.setText(R.string.stop);
        }
        try {
            mp.setDataSource(src.getAbsolutePath());
            mp.setLooping(f != null && f.audioLoopSwitch != null && f.audioLoopSwitch.isChecked());
            mp.setOnPreparedListener(player -> {
                if (audioPreviewPlayer != player) {
                    try {
                        player.release();
                    } catch (Exception ignored) {
                    }
                    return;
                }
                try {
                    player.start();
                } catch (Exception e) {
                    stopAudioPreview(f);
                }
            });
            mp.setOnCompletionListener(player -> {
                if (!player.isLooping()) {
                    host.mainHandler().post(() -> stopAudioPreview(f));
                }
            });
            mp.setOnErrorListener((player, what, extra) -> {
                host.mainHandler().post(() -> {
                    stopAudioPreview(f);
                    feedback(R.string.choose_audio_required);
                });
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            stopAudioPreview(f);
            feedback(R.string.choose_audio_required);
        }
    }

    void syncAudioUi(OverlayForm f) {
        if (f == null) return;
        boolean isClassicDialog = f.dialogSection != null && f.dialogSection.getVisibility() == View.VISIBLE;
        String mode = f.mediaTv != null ? OverlayForm.textOf(f.mediaTv) : "";
        boolean isVid = isClassicDialog
                && host.rss().getString(R.string.media_video).equals(mode);
        boolean isAud = isClassicDialog
                && host.rss().getString(R.string.media_audio).equals(mode);
        boolean hasAud = shell.overlayAudioPath != null && !shell.overlayAudioPath.isEmpty();
        String summary = hasAud ? formatAudioSummary(shell.overlayAudioPath) : "";
        if (isVid) stopAudioPreview(f);
        boolean showClassic = isAud && hasAud;
        boolean showAdvanced = !isClassicDialog && hasAud;
        if (f.previewAudioBtn != null) f.previewAudioBtn.setVisibility(showClassic ? View.VISIBLE : View.GONE);
        if (f.clearAudioBtn != null) f.clearAudioBtn.setVisibility(showClassic ? View.VISIBLE : View.GONE);
        if (f.audioSummaryTv != null) {
            f.audioSummaryTv.setText(summary);
            f.audioSummaryTv.setVisibility(showClassic ? View.VISIBLE : View.GONE);
        }
        if (f.audioLoopSwitch != null) f.audioLoopSwitch.setVisibility(showClassic ? View.VISIBLE : View.GONE);
        if (f.audioWarnTv != null) {
            f.audioWarnTv.setText(isVid ? R.string.audio_disabled_with_video : R.string.audio_size_warning);
            f.audioWarnTv.setVisibility(isVid || showClassic ? View.VISIBLE : View.GONE);
        }
        if (f.advPreviewAudioBtn != null) f.advPreviewAudioBtn.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
        if (f.advClearAudioBtn != null) f.advClearAudioBtn.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
        if (f.advAudioSummaryTv != null) {
            f.advAudioSummaryTv.setText(summary);
            f.advAudioSummaryTv.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
        }
        if (f.advAudioLoopSwitch != null) {
            f.advAudioLoopSwitch.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
            if (f.audioLoopSwitch != null && f.advAudioLoopSwitch.isChecked() != f.audioLoopSwitch.isChecked()) {
                f.advAudioLoopSwitch.setChecked(f.audioLoopSwitch.isChecked());
            }
        }
        if (f.advAudioWarnTv != null) {
            f.advAudioWarnTv.setText(R.string.audio_size_warning);
            f.advAudioWarnTv.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
        }
        if (f.dlgPreviewAudioTv != null) {
            f.dlgPreviewAudioTv.setText(summary);
            f.dlgPreviewAudioTv.setVisibility(showClassic ? View.VISIBLE : View.GONE);
        }
    }

    void updatePreviewImage(OverlayForm f) {
        String mode = f.mediaTv != null ? OverlayForm.textOf(f.mediaTv) : "";
        boolean isVid = host.rss().getString(R.string.media_video).equals(mode);
        if (f.dlgPreviewVideoTv != null) {
            String summary = isVid ? formatVideoSummary(shell.overlayVideoPath) : "";
            f.dlgPreviewVideoTv.setText(summary);
            f.dlgPreviewVideoTv.setVisibility(!summary.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (isVid) {
            f.dlgPreviewImage.setVisibility(View.GONE);
            return;
        }
        try {
            if (shell.overlayImageBase64 != null && !shell.overlayImageBase64.isEmpty()
                    && host.rss().getString(R.string.media_picture).equals(mode)) {
                byte[] bytes = Base64.decode(shell.overlayImageBase64, Base64.DEFAULT);
                Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bitmap != null) {
                    f.dlgPreviewImage.setImageBitmap(bitmap);
                    f.dlgPreviewImage.setVisibility(View.VISIBLE);
                    if (shell.overlayImagePreviewView != null) {
                        shell.overlayImagePreviewView.setImageBitmap(bitmap);
                        shell.overlayImagePreviewView.setVisibility(View.VISIBLE);
                    }
                    return;
                }
            }
        } catch (Exception ignored) {
        }
        f.dlgPreviewImage.setVisibility(View.GONE);
    }
}
