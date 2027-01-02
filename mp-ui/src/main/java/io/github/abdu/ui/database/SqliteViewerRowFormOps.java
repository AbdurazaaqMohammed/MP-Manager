package io.github.abdu.ui.database;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import io.github.abdu.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.feature.sqlite.SqliteEditor;
import io.github.abdu.feature.sqlite.SqliteEditor.Cell;
import io.github.abdu.feature.sqlite.SqliteEditor.RowKey;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// SqliteViewerActivity row add/edit form and text field factory. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerRowFormOps {

    private SqliteViewerRowFormOps() {
    }

    static void showRowForm(final SqliteViewerActivity host, @Nullable RowKey key, @Nullable Cell[] existing,
                            @Nullable List<String> names) {
        if (host.readOnly) {
            SqliteViewerFeedbackOps.feedback(host, R.string.sqlite_read_only_notice);
            return;
        }
        if (host.table == null || !host.table.editable) {
            SqliteViewerFeedbackOps.feedback(host, R.string.sqlite_object_read_only);
            return;
        }
        if (host.table.columns.isEmpty()) return;

        Map<String, Cell> current = new LinkedHashMap<>();
        if (existing != null && names != null) {
            for (int i = 0; i < names.size() && i < existing.length; i++) {
                current.put(names.get(i), existing[i]);
            }
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();

        ScrollView scroll = new ScrollView(dialogContext);
        LinearLayout form = new LinearLayout(dialogContext);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(SqliteViewerStyleOps.dp(host, 24), SqliteViewerStyleOps.dp(host, 8), SqliteViewerStyleOps.dp(host, 24), 0);
        scroll.addView(form, SqliteViewerStyleOps.matchWrap(host));

        List<SqliteViewerActivity.FormField> fields = new ArrayList<>();
        for (SqliteEditor.Column column : host.table.columns) {
            if (column.generated) continue;
            Cell cell = current.get(column.name);
            boolean blob = (cell != null && cell.isBlob()) || column.isBlobType()
                    || (cell != null && cell.truncated);

            TextView label = new TextView(dialogContext);
            label.setText(column.name + " · " + column.describe());
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            label.setAlpha(0.75f);
            AppFont.applyTo(label);
            LinearLayout.LayoutParams labelLp =
                    new LinearLayout.LayoutParams(SqliteViewerStyleOps.match(host), SqliteViewerStyleOps.wrap(host));
            labelLp.topMargin = SqliteViewerStyleOps.dp(host, 10);
            form.addView(label, labelLp);

            SqliteViewerActivity.Field field = field(host, dialogContext, "", blob ? cell.text :
                    (cell == null || cell.isNull() ? "" : cell.text), false);
            if (blob) field.input.setEnabled(false);

            MaterialCheckBox nullBox = MpFields.checkBox(dialogContext,
                    dialogContext.getString(R.string.sqlite_null_checkbox),
                    cell != null && cell.isNull(), null);

            LinearLayout row = new LinearLayout(dialogContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(field.layout, new LinearLayout.LayoutParams(0, SqliteViewerStyleOps.wrap(host), 1f));
            row.addView(nullBox, new LinearLayout.LayoutParams(SqliteViewerStyleOps.wrap(host), SqliteViewerStyleOps.wrap(host)));
            form.addView(row, SqliteViewerStyleOps.matchWrap(host));
            fields.add(new SqliteViewerActivity.FormField(column, field, nullBox, blob));
        }

        AlertDialog dialog = builder
                .setTitle(key == null ? R.string.sqlite_add_row : R.string.sqlite_edit_row)
                .setView(scroll)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    LinkedHashMap<String, Object> values = new LinkedHashMap<>();
                    for (SqliteViewerActivity.FormField formField : fields) {
                        String name = formField.column.name;
                        Cell old = current.get(name);
                        if (formField.blob && !formField.nullBox.isChecked()) continue;
                        if (formField.nullBox.isChecked()) {
                            if (key == null || old == null || !old.isNull()) values.put(name, null);
                            continue;
                        }
                        String text = formField.field.input.getText().toString();
                        if (key == null) {
                            if (!text.isEmpty()) {
                                values.put(name, UiPortsEditor.cellValueRules().autoValue(
                                        formField.column.typeLabel(), text));
                            }
                        } else {
                            if (old != null && !old.isNull() && text.equals(old.text)) continue;
                            values.put(name, UiPortsEditor.cellValueRules().autoValue(
                                    formField.column.typeLabel(), text));
                        }
                    }
                    dialog.dismiss();
                    if (key == null) {
                        SqliteViewerRowOps.insertRow(host, values);
                    } else if (!values.isEmpty()) {
                        SqliteViewerRowOps.updateRow(host, key, values);
                    }
                }));
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        SqliteViewerDialogOps.applyDialogChrome(host, dialog);
    }

    static SqliteViewerActivity.Field field(final SqliteViewerActivity host, Context context, String hint,
                                            String value, boolean multiline) {
        SqliteViewerActivity.Field field = new SqliteViewerActivity.Field();
        field.layout = MpFields.outlinedText(context,
                hint.isEmpty() ? null : hint, null, multiline);
        field.input = (TextInputEditText) field.layout.getEditText();
        field.input.setText(value);
        field.input.setSingleLine(!multiline);
        if (multiline) field.input.setMinLines(2);
        return field;
    }
}
