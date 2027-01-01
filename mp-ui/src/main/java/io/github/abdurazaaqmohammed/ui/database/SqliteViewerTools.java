package io.github.abdurazaaqmohammed.ui.database;
import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.feature.database.CsvCodec;
import io.github.abdurazaaqmohammed.feature.database.DatabaseBackups;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.TableInfo;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSqlUtils;

import java.io.File;
import java.io.IOException;


import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.ArrayList;
import java.util.List;

/** Tools menu flows for {@link SqliteViewerActivity} (part 1: menu + integrity + export). */
final class SqliteViewerTools {

    private SqliteViewerTools() {
    }

    static void showTools(final SqliteViewerActivity host) {
        if (host.busy) return;
        String[] actions = {host.getString(R.string.sqlite_integrity_check),
                host.getString(R.string.sqlite_export_csv),
                host.getString(R.string.sqlite_export_json),
                host.getString(R.string.sqlite_export_sql),
                host.getString(R.string.sqlite_import_csv),
                host.getString(R.string.sqlite_restore_backup)};
        host.showDialog(BaseDialog.builder(host)
                .setTitle(R.string.sqlite_tools)
                .setItems(actions, (d, which) -> {
                    if (which == 0) runIntegrityCheck(host);
                    else if (which == 1) startExport(host, SqliteViewerCellOps.EXPORT_CSV);
                    else if (which == 2) startExport(host, SqliteViewerCellOps.EXPORT_JSON);
                    else if (which == 3) startExport(host, SqliteViewerCellOps.EXPORT_SQL);
                    else if (which == 4) startImport(host);
                    else showRestorePoints(host);
                }));
    }

    static void runIntegrityCheck(final SqliteViewerActivity host) {
        SqliteEditor active = host.editor;
        if (active == null) return;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                List<String> problems = new ArrayList<>(active.integrityProblemsFull());
                problems.addAll(active.foreignKeyProblems());
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.setBusy(false);
                    boolean ok = problems.isEmpty();
                    host.showDialog(BaseDialog.builder(host)
                            .setTitle(R.string.sqlite_integrity_check)
                            .setMessage(ok
                                    ? host.getString(R.string.sqlite_integrity_ok)
                                    : host.getString(R.string.sqlite_integrity_problems,
                                    problems.size(),
                                    android.text.TextUtils.join("\n", problems)))
                            .setPositiveButton(android.R.string.ok, null));
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.setBusy(false);
                    host.feedback(
                            host.getString(R.string.sqlite_integrity_failed, message));
                });
            }
        });
    }

    static void startExport(final SqliteViewerActivity host, int format) {
        if (host.table == null) {
            host.feedback( R.string.sqlite_tools_need_table);
            return;
        }
        host.pendingExport = format;
        final String base = host.table.name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (format == SqliteViewerCellOps.EXPORT_CSV) {
            chooseDelimiter(host, () -> host.exportLauncher.launch(base + ".csv"));
        } else if (format == SqliteViewerCellOps.EXPORT_JSON) {
            host.exportLauncher.launch(base + ".json");
        } else {
            host.exportLauncher.launch(base + ".sql");
        }
    }

    /** Page density picker on the pager footer, mirroring MT's page selector. */
    static void choosePageSize(final SqliteViewerActivity host) {
        int[] sizes = {50, 100, 250, 500};
        String[] labels = new String[sizes.length];
        for (int i = 0; i < sizes.length; i++) {
            labels[i] = host.getString(R.string.sqlite_page_size_format, sizes[i]);
        }
        host.showDialog(BaseDialog.builder(host)
                .setTitle(R.string.sqlite_page_size_title)
                .setItems(labels, (d, which) -> {
                    if (sizes[which] == host.pageSize) return;
                    host.pageSize = sizes[which];
                    host.pageIndex = 0;
                    SqliteViewerPageOps.loadPage(host);
                }));
    }

    static void chooseDelimiter(final SqliteViewerActivity host, Runnable next) {
        String[] options = {host.getString(R.string.sqlite_delimiter_comma),
                host.getString(R.string.sqlite_delimiter_semicolon),
                host.getString(R.string.sqlite_delimiter_tab)};
        host.showDialog(BaseDialog.builder(host)
                .setTitle(R.string.sqlite_delimiter_title)
                .setItems(options, (d, which) -> {
                    host.delimiter = which == 0 ? ',' : which == 1 ? ';' : '\t';
                    next.run();
                }));
    }
    static void onExportUri(final SqliteViewerActivity host, @Nullable android.net.Uri uri) {
        if (uri == null) return;
        SqliteEditor active = host.editor;
        final TableInfo target = host.table;
        final int format = host.pendingExport;
        if (active == null || target == null) return;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            String failure = null;
            int rows = 0;
            try (java.io.OutputStream raw = host.getContentResolver().openOutputStream(uri, "w")) {
                if (raw == null) throw new IOException("The chosen file cannot be written");
                java.io.OutputStreamWriter writer = new java.io.OutputStreamWriter(
                        raw, java.nio.charset.StandardCharsets.UTF_8);
                if (format == SqliteViewerCellOps.EXPORT_CSV) rows = active.exportCsv(target, writer, host.delimiter);
                else if (format == SqliteViewerCellOps.EXPORT_JSON) rows = active.exportJson(target, writer);
                else rows = active.exportSql(target, writer);
                writer.flush();
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            final String error = failure;
            final int written = rows;
            AppExecutors.runOnUiIfAlive(host, () -> {
                host.setBusy(false);
                if (error == null) {
                    host.feedback( host.getString(R.string.sqlite_export_done,
                            written, uri.getLastPathSegment()));
                } else {
                    host.feedback(
                            host.getString(R.string.sqlite_export_failed, error));
                }
            });
        });
    }

    static void startImport(final SqliteViewerActivity host) {
        if (host.table == null) {
            host.feedback( R.string.sqlite_tools_need_table);
            return;
        }
        if (host.readOnly || !host.table.editable) {
            host.feedback( R.string.sqlite_object_read_only);
            return;
        }
        chooseDelimiter(host, () ->
                host.importLauncher.launch(new String[]{"text/*", "text/csv", "application/csv"}));
    }

    static void onImportUri(final SqliteViewerActivity host, @Nullable android.net.Uri uri) {
        if (uri == null) return;
        SqliteEditor active = host.editor;
        final TableInfo target = host.table;
        final char separator = host.delimiter;
        if (active == null || target == null) return;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            String failure = null;
            int imported = 0;
            try (java.io.InputStream raw = host.getContentResolver().openInputStream(uri)) {
                if (raw == null) throw new IOException("The chosen file cannot be read");
                java.io.Reader reader = new java.io.InputStreamReader(
                        raw, java.nio.charset.StandardCharsets.UTF_8);
                try (CsvCodec.CsvReader csv = new CsvCodec.CsvReader(reader, separator)) {
                    imported = active.importRows(target, new SqliteCsvRows(host, target, csv));
                }
                if (imported == 0) throw new IOException(host.getString(R.string.sqlite_import_empty));
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            final String error = failure;
            final int count = imported;
            AppExecutors.runOnUiIfAlive(host, () -> {
                host.setBusy(false);
                if (error == null) {
                    host.dirty = true;
                    host.updateSaveState();
                    SqliteViewerPageOps.loadPage(host);
                    host.feedback(
                            host.getString(R.string.sqlite_import_done, count));
                } else {
                    host.feedback(
                            host.getString(R.string.sqlite_import_failed, error));
                }
            });
        });
    }

    static void showRestorePoints(final SqliteViewerActivity host) {
        File target = new File(host.originalPath);
        List<File> backups = new ArrayList<>();
        for (File backup : DatabaseBackups.list(target)) {
            if (backup.isFile() && backup.getName().startsWith(target.getName() + ".bak")) {
                backups.add(backup);
            }
        }
        if (backups.isEmpty()) {
            host.feedback( R.string.sqlite_no_backups);
            return;
        }
        String[] labels = new String[backups.size()];
        java.text.SimpleDateFormat format =
                new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT);
        for (int i = 0; i < backups.size(); i++) {
            File backup = backups.get(i);
            labels[i] = backup.getName() + "  ·  "
                    + format.format(new java.util.Date(backup.lastModified()))
                    + "  ·  " + SqliteSqlUtils.formatBytes(backup.length());
        }
        host.showDialog(BaseDialog.builder(host)
                .setTitle(R.string.sqlite_restore_title)
                .setItems(labels, (d, which) -> confirmRestore(host, backups.get(which))));
    }

    static void confirmRestore(final SqliteViewerActivity host, File backup) {
        host.showDialog(BaseDialog.builder(host)
                .setTitle(R.string.sqlite_restore_title)
                .setMessage(host.getString(R.string.sqlite_restore_message, backup.getName()))
                .setPositiveButton(R.string.sqlite_restore_backup, (d, w) -> {
                    host.setBusy(true);
                    AppExecutors.io().execute(() -> {
                        String failure = null;
                        try {
                            SqliteEditor active = host.editor;
                            if (active != null) active.close();
                            host.editor = null;
                            DatabaseBackups.restore(backup, new File(host.originalPath), false);
                            if (host.workingFile != null) SqliteSave.deleteWorkingCopy(host.workingFile);
                            host.workingFile = null;
                            host.dirty = false;
                        } catch (Exception e) {
                            failure = Exceptions.briefMessage(e);
                        }
                        final String error = failure;
                        AppExecutors.runOnUiIfAlive(host, () -> {
                            host.setBusy(false);
                            if (error == null) {
                                host.feedback( R.string.sqlite_restore_done);
                                SqliteViewerOpenFlow.openDatabase(host);
                            } else {
                                host.feedback(
                                        host.getString(R.string.sqlite_restore_failed, error));
                            }
                        });
                    });
                })
                .setNegativeButton(android.R.string.cancel, null));
    }
}
