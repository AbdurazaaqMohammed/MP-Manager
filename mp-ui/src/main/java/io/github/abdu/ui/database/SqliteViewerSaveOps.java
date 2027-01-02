package io.github.abdu.ui.database;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.feature.database.DatabaseFingerprint;
import io.github.abdu.feature.sqlite.SqliteEditor;
import io.github.abdu.feature.sqlite.SqliteSave;
import io.github.abdu.feature.sqlite.SqliteSqlUtils;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.misc.AppExecutors;

import java.io.File;
import java.io.IOException;

// SqliteViewerActivity verified save flow and leave gate. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerSaveOps {

    private SqliteViewerSaveOps() {
    }

    static void saveDatabase(final SqliteViewerActivity host, boolean finishAfter) {
        SqliteEditor active = host.editor;
        if (active == null) {
            SqliteViewerFeedbackOps.feedback(host, host.getString(R.string.sqlite_save_failed,
                    host.getString(R.string.sqlite_viewer)));
            return;
        }
        if (!host.dirty) {
            if (finishAfter) host.finish();
            return;
        }
        SqliteViewerBusyOps.setBusy(host, true);
        AlertDialog saving = BaseDialog.builder(host)
                .setMessage(R.string.sqlite_saving)
                .setCancelable(false)
                .create();
        saving.show();
        DialogUtil.keepButtonsHorizontal(saving);
        SqliteViewerDialogOps.applyDialogChrome(host, saving);

        final boolean backup = UiPortsPrefs.genBackup();
        AppExecutors.io().execute(() -> {
            String failure = null;
            SqliteSave.SaveResult result = null;
            try {
                active.quickCheck();
                java.util.List<String> brokenKeys = active.foreignKeyProblems();
                if (!brokenKeys.isEmpty()) {
                    throw new IOException("Foreign key check failed: "
                            + android.text.TextUtils.join("; ", brokenKeys));
                }
                if (!active.checkpoint()) {
                    throw new IOException("The database is busy; try again once other readers finish");
                }
                active.close();
                host.editor = null;
                result = SqliteSave.save(host, host.workingFile, host.originalPath, backup,
                        host.originalFingerprint);
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            try {
                SqliteEditor reopened = new SqliteEditor(host, host.workingFile, host.passphrase, null);
                reopened.open();
                // Prove the staged bytes still open and pass the integrity
                // check before calling the save complete.
                reopened.quickCheck();
                host.editor = reopened;
                if (failure == null) {
                    try {
                        host.originalFingerprint = DatabaseFingerprint
                                .captureSqlite(new File(host.originalPath)).encode();
                    } catch (Exception ignored) {
                        host.originalFingerprint = null;
                    }
                }
            } catch (Exception e) {
                if (failure == null) failure = Exceptions.briefMessage(e);
            }
            final String error = failure;
            final SqliteSave.SaveResult saved = result;
            AppExecutors.runOnUiIfAlive(host, () -> {
                saving.dismiss();
                SqliteViewerBusyOps.setBusy(host, false);
                if (error == null && saved != null) {
                    host.dirty = false;
                    SqliteViewerBusyOps.updateSaveState(host);
                    SqliteViewerFeedbackOps.feedback(host, host.getString(R.string.sqlite_saved_verified,
                            SqliteSqlUtils.formatBytes(saved.bytes)));
                    if (finishAfter) {
                        host.finish();
                    } else {
                        host.loadPage();
                    }
                } else {
                    SqliteViewerBusyOps.updateSaveState(host);
                    SqliteViewerDialogOps.showDialog(host, BaseDialog.builder(host)
                            .setTitle(R.string.sqlite_save_failed)
                            .setMessage(error == null ? "" : error)
                            .setPositiveButton(android.R.string.ok, null));
                }
            });
        });
    }

    static void attemptFinish(final SqliteViewerActivity host) {
        if (host.busy) return;
        if (!host.dirty) {
            host.finish();
            return;
        }
        SqliteViewerDialogOps.showDialog(host, BaseDialog.builder(host)
                .setTitle(R.string.sqlite_leave_title)
                .setMessage(R.string.sqlite_leave_message)
                .setPositiveButton(R.string.save, (d, w) -> saveDatabase(host, true))
                .setNegativeButton(R.string.sqlite_discard, (d, w) -> host.finish())
                .setNeutralButton(R.string.sqlite_keep_editing, null));
    }
}
