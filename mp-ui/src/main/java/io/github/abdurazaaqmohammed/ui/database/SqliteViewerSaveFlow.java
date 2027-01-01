package io.github.abdurazaaqmohammed.ui.database;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFingerprint;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSqlUtils;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;
import java.io.IOException;

/** Save flow for {@link SqliteViewerActivity}. */
final class SqliteViewerSaveFlow {

    private SqliteViewerSaveFlow() {
    }

    static void saveDatabase(final SqliteViewerActivity host, boolean finishAfter) {
        SqliteEditor active = host.editor;
        if (active == null) {
            host.feedback( host.getString(R.string.sqlite_save_failed,
                    host.getString(R.string.sqlite_viewer)));
            return;
        }
        if (!host.dirty) {
            if (finishAfter) host.finish();
            return;
        }
        host.setBusy(true);
        AlertDialog saving = DialogUtil.showStyled(BaseDialog.builder(host)
                .setMessage(R.string.sqlite_saving)
                .setCancelable(false), false);

        final boolean backup = UiPortsPrefs.uiPrefs().genBackup();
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
                host.setBusy(false);
                if (error == null && saved != null) {
                    host.dirty = false;
                    host.updateSaveState();
                    host.feedback( host.getString(R.string.sqlite_saved_verified,
                            SqliteSqlUtils.formatBytes(saved.bytes)));
                    if (finishAfter) {
                        host.finish();
                    } else {
                        SqliteViewerPageOps.loadPage(host);
                    }
                } else {
                    host.updateSaveState();
                    host.showDialog(BaseDialog.builder(host)
                            .setTitle(R.string.sqlite_save_failed)
                            .setMessage(error == null ? "" : error)
                            .setPositiveButton(android.R.string.ok, null));
                }
            });
        });
    }
}
