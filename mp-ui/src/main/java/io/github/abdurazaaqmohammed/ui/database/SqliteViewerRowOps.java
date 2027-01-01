package io.github.abdurazaaqmohammed.ui.database;


import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Cell;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.RowKey;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.TableInfo;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.ArrayList;
import java.util.Map;
import java.util.List;

/** Row menu and row mutation operations for {@link SqliteViewerActivity}. */
final class SqliteViewerRowOps {

    private SqliteViewerRowOps() {
    }

    static void showRowMenu(final SqliteViewerActivity host, SqliteViewerActivity.RowKeyRef reference) {
        if (host.table == null) return;
        List<String> options = new ArrayList<>();
        if (host.table.editable) {
            options.add(host.getString(R.string.sqlite_edit_row));
            if (host.table.rowIdAlias != null) options.add(host.getString(R.string.sqlite_duplicate_row));
            options.add(host.getString(R.string.sqlite_delete_row));
        }
        options.add(host.getString(R.string.sqlite_copy_json));
        options.add(host.getString(R.string.sqlite_copy_insert));

        String title = reference.key == null || !reference.key.usesRowId()
                ? host.getString(R.string.sqlite_row_title_generic)
                : host.getString(R.string.sqlite_row_title, String.valueOf(reference.key.rowId));
        host.showDialog(BaseDialog.builder(host)
                .setTitle(title)
                .setItems(options.toArray(new String[0]), (dialog, which) -> {
                    String choice = options.get(which);
                    if (choice.equals(host.getString(R.string.sqlite_edit_row))) {
                        host.showRowForm(reference.key, reference.cells, reference.names);
                    } else if (choice.equals(host.getString(R.string.sqlite_duplicate_row))) {
                        duplicateRow(host, reference);
                    } else if (choice.equals(host.getString(R.string.sqlite_delete_row))) {
                        confirmDeleteRow(host, reference);
                    } else if (choice.equals(host.getString(R.string.sqlite_copy_json))) {
                        host.copyToClipboard(rowAsJson(host, reference.names, reference.cells),
                                host.getString(R.string.sqlite_copied_json));
                    } else if (choice.equals(host.getString(R.string.sqlite_copy_insert))) {
                        host.copyToClipboard(rowAsInsert(host, reference.names, reference.cells),
                                host.getString(R.string.sqlite_copied_insert));
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    static void duplicateRow(final SqliteViewerActivity host, SqliteViewerActivity.RowKeyRef reference) {
        SqliteEditor active = host.editor;
        if (active == null || host.table == null || reference.key == null) return;
        final TableInfo target = host.table;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                active.duplicateRow(target, reference.key);
                host.dirty = true;
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.updateSaveState();
                    host.feedback( R.string.sqlite_duplicated);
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

    static void confirmDeleteRow(final SqliteViewerActivity host, SqliteViewerActivity.RowKeyRef reference) {
        if (reference.key == null) return;
        host.showDialog(BaseDialog.builder(host)
                .setTitle(R.string.sqlite_delete_row)
                .setMessage(R.string.sqlite_delete_row_confirm)
                .setPositiveButton(R.string.delete, (d, w) -> deleteRow(host, reference))
                .setNegativeButton(android.R.string.cancel, null));
    }

    static void deleteRow(final SqliteViewerActivity host, SqliteViewerActivity.RowKeyRef reference) {
        SqliteEditor active = host.editor;
        if (active == null || host.table == null || reference.key == null) return;
        final TableInfo target = host.table;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                active.deleteRow(target, reference.key);
                host.dirty = true;
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.updateSaveState();
                    host.feedback( R.string.sqlite_deleted);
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

    static void insertRow(final SqliteViewerActivity host, Map<String, Object> values) {
        SqliteEditor active = host.editor;
        if (active == null || host.table == null) return;
        final TableInfo target = host.table;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                active.insertRowTyped(target, values);
                host.dirty = true;
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.updateSaveState();
                    host.feedback( R.string.sqlite_row_inserted);
                    SqliteViewerPageOps.loadPage(host);
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.setBusy(false);
                    host.feedback(
                            host.getString(R.string.sqlite_insert_failed, message));
                });
            }
        });
    }

    static void updateRow(final SqliteViewerActivity host, RowKey key, Map<String, Object> values) {
        SqliteEditor active = host.editor;
        if (active == null || host.table == null) return;
        final TableInfo target = host.table;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                active.updateRow(target, key, values);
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
    static String rowAsJson(SqliteViewerActivity host, List<String> names, Cell[] cells) {
        StringBuilder out = new StringBuilder("{\n");
        for (int i = 0; i < names.size(); i++) {
            Cell cell = cells[i];
            out.append("  ").append(org.json.JSONObject.quote(names.get(i))).append(": ");
            if (cell.isNull()) {
                out.append("null");
            } else if (cell.numeric) {
                out.append(cell.text);
            } else {
                out.append(org.json.JSONObject.quote(cell.text == null ? "" : cell.text));
            }
            if (i < names.size() - 1) out.append(',');
            out.append('\n');
        }
        return out.append('}').toString();
    }

    static String rowAsInsert(SqliteViewerActivity host, List<String> names, Cell[] cells) {
        StringBuilder out = new StringBuilder("INSERT INTO ")
                .append(UiPortsEditor.cellValueRules().quoteIdentifier(host.table == null ? "table" : host.table.name))
                .append(" (");
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(UiPortsEditor.cellValueRules().quoteIdentifier(names.get(i)));
        }
        out.append(") VALUES (");
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) out.append(", ");
            Cell cell = cells[i];
            if (cell.isNull()) {
                out.append("NULL");
            } else if (cell.numeric) {
                out.append(cell.text);
            } else {
                out.append(UiPortsEditor.cellValueRules().quoteStringLiteral(cell.text));
            }
        }
        return out.append(");").toString();
    }

}
