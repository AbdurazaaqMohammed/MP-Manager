package io.github.abdurazaaqmohammed.feature.files;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.archive.SplitArchiveUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Interactive dialogs for splitting archives/files into parts and merging parts back together.
 */
public final class SplitDialog {

    private static final long[] PRESET_BYTES = {
            10L * 1024 * 1024,        // 10 MB
            25L * 1024 * 1024,        // 25 MB
            50L * 1024 * 1024,        // 50 MB
            100L * 1024 * 1024,      // 100 MB
            250L * 1024 * 1024,      // 250 MB
            500L * 1024 * 1024,      // 500 MB
            1024L * 1024 * 1024,     // 1 GB
            2048L * 1024 * 1024,     // 2 GB
            -1L                      // Custom
    };

    private static final String[] PRESET_LABELS = {
            "10 MB (Discord / Chat)",
            "25 MB (Email)",
            "50 MB",
            "100 MB",
            "250 MB",
            "500 MB",
            "1 GB",
            "2 GB (FAT32 limit)",
            "Custom size…"
    };

    private SplitDialog() {
    }

    // Feedback anchored at the host's bottom bar when it has one (the
    // MainActivity entry points do); other hosts fall back inside MpFeedback.
    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    interface SplitConfirmedListener {
        void onConfirmed(long partSizeBytes, String namingStyle, boolean deleteOriginal);
    }

    interface MergeConfirmedListener {
        void onConfirmed(List<File> parts, File outputFile, boolean deleteParts);
    }

    public static void showSplit(MainActivity context, File target) {
        if (target == null) return;
        if (target.isDirectory()) {
            showSplitFolder(context, target);
            return;
        }
        if (!target.isFile()) return;
        long totalLength = target.length();
        if (totalLength <= 1024) {
            feedback(context, context.getString(R.string.split_too_small));
            return;
        }

        showSplit(context, target.getName(), totalLength, (partSizeBytes, namingStyle, del) -> {
            ProgressManager pm = new ProgressManager(context, false).setControllable(true).show();
            pm.setText(context.getString(R.string.split_in_progress, target.getName()));
            pm.setBytes(0, totalLength);

            java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
                try {
                    List<File> result = SplitArchiveUtil.splitFile(target, target.getParentFile(), partSizeBytes, namingStyle, pm.listener());
                    if (del && target.exists()) {
                        target.delete();
                    }
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        feedback(context, context.getString(R.string.split_success, result.size()));
                        context.reloadCurrentFolder();
                    });
                } catch (Exception e) {
                    if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(context, () ->
                                feedback(context, context.getString(R.string.split_failed, e.getMessage())));
                    } else {
                        AppExecutors.runOnUiIfAlive(context, () ->
                                feedback(context, context.getString(R.string.cancelled)));
                    }
                } finally {
                    pm.onFinished();
                    pm.dismiss();
                }
            });
            pm.bindFuture(future);
        });
    }

    private static long folderByteSize(File root, ProgressManager pm) {
        long total = 0L;
        if (root == null) return 0L;
        java.util.ArrayDeque<File> stack = new java.util.ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            pm.control().checkpoint();
            File cur = stack.pop();
            if (cur.isFile()) {
                total += cur.length();
            } else if (cur.isDirectory()) {
                File[] children = cur.listFiles();
                if (children != null) {
                    for (File child : children) stack.push(child);
                }
            }
        }
        return total;
    }

    private static void showSplitFolder(MainActivity context, File folder) {
        File parentDir = folder.getParentFile();
        if (parentDir == null) return;
        ProgressManager pm = new ProgressManager(context, false).setControllable(true).show();
        pm.setText(context.getString(R.string.split_compressing_folder, folder.getName()));

        File tempDir = new File(context.getCacheDir(), "split_folder_" + System.nanoTime());
        File cacheZip = new File(tempDir, folder.getName() + ".zip");

        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                long folderBytes = folderByteSize(folder, pm);
                pm.setBytes(0, Math.max(1L, folderBytes));
                SplitArchiveUtil.zipDirectory(folder, cacheZip, pm.listener());
                long zipLen = cacheZip.length();
                if (zipLen <= 1024) {
                    FileUtils.deleteTree(tempDir, null);
                    AppExecutors.runOnUiIfAlive(context, () ->
                            feedback(context, context.getString(R.string.split_folder_empty)));
                    return;
                }
                Runnable showOnUi = () -> {
                    if (context.isFinishing() || context.isDestroyed()) {
                        AppExecutors.io().execute(() -> FileUtils.deleteTree(tempDir, null));
                        return;
                    }
                    final boolean[] confirmed = {false};
                    AlertDialog dlg = showSplit(context, cacheZip.getName(), zipLen, (partSizeBytes, namingStyle, del) -> {
                        confirmed[0] = true;
                        ProgressManager splitPm = new ProgressManager(context, false).setControllable(true).show();
                        splitPm.setText(context.getString(R.string.split_in_progress, cacheZip.getName()));
                        splitPm.setBytes(0, zipLen);

                        java.util.concurrent.Future<?> splitFuture = AppExecutors.io().submit(() -> {
                            try {
                                List<File> result = SplitArchiveUtil.splitFile(cacheZip, parentDir, partSizeBytes, namingStyle, splitPm.listener());
                                if (del && folder.exists()) {
                                    FileUtils.deleteTree(folder, null);
                                }
                                AppExecutors.runOnUiIfAlive(context, () -> {
                                    feedback(context, context.getString(R.string.split_success, result.size()));
                                    context.reloadCurrentFolder();
                                });
                            } catch (Exception e) {
                                if (!TransferCancelledException.isCancellation(e) && !splitPm.isCancelling()) {
                                    AppExecutors.runOnUiIfAlive(context, () ->
                                            feedback(context, context.getString(R.string.split_failed, e.getMessage())));
                                } else {
                                    AppExecutors.runOnUiIfAlive(context, () ->
                                            feedback(context, context.getString(R.string.cancelled)));
                                }
                            } finally {
                                FileUtils.deleteTree(tempDir, null);
                                splitPm.onFinished();
                                splitPm.dismiss();
                            }
                        });
                        splitPm.bindFuture(splitFuture);
                    });
                    if (dlg != null) {
                        dlg.setOnDismissListener(d -> {
                            if (!confirmed[0]) {
                                AppExecutors.io().execute(() -> FileUtils.deleteTree(tempDir, null));
                            }
                        });
                    } else {
                        AppExecutors.io().execute(() -> FileUtils.deleteTree(tempDir, null));
                    }
                };
                if (context.isFinishing() || context.isDestroyed() || !context.handler.post(showOnUi)) {
                    FileUtils.deleteTree(tempDir, null);
                }
            } catch (Exception e) {
                FileUtils.deleteTree(tempDir, null);
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () ->
                            feedback(context, context.getString(R.string.split_failed, e.getMessage())));
                } else {
                    AppExecutors.runOnUiIfAlive(context, () ->
                            feedback(context, context.getString(R.string.cancelled)));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    /** Builds the same form from file metadata; the caller owns the confirmed operation. */
    static AlertDialog showSplit(Activity activity, String fileName, long totalLength,
                                 SplitConfirmedListener onConfirmed) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context context = builder.getContext();
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(context, 16);
        root.setPadding(pad, pad, pad, pad);

        // Header info
        TextView fileInfo = new TextView(context);
        fileInfo.setText(fileName + " (" + FileSize.getHumanReadableFileSize(totalLength) + ")");
        fileInfo.setTextSize(15f);
        fileInfo.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(fileInfo);
        root.addView(fileInfo);

        // Split Mode RadioGroup
        RadioGroup modeGroup = new RadioGroup(context);
        modeGroup.setOrientation(LinearLayout.VERTICAL);
        modeGroup.setPadding(0, Extensions.dp2px(context, 8), 0, Extensions.dp2px(context, 8));

        MaterialRadioButton rbBySize = new MaterialRadioButton(context);
        rbBySize.setId(View.generateViewId());
        rbBySize.setText(R.string.split_by_size);
        AppFont.applyTo(rbBySize);
        modeGroup.addView(rbBySize);

        MaterialRadioButton rbByCount = new MaterialRadioButton(context);
        rbByCount.setId(View.generateViewId());
        rbByCount.setText(R.string.split_by_count);
        AppFont.applyTo(rbByCount);
        modeGroup.addView(rbByCount);
        modeGroup.check(rbBySize.getId());
        root.addView(modeGroup);

        // Container for Size mode
        LinearLayout sizeContainer = new LinearLayout(context);
        sizeContainer.setOrientation(LinearLayout.VERTICAL);

        // Selection indices retain the existing preset/unit/naming mappings.
        final int[] selectedPreset = {findDefaultPreset(totalLength)};
        final int[] selectedUnit = {0};
        final int[] selectedNaming = {0};
        String[] units = {"MB", "GB", "KB"};
        TextInputLayout presetField = MpFields.exposedSelect(context,
                context.getString(R.string.split_by_size), PRESET_LABELS, selectedPreset[0], null);
        sizeContainer.addView(presetField);

        LinearLayout customSizeRow = new LinearLayout(context);
        customSizeRow.setOrientation(LinearLayout.HORIZONTAL);
        customSizeRow.setVisibility(View.GONE);
        customSizeRow.setPadding(0, Extensions.dp2px(context, 4), 0, 0);

        TextInputLayout customSizeField = MpFields.outlinedText(context,
                context.getString(R.string.size), "100", false);
        EditText customSizeInput = customSizeField.getEditText();
        customSizeInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        AppFont.applyTo(customSizeInput);
        customSizeRow.addView(customSizeField, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextInputLayout unitField = MpFields.exposedSelect(context, null, units, selectedUnit[0], null);
        // The selected unit names this compact control; no new unit-label string is needed.
        unitField.setHintEnabled(false);
        LinearLayout.LayoutParams unitParams = new LinearLayout.LayoutParams(
                Extensions.dp2px(context, 104), ViewGroup.LayoutParams.WRAP_CONTENT);
        unitParams.setMarginStart(Extensions.dp2px(context, 8));
        customSizeRow.setGravity(android.view.Gravity.BOTTOM);
        customSizeRow.addView(unitField, unitParams);
        sizeContainer.addView(customSizeRow);
        root.addView(sizeContainer);

        // Container for Count mode
        LinearLayout countContainer = new LinearLayout(context);
        countContainer.setOrientation(LinearLayout.VERTICAL);
        countContainer.setVisibility(View.GONE);

        TextInputLayout countField = MpFields.outlinedText(context,
                context.getString(R.string.split_by_count), "2", false);
        EditText countInput = countField.getEditText();
        countInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        AppFont.applyTo(countInput);
        countInput.setText("2");
        countContainer.addView(countField);
        root.addView(countContainer);

        // Naming format
        String origName = fileName;
        int dot = origName.lastIndexOf('.');
        String baseName = dot != -1 ? origName.substring(0, dot) : origName;
        String ext = dot != -1 ? origName.substring(dot) : "";

        String[] namingOptions = {
                context.getString(R.string.split_naming_standard) + " (" + origName + ".001…)",
                context.getString(R.string.split_naming_part) + " (" + baseName + ".part1" + ext + "…)"
        };
        TextInputLayout namingField = MpFields.exposedSelect(context,
                context.getString(R.string.split_naming), namingOptions, selectedNaming[0], null);
        LinearLayout.LayoutParams namingParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        namingParams.topMargin = Extensions.dp2px(context, 8);
        root.addView(namingField, namingParams);

        // Live preview
        TextView previewText = new TextView(context);
        previewText.setPadding(0, Extensions.dp2px(context, 12), 0, Extensions.dp2px(context, 8));
        previewText.setTextSize(13f);
        AppFont.applyTo(previewText);
        root.addView(previewText);

        // Delete original CheckBox
        MaterialCheckBox deleteOriginal = MpFields.checkBox(context,
                context.getString(R.string.delete_original_after_split), false, null);
        root.addView(deleteOriginal);

        // Calculate and update preview
        final long[] chosenPartSize = new long[]{PRESET_BYTES[selectedPreset[0]]};

        Runnable updatePreview = () -> {
            boolean bySize = rbBySize.isChecked();
            long partBytes;
            if (bySize) {
                int pos = selectedPreset[0];
                if (pos >= 0 && pos < PRESET_BYTES.length - 1) {
                    partBytes = PRESET_BYTES[pos];
                } else {
                    // Custom
                    String s = customSizeInput.getText().toString().trim();
                    try {
                        double val = Double.parseDouble(s);
                        String unit = units[selectedUnit[0]];
                        long mult = "GB".equals(unit) ? 1024L * 1024 * 1024 : ("KB".equals(unit) ? 1024L : 1024L * 1024);
                        partBytes = (long) (val * mult);
                    } catch (Exception e) {
                        partBytes = 100L * 1024 * 1024;
                    }
                }
            } else {
                String cStr = countInput.getText().toString().trim();
                int cnt = 2;
                try {
                    cnt = Math.max(2, Integer.parseInt(cStr));
                } catch (Exception ignored) {}
                partBytes = (long) Math.ceil((double) totalLength / cnt);
            }

            if (partBytes < 1024) partBytes = 1024;
            chosenPartSize[0] = partBytes;

            int parts = (int) Math.ceil((double) totalLength / partBytes);
            String partSizeStr = FileSize.getHumanReadableFileSize(partBytes);
            String preview = context.getString(R.string.split_result_preview, parts, partSizeStr);

            boolean partStyle = selectedNaming[0] == 1;
            String example1 = partStyle ? (baseName + ".part1" + ext) : (origName + ".001");
            String exampleLast = partStyle ? (baseName + ".part" + parts + ext) : (origName + "." + String.format(Locale.ROOT, "%03d", parts));
            preview += "\n" + example1 + " → " + exampleLast;

            previewText.setText(preview);
        };

        ((MaterialAutoCompleteTextView) presetField.getEditText()).setOnItemClickListener((parent, view, position, id) -> {
            selectedPreset[0] = position;
            customSizeRow.setVisibility(position == PRESET_BYTES.length - 1 ? View.VISIBLE : View.GONE);
            updatePreview.run();
        });

        ((MaterialAutoCompleteTextView) unitField.getEditText()).setOnItemClickListener((parent, view, position, id) -> {
            selectedUnit[0] = position;
            updatePreview.run();
        });

        ((MaterialAutoCompleteTextView) namingField.getEditText()).setOnItemClickListener((parent, view, position, id) -> {
            selectedNaming[0] = position;
            updatePreview.run();
        });

        customSizeInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { updatePreview.run(); }
        });

        countInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { updatePreview.run(); }
        });

        modeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            boolean bySize = rbBySize.isChecked();
            sizeContainer.setVisibility(bySize ? View.VISIBLE : View.GONE);
            countContainer.setVisibility(bySize ? View.GONE : View.VISIBLE);
            updatePreview.run();
        });

        updatePreview.run();

        View scroll = KeyboardUtil.boundedScroll(context, root);

        AlertDialog splitDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.split_dialog_title)
                .setIcon(R.drawable.call_split_24px)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.split_file, (dialogInterface, which) -> {
                    long partSizeBytes = chosenPartSize[0];
                    boolean isPartStyle = selectedNaming[0] == 1;
                    String namingStyle = isPartStyle ? "part_ext" : "ext_numbered";
                    boolean del = deleteOriginal.isChecked();

                    onConfirmed.onConfirmed(partSizeBytes, namingStyle, del);
                }));
        KeyboardUtil.resizeForIme(splitDialog);
        return splitDialog;
    }

    public static void showMerge(MainActivity context, List<File> selectedParts) {
        if (selectedParts == null || selectedParts.size() < 2) {
            DialogUtil.showHorizontal(BaseDialog.builder(context)
                    .setTitle(R.string.merge_split_files)
                    .setMessage(R.string.split_missing_parts)
                    .setPositiveButton(android.R.string.ok, null));
            return;
        }

        List<File> parts = SplitArchiveUtil.sortParts(selectedParts);
        long[] partLengths = new long[parts.size()];
        for (int i = 0; i < parts.size(); i++) partLengths[i] = parts.get(i).length();

        String suggestedOutput = SplitArchiveUtil.getMergedFileName(parts.get(0));

        showMerge(context, parts, partLengths, suggestedOutput, (toMerge, outFile, del) -> {
            ProgressManager pm = new ProgressManager(context, false).setControllable(true).show();
            pm.setText(context.getString(R.string.merge_in_progress));
            long mergeTotal = 0L;
            for (File p : toMerge) mergeTotal += p.length();
            pm.setBytes(0, Math.max(1L, mergeTotal));

            java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
                try {
                    SplitArchiveUtil.mergeParts(toMerge, outFile, pm.listener());
                    if (del) {
                        for (File p : toMerge) {
                            if (p.exists() && !p.equals(outFile)) p.delete();
                        }
                    }
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        feedback(context, context.getString(R.string.merge_success, outFile.getName()));
                        context.reloadCurrentFolder();
                    });
                } catch (Exception e) {
                    if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(context, () ->
                                feedback(context, context.getString(R.string.merge_failed, e.getMessage())));
                    } else {
                        AppExecutors.runOnUiIfAlive(context, () ->
                                feedback(context, context.getString(R.string.cancelled)));
                    }
                } finally {
                    pm.onFinished();
                    pm.dismiss();
                }
            });
            pm.bindFuture(future);
        });
    }

    /** Builds the form from ordered parts and their lengths; the caller owns the operation. */
    static AlertDialog showMerge(Activity activity, List<File> parts, long[] partLengths,
                                 String suggestedOutput, MergeConfirmedListener onConfirmed) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context context = builder.getContext();
        long totalSize = 0;
        for (long length : partLengths) totalSize += length;

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(context, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView partsInfo = new TextView(context);
        partsInfo.setText(context.getString(R.string.merge_split_files) + ": " + parts.size() + " (" + FileSize.getHumanReadableFileSize(totalSize) + ")");
        partsInfo.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(partsInfo);
        root.addView(partsInfo);

        // List of checkboxes for each detected split part (all checked by default)
        LinearLayout partsListLayout = new LinearLayout(context);
        partsListLayout.setOrientation(LinearLayout.VERTICAL);
        partsListLayout.setPadding(0, Extensions.dp2px(context, 8), 0, Extensions.dp2px(context, 8));

        List<MaterialCheckBox> partCheckBoxes = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            MaterialCheckBox cb = MpFields.checkBox(context, parts.get(i).getName()
                    + " (" + FileSize.getHumanReadableFileSize(partLengths[i]) + ")", true, null);
            partCheckBoxes.add(cb);
            partsListLayout.addView(cb);
        }
        root.addView(partsListLayout);

        TextInputLayout outputNameField = MpFields.outlinedText(context,
                context.getString(R.string.output_filename), null, false);
        EditText outputNameInput = outputNameField.getEditText();
        outputNameInput.setText(suggestedOutput);
        root.addView(outputNameField);

        MaterialCheckBox deleteParts = MpFields.checkBox(context,
                context.getString(R.string.delete_parts_after_merge), false, null);
        root.addView(deleteParts);

        View scroll = KeyboardUtil.boundedScroll(context, root);

        Drawable mergeIcon = AppCompatResources.getDrawable(context, R.drawable.baseline_compress_24);
        if (mergeIcon != null) {
            mergeIcon = mergeIcon.mutate();
            mergeIcon.setTint(ThemeRegistry.onSurfaceColor(context,
                    ThemeRegistry.elevatedSurfaceColor(context)));
        }

        AlertDialog mergeDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.merge_split_files)
                .setIcon(mergeIcon)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.merge_split_files, (dialogInterface, which) -> {
                    List<File> toMerge = new ArrayList<>();
                    for (int i = 0; i < parts.size(); i++) {
                        if (partCheckBoxes.get(i).isChecked()) {
                            toMerge.add(parts.get(i));
                        }
                    }
                    if (toMerge.isEmpty()) {
                        feedback(activity, activity.getString(R.string.split_no_parts_selected));
                        return;
                    }

                    String outName = outputNameInput.getText().toString().trim();
                    if (outName.isEmpty()) outName = suggestedOutput;
                    File outFile = new File(parts.get(0).getParentFile(), outName);
                    boolean del = deleteParts.isChecked();

                    onConfirmed.onConfirmed(toMerge, outFile, del);
                }));
        KeyboardUtil.resizeForIme(mergeDialog);
        return mergeDialog;
    }

    private static int findDefaultPreset(long fileLen) {
        if (fileLen <= 50L * 1024 * 1024) return 0; // 10MB
        if (fileLen <= 200L * 1024 * 1024) return 1; // 25MB
        if (fileLen <= 500L * 1024 * 1024) return 2; // 50MB
        if (fileLen <= 2000L * 1024 * 1024) return 3; // 100MB
        return 4; // 250MB
    }
}
