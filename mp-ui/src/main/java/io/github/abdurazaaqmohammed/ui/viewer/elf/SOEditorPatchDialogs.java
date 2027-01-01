package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.re.api.ElfPatchQueue;
import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Patch, inspect, export and save-apply dialogs for SOEditorActivity.
 * Extracted from SOEditorActivity. W-13 pass 2.
 */
final class SOEditorPatchDialogs {

    boolean savingPatches = false;

    void showCreditsDialog(SOEditorActivity activity) {
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(activity.dp(24), activity.dp(16), activity.dp(24), activity.dp(8));
        scroll.addView(content);

        TextView createdHeader = new TextView(activity);
        createdHeader.setText("Created By");
        createdHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(createdHeader);
        createdHeader.setTextColor(primary);
        AppFont.applyTo(createdHeader);
        content.addView(createdHeader);

        TextView nameTv = new TextView(activity);
        nameTv.setText("Tawhid Islam");
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        AppFont.bold(nameTv);
        nameTv.setTextColor(onSurface);
        nameTv.setPadding(0, activity.dp(4), 0, activity.dp(2));
        AppFont.applyTo(nameTv);
        content.addView(nameTv);

        final String githubUrl = "https://github.com/mdtawhidislamtg";
        TextView githubTv = new TextView(activity);
        githubTv.setText(githubUrl);
        githubTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        githubTv.setTextColor(primary);
        githubTv.setPaintFlags(githubTv.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        githubTv.setPadding(0, activity.dp(2), 0, activity.dp(8));
        githubTv.setClickable(true);
        githubTv.setFocusable(true);
        githubTv.setOnClickListener(v -> {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(githubUrl)));
            } catch (Exception ignored) {
                MpFeedback.show(activity, githubUrl, null);
            }
        });
        AppFont.applyTo(githubTv);
        content.addView(githubTv);

        TextView createdDesc = new TextView(activity);
        createdDesc.setText("The original SO Editor feature was designed and developed entirely from scratch by Tawhid Islam.");
        createdDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        createdDesc.setTextColor(onSurfaceVariant);
        createdDesc.setPadding(0, 0, 0, activity.dp(16));
        AppFont.applyTo(createdDesc);
        content.addView(createdDesc);

        View div = new View(activity);
        div.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1);
        dlp.bottomMargin = activity.dp(16);
        div.setLayoutParams(dlp);
        content.addView(div);

        TextView contribHeader = new TextView(activity);
        contribHeader.setText("Contributions");
        contribHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(contribHeader);
        contribHeader.setTextColor(primary);
        AppFont.applyTo(contribHeader);
        content.addView(contribHeader);

        TextView contribDesc = new TextView(activity);
        contribDesc.setText("Future contributors who improve, modify, or extend activity feature may be credited in activity section. The original \"Created By\" credit above must never be removed, replaced, or overwritten.");
        contribDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        contribDesc.setTextColor(onSurfaceVariant);
        contribDesc.setPadding(0, activity.dp(4), 0, activity.dp(4));
        AppFont.applyTo(contribDesc);
        content.addView(contribDesc);

        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle("SO Editor Credits");
        b.setView(scroll);
        b.setPositiveButton(android.R.string.ok, null);
        activity.showDialog(b);
    }

    void showDataSheet(SOEditorActivity activity) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(R.string.so_editor_data);
        CharSequence[] items = {
                activity.getString(R.string.so_editor_patch_add),
                activity.getString(R.string.so_editor_data_inspect),
                activity.getString(R.string.so_editor_data_copy_summary),
                activity.getString(R.string.so_editor_data_export),
                activity.getString(R.string.so_editor_data_save),
                activity.getString(R.string.reload)
        };
        b.setItems(items, (d, which) -> {
            d.dismiss();
            switch (which) {
                case 0: showAddPatchDialog(activity); break;
                case 1: showInspectOffsetDialog(activity); break;
                case 2: copyStructureSummary(activity); break;
                case 3: exportPatchedCopy(activity); break;
                case 4: confirmApplyPatches(activity); break;
                case 5: reloadFromDisk(activity); break;
                default: break;
            }
        });
        b.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        activity.showDialog(b);
    }

    void showAddPatchDialog(SOEditorActivity activity) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(R.string.so_editor_patch_add_title);
        Context ctx = b.getContext();
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(activity.dp(20), activity.dp(12), activity.dp(20), activity.dp(4));

        final TextInputLayout offsetField = MpFields.outlinedText(ctx,
                activity.getString(R.string.so_editor_patch_offset_label),
                activity.getString(R.string.so_editor_patch_offset_hint), false);
        final TextInputLayout bytesField = MpFields.outlinedText(ctx,
                activity.getString(R.string.so_editor_patch_bytes_label),
                activity.getString(R.string.so_editor_patch_bytes_hint), false);
        final TextInputLayout labelField = MpFields.outlinedText(ctx,
                activity.getString(R.string.so_editor_patch_label_label), null, false);

        LinearLayout.LayoutParams fieldLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fieldLp.bottomMargin = activity.dp(8);
        content.addView(offsetField, fieldLp);
        content.addView(bytesField, fieldLp);
        content.addView(labelField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(content);
        b.setView(scroll);
        b.setNegativeButton(R.string.cancel, (d, w) -> d.dismiss());
        b.setPositiveButton(R.string.add, null);
        AlertDialog dialog = activity.showDialog(b);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            MpFields.setError(offsetField, null);
            MpFields.setError(bytesField, null);
            EditText offsetInput = offsetField.getEditText();
            EditText bytesInput = bytesField.getEditText();
            EditText labelInput = labelField.getEditText();
            String offsetText = offsetInput != null && offsetInput.getText() != null
                    ? offsetInput.getText().toString() : "";
            String bytesText = bytesInput != null && bytesInput.getText() != null
                    ? bytesInput.getText().toString() : "";
            String labelText = labelInput != null && labelInput.getText() != null
                    ? labelInput.getText().toString() : "";
            long offset;
            byte[] bytes;
            try {
                offset = ElfPatchQueue.parseOffset(offsetText);
            } catch (IOException e) {
                MpFields.setError(offsetField, Exceptions.briefMessage(e));
                return;
            }
            try {
                bytes = ElfPatchQueue.parseHex(bytesText);
            } catch (IOException e) {
                MpFields.setError(bytesField, Exceptions.briefMessage(e));
                return;
            }
            if (activity.soPath == null) return;
            try {
                ElfPatch patch = activity.patchQueue.add(new File(activity.soPath), offset, bytes, labelText);
                SOEditorShared.recordPatchAdd(activity.overlays.patchUndoStack, activity.overlays.patchRedoStack, patch);
                dialog.dismiss();
                activity.updateSaveButtonState();
                activity.updateOverlaySaveButton();
                if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) activity.renderStructureTab();
                MpFeedback.show(activity, activity.getString(R.string.so_editor_patch_added, patch.label),
                        activity.bottomBar);
            } catch (IOException e) {
                String msg = Exceptions.briefMessage(e);
                MpFields.setError(offsetField, msg);
                MpFeedback.show(activity, activity.getString(R.string.so_editor_patch_add_failed, msg),
                        activity.bottomBar);
            }
        });
    }

    void showInspectOffsetDialog(SOEditorActivity activity) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(R.string.so_editor_data_inspect_title);
        Context ctx = b.getContext();
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(activity.dp(20), activity.dp(12), activity.dp(20), activity.dp(4));
        final TextInputLayout offsetField = MpFields.outlinedText(ctx,
                activity.getString(R.string.so_editor_patch_offset_label),
                activity.getString(R.string.so_editor_patch_offset_hint), false);
        content.addView(offsetField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(content);
        b.setView(scroll);
        b.setNegativeButton(R.string.cancel, (d, w) -> d.dismiss());
        b.setPositiveButton(R.string.so_editor_data_inspect_ok, null);
        AlertDialog dialog = activity.showDialog(b);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            MpFields.setError(offsetField, null);
            EditText input = offsetField.getEditText();
            String text = input != null && input.getText() != null
                    ? input.getText().toString() : "";
            long offset;
            try {
                offset = ElfPatchQueue.parseOffset(text);
            } catch (IOException e) {
                MpFields.setError(offsetField, Exceptions.briefMessage(e));
                return;
            }
            if (activity.soPath == null) return;
            final File source = new File(activity.soPath);
            AppExecutors.io().execute(() -> {
                byte[] bytes = null;
                String error = null;
                try (RandomAccessFile raf = new RandomAccessFile(source, "r")) {
                    if (offset < 0 || offset >= raf.length()) {
                        error = activity.getString(R.string.so_editor_data_inspect_invalid);
                    } else {
                        int len = (int) Math.min(128L, raf.length() - offset);
                        bytes = new byte[len];
                        raf.seek(offset);
                        raf.readFully(bytes);
                    }
                } catch (Exception ex) {
                    error = Exceptions.briefMessage(ex);
                }
                final byte[] data = bytes;
                final String err = error;
                final long startOffset = offset;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (err != null) {
                        MpFeedback.show(activity,
                                activity.getString(R.string.so_editor_data_inspect_failed, err), activity.bottomBar);
                    } else {
                        dialog.dismiss();
                        showHexDumpDialog(activity, startOffset, data);
                    }
                });
            });
        });
    }

    void showHexDumpDialog(SOEditorActivity activity, long offset, byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < data.length; i += 16) {
            sb.append(String.format(Locale.US, "%08X  ", offset + i));
            for (int j = 0; j < 16; j++) {
                if (i + j < data.length) {
                    sb.append(String.format(Locale.US, "%02X ", data[i + j] & 0xFF));
                } else {
                    sb.append("   ");
                }
            }
            sb.append(' ');
            for (int j = 0; j < 16 && i + j < data.length; j++) {
                int c = data[i + j] & 0xFF;
                sb.append(c >= 0x20 && c < 0x7F ? (char) c : '.');
            }
            sb.append('\n');
        }
        final String dump = sb.toString();
        final String offsetHex = String.format(Locale.US, "0x%X", offset);
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(activity.getString(R.string.so_editor_hex_dump_title, offsetHex));
        Context ctx = b.getContext();
        TextView view = new TextView(ctx);
        view.setText(dump);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        // Data text keeps the monospace family by design (UI standard section 9).
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT));
        view.setTextIsSelectable(true);
        view.setPadding(activity.dp(16), activity.dp(12), activity.dp(16), activity.dp(12));
        ScrollView vertical = new ScrollView(ctx);
        android.widget.HorizontalScrollView horizontal = new android.widget.HorizontalScrollView(ctx);
        horizontal.addView(view);
        vertical.addView(horizontal);
        b.setView(vertical);
        b.setNeutralButton(R.string.so_editor_hex_dump_copy, (d, w) ->
                copyText(activity, activity.getString(R.string.so_editor_hex_dump_title, offsetHex), dump,
                        R.string.so_editor_hex_dump_copied));
        b.setPositiveButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        activity.showDialog(b);
    }

    void copyText(SOEditorActivity activity, String label, String text, int feedbackRes) {
        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText(label, text));
        MpFeedback.show(activity, activity.getString(feedbackRes), activity.bottomBar);
    }

    void copyStructureSummary(SOEditorActivity activity) {
        if (activity.structureTab.structureHeader == null) {
            MpFeedback.show(activity, activity.getString(R.string.so_editor_metadata_not_ready), activity.bottomBar);
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(activity.getString(R.string.so_editor_title)).append(": ").append(activity.fileName).append('\n');
        sb.append(activity.getString(R.string.so_editor_summary_path, activity.soPath == null ? "" : activity.soPath)).append('\n');
        sb.append(activity.getString(R.string.so_editor_summary_meta, activity.structureTab.structureHeader.metaStrip())).append('\n');
        sb.append(activity.getString(R.string.so_editor_summary_size, activity.structureTab.structureHeader.fileSize)).append('\n');
        if (activity.structureTab.structureHeader.sha256 != null && !activity.structureTab.structureHeader.sha256.isEmpty()) {
            sb.append(activity.getString(R.string.so_editor_summary_sha, activity.structureTab.structureHeader.sha256)).append('\n');
        }
        for (int cat = 0; cat < ElfStructureData.CAT_COUNT; cat++) {
            sb.append(activity.getString(R.string.so_editor_summary_line,
                    activity.getString(SOEditorStructureExtras.categoryTitleRes(cat)), activity.structureTab.structureHeader.countFor(cat))).append('\n');
        }
        SOEditorStructureTab.ExtraLoadResult sec = activity.structureTab.extraResults[ElfStructureData.EXTRA_SECURITY];
        if (sec != null && sec.security != null) {
            sb.append(activity.getString(R.string.so_editor_summary_security, sec.security.summary())).append('\n');
        }
        SOEditorStructureTab.ExtraLoadResult flutter = activity.structureTab.extraResults[ElfStructureData.EXTRA_FLUTTER];
        if (flutter != null && flutter.snapshot != null) {
            sb.append(activity.getString(R.string.so_editor_summary_flutter, flutter.snapshot.summary())).append('\n');
        }
        copyText(activity, activity.getString(R.string.so_editor_copy_summary_title), sb.toString(), R.string.copied);
    }

    void exportPatchedCopy(SOEditorActivity activity) {
        if (savingPatches) return;
        if (!activity.patchQueue.hasEnabledPatches()) {
            MpFeedback.show(activity, activity.getString(R.string.so_editor_patch_none), activity.bottomBar);
            return;
        }
        if (activity.soPath == null) return;
        final File source = new File(activity.soPath);
        final List<ElfPatch> patches = new ArrayList<>(activity.patchQueue.enabled());
        final Context appContext = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            try {
                File base = appContext.getExternalFilesDir(null);
                if (base == null) base = appContext.getCacheDir();
                File outDir = new File(base, "so-editor-exports");
                if (!outDir.isDirectory() && !outDir.mkdirs()) {
                    throw new IOException("Export directory is not available");
                }
                File temp = ReGatewayHolder.gateway().elfSaveService()
                        .buildPatchedCopy(source, patches, outDir);
                File dest = new File(outDir, source.getName() + ".patched");
                if (dest.exists() && !dest.delete()) {
                    //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                    throw new IOException("Cannot replace " + dest.getName());
                }
                if (!temp.renameTo(dest)) {
                    //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                    throw new IOException("Cannot create " + dest.getName());
                }
                final String path = dest.getAbsolutePath();
                AppExecutors.runOnUiIfAlive(activity, () ->
                        MpFeedback.show(activity, activity.getString(R.string.so_editor_exported, path), activity.bottomBar));
            } catch (Exception e) {
                final String msg = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(activity, () ->
                        MpFeedback.show(activity, activity.getString(R.string.so_editor_export_failed, msg), activity.bottomBar));
            }
        });
    }

    void confirmApplyPatches(SOEditorActivity activity) {
        SOEditorShared.confirmApplyPatches(activity, savingPatches, activity.patchQueue, activity.soPath, activity.bottomBar,
                () -> applyPatches(activity), activity::showDialog);
    }

    void applyPatches(SOEditorActivity activity) {
        if (savingPatches || activity.soPath == null) return;
        savingPatches = true;
        activity.updateSaveButtonState();
        final File target = new File(activity.soPath);
        final String rootOriginal = activity.originalPath;
        final List<ElfPatch> patches = new ArrayList<>(activity.patchQueue.enabled());
        MpFeedback.show(activity, activity.getString(R.string.saving), activity.bottomBar);
        SOEditorShared.savePatchesAsync(activity, target, rootOriginal, patches, null, null,
                outcome -> {
                    savingPatches = false;
                    if (outcome.error() != null) {
                        activity.updateSaveButtonState();
                        MpFeedback.show(activity,
                                activity.getString(R.string.so_editor_save_failed, outcome.error()), activity.bottomBar);
                    } else {
                        activity.patchQueue.clear();
                        activity.structureTab.extraExpanded[ElfStructureData.EXTRA_PATCH] = false;
                        activity.updateSaveButtonState();
                        if (outcome.localSaved()) {
                            Intent resultData = new Intent().setData(android.net.Uri.fromFile(target));
                            if (activity.originalPath != null) resultData.putExtra(SOEditorActivity.EXTRA_ORIGINAL_PATH, activity.originalPath);
                            if (activity.zipFilePath != null) resultData.putExtra(SOEditorActivity.EXTRA_ZIP_PATH, activity.zipFilePath);
                            if (activity.zipEntryPath != null) resultData.putExtra(SOEditorActivity.EXTRA_ZIP_ENTRY, activity.zipEntryPath);
                            activity.pendingEditResult = resultData;
                            activity.setEditorResult(757, resultData);
                        }
                        MpFeedback.show(activity, activity.getString(R.string.so_editor_saved_with_backup,
                                outcome.backupPath() == null ? "-" : outcome.backupPath()), activity.bottomBar);
                        activity.reloadFromDiskInternal(false);
                    }
                });
    }

    void reloadFromDisk(SOEditorActivity activity) {
        MpFeedback.show(activity, activity.getString(R.string.so_editor_reloaded), activity.bottomBar);
        activity.reloadFromDiskInternal(true);
    }

    void showPatchActions(SOEditorActivity activity, ElfPatch patch) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(patch.label);
        CharSequence[] items = {
                activity.getString(patch.enabled
                        ? R.string.so_editor_patch_toggle_disable
                        : R.string.so_editor_patch_toggle_enable),
                activity.getString(R.string.so_editor_patch_view_diff),
                activity.getString(R.string.so_editor_patch_remove)
        };
        b.setItems(items, (d, which) -> {
            d.dismiss();
            if (which == 0) {
                activity.patchQueue.setEnabled(patch.id, !patch.enabled);
                activity.updateSaveButtonState();
                activity.renderStructureTab();
            } else if (which == 1) {
                showPatchDiff(activity, patch);
            } else {
                activity.patchQueue.remove(patch.id);
                activity.updateSaveButtonState();
                activity.renderStructureTab();
                MpFeedback.show(activity, activity.getString(R.string.so_editor_patch_removed), activity.bottomBar);
            }
        });
        b.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        activity.showDialog(b);
    }

    void showPatchDiff(SOEditorActivity activity, ElfPatch patch) {
        ElfStructureData.Entry e = new ElfStructureData.Entry();
        e.category = 100 + ElfStructureData.EXTRA_PATCH;
        e.name = activity.getString(R.string.so_editor_patch_diff_name,
                String.format(Locale.US, "0x%X", patch.offset));
        e.subtitle = patch.label;
        e.detail(activity.getString(R.string.so_editor_field_label), patch.label);
        e.detail(activity.getString(R.string.so_editor_field_file_offset),
                "0x" + Long.toHexString(patch.offset));
        e.detail(activity.getString(R.string.so_editor_field_size),
                patch.replacement.length + " B");
        e.detail(activity.getString(R.string.so_editor_field_state), activity.getString(patch.enabled
                ? R.string.so_editor_patch_state_enabled
                : R.string.so_editor_patch_state_disabled));
        e.detail(activity.getString(R.string.so_editor_field_original_bytes),
                ElfPatchQueue.toHex(patch.original));
        e.detail(activity.getString(R.string.so_editor_field_replacement_bytes),
                ElfPatchQueue.toHex(patch.replacement));
        activity.showEntryDetail(e);
    }
}
