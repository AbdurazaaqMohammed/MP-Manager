package io.github.abdurazaaqmohammed.ui.viewer.image;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.viewer.image.DrawableInfo;
import io.github.abdurazaaqmohammed.domain.viewer.image.DrawableRenderSession;
import io.github.abdurazaaqmohammed.domain.viewer.image.ImageViewerException;
import io.github.abdurazaaqmohammed.domain.viewer.image.ImageViewerPort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.viewer.ZoomableImageView;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Full size preview for drawable XMLs under the res/drawable*, res/mipmap*
 * and res/color* directories of an APK/ZIP archive (and for loose drawable
 * XML files).
 *
 * <p>Shows the rendered drawable on a checkerboard with pinch zoom, lets the
 * user switch states of a selector / level of a level-list or clip drawable,
 * toggle the background, inspect the decoded XML and export a PNG.</p>
 */
public final class DrawablePreviewDialog {

    private static final int RENDER_PX = 768;
    private static final String AUTHORITY = "io.github.abdurazaaqmohammed.MPManager.provider";

    private DrawablePreviewDialog() {
    }

    public static void show(Activity activity, File archive, String entryPath) {
        show(activity, archive, entryPath, null);
    }

    /**
     * @param viewSource optional callback for "XML source" - when supplied the
     *                   host opens its own editor (so edits can be written back
     *                   into the archive) instead of showing a read-only dialog.
     */
    public static void show(Activity activity, File archive, String entryPath,
                            Runnable viewSource) {
        if (activity == null || entryPath == null || activity.isFinishing()
                || activity.isDestroyed()) return;
        new Controller(activity, archive, entryPath, viewSource).start();
    }

    /** Preview a loose (extracted / decompiled) drawable XML file. */
    public static void showFile(Activity activity, File xmlFile) {
        if (xmlFile == null) return;
        show(activity, null, xmlFile.getAbsolutePath(), null);
    }

    // AppCompat replaces custom-view LayoutParams during attachment.
    // Bound measurement instead (55% cap, 48dp minimum viewport,
    // button-panel aware), as in DeadManWarningDialog.
    private static NestedScrollView boundedScroll(Context context) {
        NestedScrollView scroll = new NestedScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                int minViewport = Math.min(dp(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        return scroll;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof android.view.ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    // Inflated dialog title/buttons bypass the activity inflater's app-font
    // factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static final class StateChip {
        final String label;
        final int[] state;
        TextView view;

        StateChip(String label, int... state) {
            this.label = label;
            this.state = state;
        }
    }

    private static final class Controller {

        final Activity activity;
        final File archive;
        final String entryPath;
        final Runnable viewSource;
        final String fileName;
        final ImageViewerPort port = ServiceLocator.get().imageViewerPort();
        Context dialogContext;

        LinearLayout stateRow;
        FrameLayout frame;
        ZoomableImageView image;
        ProgressBar progress;
        TextView error;
        TextView info;
        Button backgroundBtn;
        Button xmlBtn;
        Button shareBtn;
        LinearLayout levelRow;
        SeekBar levelSeek;

        AlertDialog dialog;
        volatile DrawableRenderSession session;
        volatile Bitmap lastBitmap;
        volatile String fallbackXml;
        final List<StateChip> chips = new ArrayList<>();
        int selectedChip = 0;
        int level = 0;
        int backgroundMode = 0;
        int defaultChipTextColor;

        Controller(Activity activity, File archive, String entryPath, Runnable viewSource) {
            this.activity = activity;
            this.archive = archive;
            this.entryPath = entryPath;
            this.viewSource = viewSource;
            int slash = entryPath.replace('\\', '/').lastIndexOf('/');
            this.fileName = slash >= 0 ? entryPath.substring(slash + 1) : entryPath;
        }

        void start() {
            MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
            dialogContext = builder.getContext();
            View root = LayoutInflater.from(dialogContext)
                    .inflate(R.layout.dialog_drawable_preview, null);
            stateRow = root.findViewById(R.id.drawableStateRow);
            frame = root.findViewById(R.id.drawablePreviewFrame);
            image = root.findViewById(R.id.drawablePreviewImage);
            progress = root.findViewById(R.id.drawablePreviewProgress);
            error = root.findViewById(R.id.drawablePreviewError);
            info = root.findViewById(R.id.drawablePreviewInfo);
            backgroundBtn = root.findViewById(R.id.drawableBackgroundBtn);
            xmlBtn = root.findViewById(R.id.drawableXmlBtn);
            shareBtn = root.findViewById(R.id.drawableShareBtn);
            levelRow = root.findViewById(R.id.drawableLevelRow);
            levelSeek = root.findViewById(R.id.drawableLevelSeek);

            AppFont.applyTo(error);
            AppFont.applyTo(info);
            AppFont.applyTo(backgroundBtn);
            AppFont.applyTo(xmlBtn);
            AppFont.applyTo(shareBtn);
            if (levelRow.getChildCount() > 0
                    && levelRow.getChildAt(0) instanceof TextView levelLabel) {
                AppFont.applyTo(levelLabel);
            }

            frame.setBackground(checkerboardBackground());
            defaultChipTextColor = new TextView(dialogContext).getCurrentTextColor();
            buildStateChips();

            backgroundBtn.setOnClickListener(v -> cycleBackground());
            xmlBtn.setOnClickListener(v -> openXml());
            shareBtn.setOnClickListener(v -> sharePng());
            levelSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int p, boolean fromUser) {
                    if (fromUser) {
                        level = p;
                        rasterize();
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });

            NestedScrollView scroll = boundedScroll(dialogContext);
            scroll.addView(root, new NestedScrollView.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

            dialog = builder
                    .setTitle(activity.getString(R.string.drawable_preview) + ": " + fileName)
                    .setView(scroll)
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            dialog.setOnShowListener(d -> DialogUtil.keepButtonsHorizontal(dialog));
            dialog.setOnDismissListener(d -> closeSession());
            dialog.show();
            applyChrome(dialog);
            info.setText(fileName);
            load();
        }

        private void buildStateChips() {
            int E = android.R.attr.state_enabled;
            int W = android.R.attr.state_window_focused;
            chips.add(new StateChip(activity.getString(R.string.drawable_preview_default), E, W));
            chips.add(new StateChip(activity.getString(R.string.drawable_preview_pressed),
                    android.R.attr.state_pressed, E, W));
            chips.add(new StateChip(activity.getString(R.string.drawable_preview_focused),
                    android.R.attr.state_focused, E, W));
            chips.add(new StateChip(activity.getString(R.string.drawable_preview_selected),
                    android.R.attr.state_selected, E, W));
            chips.add(new StateChip(activity.getString(R.string.drawable_preview_checked),
                    android.R.attr.state_checked, E, W));
            chips.add(new StateChip(activity.getString(R.string.drawable_preview_activated),
                    android.R.attr.state_activated, E, W));
            chips.add(new StateChip(activity.getString(R.string.drawable_preview_disabled)));

            float density = activity.getResources().getDisplayMetrics().density;
            int padH = (int) (12 * density);
            int padV = (int) (6 * density);
            for (int i = 0; i < chips.size(); i++) {
                final int index = i;
                StateChip chip = chips.get(i);
                TextView tv = new TextView(dialogContext);
                tv.setText(chip.label);
                tv.setTextSize(12);
                tv.setPadding(padH, padV, padH, padV);
                tv.setMinimumHeight(dp(dialogContext, 48));
                tv.setGravity(android.view.Gravity.CENTER_VERTICAL);
                tv.setSingleLine(true);
                tv.setClickable(true);
                AppFont.applyTo(tv);
                tv.setOnClickListener(v -> selectChip(index));
                chip.view = tv;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMarginEnd((int) (6 * density));
                stateRow.addView(tv, lp);
            }
            highlightChips();
        }

        private void selectChip(int index) {
            selectedChip = index;
            highlightChips();
            rasterize();
        }

        private void highlightChips() {
            for (int i = 0; i < chips.size(); i++) {
                TextView tv = chips.get(i).view;
                if (tv == null) continue;
                GradientDrawable bg = new GradientDrawable();
                float density = activity.getResources().getDisplayMetrics().density;
                bg.setCornerRadius(16 * density);
                Context ctx = tv.getContext();
                if (i == selectedChip) {
                    int primary = MaterialColors.getColor(ctx,
                            com.google.android.material.R.attr.colorPrimary, 0xFF4488FF);
                    bg.setColor(ColorUtils.setAlphaComponent(primary, 0x33));
                    bg.setStroke((int) density, primary);
                    tv.setTextColor(primary);
                } else {
                    bg.setColor(Color.TRANSPARENT);
                    bg.setStroke((int) density, MaterialColors.getColor(ctx,
                            com.google.android.material.R.attr.colorOutline, 0x66888888));
                    tv.setTextColor(defaultChipTextColor);
                }
                tv.setSelected(i == selectedChip);
                tv.setBackground(bg);
            }
        }

        private void cycleBackground() {
            backgroundMode = (backgroundMode + 1) % 4;
            int label;
            switch (backgroundMode) {
                case 1:
                    frame.setBackground(new ColorDrawable(0xFFFFFFFF));
                    label = R.string.drawable_bg_white;
                    break;
                case 2:
                    frame.setBackground(new ColorDrawable(0xFF202124));
                    label = R.string.drawable_bg_black;
                    break;
                case 3:
                    frame.setBackground(null);
                    label = R.string.drawable_bg_theme;
                    break;
                default:
                    frame.setBackground(checkerboardBackground());
                    label = R.string.drawable_bg_checkerboard;
                    break;
            }
            backgroundBtn.setText(label);
        }

        private Drawable checkerboardBackground() {
            BitmapDrawable tile = new BitmapDrawable(dialogContext.getResources(),
                    port.checkerboardTileBitmap());
            tile.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            return tile;
        }

        private void closeSession() {
            DrawableRenderSession s = session;
            session = null;
            if (s != null) s.close();
        }

        // ------------------------------------------------------------ rendering

        private void load() {
            progress.setVisibility(View.VISIBLE);
            error.setVisibility(View.GONE);
            AppExecutors.io().execute(() -> {
                DrawableRenderSession opened = null;
                try {
                    opened = archive == null
                            ? port.renderDrawableFile(new File(entryPath), RENDER_PX)
                            : port.renderDrawable(archive, entryPath, RENDER_PX);
                    Bitmap bm = opened.rasterize(chips.get(selectedChip).state, level, RENDER_PX);
                    if (!alive()) {
                        opened.close();
                        return;
                    }
                    session = opened;
                    lastBitmap = bm;
                    final DrawableInfo meta = opened.info();
                    post(() -> {
                        if (!alive()) {
                            closeSession();
                            return;
                        }
                        apply(meta, bm);
                    });
                } catch (ImageViewerException e) {
                    if (opened != null) opened.close();
                    fallbackXml = e.xml;
                    post(() -> fail(e.getMessage(), e.xml));
                } catch (Throwable t) {
                    if (opened != null) opened.close();
                    post(() -> fail(String.valueOf(t.getMessage()), null));
                }
            });
        }

        private void rasterize() {
            final DrawableRenderSession s = session;
            if (s == null) return;
            final int[] state = chips.get(selectedChip).state;
            final int lvl = level;
            AppExecutors.io().execute(() -> {
                Bitmap bm = s.rasterize(state, lvl, RENDER_PX);
                lastBitmap = bm;
                post(() -> {
                    if (alive() && bm != null) image.setImageBitmap(bm);
                });
            });
        }

        private void apply(DrawableInfo meta, Bitmap bm) {
            if (!alive()) return;
            progress.setVisibility(View.GONE);
            if (bm != null) image.setImageBitmap(bm);
            String renderer = "APK resources".equals(meta.source)
                    ? activity.getString(R.string.drawable_preview_renderer_apk)
                    : activity.getString(R.string.drawable_preview_renderer_xml);
            StringBuilder sb = new StringBuilder();
            sb.append(activity.getString(R.string.drawable_preview_info,
                    meta.resourceRef == null ? fileName : meta.resourceRef,
                    meta.rootTag,
                    meta.intrinsicWidth > 0 ? meta.intrinsicWidth : (bm == null ? 0 : bm.getWidth()),
                    meta.intrinsicHeight > 0 ? meta.intrinsicHeight : (bm == null ? 0 : bm.getHeight())));
            sb.append('\n').append(activity.getString(R.string.drawable_preview_rendered_with, renderer));
            if (meta.note != null && !meta.note.isEmpty()) sb.append('\n').append(meta.note);
            info.setText(sb.toString());

            String tag = meta.rootTag;
            boolean levelBased = "level-list".equals(tag) || "clip".equals(tag)
                    || "scale".equals(tag) || "rotate".equals(tag)
                    || "transition".equals(tag) || "animation-list".equals(tag);
            levelRow.setVisibility(levelBased ? View.VISIBLE : View.GONE);
            shareBtn.setEnabled(bm != null);
        }

        private void fail(String message, String xml) {
            if (!alive()) return;
            fallbackXml = xml;
            progress.setVisibility(View.GONE);
            error.setVisibility(View.VISIBLE);
            error.setText(activity.getString(R.string.drawable_preview_error,
                    message == null ? "unknown error" : message));
            info.setText(fileName);
            image.setVisibility(View.GONE);
            shareBtn.setEnabled(false);
        }

        // --------------------------------------------------------------- actions

        private void openXml() {
            if (viewSource != null) {
                viewSource.run();
                return;
            }
            DrawableRenderSession s = session;
            DrawableInfo meta = s != null ? s.info() : null;
            String xml = meta != null ? meta.xml : fallbackXml;
            if (xml == null || xml.isEmpty()) {
                MpFeedback.show(activity, activity.getString(R.string.cannot_open_item), null);
                return;
            }
            MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
            Context ctx = builder.getContext();
            NestedScrollView scroll = boundedScroll(ctx);
            // XML source is data text: keep its typeface as-is (like the
            // HtmlViewer view-source precedent) rather than the app font.
            TextView tv = new TextView(ctx);
            tv.setText(xml);
            tv.setTextIsSelectable(true);
            tv.setTextSize(12);
            int pad = dp(ctx, 16);
            tv.setPadding(pad, pad, pad, pad);
            scroll.addView(tv, new NestedScrollView.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            AlertDialog xmlDialog = DialogUtil.showHorizontal(builder
                    .setTitle(activity.getString(R.string.drawable_preview_xml_title, fileName))
                    .setView(scroll)
                    .setPositiveButton(android.R.string.ok, null)
                    .setNeutralButton(R.string.drawable_preview_copy_xml, (d, w) -> {
                        ClipboardManager cm = (ClipboardManager) activity
                                .getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(fileName, xml));
                        MpFeedback.show(activity, activity.getString(R.string.copied), null);
                    }));
            applyChrome(xmlDialog);
        }

        private void sharePng() {
            final Bitmap bm = lastBitmap;
            if (bm == null) return;
            AppExecutors.io().execute(() -> {
                try {
                    File dir = new File(activity.getCacheDir(), "drawable_previews");
                    if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("mkdir");
                    String base = fileName.toLowerCase(Locale.ROOT).replaceAll("\\.xml$", "");
                    if (base.isEmpty()) base = "drawable";
                    File png = new File(dir, base + ".png");
                    try (FileOutputStream out = new FileOutputStream(png)) {
                        if (!bm.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            throw new IllegalStateException("compress");
                        }
                    }
                    Uri uri = FileProvider.getUriForFile(activity, AUTHORITY, png);
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("image/png");
                    send.putExtra(Intent.EXTRA_STREAM, uri);
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    post(() -> {
                        if (!alive()) return;
                        try {
                            activity.startActivity(Intent.createChooser(send,
                                    activity.getString(R.string.drawable_preview_share_png)));
                        } catch (Throwable ignored) {
                        }
                    });
                } catch (Throwable t) {
                    post(() -> {
                        if (alive()) MpFeedback.show(activity,
                                activity.getString(R.string.drawable_preview_share_failed), null);
                    });
                }
            });
        }

        private void post(Runnable r) {
            AppExecutors.runOnUiIfAlive(activity, r);
        }

        private boolean alive() {
            return dialog != null && dialog.isShowing()
                    && !activity.isFinishing() && !activity.isDestroyed();
        }
    }
}
