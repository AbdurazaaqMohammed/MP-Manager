package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import io.github.abdurazaaqmohammed.ui.common.util.Haptics;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.radiobutton.MaterialRadioButton;

import java.io.File;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.FileIconLoader;
import io.github.abdurazaaqmohammed.ui.main.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.main.ColorWheelView;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.editor.FilePickerDialog;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import com.google.android.material.textfield.TextInputLayout;

/** Configures, previews and publishes file/folder bookmark shortcuts without decoding on the UI thread. */
public final class BookmarkShortcutDialog {
    private final MainActivity activity;
    private final File file;
    private final String label;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService images = Executors.newSingleThreadExecutor();
    private AlertDialog dialog;
    private FileIconSpec spec;
    private int foreground, background, imageGeneration;
    private Bitmap image;
    private boolean directory, tintImage, backgroundEdited;
    private boolean iconEdited, foregroundEdited, settingDefaults;
    private ImageView preview;
    private MaterialSwitch backgroundToggle;

    public BookmarkShortcutDialog(MainActivity activity, File file, String label) {
        this.activity = activity;
        this.file = SafFs.isSaf(file) ? SafFs.wrap(file) : file;
        this.label = label;
        directory = this.file.isDirectory() || (!this.file.isFile() && !SafFs.isSaf(this.file));
        spec = FileIconSpec.forPath(this.file.getPath(), directory, activity.theme);
        foreground = spec.foreground();
        background = spec.background();
    }

    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(activity.getString(resId));
    }

    public void show() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout content = column(dialogContext);
        TextInputLayout nameBox = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.name), null, false);
        EditText name = nameBox.getEditText();
        name.setSingleLine(true);
        name.setText(label == null || label.isEmpty() ? file.getName() : label);
        content.addView(nameBox);

        RadioGroup modes = new RadioGroup(dialogContext);
        MaterialRadioButton launcher = new MaterialRadioButton(dialogContext);
        launcher.setId(View.generateViewId());
        launcher.setText(R.string.shortcut_mode_launcher);
        launcher.setMinimumHeight(dp(dialogContext, 48));
        launcher.setUseMaterialThemeColors(true);
        AppFont.applyTo(launcher);
        MaterialRadioButton icon = new MaterialRadioButton(dialogContext);
        icon.setId(View.generateViewId());
        icon.setText(R.string.shortcut_mode_app_icon);
        icon.setEnabled(Build.VERSION.SDK_INT >= 25);
        icon.setMinimumHeight(dp(dialogContext, 48));
        icon.setUseMaterialThemeColors(true);
        AppFont.applyTo(icon);
        modes.addView(launcher, new RadioGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        modes.addView(icon, new RadioGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        modes.check(launcher.getId());
        content.addView(modes);
        TextView explanation = new TextView(dialogContext);
        explanation.setText(R.string.shortcut_launcher_description);
        explanation.setTextAppearance(dialogContext, com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        explanation.setTextColor(MaterialColors.getColor(explanation, com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(explanation);
        content.addView(explanation);
        modes.setOnCheckedChangeListener((group, checked) -> {
            explanation.setText(checked == launcher.getId() ? R.string.shortcut_launcher_description : R.string.shortcut_app_icon_description);
            Haptics.perform(group, Haptics.Event.SELECTION);
        });

        preview = new ImageView(dialogContext);
        preview.setContentDescription(activity.getString(R.string.file_icon));
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                dp(dialogContext, 96), dp(dialogContext, 96));
        previewParams.gravity = Gravity.CENTER_HORIZONTAL;
        previewParams.topMargin = dp(dialogContext, 12);
        content.addView(preview, previewParams);
        button(content, R.string.shortcut_choose_icon, this::chooseIcon);
        button(content, R.string.shortcut_choose_image, this::chooseImage);
        button(content, R.string.shortcut_icon_color, () -> chooseColor(foreground, color -> {
            iconEdited = true;
            foregroundEdited = true;
            foreground = color;
            tintImage = image != null;
            updatePreview();
        }));
        backgroundToggle = MpFields.switchControl(dialogContext,
                dialogContext.getString(R.string.shortcut_background_enabled), true, null);
        content.addView(backgroundToggle);
        backgroundToggle.setOnCheckedChangeListener((button, checked) -> {
            if (!settingDefaults) { backgroundEdited = true; iconEdited = true; }
            updatePreview();
        });
        button(content, R.string.shortcut_background_color, () -> chooseColor(background, color -> {
            iconEdited = true;
            background = color;
            backgroundEdited = true;
            backgroundToggle.setChecked(true);
            updatePreview();
        }));
        button(content, R.string.shortcut_reset_icon, this::resetIcon);

        View scroll = KeyboardUtil.boundedScroll(dialogContext, content, 1f);
        dialog = builder.setTitle(R.string.plugin_create_shortcut).setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.create, null).create();
        dialog.setOnDismissListener(d -> {
            ++imageGeneration;
            images.shutdownNow();
        });
        KeyboardUtil.resizeForIme(dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = name.getText().toString().trim();
            if (title.isEmpty()) { nameBox.setError(activity.getString(R.string.shortcut_name_required)); return; }
            boolean pin = modes.getCheckedRadioButtonId() == launcher.getId();
            if (pin && !ShortcutManagerCompat.isRequestPinShortcutSupported(activity)) {
                feedback(R.string.plugin_shortcut_unsupported);
                return;
            }
            try {
                Bitmap bitmap = BookmarkShortcuts.render(activity, spec, foreground, background,
                        backgroundToggle.isChecked(), image, tintImage);
                boolean created = BookmarkShortcuts.create(activity,
                        BookmarkShortcuts.info(activity, file, directory, title, bitmap), pin);
                if (!created) {
                    feedback(pin ? R.string.plugin_shortcut_unsupported : R.string.shortcut_limit_reached);
                    return;
                }
                Haptics.perform(v, Haptics.Event.ACTION);
                feedback(pin ? R.string.plugin_shortcut_done : R.string.shortcut_app_icon_added);
                dialog.dismiss();
            } catch (RuntimeException failure) {
                feedback(R.string.dns_shortcut_failed);
            }
        });
        updatePreview();
        // Bookmarks restored from preferences no longer carry root/SAF stat.
        images.execute(() -> {
            boolean resolved = directory;
            try {
                resolved = SafFs.isSaf(file) ? SafFs.statWrap(file.getPath()).isDirectory()
                        : PrivilegeManager.Files.isDirectory(activity, file.getAbsolutePath());
            } catch (Exception ignored) {}
            boolean result = resolved;
            handler.post(() -> {
                if (!dialog.isShowing()) return;
                directory = result;
                if (!iconEdited) resetIcon();
            });
        });
    }

    private void resetIcon() {
        iconEdited = false;
        foregroundEdited = false;
        ++imageGeneration;
        image = null;
        tintImage = false;
        backgroundEdited = false;
        spec = FileIconSpec.forPath(file.getPath(), directory, activity.theme);
        foreground = spec.foreground();
        background = spec.background();
        settingDefaults = true;
        backgroundToggle.setChecked(true);
        settingDefaults = false;
        backgroundEdited = false;
        updatePreview();
        if (!directory && (spec == FileIconSpec.IMAGE || spec == FileIconSpec.VIDEO)) {
            boolean video = spec == FileIconSpec.VIDEO;
            loadImage(() -> video ? FileIconLoader.loadVideoThumbnail(file.getPath())
                    : FileIconLoader.loadImageThumbnail(file.getPath()), false);
        }
    }

    private void updatePreview() {
        if (preview == null || backgroundToggle == null) return;
        preview.setImageBitmap(BookmarkShortcuts.render(activity, spec, foreground, background,
                backgroundToggle.isChecked(), image, tintImage));
    }

    private void chooseIcon() {
        List<FileIconSpec> icons = FileIconSpec.all();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        RecyclerView grid = new RecyclerView(dialogContext);
        grid.setLayoutManager(new GridLayoutManager(dialogContext, 3));
        AlertDialog picker = builder.setTitle(R.string.shortcut_choose_icon)
                .setView(grid).setNegativeButton(android.R.string.cancel, null).create();
        grid.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
                TextView item = new TextView(dialogContext);
                item.setTextAppearance(dialogContext, com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
                item.setTextColor(MaterialColors.getColor(item, com.google.android.material.R.attr.colorOnSurface));
                AppFont.applyTo(item);
                item.setGravity(Gravity.CENTER);
                item.setPadding(dp(dialogContext, 4), dp(dialogContext, 10),
                        dp(dialogContext, 4), dp(dialogContext, 10));
                item.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(dialogContext, 100)));
                return new RecyclerView.ViewHolder(item) {};
            }
            @Override public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                FileIconSpec candidate = icons.get(position);
                TextView item = (TextView) holder.itemView;
                item.setText(candidate.label());
                var drawable = candidate.drawable(dialogContext);
                drawable.setBounds(0, 0, dp(dialogContext, 40), dp(dialogContext, 40));
                item.setCompoundDrawables(null, drawable, null, null);
                item.setOnClickListener(v -> {
                    ++imageGeneration;
                    image = null;
                    tintImage = false;
                    spec = candidate;
                    if (!foregroundEdited) foreground = candidate.foreground();
                    if (!backgroundEdited) background = candidate.background();
                    iconEdited = true;
                    updatePreview();
                    Haptics.perform(v, Haptics.Event.SELECTION);
                    picker.dismiss();
                });
            }
            @Override public int getItemCount() { return icons.size(); }
        });
        picker.show();
        DialogUtil.keepButtonsHorizontal(picker);
    }

    private void chooseImage() {
        DialogUtil.showHorizontal(BaseDialog.builder(activity).setTitle(R.string.shortcut_choose_image)
                .setItems(new String[]{activity.getString(R.string.shortcut_image_file_picker),
                        activity.getString(R.string.shortcut_image_system_picker)}, (d, which) -> {
                    if (which == 0) {
                        FilePickerDialog.Properties properties = new FilePickerDialog.Properties();
                        properties.root = Environment.getExternalStorageDirectory();
                        properties.extensions = new String[]{"png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif"};
                        properties.preferenceKey = "shortcut_custom_image";
                        FilePickerDialog picker = new FilePickerDialog(activity, properties);
                        picker.setTitle(activity.getString(R.string.shortcut_choose_image));
                        picker.setDialogSelectionListener(paths -> {
                            if (paths != null && paths.length > 0) loadImage(() -> FileIconLoader.loadImageThumbnail(paths[0]), true);
                        });
                        picker.show();
                    } else {
                        activity.launchExternalFile(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), result -> {
                            if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
                            Uri uri = result.getData().getData();
                            if (uri != null && dialog.isShowing()) loadImage(() -> decodeUri(uri), true);
                        });
                    }
                }));
    }

    private Bitmap decodeUri(Uri uri) throws Exception {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = activity.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(input, null, options); }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 512) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        try (InputStream input = activity.getContentResolver().openInputStream(uri)) { return BitmapFactory.decodeStream(input, null, options); }
    }

    private interface ImageSource { Bitmap load() throws Exception; }
    private void loadImage(ImageSource source, boolean reportFailure) {
        if (images.isShutdown()) return;
        int generation = ++imageGeneration;
        if (reportFailure) iconEdited = true;
        images.execute(() -> {
            Bitmap loaded = null;
            try { loaded = source.load(); } catch (Exception | OutOfMemoryError ignored) {}
            Bitmap result = loaded;
            handler.post(() -> {
                if (generation != imageGeneration || !dialog.isShowing()) return;
                if (result == null) { if (reportFailure) feedback(R.string.shortcut_image_failed); return; }
                image = result;
                tintImage = foregroundEdited;
                if (!backgroundEdited) {
                    settingDefaults = true;
                    backgroundToggle.setChecked(false);
                    settingDefaults = false;
                }
                updatePreview();
            });
        });
    }

    private void chooseColor(int initial, IntConsumer apply) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout content = column(dialogContext);
        ColorWheelView wheel = new ColorWheelView(dialogContext);
        content.addView(wheel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(dialogContext, 240)));
        TextInputLayout hexBox = MpFields.outlinedText(dialogContext, "#RRGGBB", null, false);
        EditText hex = hexBox.getEditText();
        hex.setSingleLine(true);
        content.addView(hexBox);
        boolean[] syncing = {false};
        wheel.setListener(() -> {
            if (syncing[0]) return;
            syncing[0] = true;
            hex.setText(String.format(Locale.ROOT, "#%06X", wheel.getColor(255) & 0xffffff));
            syncing[0] = false;
        });
        hex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (syncing[0] || !s.toString().matches("#[0-9a-fA-F]{6}")) return;
                syncing[0] = true;
                wheel.setColor(Color.parseColor(s.toString()));
                syncing[0] = false;
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        wheel.setColor(initial);
        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(content);
        DialogUtil.showHorizontal(builder.setTitle(R.string.color_picker).setView(scroll)
                .setPositiveButton(R.string.apply, (d, w) -> apply.accept(wheel.getColor(255)))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private LinearLayout column(Context context) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 8));
        return column;
    }
    private void button(LinearLayout content, int text, Runnable action) {
        MaterialButton button = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.create(
                content.getContext(), text,
                io.github.abdurazaaqmohammed.ui.common.util.UiButtons.Variant.OUTLINED);
        button.setOnClickListener(v -> {
            Haptics.perform(v, Haptics.Event.ACTION);
            action.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(content.getContext(), 4);
        content.addView(button, lp);
    }
    private int dp(Context context, int size) {
        return Math.round(size * context.getResources().getDisplayMetrics().density);
    }
}
