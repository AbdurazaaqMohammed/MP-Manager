package io.github.abdurazaaqmohammed.ui.viewer;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;

import androidx.appcompat.app.AlertDialog;
import androidx.exifinterface.media.ExifInterface;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import androidx.core.widget.NestedScrollView;

import android.widget.HorizontalScrollView;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.archive.JpegMetaStrip;
import io.github.abdurazaaqmohammed.util.image.JpegLosslessTransformer;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.app.ServiceLocator;

public class ImageEditActivity extends BaseActivity {

    public static String sessionPath;

    private String originalPath;
    private String saveTargetPath;
    private File workingFile;
    private boolean isJpeg;
    private String sharedName;
    private ImageView preview;
    private CropOverlayView overlay;
    private TextView infoView;
    private RectF cropImageRect;
    private float aspect;
    private boolean dirty;
    private boolean hasPixelEdits;
    private long targetMtime = -1L;
    private boolean fromShared;
    private int imgW;
    private int imgH;
    private RectF restoredCropRect;
    private MaterialToolbar toolbar;
    private static final String PREFS_EDITOR = "image_editor";
    private static final String PREF_JPEG_CROP_MODE = "jpeg_crop_mode";
    private static final String CROP_MODE_ASK = "ask";
    private static final String CROP_MODE_LOSSLESS = "lossless";
    private static final String CROP_MODE_PRECISE = "precise";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ParkedImageState parked = takeParkedState(ParkedImageState.class);
        if (parked != null && parked.originalPath != null) {
            originalPath = parked.originalPath;
            saveTargetPath = parked.saveTargetPath;
            workingFile = parked.workingFile;
            sharedName = parked.sharedName;
            isJpeg = parked.isJpeg;
            fromShared = parked.fromShared;
            dirty = parked.dirty;
            hasPixelEdits = parked.hasPixelEdits;
            targetMtime = parked.targetMtime;
            aspect = parked.aspect;
            restoredCropRect = parked.cropRect;
            sessionPath = null;
            initEditor();
            return;
        }
        originalPath = sessionPath;
        sessionPath = null;
        saveTargetPath = null;
        Uri incoming = getIntent().getData();
        if (incoming == null && Intent.ACTION_SEND.equals(getIntent().getAction())) {
            try {
                incoming = getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
            } catch (Exception ignored) {
            }
        }
        if (originalPath == null && incoming != null) {
            resolveSharedImage(incoming);
            return;
        }
        if (originalPath == null || (!new File(originalPath).isFile() && !isRootFile(originalPath))) {
            finish();
            return;
        }
        initEditor();
    }

    private String resolveSaveTargetPath(String sourcePath) {
        if (sourcePath == null) return null;
        try {
            String origin = PrivilegeManager.Staging.originOf(sourcePath);
            if (origin != null && !origin.isEmpty() && !origin.equals(sourcePath)) {
                return origin;
            }
        } catch (Exception ignored) {
        }
        return sourcePath;
    }

    private String getSaveTargetPath() {
        if (saveTargetPath == null) saveTargetPath = resolveSaveTargetPath(originalPath);
        return saveTargetPath != null ? saveTargetPath : originalPath;
    }

    private boolean isStagedSource() {
        String source = originalPath;
        String target = getSaveTargetPath();
        return source != null && target != null && !target.equals(source);
    }

    private String displayName() {
        String target = getSaveTargetPath();
        if (target != null && target.startsWith("/")) return new File(target).getName();
        if (originalPath != null) return new File(originalPath).getName();
        return target != null ? new File(target).getName() : null;
    }

    private long logicalLastModified(File sourceFile) {
        String target = getSaveTargetPath();
        if (isStagedSource() && target != null) {
            try {
                long elevated = PrivilegeManager.Files.getMtime(this, target);
                if (elevated > 0) return elevated;
            } catch (Exception ignored) {
            }
        }
        return sourceFile != null ? sourceFile.lastModified() : 0;
    }

    private void writeToTarget(File source, File target) throws Exception {
        if (isStagedSource()) {
            PrivilegeManager.Staging.writeBack(this, source, target.getAbsolutePath());
            return;
        }
        copyFile(source, target);
    }

    private String toPhysicalPathIfRoot(String path) {
        if (path == null) return null;
        try {
            if (PrivilegeManager.Root.isRootFileOpsEnabled(this) && PrivilegeManager.Root.isRootAvailable(this)) {
                if (path.startsWith("/storage/emulated/0")) {
                    return "/data/media/0" + path.substring("/storage/emulated/0".length());
                } else if (path.startsWith("/storage/emulated/")) {
                    return "/data/media/" + path.substring("/storage/emulated/".length());
                }
            }
        } catch (Exception ignored) {}
        return path;
    }

    private boolean isRootFile(String path) {
        if (path == null) return false;
        try {
            if (PrivilegeManager.Root.isRootFileOpsEnabled(this) && PrivilegeManager.Root.isRootAvailable(this)) {
                ShellSession.ShellResult r = PrivilegeManager.Root.execute(this, "test -f " + ShellQuote.escapeShellArg(path), 5);
                return r.isSuccess();
            }
        } catch (Exception ignored) {}
        return false;
    }

    private void resolveSharedImage(Uri uri) {
        if ("file".equals(uri.getScheme())) {
            originalPath = uri.getPath();
            fromShared = false;
            if (originalPath == null || !new File(originalPath).isFile()) {
                finish();
                return;
            }
            initEditor();
            return;
        }
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.loading)
                .setText(getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File dest = null;
            try {
                pm.control().checkpoint();
                String name = "shared_image";
                try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if (idx >= 0) {
                            String display = cursor.getString(idx);
                            if (display != null && !display.isEmpty()) name = display;
                        }
                    }
                } catch (Exception ignored) {
                }
                if (!name.contains(".")) name += ".jpg";
                sharedName = name;
                dest = new File(getCacheDir(), "shared_" + System.currentTimeMillis() + "_" + name.replaceAll("[^a-zA-Z0-9._-]", "_"));
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream os = new FileOutputStream(dest)) {
                    if (in == null) throw new Exception("Cannot open shared file");
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        pm.control().checkpoint();
                        os.write(buf, 0, n);
                    }
                }
                originalPath = dest.getAbsolutePath();
                fromShared = true;
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, this::initEditor);
            } catch (TransferCancelledException ignored) {
                if (dest != null) dest.delete();
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, this::finish);
            } catch (Exception e) {
                if (dest != null && pm.isCancelling()) dest.delete();
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                    if (!pm.isCancelling()) {
                        showError(Exceptions.briefMessage(e));
                    }
                    finish();
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void initEditor() {
        String lower = originalPath.toLowerCase(Locale.US);
        isJpeg = lower.endsWith(".jpg") || lower.endsWith(".jpeg");
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(displayName());
        toolbar.setSubtitle(R.string.image_editor);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());
        Menu toolbarMenu = toolbar.getMenu();
        toolbarMenu.add(0, R.id.image_editor_save, 0, R.string.save).setIcon(R.drawable.save_24px).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        toolbarMenu.add(0, R.id.action_more, 1, R.string.more).setIcon(R.drawable.baseline_more_vert_24).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        ThemeRegistry.tintMenuIcons(this, toolbarMenu);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.image_editor_save) {
                saveAndFinish();
                return true;
            }
            if (item.getItemId() == R.id.action_more) {
                showImageMoreMenu();
                return true;
            }
            return false;
        });
        PopupMenus.installOverflowButtonLongClick(toolbar,
                () -> MinimizedEditors.minimize(this, getMinimizeTitle()));
        main.addView(toolbar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        toolbar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> attachSaveLongPress());
        toolbar.post(this::attachSaveLongPress);
        infoView = new TextView(this);
        infoView.setTextSize(12);
        int pad = dp(12);
        infoView.setPadding(pad, pad / 2, pad, 0);
        main.addView(infoView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout stage = new FrameLayout(this);
        preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setAdjustViewBounds(false);
        stage.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = new CropOverlayView(this);
        stage.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.setCropListener(rect -> updateInfo());
        stage.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) resetCropToFull();
        });
        main.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        main.addView(buildAspectRow(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        main.addView(buildOpsRow(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        main.addView(buildMetaRow(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(main);
        prepareWorkingCopy();
    }

    private HorizontalScrollView buildAspectRow() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(4), dp(8), dp(2));
        String[] names = {getString(R.string.free), "1:1", "4:3", "3:4", "16:9", "9:16", getString(R.string.custom)};
        float[] ratios = {0f, 1f, 4f / 3f, 3f / 4f, 16f / 9f, 9f / 16f, -1f};
        for (int i = 0; i < names.length; i++) {
            final float ratio = ratios[i];
            MaterialButton b = UiButtons.create(this, names[i], UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(b);
            if (ratio < 0) {
                b.setOnClickListener(v -> showCustomAspectDialog());
            } else {
                b.setOnClickListener(v -> {
                    aspect = ratio;
                    overlay.setAspectRatio(ratio);
                    resetCropToFull();
                    updateInfo();
                });
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.setMarginStart(dp(6));
            row.addView(b, lp);
        }
        scroll.addView(row);
        return scroll;
    }

    private void showCustomAspectDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout wField = MpFields.outlinedText(dialogContext, "W", null, false);
        EditText wInput = wField.getEditText();
        wInput.setText("3");
        wInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        AppFont.applyTo(wInput);
        root.addView(wField, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView colon = new TextView(dialogContext);
        colon.setText(" : ");
        colon.setTextSize(16);
        AppFont.applyTo(colon);
        root.addView(colon);
        TextInputLayout hField = MpFields.outlinedText(dialogContext, "H", null, false);
        EditText hInput = hField.getEditText();
        hInput.setText("2");
        hInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        AppFont.applyTo(hInput);
        root.addView(hField, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AlertDialog aspectDialog = DialogUtil.showHorizontal(builder
                .setTitle(getString(R.string.img_aspect))
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        float fw = Float.parseFloat(wInput.getText().toString().trim());
                        float fh = Float.parseFloat(hInput.getText().toString().trim());
                        if (fw <= 0 || fh <= 0) {
                            showError(getString(R.string.img_above_zero));
                            return;
                        }
                        aspect = fw / fh;
                        overlay.setAspectRatio(aspect);
                        resetCropToFull();
                        updateInfo();
                    } catch (NumberFormatException e) {
                        showError(getString(R.string.img_enter_numbers));
                    }
                }));
        applyChrome(aspectDialog);
    }

    private ResponsiveButtonBar buildOpsRow() {
        ResponsiveButtonBar row = UiButtons.createResponsiveBar(this, false);
        row.setGapsDp(6, 6);
        row.setPadding(dp(8), dp(4), dp(8), dp(2));
        String[] names = {getString(R.string.img_rot_l), getString(R.string.img_rot_r), getString(R.string.img_flip_h), getString(R.string.img_flip_v)};
        String[] ops = {"left", "right", "flipH", "flipV"};
        for (int i = 0; i < names.length; i++) {
            final String op = ops[i];
            MaterialButton b = UiButtons.create(this, names[i], UiButtons.Variant.TONAL);
            UiButtons.configureCompactPill(b);
            b.setOnClickListener(v -> applyOp(op));
            row.addView(b);
        }
        return row;
    }

    private ResponsiveButtonBar buildMetaRow() {
        ResponsiveButtonBar row = UiButtons.createResponsiveBar(this, false);
        row.setGapsDp(6, 6);
        row.setPadding(dp(8), dp(2), dp(8), dp(6));

        MaterialButton exifBtn = UiButtons.create(this, getString(R.string.img_exif), UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(exifBtn);
        exifBtn.setOnClickListener(v -> showExifEditor());
        row.addView(exifBtn);

        MaterialButton resizeBtn = UiButtons.create(
                this, getString(R.string.crop), R.drawable.ic_size_select, UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(resizeBtn);
        resizeBtn.setOnClickListener(v -> showResizeDialog());
        row.addView(resizeBtn);

        MaterialButton stripBtn = UiButtons.create(this, getString(R.string.img_strip_meta), UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(stripBtn);
        stripBtn.setOnClickListener(v -> confirmStripMetadata());
        row.addView(stripBtn);

        return row;
    }

    private void showResizeDialog() {
        int initialW = imgW;
        int initialH = imgH;
        final int cropX, cropY, cropW, cropH;
        if (hasCrop()) {
            RectF crop = cropImageRect;
            cropX = Math.round(crop.left);
            cropY = Math.round(crop.top);
            cropW = Math.round(crop.width());
            cropH = Math.round(crop.height());
            initialW = cropW;
            initialH = cropH;
        } else {
            cropX = 0;
            cropY = 0;
            cropW = imgW;
            cropH = imgH;
        }

        final int baseCropW = cropW;
        final int baseCropH = cropH;
        final float ratio = initialH > 0 ? initialW / (float) initialH : 1f;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout inputRow = new LinearLayout(dialogContext);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);

        TextInputLayout widthField = MpFields.outlinedText(dialogContext,
                getString(R.string.width), null, false);
        EditText widthView = widthField.getEditText();
        widthView.setInputType(InputType.TYPE_CLASS_NUMBER);
        widthView.setText(String.valueOf(initialW));
        AppFont.applyTo(widthView);
        inputRow.addView(widthField, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView colon = new TextView(dialogContext);
        colon.setText(" : ");
        colon.setTextSize(16);
        colon.setTypeface(colon.getTypeface(), Typeface.BOLD);
        colon.setPadding(dp(8), 0, dp(8), 0);
        AppFont.applyTo(colon);
        inputRow.addView(colon);

        TextInputLayout heightField = MpFields.outlinedText(dialogContext,
                getString(R.string.height), null, false);
        EditText heightView = heightField.getEditText();
        heightView.setInputType(InputType.TYPE_CLASS_NUMBER);
        heightView.setText(String.valueOf(initialH));
        AppFont.applyTo(heightView);
        inputRow.addView(heightField, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(inputRow);

        CheckBox keepAspect = MpFields.checkBox(dialogContext,
                getString(R.string.keep_aspect_ratio), true, null);
        keepAspect.setPadding(dp(8), dp(8), dp(8), dp(8));
        root.addView(keepAspect);

        CheckBox stretchImage = MpFields.checkBox(dialogContext,
                getString(R.string.stretch_image), false, null);
        stretchImage.setPadding(dp(8), dp(8), dp(8), dp(8));
        root.addView(stretchImage);

        stretchImage.setOnCheckedChangeListener((btn, isChecked) -> {
            if (isChecked) {
                keepAspect.setChecked(false);
            }
        });

        keepAspect.setOnCheckedChangeListener((btn, isChecked) -> {
            if (isChecked) {
                stretchImage.setChecked(false);
                try {
                    String wStr = widthView.getText().toString().trim();
                    if (!wStr.isEmpty()) {
                        int wVal = Integer.parseInt(wStr);
                        if (wVal > 0 && ratio > 0) {
                            heightView.setText(String.valueOf(Math.round(wVal / ratio)));
                        }
                    }
                } catch (Exception ignored) {}
            }
        });

        widthView.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (widthView.hasFocus() && keepAspect.isChecked()) {
                    try {
                        String str = s.toString().trim();
                        if (!str.isEmpty()) {
                            int wVal = Integer.parseInt(str);
                            if (wVal > 0 && ratio > 0) {
                                heightView.setText(String.valueOf(Math.round(wVal / ratio)));
                            }
                        }
                    } catch (Exception ignored) {}
                }
            }
        });

        heightView.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (heightView.hasFocus() && keepAspect.isChecked()) {
                    try {
                        String str = s.toString().trim();
                        if (!str.isEmpty()) {
                            int hVal = Integer.parseInt(str);
                            if (hVal > 0 && ratio > 0) {
                                widthView.setText(String.valueOf(Math.round(hVal * ratio)));
                            }
                        }
                    } catch (Exception ignored) {}
                }
            }
        });

        builder.setTitle(getString(R.string.resize_and_save))
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(getString(R.string.preview), null);
        AlertDialog dialog = builder.create();
        KeyboardUtil.resizeForIme(dialog);

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                int targetW = 0, targetH = 0;
                try {
                    targetW = Integer.parseInt(widthView.getText().toString().trim());
                    targetH = Integer.parseInt(heightView.getText().toString().trim());
                } catch (Exception ignored) {}
                if (targetW <= 0 || targetH <= 0) {
                    showError(getString(R.string.invalid_values));
                    return;
                }
                showResizePreview(targetW, targetH, cropX, cropY, baseCropW, baseCropH);
            });

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                int targetW = 0, targetH = 0;
                try {
                    targetW = Integer.parseInt(widthView.getText().toString().trim());
                    targetH = Integer.parseInt(heightView.getText().toString().trim());
                } catch (Exception ignored) {}
                if (targetW <= 0 || targetH <= 0) {
                    showError(getString(R.string.invalid_values));
                    return;
                }
                dialog.dismiss();
                if (targetW == baseCropW && targetH == baseCropH) {
                    applyPureCrop(cropX, cropY, baseCropW, baseCropH);
                } else {
                    applyResizeAndCrop(targetW, targetH, cropX, cropY, baseCropW, baseCropH);
                }
            });
        });
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);
    }

    private void showResizePreview(int targetW, int targetH, int cropX, int cropY, int cropW, int cropH) {
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.image_editor)
                .setText(getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                Bitmap src = BitmapFactory.decodeFile(workingFile.getAbsolutePath(), opts);
                if (src == null) throw new Exception("Cannot decode image");

                pm.control().checkpoint();
                int cx = Math.max(0, Math.min(cropX, src.getWidth() - 1));
                int cy = Math.max(0, Math.min(cropY, src.getHeight() - 1));
                int cw = Math.max(1, Math.min(cropW, src.getWidth() - cx));
                int ch = Math.max(1, Math.min(cropH, src.getHeight() - cy));

                Bitmap cropped = Bitmap.createBitmap(src, cx, cy, cw, ch);
                if (cropped != src) src.recycle();

                int maxDim = 2048;
                int pw = targetW;
                int ph = targetH;
                if (pw > maxDim || ph > maxDim) {
                    if (pw >= ph) {
                        ph = Math.max(1, Math.round(maxDim * (ph / (float) pw)));
                        pw = maxDim;
                    } else {
                        pw = Math.max(1, Math.round(maxDim * (pw / (float) ph)));
                        ph = maxDim;
                    }
                }

                Bitmap previewBitmap = Bitmap.createScaledBitmap(cropped, pw, ph, true);
                if (previewBitmap != cropped) cropped.recycle();

                if (pm.isCancelling()) {
                    previewBitmap.recycle();
                    return;
                }
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                    if (pm.isCancelling()) {
                        previewBitmap.recycle();
                        return;
                    }
                    MaterialAlertDialogBuilder previewBuilder = BaseDialog.builder(this);
                    Context previewContext = previewBuilder.getContext();
                    ImageView iv = new ImageView(previewContext);
                    iv.setAdjustViewBounds(true);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    iv.setImageBitmap(previewBitmap);
                    int p = dp(16);
                    iv.setPadding(p, p, p, p);

                    AlertDialog previewDialog = DialogUtil.showHorizontal(previewBuilder
                            .setTitle(getString(R.string.preview) + " (" + targetW + " × " + targetH + ")")
                            .setView(iv)
                            .setPositiveButton(android.R.string.ok, null));
                    applyChrome(previewDialog);
                });
            } catch (TransferCancelledException ignored) {
            } catch (Throwable e) {
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> showError(Exceptions.briefMessage(e)));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void applyResizeAndCrop(int targetW, int targetH, int cropX, int cropY, int cropW, int cropH) {
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tmp = null;
            try {
                pm.control().checkpoint();
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                Bitmap src = BitmapFactory.decodeFile(workingFile.getAbsolutePath(), opts);
                if (src == null) throw new Exception("Cannot decode image");

                pm.control().checkpoint();
                int cx = Math.max(0, Math.min(cropX, src.getWidth() - 1));
                int cy = Math.max(0, Math.min(cropY, src.getHeight() - 1));
                int cw = Math.max(1, Math.min(cropW, src.getWidth() - cx));
                int ch = Math.max(1, Math.min(cropH, src.getHeight() - cy));

                Bitmap cropped = Bitmap.createBitmap(src, cx, cy, cw, ch);
                if (cropped != src) src.recycle();

                pm.control().checkpoint();
                Bitmap scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true);
                if (scaled != cropped) cropped.recycle();

                tmp = File.createTempFile("resize-", isJpeg ? ".jpg" : ".png", getCacheDir());
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    if (isJpeg) {
                        scaled.compress(Bitmap.CompressFormat.JPEG, 95, fos);
                    } else {
                        scaled.compress(Bitmap.CompressFormat.PNG, 100, fos);
                    }
                }
                scaled.recycle();

                pm.control().checkpoint();
                copyFile(tmp, workingFile);
                preserveMetadata();
                resetOrientationTag();
                readDims();
                dirty = true;
                hasPixelEdits = true;
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                    reloadPreview();
                    resetCropToFull();
                    updateInfo();
                });
            } catch (Throwable e) {
                if (e instanceof OutOfMemoryError) System.gc();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> showError(Exceptions.briefMessage(e)));
                }
            } finally {
                if (tmp != null) //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void applyPureCrop(int x, int y, int w, int h) {
        if (isJpeg) {
            chooseCropMode(
                    () -> runPureCrop(x, y, w, h, true),
                    () -> runPureCrop(x, y, w, h, false));
        } else {
            runPureCrop(x, y, w, h, false);
        }
    }

    private void runPureCrop(int x, int y, int w, int h, boolean lossless) {
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tmp = null;
            try {
                pm.control().checkpoint();
                boolean cropped = false;
                if (isJpeg && lossless) {
                    try {
                        tmp = File.createTempFile("crop-", ".jpg", getCacheDir());
                        JpegLosslessTransformer.crop(workingFile, tmp, x, y, w, h);
                        pm.control().checkpoint();
                        copyFile(tmp, workingFile);
                        cropped = true;
                    } catch (Throwable t) {
                        if (TransferCancelledException.isCancellation(t)) throw t;
                    } finally {
                        if (tmp != null) //noinspection ResultOfMethodCallIgnored
                            tmp.delete();
                    }
                }
                if (!cropped) {
                    pm.control().checkpoint();
                    if (isJpeg) {
                        applyLossyCrop(workingFile, x, y, w, h);
                        preserveMetadata();
                    } else {
                        applyBitmapOp(null, new int[]{x, y, w, h});
                    }
                }
                resetOrientationTag();
                readDims();
                dirty = true;
                hasPixelEdits = true;
                final boolean usedFallback = isJpeg && lossless && !cropped;
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                    reloadPreview();
                    resetCropToFull();
                    updateInfo();
                    if (usedFallback) showError(getString(R.string.img_lossless_unavailable));
                });
            } catch (Throwable e) {
                if (e instanceof OutOfMemoryError) System.gc();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> showError(Exceptions.briefMessage(e)));
                }
            } finally {
                if (tmp != null) //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    @Override
    protected String getMinimizeTitle() {
        String name = displayName();
        return MinimizedEditors.composeLabel(this, R.string.image_editor, name);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        return new ParkedImageState(
                originalPath, getSaveTargetPath(), workingFile, sharedName, isJpeg, fromShared,
                dirty, hasPixelEdits, targetMtime, aspect,
                cropImageRect != null ? new RectF(cropImageRect) : null);
    }

    private void attachSaveLongPress() {
        if (toolbar == null) return;
        View saveView = toolbar.findViewById(R.id.image_editor_save);
        if (saveView == null || Boolean.TRUE.equals(saveView.getTag(R.id.image_editor_save))) return;
        saveView.setTag(R.id.image_editor_save, Boolean.TRUE);
        saveView.setOnLongClickListener(v -> {
            promptSaveCopy();
            return true;
        });
    }

    private void showImageMoreMenu() {
        View anchor = toolbar != null ? toolbar.findViewById(R.id.action_more) : null;
        if (anchor == null) anchor = toolbar;
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 1, 0, R.string.save);
            menu.add(0, 4, 1, R.string.save_copy);
            menu.add(0, 2, 2, R.string.minimize);
            menu.add(0, 3, 3, R.string.exit);
        }, item -> {
            switch (item.getItemId()) {
                case 1 -> saveAndFinish();
                case 4 -> promptSaveCopy();
                case 2 -> MinimizedEditors.minimize(this, getMinimizeTitle());
                case 3 -> confirmExit();
            }
            return true;
        });
    }

    private static final class ParkedImageState implements MinimizedEditors.ParkedState {
        final String originalPath;
        final String saveTargetPath;
        final File workingFile;
        final String sharedName;
        final boolean isJpeg;
        final boolean fromShared;
        final boolean dirty;
        final boolean hasPixelEdits;
        final long targetMtime;
        final float aspect;
        final RectF cropRect;

        ParkedImageState(String originalPath, String saveTargetPath, File workingFile, String sharedName,
                         boolean isJpeg, boolean fromShared, boolean dirty, boolean hasPixelEdits,
                         long targetMtime, float aspect, RectF cropRect) {
            this.originalPath = originalPath;
            this.saveTargetPath = saveTargetPath;
            this.workingFile = workingFile;
            this.sharedName = sharedName;
            this.isJpeg = isJpeg;
            this.fromShared = fromShared;
            this.dirty = dirty;
            this.hasPixelEdits = hasPixelEdits;
            this.targetMtime = targetMtime;
            this.aspect = aspect;
            this.cropRect = cropRect;
        }

        @Override
        public void discard() {
            try {
                if (workingFile != null && !workingFile.getAbsolutePath().equals(originalPath)) {
                    workingFile.delete();
                }
            } catch (Exception ignored) {
            }
        }
    }

    private void prepareWorkingCopy() {
        if (workingFile != null && workingFile.isFile()) {
            AppExecutors.io().execute(() -> {
                readDims();
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                    if (overlay != null) overlay.setAspectRatio(aspect);
                    reloadPreview();
                    if (restoredCropRect != null && cropImageRect != null) {
                        cropImageRect.set(restoredCropRect);
                        restoredCropRect = null;
                    } else {
                        resetCropToFull();
                    }
                    updateInfo();
                });
            });
            return;
        }
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.loading)
                .setText(getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                File src = new File(originalPath);
                workingFile = new File(getCacheDir(), "imageedit_" + System.currentTimeMillis()
                        + (isJpeg ? ".jpg" : ".png"));
                copyFile(src, workingFile);
                pm.control().checkpoint();
                if (isJpeg) normalizeOrientation();
                pm.control().checkpoint();
                readDims();
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                    reloadPreview();
                    resetCropToFull();
                    updateInfo();
                    EditorLongPressHints.showMinimizeOnlyHint(
                            ImageEditActivity.this, "image_editor", R.string.image_editor);
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    if (workingFile != null) //noinspection ResultOfMethodCallIgnored
                        workingFile.delete();
                    AppExecutors.runOnUiIfAlive(ImageEditActivity.this, this::finish);
                } else {
                    AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                        showError(Exceptions.briefMessage(e));
                        finish();
                    });
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void normalizeOrientation() {
        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try {
            orientation = new ExifInterface(workingFile.getAbsolutePath())
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        } catch (Exception ignored) {
        }
        if (orientation == ExifInterface.ORIENTATION_NORMAL) return;
        int op = -1;
        if (orientation == ExifInterface.ORIENTATION_FLIP_HORIZONTAL) op = JpegLosslessTransformer.OP_FLIP_H;
        else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) op = JpegLosslessTransformer.OP_ROT_180;
        else if (orientation == ExifInterface.ORIENTATION_FLIP_VERTICAL) op = JpegLosslessTransformer.OP_FLIP_V;
        else if (orientation == ExifInterface.ORIENTATION_TRANSPOSE) op = JpegLosslessTransformer.OP_TRANSPOSE;
        else if (orientation == ExifInterface.ORIENTATION_ROTATE_90) op = JpegLosslessTransformer.OP_ROT_90;
        else if (orientation == ExifInterface.ORIENTATION_TRANSVERSE) op = JpegLosslessTransformer.OP_TRANSVERSE;
        else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) op = JpegLosslessTransformer.OP_ROT_270;
        if (op < 0) return;
        try {
            File tmp = new File(getCacheDir(), "norm_" + System.currentTimeMillis() + ".jpg");
            try {
                JpegLosslessTransformer.transform(workingFile, tmp, op);
                copyFile(tmp, workingFile);
            } finally {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            resetOrientationTag();
        } catch (Exception e) {
            try {
                normalizeOrientationBitmap(orientation);
            } catch (Exception fallback) {
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> showError(getString(R.string.img_orientation_kept)));
            }
        }
    }

    private void normalizeOrientationBitmap(int orientation) throws Exception {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap src = BitmapFactory.decodeFile(workingFile.getAbsolutePath(), opts);
        if (src == null) throw new Exception("Cannot decode image");
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.postScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.postRotate(90);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.postRotate(270);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270);
                break;
            default:
                src.recycle();
                return;
        }
        Bitmap out = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), matrix, true);
        try {
            try (FileOutputStream fos = new FileOutputStream(workingFile)) {
                out.compress(Bitmap.CompressFormat.JPEG, 95, fos);
            }
            preserveMetadata();
            resetOrientationTag();
        } finally {
            if (out != src) out.recycle();
            src.recycle();
        }
    }

    private void readDims() {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(workingFile.getAbsolutePath(), bounds);
        imgW = bounds.outWidth;
        imgH = bounds.outHeight;
    }

    private void reloadPreview() {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap = null;
        try {
            bitmap = BitmapFactory.decodeFile(workingFile.getAbsolutePath(), opts);
        } catch (OutOfMemoryError e) {
            opts.inSampleSize = 2;
            try {
                bitmap = BitmapFactory.decodeFile(workingFile.getAbsolutePath(), opts);
            } catch (OutOfMemoryError ignored) {
            }
        }
        if (bitmap != null) preview.setImageBitmap(bitmap);
    }

    private RectF displayedRect() {
        int vw = preview.getWidth();
        int vh = preview.getHeight();
        if (vw <= 0 || vh <= 0 || imgW <= 0 || imgH <= 0) return null;
        float scale = Math.min(vw / (float) imgW, vh / (float) imgH);
        float dx = (vw - imgW * scale) / 2f;
        float dy = (vh - imgH * scale) / 2f;
        return new RectF(dx, dy, dx + imgW * scale, dy + imgH * scale);
    }

    private void resetCropToFull() {
        RectF shown = displayedRect();
        if (shown == null) {
            preview.post(this::resetCropToFull);
            return;
        }
        overlay.setImageBounds(shown);
        overlay.setImageRect(shown);
        cropImageRect = null;
        updateInfo();
    }

    private void updateInfo() {
        if (infoView == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append(imgW).append("x").append(imgH);
        RectF viewRect = overlay != null && overlay.hasCrop() ? overlay.getCropRect() : null;
        RectF shown = displayedRect();
        if (viewRect != null && shown != null && imgW > 0 && imgH > 0) {
            float scale = Math.min(preview.getWidth() / (float) imgW, preview.getHeight() / (float) imgH);
            float left = Math.max(shown.left, viewRect.left);
            float top = Math.max(shown.top, viewRect.top);
            float right = Math.min(shown.right, viewRect.right);
            float bottom = Math.min(shown.bottom, viewRect.bottom);
            int x = Math.max(0, Math.round((left - shown.left) / scale));
            int y = Math.max(0, Math.round((top - shown.top) / scale));
            int w = Math.round((right - left) / scale);
            int h = Math.round((bottom - top) / scale);
            if (w > 0 && h > 0) {
                cropImageRect = new RectF(x, y, x + w, y + h);
                sb.append("  crop ").append(w).append("x").append(h).append("+").append(x).append("+").append(y);
            } else {
                cropImageRect = null;
            }
        } else {
            cropImageRect = null;
        }
        if (dirty) sb.append("  *");
        infoView.setText(sb.toString());
    }

    private void applyOp(String op) {
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.image_editor)
                .setText(getString(R.string.image_editor))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tmp = null;
            try {
                pm.control().checkpoint();
                if (isJpeg) {
                    int jop = op.equals("left") ? JpegLosslessTransformer.OP_ROT_270
                            : op.equals("right") ? JpegLosslessTransformer.OP_ROT_90
                            : op.equals("flipH") ? JpegLosslessTransformer.OP_FLIP_H
                            : JpegLosslessTransformer.OP_FLIP_V;
                    tmp = new File(getCacheDir(), "op_" + System.currentTimeMillis() + ".jpg");
                    try {
                        JpegLosslessTransformer.transform(workingFile, tmp, jop);
                        pm.control().checkpoint();
                        copyFile(tmp, workingFile);
                        resetOrientationTag();
                    } catch (java.io.IOException unsupported) {
                        // Progressive or unusual JPEG: keep the editor usable.
                        if (TransferCancelledException.isCancellation(unsupported)) throw unsupported;
                        applyBitmapOp(op, null);
                    }
                } else {
                    applyBitmapOp(op, null);
                }
                pm.control().checkpoint();
                readDims();
                dirty = true;
                hasPixelEdits = true;
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                    reloadPreview();
                    resetCropToFull();
                });
            } catch (Throwable e) {
                if (e instanceof OutOfMemoryError) System.gc();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> showError(Exceptions.briefMessage(e)));
                }
            } finally {
                if (tmp != null) //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void applyBitmapOp(String op, int[] crop) throws Exception {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap src = BitmapFactory.decodeFile(workingFile.getAbsolutePath(), opts);
        if (src == null) throw new Exception("Cannot decode image");
        Bitmap out = src;
        try {
            if (crop != null) {
                int x = Math.max(0, Math.min(crop[0], src.getWidth() - 1));
                int y = Math.max(0, Math.min(crop[1], src.getHeight() - 1));
                int w = Math.max(1, Math.min(crop[2], src.getWidth() - x));
                int h = Math.max(1, Math.min(crop[3], src.getHeight() - y));
                out = Bitmap.createBitmap(src, x, y, w, h);
            } else {
                Matrix matrix = new Matrix();
                switch (op) {
                    case "left" -> matrix.postRotate(-90);
                    case "right" -> matrix.postRotate(90);
                    case "flipH" -> matrix.postScale(-1, 1);
                    default -> matrix.postScale(1, -1);
                }
                out = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), matrix, true);
            }
            try (FileOutputStream fos = new FileOutputStream(workingFile)) {
                // Match the file's real format; PNG bytes inside a .jpg corrupt it.
                if (isJpeg) {
                    out.compress(Bitmap.CompressFormat.JPEG, 95, fos);
                } else {
                    out.compress(Bitmap.CompressFormat.PNG, 100, fos);
                }
            }
            preserveMetadata();
        } finally {
            if (out != src) out.recycle();
            src.recycle();
        }
    }

    /** Cache snapshot of the original's metadata: re-encodes (resize, rotate,
     *  lossy crop) copy their EXIF from here so tags survive pixel operations. */
    private File metadataSource;

    private File metadataSourceFile() {
        if (metadataSource == null) {
            metadataSource = new File(getCacheDir(), "imageedit_exif_" + System.currentTimeMillis()
                    + (isJpeg ? ".jpg" : ".png"));
            try {
                copyFile(new File(originalPath), metadataSource);
            } catch (Exception ignored) {
            }
        }
        return metadataSource;
    }

    /** Copies every EXIF tag (except orientation) from the metadata snapshot
     *  onto the re-encoded working file, so resized/rotated images keep their
     *  Date Taken, GPS, camera tags etc. */
    private void preserveMetadata() {
        preserveMetadataTo(workingFile);
    }

    private void preserveMetadataTo(File target) {
        try {
            ExifInterface src = new ExifInterface(metadataSourceFile().getAbsolutePath());
            ExifInterface dst = new ExifInterface(target.getAbsolutePath());
            String[] tags = {
                    ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL,
                    ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_MAKE,
                    ExifInterface.TAG_MODEL, ExifInterface.TAG_FLASH,
                    ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_EXPOSURE_TIME,
                    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_FOCAL_LENGTH,
                    ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_ISO_SPEED_RATINGS,
                    ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
                    ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
                    ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
                    ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
                    ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_ARTIST,
                    ExifInterface.TAG_COPYRIGHT, ExifInterface.TAG_SOFTWARE,
                    ExifInterface.TAG_X_RESOLUTION, ExifInterface.TAG_Y_RESOLUTION,
                    ExifInterface.TAG_RESOLUTION_UNIT, ExifInterface.TAG_SUBSEC_TIME
            };
            boolean any = false;
            for (String tag : tags) {
                String value = src.getAttribute(tag);
                if (value != null) {
                    dst.setAttribute(tag, value);
                    any = true;
                }
            }
            if (any) {
                dst.saveAttributes();
                if (isJpeg) JpegMetaStrip.fixJpegMarkerOrder(target);
            }
        } catch (Exception ignored) {
        }
    }

    private void resetOrientationTag() {
        resetOrientationTagOn(workingFile);
    }

    private void resetOrientationTagOn(File target) {
        try {
            ExifInterface exif = new ExifInterface(target.getAbsolutePath());
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, String.valueOf(ExifInterface.ORIENTATION_NORMAL));
            exif.saveAttributes();
            if (isJpeg) JpegMetaStrip.fixJpegMarkerOrder(target);
        } catch (Exception ignored) {
        }
    }

    private void showExifEditor() {
        String[] tags = {
                ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_ARTIST,
                ExifInterface.TAG_COPYRIGHT, ExifInterface.TAG_SOFTWARE};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad / 2, pad, 0);
        LinearLayout fields = new LinearLayout(dialogContext);
        fields.setOrientation(LinearLayout.VERTICAL);
        root.addView(KeyboardUtil.boundedScroll(dialogContext, fields));
        List<EditText> inputs = new ArrayList<>();

        TextInputLayout dateTakenField = MpFields.outlinedText(dialogContext, null, null, false);
        EditText dateTakenInput = dateTakenField.getEditText();
        TextInputLayout mtimeField = MpFields.outlinedText(dialogContext, null, null, false);
        EditText mtimeInput = mtimeField.getEditText();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);

        try {
            ExifInterface exif = new ExifInterface(workingFile.getAbsolutePath());
            for (String tag : tags) {
                TextInputLayout field = MpFields.outlinedText(dialogContext, tag, null, false);
                EditText input = field.getEditText();
                String val = exif.getAttribute(tag);
                input.setText(val == null ? "" : val);
                AppFont.applyTo(input);
                fields.addView(field);
                inputs.add(input);
            }

            // 1. Date taken
            dateTakenField.setHint(getString(R.string.date_taken));

            LinearLayout dateTakenRow = new LinearLayout(dialogContext);
            dateTakenRow.setOrientation(LinearLayout.HORIZONTAL);
            dateTakenRow.setGravity(Gravity.CENTER_VERTICAL);

            String origDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
            long parsedTaken = parseDateTime(origDate);
            if (parsedTaken > 0) {
                dateTakenInput.setText(sdf.format(new Date(parsedTaken)));
            } else {
                dateTakenInput.setText(origDate != null ? origDate : "");
            }
            AppFont.applyTo(dateTakenInput);
            dateTakenRow.addView(dateTakenField, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

            ImageView dateTakenPickerBtn = new ImageView(dialogContext);
            dateTakenPickerBtn.setImageResource(R.drawable.ic_calendar_today_24);
            dateTakenPickerBtn.setContentDescription(getString(R.string.date_taken));
            int iconPad = dp(8);
            dateTakenPickerBtn.setPadding(iconPad, iconPad, iconPad, iconPad);
            dateTakenPickerBtn.setMinimumWidth(dp(48));
            dateTakenPickerBtn.setMinimumHeight(dp(48));
            dateTakenPickerBtn.setOnClickListener(v -> showDateTimePicker(dateTakenInput, sdf));
            dateTakenRow.addView(dateTakenPickerBtn);
            fields.addView(dateTakenRow);

            // 2. Last modified time
            mtimeField.setHint(getString(R.string.sort_by_modified_time));

            LinearLayout mtimeRow = new LinearLayout(dialogContext);
            mtimeRow.setOrientation(LinearLayout.HORIZONTAL);
            mtimeRow.setGravity(Gravity.CENTER_VERTICAL);

            long curMtime = targetMtime > 0 ? targetMtime : -1L;
            if (curMtime <= 0 && originalPath != null) {
                String targetPath = getSaveTargetPath();
                if (isStagedSource() && targetPath != null) {
                    try {
                        curMtime = PrivilegeManager.Files.getMtime(this, targetPath);
                    } catch (Exception ignored) {}
                }
                if (curMtime <= 0) curMtime = new File(originalPath).lastModified();
                if (curMtime <= 0) {
                    try {
                        curMtime = PrivilegeManager.Files.getMtime(this, targetPath != null ? targetPath : originalPath);
                    } catch (Exception ignored) {}
                }
            }
            if (curMtime <= 0) {
                String dtTag = exif.getAttribute(ExifInterface.TAG_DATETIME);
                curMtime = parseDateTime(dtTag);
            }
            if (curMtime <= 0) curMtime = workingFile.lastModified();
            if (curMtime <= 0) curMtime = System.currentTimeMillis();
            mtimeInput.setText(sdf.format(new Date(curMtime)));
            AppFont.applyTo(mtimeInput);
            mtimeRow.addView(mtimeField, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

            ImageView mtimePickerBtn = new ImageView(dialogContext);
            mtimePickerBtn.setImageResource(R.drawable.ic_calendar_today_24);
            mtimePickerBtn.setContentDescription(getString(R.string.sort_by_modified_time));
            mtimePickerBtn.setPadding(iconPad, iconPad, iconPad, iconPad);
            mtimePickerBtn.setMinimumWidth(dp(48));
            mtimePickerBtn.setMinimumHeight(dp(48));
            mtimePickerBtn.setOnClickListener(v -> showDateTimePicker(mtimeInput, sdf));
            mtimeRow.addView(mtimePickerBtn);
            fields.addView(mtimeRow);

        } catch (Exception e) {
            showError(getString(R.string.img_no_exif));
            return;
        }

        AlertDialog exifDialog = DialogUtil.showHorizontal(builder
                .setTitle(getString(R.string.img_exif))
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(getString(R.string.save), (d, w) -> {
                    AppExecutors.io().execute(() -> {
                        try {
                            ExifInterface exif = new ExifInterface(workingFile.getAbsolutePath());
                            for (int i = 0; i < tags.length; i++) {
                                String text = inputs.get(i).getText() == null ? "" : inputs.get(i).getText().toString();
                                exif.setAttribute(tags[i], text);
                            }

                            // Save Date Taken
                            String takenText = dateTakenInput.getText() == null ? "" : dateTakenInput.getText().toString().trim();
                            if (!takenText.isEmpty()) {
                                long takenMillis = parseDateTime(takenText);
                                SimpleDateFormat exifSdf = new SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US);
                                String formattedTaken = takenMillis > 0 ? exifSdf.format(new Date(takenMillis)) : takenText;
                                exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, formattedTaken);
                                exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, formattedTaken);
                            } else {
                                exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, null);
                                exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, null);
                            }

                            // Save Mtime to ExifInterface and file system
                            String mtimeText = mtimeInput.getText() == null ? "" : mtimeInput.getText().toString().trim();
                            long parsedMtime = parseDateTime(mtimeText);
                            if (parsedMtime > 0) {
                                targetMtime = parsedMtime;
                                SimpleDateFormat exifSdf = new SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US);
                                exif.setAttribute(ExifInterface.TAG_DATETIME, exifSdf.format(new Date(parsedMtime)));
                            }

                            exif.saveAttributes();
                            if (isJpeg) JpegMetaStrip.fixJpegMarkerOrder(workingFile);
                            // Keep the snapshot in sync so later re-encodes
                            // (resize/rotate) carry the edited tags forward.
                            metadataSource = null;

                            if (parsedMtime > 0) {
                                workingFile.setLastModified(parsedMtime);
                                if (originalPath != null) {
                                    String targetPath = getSaveTargetPath();
                                    new File(targetPath != null ? targetPath : originalPath).setLastModified(parsedMtime);
                                    try {
                                        PrivilegeManager.Files.touchMtime(ImageEditActivity.this, targetPath != null ? targetPath : originalPath, parsedMtime);
                                    } catch (Exception ignored) {}
                                }
                            }

                            if (originalPath != null) {
                                String targetPath = getSaveTargetPath();
                                scanMediaFile(targetPath != null ? targetPath : originalPath);
                            }

                            dirty = true;
                            AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                                updateInfo();
                                showError(getString(R.string.img_exif_saved));
                            });
                        } catch (Exception e) {
                            AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> showError(Exceptions.briefMessage(e)));
                        }
                    });
                }));
        KeyboardUtil.resizeForIme(exifDialog);
        applyChrome(exifDialog);
    }

    private void showDateTimePicker(EditText targetInput, SimpleDateFormat sdf) {
        long current = parseDateTime(targetInput.getText() != null ? targetInput.getText().toString().trim() : "");
        if (current <= 0) current = System.currentTimeMillis();

        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(current);
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH);
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);

        new DatePickerDialog(this, (dp, y, m, d) ->
                new TimePickerDialog(this, (tp, h, min) -> {
                    Calendar res = Calendar.getInstance();
                    res.set(y, m, d, h, min, 0);
                    targetInput.setText(sdf.format(new Date(res.getTimeInMillis())));
                }, hour, minute, true).show(), year, month, day).show();
    }

    private static long parseDateTime(String str) {
        if (str == null || str.trim().isEmpty()) return -1;
        String[] patterns = {
                "yyyy-MM-dd HH:mm:ss",
                "yyyy:MM:dd HH:mm:ss",
                "yyyy-MM-dd HH:mm",
                "yyyy/MM/dd HH:mm:ss",
                "yyyy-MM-dd"
        };
        for (String pattern : patterns) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(pattern, Locale.US);
                sdf.setLenient(false);
                Date date = sdf.parse(str.trim());
                if (date != null) return date.getTime();
            } catch (Exception ignored) {}
        }
        try {
            long millis = Long.parseLong(str.trim());
            if (millis > 0) return millis;
        } catch (Exception ignored) {}
        return -1;
    }

    private void confirmStripMetadata() {
        if (!isJpeg) {
            showError(getString(R.string.img_only_jpeg));
            return;
        }
        AlertDialog stripDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.img_strip_meta))
                .setMessage(getString(R.string.img_strip_msg))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(getString(R.string.img_strip), (d, w) -> {
                    ProgressManager pm = new ProgressManager(this, true)
                            .setOperation(R.string.remove_metadata)
                            .setText(getString(R.string.remove_metadata))
                            .setCancellable(true)
                            .setHideable(false)
                            .show();
                    Future<?> future = AppExecutors.io().submit(() -> {
                        File tmp = null;
                        try {
                            pm.control().checkpoint();
                            tmp = File.createTempFile("strip-", ".jpg", getCacheDir());
                            copyFile(workingFile, tmp);
                            pm.control().checkpoint();
                            JpegMetaStrip.stripFile(tmp);
                            pm.control().checkpoint();
                            copyFile(tmp, workingFile);
                            readDims();
                            dirty = true;
                            AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                                reloadPreview();
                                updateInfo();
                                showError(getString(R.string.img_meta_stripped));
                            });
                        } catch (Exception e) {
                            if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> showError(Exceptions.briefMessage(e)));
                            }
                        } finally {
                            if (tmp != null) //noinspection ResultOfMethodCallIgnored
                                tmp.delete();
                            pm.onFinished();
                            pm.dismiss();
                        }
                    });
                    pm.bindFuture(future);
                }));
        applyChrome(stripDialog);
    }

    private boolean hasCrop() {
        RectF crop = cropImageRect;
        return crop != null && crop.width() > 0 && crop.height() > 0
                && (crop.width() < imgW || crop.height() < imgH || crop.left > 0 || crop.top > 0);
    }

    private void chooseCropMode(Runnable lossless, Runnable precise) {
        String mode = ServiceLocator.get().uiStore().open(PREFS_EDITOR)
                .getString(PREF_JPEG_CROP_MODE, CROP_MODE_ASK);
        if (CROP_MODE_LOSSLESS.equals(mode)) {
            lossless.run();
            return;
        }
        if (CROP_MODE_PRECISE.equals(mode)) {
            precise.run();
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad / 2, pad, 0);
        TextView message = new TextView(dialogContext);
        message.setText(R.string.img_crop_msg);
        message.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        message.setTextColor(MaterialColors.getColor(message,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(message);
        root.addView(message);
        CheckBox remember = MpFields.checkBox(dialogContext,
                getString(R.string.img_crop_remember), false, null);
        root.addView(remember);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.img_crop_quality)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.img_precise_crop, (d, w) -> {
                    if (remember.isChecked()) saveCropMode(CROP_MODE_PRECISE);
                    precise.run();
                })
                .setPositiveButton(R.string.img_lossless, (d, w) -> {
                    if (remember.isChecked()) saveCropMode(CROP_MODE_LOSSLESS);
                    lossless.run();
                }));
        applyChrome(dialog);
    }

    private void saveCropMode(String mode) {
        ServiceLocator.get().uiStore().open(PREFS_EDITOR)
                .edit().putString(PREF_JPEG_CROP_MODE, mode).apply();
    }

    private void saveAndFinish() {
        if (!dirty && !hasCrop()) {
            setResult(RESULT_CANCELED);
            finish();
            return;
        }
        if (hasCrop() && isJpeg) {
            chooseCropMode(() -> doSave(true), () -> doSave(false));
        } else {
            doSave(false);
        }
    }

    private void applyLossyCrop(File file, int x, int y, int w, int h) throws Exception {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap src = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        if (src == null) throw new Exception("Cannot decode image");
        try {
            x = Math.max(0, Math.min(x, src.getWidth() - 1));
            y = Math.max(0, Math.min(y, src.getHeight() - 1));
            w = Math.max(1, Math.min(w, src.getWidth() - x));
            h = Math.max(1, Math.min(h, src.getHeight() - y));
            Bitmap out = Bitmap.createBitmap(src, x, y, w, h);
            try {
                try (FileOutputStream fos = new FileOutputStream(file)) {
                    out.compress(Bitmap.CompressFormat.JPEG, 95, fos);
                }
            } finally {
                if (out != src) out.recycle();
            }
        } finally {
            src.recycle();
        }
    }

    private void applyPngCrop(File file, int x, int y, int w, int h) throws Exception {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap src = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        if (src == null) throw new Exception("Cannot decode image");
        try {
            x = Math.max(0, Math.min(x, src.getWidth() - 1));
            y = Math.max(0, Math.min(y, src.getHeight() - 1));
            w = Math.max(1, Math.min(w, src.getWidth() - x));
            h = Math.max(1, Math.min(h, src.getHeight() - y));
            Bitmap out = Bitmap.createBitmap(src, x, y, w, h);
            try {
                try (FileOutputStream fos = new FileOutputStream(file)) {
                    out.compress(Bitmap.CompressFormat.PNG, 100, fos);
                }
            } finally {
                if (out != src) out.recycle();
            }
        } finally {
            src.recycle();
        }
    }

    private void doSave(boolean losslessCrop) {
        boolean hasCrop = hasCrop();
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                if (hasCrop) {
                    RectF crop = cropImageRect;
                    int x = Math.round(crop.left);
                    int y = Math.round(crop.top);
                    int w = Math.round(crop.width());
                    int h = Math.round(crop.height());
                    boolean cropped = false;
                    if (isJpeg && losslessCrop) {
                        File tmp = null;
                        try {
                            tmp = File.createTempFile("crop-", ".jpg", getCacheDir());
                            JpegLosslessTransformer.crop(workingFile, tmp, x, y, w, h);
                            pm.control().checkpoint();
                            copyFile(tmp, workingFile);
                            cropped = true;
                        } catch (Throwable t) {
                            if (TransferCancelledException.isCancellation(t)) throw t;
                        } finally {
                            if (tmp != null) //noinspection ResultOfMethodCallIgnored
                                tmp.delete();
                        }
                    }
                    if (!cropped) {
                        pm.control().checkpoint();
                        if (isJpeg) {
                            applyLossyCrop(workingFile, x, y, w, h);
                            preserveMetadata();
                        } else {
                            applyBitmapOp(null, new int[]{x, y, w, h});
                        }
                    }
                    resetOrientationTag();
                }
                pm.control().checkpoint();
                if (fromShared) {
                    AppExecutors.runOnUiIfAlive(ImageEditActivity.this, this::promptSharedSaveLocation);
                    return;
                }
                File original = new File(originalPath);
                String targetPath = getSaveTargetPath();
                File target = new File(targetPath);
                long mtimeToPreserve = targetMtime > 0 ? targetMtime : logicalLastModified(original);
                if (hasCrop || hasPixelEdits) {
                    try {
                        File bak = new File(targetPath + ".bak");
                        writeToTarget(original, bak);
                        if (mtimeToPreserve > 0) {
                            bak.setLastModified(mtimeToPreserve);
                            PrivilegeManager.Files.touchMtime(this, bak.getAbsolutePath(), mtimeToPreserve);
                        }
                        scanMediaFile(bak.getAbsolutePath());
                    } catch (Exception ignored) {
                    }
                }
                pm.control().checkpoint();
                writeToTarget(workingFile, target);
                if (isStagedSource()) {
                    try {
                        copyFile(workingFile, original);
                    } catch (Exception ignored) {
                    }
                }
                if (mtimeToPreserve > 0) {
                    try {
                        target.setLastModified(mtimeToPreserve);
                        PrivilegeManager.Files.touchMtime(this, targetPath, mtimeToPreserve);
                    } catch (Exception ignored) {
                    }
                }
                scanMediaFile(targetPath);
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                    setResult(RESULT_OK);
                    finish();
                });
            } catch (Throwable e) {
                if (e instanceof OutOfMemoryError) System.gc();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> showError(Exceptions.briefMessage(e)));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void promptSaveCopy() {
        File pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.preferenceKey = "image_edit_copy_folder";
        if (pictures != null && pictures.isDirectory()) props.offset = pictures;
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.save_copy));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            File dir = new File(files[0]);
            if (hasCrop() && isJpeg) {
                chooseCropMode(() -> saveCopyToFolder(dir, true), () -> saveCopyToFolder(dir, false));
            } else {
                saveCopyToFolder(dir, false);
            }
        });
        picker.show();
    }

    private String copyBaseName() {
        String name = fromShared && sharedName != null ? sharedName : displayName();
        if (name == null || name.isEmpty()) name = "image" + (isJpeg ? ".jpg" : ".png");
        return name;
    }

    private File uniqueCopyFile(File dir, String name) throws Exception {
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
            throw new Exception(getString(R.string.failed));
        }
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        File dest = new File(dir, getString(R.string.img_copy_name, base) + ext);
        int copy = 2;
        while (dest.exists()) {
            dest = new File(dir, getString(R.string.img_copy_name_n, base, copy) + ext);
            copy++;
        }
        return dest;
    }

    private void saveCopyToFolder(File dir, boolean losslessCrop) {
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File temp = null;
            try {
                pm.control().checkpoint();
                File source = workingFile;
                if (hasCrop()) {
                    RectF crop = cropImageRect;
                    int x = Math.round(crop.left);
                    int y = Math.round(crop.top);
                    int w = Math.round(crop.width());
                    int h = Math.round(crop.height());
                    temp = File.createTempFile("copycrop-", isJpeg ? ".jpg" : ".png", getCacheDir());
                    copyFile(workingFile, temp);
                    boolean cropped = false;
                    if (isJpeg && losslessCrop) {
                        File tmp = null;
                        try {
                            tmp = File.createTempFile("copycrop2-", ".jpg", getCacheDir());
                            JpegLosslessTransformer.crop(temp, tmp, x, y, w, h);
                            pm.control().checkpoint();
                            copyFile(tmp, temp);
                            cropped = true;
                        } catch (Throwable t) {
                            if (TransferCancelledException.isCancellation(t)) throw t;
                        } finally {
                            if (tmp != null) //noinspection ResultOfMethodCallIgnored
                                tmp.delete();
                        }
                    }
                    if (!cropped) {
                        pm.control().checkpoint();
                        if (isJpeg) {
                            applyLossyCrop(temp, x, y, w, h);
                        } else {
                            applyPngCrop(temp, x, y, w, h);
                        }
                        preserveMetadataTo(temp);
                    }
                    resetOrientationTagOn(temp);
                    source = temp;
                }
                pm.control().checkpoint();
                File dest = uniqueCopyFile(dir, copyBaseName());
                copyFile(source, dest);
                pm.control().checkpoint();
                String savedPath = dest.getAbsolutePath();
                scanMediaFile(savedPath);
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                    showError(getString(R.string.logger_saved_to, savedPath));
                });
            } catch (Throwable e) {
                if (e instanceof OutOfMemoryError) System.gc();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> showError(Exceptions.briefMessage(e)));
                }
            } finally {
                if (temp != null) //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void promptSharedSaveLocation() {
        File pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.preferenceKey = "image_edit_save_folder";
        if (pictures != null && pictures.isDirectory()) props.offset = pictures;
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.save_to_folder));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) {
                setResult(RESULT_CANCELED);
                finish();
                return;
            }
            saveSharedToFolder(new File(files[0]));
        });
        picker.show();
    }

    private void saveSharedToFolder(File dir) {
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File dest = null;
            try {
                pm.control().checkpoint();
                String name = sharedName != null ? sharedName : new File(originalPath).getName();
                dest = new File(dir, name);
                int copy = 1;
                while (dest.exists()) {
                    int dot = name.lastIndexOf('.');
                    String base = dot > 0 ? name.substring(0, dot) : name;
                    String ext = dot > 0 ? name.substring(dot) : "";
                    dest = new File(dir, base + " (" + (++copy) + ")" + ext);
                }
                pm.control().checkpoint();
                copyFile(workingFile, dest);
                pm.control().checkpoint();
                final String savedPath = dest.getAbsolutePath();
                scanMediaFile(savedPath);
                AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> {
                    showError(getString(R.string.logger_saved_to, savedPath));
                    finish();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    if (dest != null && dest.exists()) //noinspection ResultOfMethodCallIgnored
                        dest.delete();
                } else {
                    AppExecutors.runOnUiIfAlive(ImageEditActivity.this, () -> showError(Exceptions.briefMessage(e)));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void scanMediaFile(String path) {
        if (path == null) return;
        try {
            MediaScannerConnection.scanFile(this, new String[]{path}, null, null);
            if (path.startsWith("/data/media/0/")) {
                String emulated = "/storage/emulated/0/" + path.substring("/data/media/0/".length());
                MediaScannerConnection.scanFile(this, new String[]{emulated}, null, null);
            } else if (path.startsWith("/data/media/")) {
                String emulated = "/storage/emulated/" + path.substring("/data/media/".length());
                MediaScannerConnection.scanFile(this, new String[]{emulated}, null, null);
            }
        } catch (Exception ignored) {}
    }

    private void confirmExit() {
        if (!dirty && !hasCrop()) {
            setResult(RESULT_CANCELED);
            finish();
            return;
        }
        AlertDialog exitDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.unsaved_changes))
                .setMessage(getString(R.string.save_before_exit))
                .setPositiveButton(getString(R.string.save), (d, w) -> saveAndFinish())
                .setNegativeButton(getString(R.string.discard), (d, w) -> {
                    setResult(RESULT_CANCELED);
                    finish();
                })
                .setNeutralButton(android.R.string.cancel, null));
        applyChrome(exitDialog);
    }

    @Override
    public void onBackPressed() {
        confirmExit();
    }

    protected void onDestroy() {
        if (shouldDiscardStateOnDestroy()) {
            try {
                if (workingFile != null) workingFile.delete();
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }

    private void copyFile(File src, File dst) throws Exception {
        try {
            PrivilegeManager.Files.copyFile(this, src.getAbsolutePath(), dst.getAbsolutePath(), PrivilegeManager.Files.needsElevated(this, src.getAbsolutePath()) || PrivilegeManager.Files.needsElevated(this, dst.getAbsolutePath()));
            return;
        } catch (Exception e) {
            // Fall back to direct stream or executeFs
            try (InputStream in = new FileInputStream(src); OutputStream os = new FileOutputStream(dst)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
                return;
            } catch (Exception directError) {
                try {
                    if (PrivilegeManager.Root.isRootAvailable(this)) {
                        PrivilegeManager.Root.copyFile(this, src.getAbsolutePath(), dst.getAbsolutePath());
                        return;
                    }
                } catch (Exception ignored) {}
                throw e;
            }
        }
    }

    private void showError(String message) {
        if (message != null) MpFeedback.show(this, message, null);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
