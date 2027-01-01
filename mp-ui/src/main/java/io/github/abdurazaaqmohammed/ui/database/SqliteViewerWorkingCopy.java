package io.github.abdurazaaqmohammed.ui.database;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.database.CellValueRules;
import io.github.abdurazaaqmohammed.feature.database.DatabaseBackups;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFingerprint;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFiles;
import io.github.abdurazaaqmohammed.feature.database.CsvCodec;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Cell;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.Page;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.RowKey;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.TableInfo;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSqlUtils;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteFormat;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqlCipherLibraries;
import io.github.abdurazaaqmohammed.domain.database.SqlQueryRules;

/** Working-copy staging for the sqlite viewer. */
final class SqliteViewerWorkingCopy {

    private SqliteViewerWorkingCopy() {
    }

    static File prepareWorkingCopy(SqliteViewerActivity host, File source) throws IOException {
        if (!source.isFile()) throw new IOException("Database file not found: " + host.dbPath);
        cleanupStaleCopies(host);
        DatabaseFiles.recoverInterrupted(source);
        File dir = workDir(host);
        DatabaseFingerprint before = DatabaseFingerprint.captureSqlite(source);
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            File copy = new File(dir,
                    System.currentTimeMillis() + "-" + SqliteViewerActivity.safeFileName(source.getName()));
            try {
                SqliteSave.copyFile(source, copy);
                // Committed pages can still live in a sidecar; without it the
                // working copy would silently lose the newest transactions.
                stageSidecar(host, host.originalPath + "-wal", copy.getPath() + "-wal");
                stageSidecar(host, host.originalPath + "-journal", copy.getPath() + "-journal");
                DatabaseFingerprint after = DatabaseFingerprint.captureSqlite(source);
                if (before.sameAs(after)) {
                    host.originalFingerprint = after.encode();
                    return copy;
                }
                // The writer moved bytes while the snapshot was taken. Start
                // over instead of saving a half-copied WAL database.
                SqliteSave.deleteWorkingCopy(copy);
                before = after;
                last = new IOException("The database is being written by another app");
            } catch (IOException e) {
                SqliteSave.deleteWorkingCopy(copy);
                last = e;
            }
        }
        throw last != null ? last
                : new IOException("Could not take a stable snapshot of the database");
    }

    private static void stageSidecar(SqliteViewerActivity host, String originalSidecar, String destination) throws IOException {
        File direct = new File(originalSidecar);
        if (direct.isFile() && direct.canRead()) {
            try {
                SqliteSave.copyFile(direct, new File(destination));
            } catch (IOException e) {
                throw new IOException("Could not read database sidecar: " + direct.getName(), e);
            }
            return;
        }

        boolean elevated = false;
        try {
            elevated = PrivilegeManager.Files.fileOpsOn(host)
                    && PrivilegeManager.Files.exists(host, originalSidecar);
        } catch (Exception ignored) {
        }
        if (!elevated) {
            if (direct.isFile()) {
                throw new IOException("Could not read database sidecar: " + direct.getName());
            }
            return;
        }

        File staged = null;
        try {
            staged = PrivilegeManager.Files.stageForRead(host, originalSidecar);
            SqliteSave.copyFile(staged, new File(destination));
        } catch (Exception e) {
            throw new IOException("Could not read database sidecar: " + originalSidecar, e);
        } finally {
            SqliteSave.deleteQuiet(staged);
        }
    }

    private static File workDir(SqliteViewerActivity host) throws IOException {
        File dir = new File(host.getCacheDir(), SqliteViewerActivity.WORK_DIR);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Could not create the working folder");
        }
        return dir;
    }

    private static void cleanupStaleCopies(SqliteViewerActivity host) {
        try {
            File dir = new File(host.getCacheDir(), SqliteViewerActivity.WORK_DIR);
            File[] files = dir.listFiles();
            if (files == null) return;
            long now = System.currentTimeMillis();
            for (File file : files) {
                if (now - file.lastModified() > SqliteViewerActivity.STALE_COPY_MS) {
                    SqliteSave.deleteWorkingCopy(file);
                }
            }
        } catch (Exception ignored) {
        }
    }

}
