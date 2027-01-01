package io.github.abdurazaaqmohammed.ui.apk;

import android.graphics.Typeface;
import android.text.TextUtils;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayPathRules;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkOverlayInjector;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.apk.OverlayForm;

/** Font pickers, label family and typeface helpers extracted from ApkOverlayTools (W-13 pass 2). */
final class ApkOverlayFontOps {

    private final ApkOverlayTools shell;
    private final ApkOverlayTools.Host host;

    ApkOverlayFontOps(ApkOverlayTools shell) {
        this.shell = shell;
        this.host = shell.host;
    }

    private void feedback(int resId) {
        shell.feedback(resId);
    }

    private void feedback(CharSequence message) {
        shell.feedback(message);
    }

    static String fontLabel(String family) { return OverlayPathRules.defaultInstance.fontLabel(family); }

    private static final String[] FONT_LABELS = {"Default", "Sans", "Serif", "Mono", "Light", "Medium", "Black", "Condensed"};
    private static final String[] FONT_VALUES = {"", "sans-serif", "serif", "monospace", "sans-serif-light",
            "sans-serif-medium", "sans-serif-black", "sans-serif-condensed"};

    interface FontPicked {
        void onFont(String path);
    }

    interface FontApplier {
        void apply(String font, String fontPath);
    }

    interface VideoPicked {
        void onVideo(String path);
    }

    interface AudioPicked {
        void onAudio(String path);
    }

    void pickAudioFile(AudioPicked cb) {
        try {
            FilePickerDialog.Properties props = new FilePickerDialog.Properties();
            props.selection_mode = FilePickerDialog.SINGLE_MODE;
            props.selection_type = FilePickerDialog.FILE_SELECT;
            props.extensions = new String[]{"mp3", "m4a", "ogg", "wav", "aac"};
            props.preferenceKey = "overlay_audio";
            FilePickerDialog dlg = new FilePickerDialog(host.hostContext(), props);
            dlg.setTitle(host.hostContext().getString(R.string.choose_audio));
            dlg.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;
                File src = new File(files[0]);
                if (!src.isFile() || src.length() <= 0) {
                    feedback(R.string.choose_audio_required);
                    return;
                }
                if (src.length() > ApkOverlayInjector.MAX_AUDIO_BYTES) {
                    feedback(R.string.audio_too_large);
                    return;
                }
                if (cb != null) cb.onAudio(src.getAbsolutePath());
            });
            dlg.show();
        } catch (Exception e) {
            feedback(R.string.choose_audio_required);
        }
    }

    void pickVideoFile(VideoPicked cb) {
        try {
            FilePickerDialog.Properties props = new FilePickerDialog.Properties();
            props.selection_mode = FilePickerDialog.SINGLE_MODE;
            props.selection_type = FilePickerDialog.FILE_SELECT;
            props.extensions = new String[]{"mp4", "webm", "3gp", "mkv", "mov"};
            props.preferenceKey = "overlay_video";
            FilePickerDialog dlg = new FilePickerDialog(host.hostContext(), props);
            dlg.setTitle(host.hostContext().getString(R.string.choose_video));
            dlg.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;
                File src = new File(files[0]);
                if (!src.isFile() || src.length() <= 0) {
                    feedback(R.string.choose_video_required);
                    return;
                }
                if (src.length() > ApkOverlayInjector.MAX_VIDEO_BYTES) {
                    feedback(R.string.video_too_large);
                    return;
                }
                if (cb != null) cb.onVideo(src.getAbsolutePath());
            });
            dlg.show();
        } catch (Exception e) {
            feedback(R.string.choose_video_required);
        }
    }
    private void pickFontFile(FontPicked cb) {
        try {
            FilePickerDialog.Properties props = new FilePickerDialog.Properties();
            props.selection_mode = FilePickerDialog.SINGLE_MODE;
            props.selection_type = FilePickerDialog.FILE_SELECT;
            props.extensions = new String[]{"ttf", "otf"};
            props.preferenceKey = "overlay_font";
            FilePickerDialog dlg = new FilePickerDialog(host.hostContext(), props);
            dlg.setTitle(host.hostContext().getString(R.string.choose_font));
            dlg.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;
                onFontFilePicked(new File(files[0]), cb);
            });
            dlg.show();
        } catch (Exception e) {
            feedback(host.hostContext().getString(R.string.overlay_font_picker_unavailable));
        }
    }

    private void onFontFilePicked(File src, FontPicked cb) {
        AppExecutors.io().execute(() -> {
            try {
                if (src == null || !src.isFile()) throw new IOException("Not a file");
                String lower = src.getName().toLowerCase(Locale.ROOT);
                if (!lower.endsWith(".ttf") && !lower.endsWith(".otf")) {
                    host.mainHandler().post(() -> feedback(host.hostContext().getString(R.string.overlay_pick_font_file)));
                    return;
                }
                File dir = host.hostContext().getExternalFilesDir("Fonts");
                if (dir == null) dir = host.hostContext().getFilesDir();
                if (!dir.exists()) dir.mkdirs();
                File dst = new File(dir, "mpfont_" + System.currentTimeMillis()
                        + (lower.endsWith(".otf") ? ".otf" : ".ttf"));
                try (InputStream is = new FileInputStream(src);
                     FileOutputStream os = new FileOutputStream(dst)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = is.read(buf)) != -1) os.write(buf, 0, n);
                }
                if (!dst.exists() || dst.length() == 0) {
                    host.mainHandler().post(() -> feedback(host.hostContext().getString(R.string.overlay_font_copy_failed)));
                    return;
                }
                String path = dst.getAbsolutePath();
                host.mainHandler().post(() -> {
                    if (cb != null) cb.onFont(path);
                    feedback(host.hostContext().getString(R.string.overlay_font_loaded, dst.getName()));
                });
            } catch (Exception e) {
                host.mainHandler().post(() -> feedback(host.hostContext().getString(R.string.overlay_font_failed, e.getMessage())));
            }
        });
    }

    private static String baseName(String path) { return OverlayPathRules.defaultInstance.baseName(path); }

    static Typeface loadTypeface(String font, String fontPath) {
        try {
            if (fontPath != null && !fontPath.isEmpty()) {
                Typeface tf = Typeface.createFromFile(fontPath);
                if (tf != null) return tf;
            }
            if (font != null && !font.isEmpty()) {
                return Typeface.create(font, Typeface.NORMAL);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    void refreshFontLabels(OverlayForm f) {
        if (f == null || f.dlgFontBtn == null) return;
        if (f.dlgFontPath != null && !f.dlgFontPath.isEmpty()) {
            f.dlgFontBtn.setText(host.rss().getString(R.string.font_x, baseName(f.dlgFontPath)));
        } else {
            f.dlgFontBtn.setText(fontLabel(f.dlgFont));
        }
    }

    void refreshAdvFontLabels(OverlayForm f) {
        if (f == null || f.advFontBtn == null) return;
        if (f.advFontPath != null && !f.advFontPath.isEmpty()) {
            f.advFontBtn.setText(host.rss().getString(R.string.dialog_font_x, baseName(f.advFontPath)));
        } else {
            String label = fontLabel(f.advFont).replace(host.rss().getString(R.string.font_x), host.rss().getString(R.string.dialog_font_x));
            f.advFontBtn.setText(label);
        }
    }

    String widgetFontLabel(OverlayOptions.AdvWidget w) {
        if (w == null) return host.rss().getString(R.string.font_default);
        if (!TextUtils.isEmpty(w.fontPath)) return host.rss().getString(R.string.dialog_font_x, baseName(w.fontPath));
        if (TextUtils.isEmpty(w.font)) return host.rss().getString(R.string.font_dialog);
        return fontLabel(w.font);
    }

    private static String effectivePreviewFont(OverlayOptions.AdvWidget w, OverlayForm f) {
        if (w != null && !TextUtils.isEmpty(w.font)) return w.font;
        if (f != null && !TextUtils.isEmpty(f.advFont)) return f.advFont;
        return "";
    }

    private static String effectivePreviewFontPath(OverlayOptions.AdvWidget w, OverlayForm f) {
        if (w != null && !TextUtils.isEmpty(w.fontPath)) return w.fontPath;
        if (f != null && !TextUtils.isEmpty(f.advFontPath)) return f.advFontPath;
        return "";
    }

    static void applyWidgetTypeface(TextView tv, OverlayOptions.AdvWidget w, OverlayForm f) {
        if (tv == null || w == null) return;
        try {
            Typeface tf = loadTypeface(
                    effectivePreviewFont(w, f), effectivePreviewFontPath(w, f));
            if (tf != null) tv.setTypeface(tf, w.fontStyle);
            else if (w.fontStyle != 0) tv.setTypeface(null, w.fontStyle);
        } catch (Exception ignored) {
        }
    }

    void showFontPickerDialog(FontApplier applier, String currentFont, String currentFontPath,
                              MaterialButton labelBtn) {
        String[] labels = new String[FONT_LABELS.length + 2];
        System.arraycopy(FONT_LABELS, 0, labels, 0, FONT_LABELS.length);
        labels[FONT_LABELS.length] = "Choose font file (ttf/otf)…";
        labels[FONT_LABELS.length + 1] = "Clear";
        int checked = -1;
        if (currentFontPath == null || currentFontPath.isEmpty()) {
            for (int i = 0; i < FONT_VALUES.length; i++) {
                if (FONT_VALUES[i].equals(currentFont)) {
                    checked = i;
                    break;
                }
            }
        }
        BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                .setTitle(R.string.font)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    if (which < FONT_LABELS.length) {
                        applier.apply(FONT_VALUES[which], "");
                        if (labelBtn != null) labelBtn.setText(fontLabel(FONT_VALUES[which]));
                    } else if (which == FONT_LABELS.length) {
                        pickFontFile(path -> {
                            applier.apply("", path);
                             if (labelBtn != null) labelBtn.setText(host.hostContext().getString(R.string.font_label_format, baseName(path)));
                        });
                    } else {
                        applier.apply("", "");
                         if (labelBtn != null) labelBtn.setText(host.hostContext().getString(R.string.font_default_label));
                    }
                }).show();
    }

    void showFontPicker(OverlayOptions.AdvWidget w, MaterialButton fontBtn) {
        showFontPickerDialog((font, path) -> {
            w.font = font;
            w.fontPath = path;
            shell.renderAdvSafe();
        }, w.font, w.fontPath, fontBtn);
    }

}
