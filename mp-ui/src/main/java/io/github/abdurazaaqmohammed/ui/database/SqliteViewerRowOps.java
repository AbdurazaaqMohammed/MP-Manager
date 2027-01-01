package io.github.abdurazaaqmohammed.ui.database;


import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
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
                        host.copyToClipboard(host.rowAsJson(reference.names, reference.cells),
                                host.getString(R.string.sqlite_copied_json));
                    } else if (choice.equals(host.getString(R.string.sqlite_copy_insert))) {
                        host.copyToClipboard(host.rowAsInsert(reference.names, reference.cells),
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
                    host.loadPage();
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
                    host.loadPage();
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
                    host.loadPage();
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
                    host.loadPage();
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
