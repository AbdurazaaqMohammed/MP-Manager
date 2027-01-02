package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Context;
import android.content.DialogInterface;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.ElfDynamicEditor;
import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Dialog flow for editing dynamic ELF entries in place. It validates the
 * current file before opening, prepares a bounded patch, and hands that patch
 * to the SO editor patch queue through {@link PatchSink}.
 */
public final class SoDynamicEditDialogs {

    public interface PatchSink {
        boolean onPatchPrepared(ElfDynamicEditor.PreparedPatch patch);
    }

    private SoDynamicEditDialogs() {
    }

    public static void open(final SOEditorActivity activity, final File soFile,
                            final ElfStructureData.Entry row, final PatchSink sink) {
        if (activity == null || soFile == null || row == null || sink == null) return;
        AppExecutors.io().execute(() -> {
            try {
                ElfDynamicEditor.Snapshot snapshot = ElfDynamicEditor.inspect(soFile);
                ElfDynamicEditor.Entry target = resolveTarget(activity, snapshot, row);
                if (!ElfDynamicEditor.isEditableTag(target.tag)) {
                    throw new IOException(activity.getString(R.string.so_editor_dynamic_not_editable));
                }
                if (target.stringValued && (!target.resolvedString || target.slotLength <= 0)) {
                    throw new IOException(activity.getString(R.string.so_editor_dynamic_missing_string));
                }
                AppExecutors.runOnUiIfAlive(activity,
                        () -> showDialog(activity, soFile, snapshot, target, sink));
            } catch (Exception e) {
                final String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(activity, () -> MpFeedback.show(activity,
                        activity.getString(R.string.so_editor_dynamic_edit_failed, message), null));
            }
        });
    }

    private static ElfDynamicEditor.Entry resolveTarget(SOEditorActivity activity,
                                                        ElfDynamicEditor.Snapshot snapshot,
                                                        ElfStructureData.Entry row)
            throws IOException {
        if (row.category == ElfStructureData.CAT_LIBRARIES) {
            List<ElfDynamicEditor.Entry> needed = snapshot.neededEntries();
            if (row.index < 0 || row.index >= needed.size()) {
                throw new IOException(activity.getString(R.string.so_editor_dynamic_missing_entry));
            }
            ElfDynamicEditor.Entry e = needed.get(row.index);
            if (!e.resolvedString || !safe(e.stringValue).equals(safe(row.name))) {
                throw new IOException(activity.getString(R.string.so_editor_dynamic_stale));
            }
            return e;
        }
        if (row.category == 100 + ElfStructureData.EXTRA_DYNAMIC) {
            ElfDynamicEditor.Entry e = snapshot.entry(row.index);
            if (e == null) {
                throw new IOException(activity.getString(R.string.so_editor_dynamic_missing_entry));
            }
            if (!safe(e.tagName).equals(safe(row.name))) {
                throw new IOException(activity.getString(R.string.so_editor_dynamic_stale));
            }
            return e;
        }
        throw new IOException(activity.getString(R.string.so_editor_dynamic_invalid_type));
    }

    private static void showDialog(final SOEditorActivity activity, final File soFile,
                                   final ElfDynamicEditor.Snapshot snapshot,
                                   final ElfDynamicEditor.Entry entry,
                                   final PatchSink sink) {
        if (!AppExecutors.isActivityAlive(activity)) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(activity.getString(R.string.so_editor_dynamic_edit_title, entry.tagName));
        Context ctx = builder.getContext();

        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 20);
        content.setPadding(pad, dp(activity, 12), pad, dp(activity, 4));

        String label = activity.getString(entry.stringValued
                ? R.string.so_editor_dynamic_edit_string_label
                : R.string.so_editor_dynamic_edit_value_label);
        String hint = entry.stringValued
                ? activity.getString(R.string.so_editor_dynamic_edit_string_hint)
                : activity.getString(R.string.so_editor_dynamic_edit_value_hint);
        final TextInputLayout field = MpFields.outlinedText(ctx, label, hint, false);
        EditText input = field.getEditText();
        if (input != null) {
            input.setText(entry.stringValued
                    ? entry.stringValue
                    : ElfDynamicEditor.formatHexValue(entry.value));
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            input.setSelectAllOnFocus(true);
            AppFont.applyTo(input);
        }
        content.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView help = new TextView(ctx);
        help.setText(entry.stringValued
                ? activity.getString(R.string.so_editor_dynamic_edit_string_help, entry.slotLength)
                : activity.getString(R.string.so_editor_dynamic_edit_decimal_help,
                ElfDynamicEditor.formatUnsignedValue(entry.value)));
        help.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        help.setPadding(0, dp(activity, 8), 0, dp(activity, 4));
        AppFont.applyTo(help);
        content.addView(help);

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(content);
        builder.setView(scroll);
        builder.setNegativeButton(R.string.cancel, (d, w) -> d.dismiss());
        builder.setPositiveButton(R.string.so_editor_save, null);

        final var dialog = DialogUtil.showHorizontal(builder);
        DialogUtil.applyAppFont(dialog);
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            MpFields.setError(field, null);
            String text = input != null && input.getText() != null
                    ? input.getText().toString().trim() : "";
            try {
                ElfDynamicEditor.PreparedPatch patch;
                if (entry.stringValued) {
                    patch = ElfDynamicEditor.renameString(soFile, snapshot, entry.index, text);
                } else {
                    long value = ElfDynamicEditor.parseNumericValue(text);
                    patch = ElfDynamicEditor.setNumericValue(soFile, snapshot, entry.index, value);
                }
                if (sink.onPatchPrepared(patch)) dialog.dismiss();
            } catch (Exception e) {
                MpFields.setError(field, Exceptions.briefMessage(e));
            }
        });
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }
}
