package io.github.abdurazaaqmohammed.ui.database;

import android.content.Context;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.domain.editor.database.CellValueRules;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Cell;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.TableInfo;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Cell editing operations for {@link SqliteViewerActivity}. */
final class SqliteViewerCellOps {

    private SqliteViewerCellOps() {
    }

    static void showTablePicker(final SqliteViewerActivity host) {
        if (host.busy || host.tables.isEmpty()) return;
        String[] labels = new String[host.tables.size()];
        int checked = 0;
        for (int i = 0; i < host.tables.size(); i++) {
            TableInfo info = host.tables.get(i);
            labels[i] = info.name
                    + (info.view ? host.getString(R.string.sqlite_view_suffix) : "")
                    + "  ·  " + host.getResources().getQuantityString(
                    R.plurals.sqlite_structure_summary, info.columns.size(), info.columns.size());
            if (host.table != null && info.name.equals(host.table.name)) checked = i;
        }
        host.showDialog(BaseDialog.builder(host)
                .setTitle(R.string.sqlite_choose_table)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    selectTable(host, host.tables.get(which));
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    static void selectTable(final SqliteViewerActivity host, TableInfo selected) {
        if (host.busy || selected == null) return;
        if (host.table != null && selected.name.equals(host.table.name)) return;
        host.table = selected;
        host.page = null;
        host.pageIndex = 0;
        host.sortColumn = null;
        host.sortAsc = true;
        host.filter = "";
        if (host.searchInput != null) host.searchInput.setText("");
        SqliteViewerPageOps.updateTableButton(host);
        SqliteViewerPageOps.loadPage(host);
    }

    static void showCellEditor(final SqliteViewerActivity host, SqliteViewerActivity.RowKeyRef reference, SqliteEditor.Column column, Cell cell) {
        if (host.readOnly) {
            host.feedback( R.string.sqlite_read_only_notice);
            return;
        }
        if (host.table == null || !host.table.editable) {
            host.feedback( R.string.sqlite_object_read_only);
            return;
        }
        if (cell.isBlob() || column.isBlobType()) {
            openBlobEditor(host, reference, column);
            return;
        }
        if (cell.truncated) {
            host.showDialog(BaseDialog.builder(host)
                    .setTitle(column.name + " · " + column.typeLabel())
                    .setMessage(cell.text)
                    .setPositiveButton(android.R.string.ok, null));
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();

        SqliteViewerUiBuilder.Field field = SqliteViewerUiBuilder.field(dialogContext, column.name + " · " + column.typeLabel(),
                cell.isNull() ? "" : cell.text, true);

        String[] modes = {
                host.getString(R.string.sqlite_type_auto),
                host.getString(R.string.sqlite_type_text),
                host.getString(R.string.sqlite_type_integer),
                host.getString(R.string.sqlite_type_real),
                host.getString(R.string.sqlite_type_null)
        };
        int[] selectedMode = {0};
        TextInputLayout modeSelect = MpFields.exposedSelect(dialogContext,
                host.getString(R.string.sqlite_store_as), modes, 0,
                index -> selectedMode[0] = index);

        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(host.dp(24), host.dp(8), host.dp(24), 0);

        content.addView(modeSelect, host.matchWrap());
        LinearLayout.LayoutParams fieldLp = new LinearLayout.LayoutParams(host.match(), host.wrap());
        fieldLp.topMargin = host.dp(10);
        content.addView(field.layout, fieldLp);

        AlertDialog dialog = builder
                .setTitle(host.getString(R.string.sqlite_edit_cell, column.name))
                .setView(content)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.sqlite_type_null,
                        (d, w) -> applyCell(host, reference, column, null))
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    int selected = selectedMode[0];
                    final Object value;
                    try {
                        value = UiPortsEditor.cellValueRules().parseSqliteCell(column.typeLabel(),
                                field.input.getText().toString(), selected);
                    } catch (IllegalArgumentException e) {
                        field.layout.setError(host.getString(selected == CellValueRules.MODE_INTEGER
                                ? R.string.sqlite_invalid_integer : R.string.sqlite_invalid_real));
                        return;
                    }
                    dialog.dismiss();
                    applyCell(host, reference, column, value);
                }));
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
    }

    static void applyCell(final SqliteViewerActivity host, SqliteViewerActivity.RowKeyRef reference, SqliteEditor.Column column, @Nullable Object value) {
        SqliteEditor active = host.editor;
        if (active == null || host.table == null || reference.key == null) return;
        final TableInfo target = host.table;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                active.updateCell(target, reference.key, column.name, value);
                host.dirty = true;
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.updateSaveState();
                    SqliteViewerPageOps.loadPage(host);
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.setBusy(false);
                    host.feedback(
                            host.getString(R.string.sqlite_update_failed, message));
                });
            }
        });
    }

    /** Bytes the hex host.editor accepts in one dialog; keeps DEX/heap pressure bounded. */
    static final int MAX_BLOB_EDIT = 256 * 1024;
    static final int EXPORT_CSV = 0;
    static final int EXPORT_JSON = 1;
    static final int EXPORT_SQL = 2;

    static void openBlobEditor(final SqliteViewerActivity host, SqliteViewerActivity.RowKeyRef reference, SqliteEditor.Column column) {
        SqliteEditor active = host.editor;
        if (active == null || host.table == null || reference.key == null) return;
        final TableInfo target = host.table;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                byte[] bytes = active.readBlob(target, reference.key, column.name);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.setBusy(false);
                    host.showBlobDialog(reference, column, bytes);
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.setBusy(false);
                    host.feedback(
                            host.getString(R.string.sqlite_update_failed, message));
                });
            }
        });
    }
}
