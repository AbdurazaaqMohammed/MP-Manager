package io.github.abdu.ui.database;

import android.content.Context;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import com.google.android.material.textfield.TextInputEditText;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.feature.sqlite.SqliteEditor;
import io.github.abdu.feature.sqlite.SqliteSqlUtils;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.DialogUtil;

// SqliteViewerActivity blob cell editing dialog. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerBlobOps {

    private SqliteViewerBlobOps() {
    }

    static void showBlobDialog(SqliteViewerActivity host, SqliteViewerActivity.RowKeyRef reference, SqliteEditor.Column column,
                               @Nullable byte[] bytes) {
        int length = bytes == null ? 0 : bytes.length;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();
        if (length > host.MAX_BLOB_EDIT) {
            SqliteViewerDialogOps.showDialog(host, builder
                    .setTitle(host.getString(R.string.sqlite_edit_cell, column.name))
                    .setMessage(host.getString(R.string.sqlite_blob_too_large,
                            SqliteSqlUtils.formatBytes(length),
                            SqliteSqlUtils.formatBytes(host.MAX_BLOB_EDIT)))
                    .setPositiveButton(R.string.sqlite_type_null,
                            (d, w) -> SqliteViewerCellOps.applyCell(host, reference, column, null))
                    .setNegativeButton(android.R.string.cancel, null));
            return;
        }

        TextInputLayout layout = MpFields.outlinedText(dialogContext,
                host.getString(R.string.sqlite_blob_hint,
                        SqliteSqlUtils.formatBytes(length)), null, true);
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        input.setTypeface(Typeface.MONOSPACE);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setMinLines(4);
        input.setMaxLines(12);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (length > 0) input.setText(SqliteSqlUtils.hex(bytes));
        layout.setHelperText(host.getString(R.string.sqlite_blob_bytes, length));
        int pad = SqliteViewerStyleOps.dp(host, 20);
        layout.setPadding(pad, SqliteViewerStyleOps.dp(host, 8), pad, 0);

        AlertDialog dialog = builder
                .setTitle(host.getString(R.string.sqlite_edit_cell, column.name))
                .setView(layout)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.sqlite_type_null,
                        (d, w) -> SqliteViewerCellOps.applyCell(host, reference, column, null))
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String text = input.getText() == null ? "" : input.getText().toString();
                    byte[] parsed = SqliteSqlUtils.parseHex(text);
                    if (parsed == null) {
                        layout.setError(host.getString(R.string.sqlite_invalid_hex));
                        return;
                    }
                    dialog.dismiss();
                    SqliteViewerCellOps.applyCell(host, reference, column, parsed);
                }));
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        SqliteViewerDialogOps.applyDialogChrome(host, dialog);
    }
}
