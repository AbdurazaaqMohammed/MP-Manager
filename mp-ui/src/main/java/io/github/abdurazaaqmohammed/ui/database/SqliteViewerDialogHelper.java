package io.github.abdurazaaqmohammed.ui.database;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Cell;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.RowKey;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;

/** Dialog helpers for {@link SqliteViewerActivity}. Keeps long dialog code out of the activity. */
final class SqliteViewerDialogHelper {

    private SqliteViewerDialogHelper() {
    }

    static void renderStructure(final SqliteViewerActivity host) {
        if (host.structureBody == null) return;
        host.structureBody.removeAllViews();
        int textColor = host.color(android.R.attr.textColorPrimary, Color.WHITE);
        int muted = ColorUtils.setAlphaComponent(textColor, 170);
        int accent = host.color(com.google.android.material.R.attr.colorPrimary, 0xFF90CAF9);

        if (host.table == null) {
            host.structureBody.addView(host.emptyNote(R.string.sqlite_structure_empty));
            return;
        }
        TextView summary = new TextView(host);
        AppFont.applyTo(summary);
        summary.setText(host.getResources().getQuantityString(
                R.plurals.sqlite_structure_summary, host.table.columns.size(),
                host.table.columns.size()));
        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        summary.setTextColor(muted);
        host.structureBody.addView(summary, host.matchWrap());

        TableLayout fields = new TableLayout(host);
        LinearLayout.LayoutParams fieldsLp = new LinearLayout.LayoutParams(host.match(), host.wrap());
        fieldsLp.topMargin = host.dp(8);
        host.structureBody.addView(fields, fieldsLp);

        TableRow head = new TableRow(host);
        head.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 18));
        head.addView(host.cellHeader(host.getString(R.string.sqlite_field_name), textColor));
        head.addView(host.cellHeader(host.getString(R.string.sqlite_field_type), textColor));
        head.addView(host.cellHeader(host.getString(R.string.sqlite_field_constraints), textColor));
        fields.addView(head, host.matchWrap());

        for (int i = 0; i < host.table.columns.size(); i++) {
            SqliteEditor.Column column = host.table.columns.get(i);
            TableRow row = new TableRow(host);
            if (i % 2 == 0) {
                row.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 8));
            }
            row.addView(host.cellValue(column.name, textColor));
            row.addView(host.cellValue(column.typeLabel(), muted));
            row.addView(host.cellValue(column.constraints(), muted));
            fields.addView(row, host.matchWrap());
        }

        LinearLayout definitionHead = new LinearLayout(host);
        definitionHead.setOrientation(LinearLayout.HORIZONTAL);
        definitionHead.setGravity(Gravity.CENTER_VERTICAL);
        definitionHead.setPadding(0, host.dp(18), 0, host.dp(4));
        TextView label = new TextView(host);
        label.setText(R.string.sqlite_table_definition);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        label.setTextColor(textColor);
        AppFont.bold(label);
        AppFont.applyTo(label);
        definitionHead.addView(label, new LinearLayout.LayoutParams(0, host.wrap(), 1f));
        MaterialButton copy = UiButtons.create(host, host.getString(R.string.sqlite_copy_sql),
                R.drawable.baseline_content_copy_24, UiButtons.Variant.TONAL);
        AppFont.applyTo(copy);
        UiButtons.configureCompactPill(copy);
        copy.setMinHeight(host.dp(48));
        copy.setMinimumHeight(host.dp(48));
        definitionHead.addView(copy);
        host.structureBody.addView(definitionHead, host.matchWrap());

        TextView sql = new TextView(host);
        sql.setTypeface(Typeface.MONOSPACE);
        sql.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sql.setTextColor(textColor);
        sql.setTextIsSelectable(true);
        String definition = host.table.sql == null || host.table.sql.trim().isEmpty()
                ? "" : host.table.sql.trim();
        sql.setText(SqliteViewerActivity.highlightSql(definition, accent));
        LinearLayout.LayoutParams sqlLp = new LinearLayout.LayoutParams(host.match(), host.wrap());
        sqlLp.topMargin = host.dp(6);
        host.structureBody.addView(sql, sqlLp);
        copy.setOnClickListener(v -> {
            host.copySql(definition);
            host.feedback( R.string.sqlite_copied);
        });
    }

    static void showRowForm(final SqliteViewerActivity host, @Nullable RowKey key,
                            @Nullable Cell[] existing, @Nullable List<String> names) {
        if (host.readOnly) {
            host.feedback( R.string.sqlite_read_only_notice);
            return;
        }
        if (host.table == null || !host.table.editable) {
            host.feedback( R.string.sqlite_object_read_only);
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
        form.setPadding(host.dp(24), host.dp(8), host.dp(24), 0);
        scroll.addView(form, host.matchWrap());

        List<SqliteViewerUiBuilder.FormField> fields = new ArrayList<>();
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
                    new LinearLayout.LayoutParams(host.match(), host.wrap());
            labelLp.topMargin = host.dp(10);
            form.addView(label, labelLp);

            SqliteViewerUiBuilder.Field field = SqliteViewerUiBuilder.field(dialogContext, "", blob ? cell.text :
                    (cell == null || cell.isNull() ? "" : cell.text), false);
            if (blob) field.input.setEnabled(false);

            MaterialCheckBox nullBox = MpFields.checkBox(dialogContext,
                    dialogContext.getString(R.string.sqlite_null_checkbox),
                    cell != null && cell.isNull(), null);

            LinearLayout row = new LinearLayout(dialogContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(field.layout, new LinearLayout.LayoutParams(0, host.wrap(), 1f));
            row.addView(nullBox, new LinearLayout.LayoutParams(host.wrap(), host.wrap()));
            form.addView(row, host.matchWrap());
            fields.add(new SqliteViewerUiBuilder.FormField(column, field, nullBox, blob));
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
                    for (SqliteViewerUiBuilder.FormField formField : fields) {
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
        DialogUtil.applyAppFont(dialog);
    }
}
