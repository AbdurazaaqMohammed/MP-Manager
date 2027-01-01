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

/** Open-database flow for the sqlite viewer. */
final class SqliteViewerOpenFlow {

    private SqliteViewerOpenFlow() {
    }

    static void openDatabase(SqliteViewerActivity host) {
        final File source = new File(host.dbPath);
        final boolean restored = host.workingFile != null && host.workingFile.isFile();
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                if (!restored) host.workingFile = SqliteViewerWorkingCopy.prepareWorkingCopy(host, source);
                boolean plain = SqliteFormat.isPlain(host.workingFile);
                if (!plain && host.passphrase == null) {
                    AppExecutors.runOnUiIfAlive(host, () -> {
                        host.setBusy(false);
                        promptPassphrase(host, null);
                    });
                    return;
                }
                final TransferControl cipherControl = new TransferControl();
                host.activeCipherControl = cipherControl;
                SqliteEditor opened = new SqliteEditor(host, host.workingFile,
                        plain ? null : host.passphrase, host.dependencyProgress(cipherControl), cipherControl);
                try {
                    opened.open();
                } finally {
                    host.activeCipherControl = null;
                    host.hideDependencyProgress();
                }
                List<TableInfo> loaded;
                try {
                    loaded = opened.loadTables();
                } catch (Exception e) {
                    opened.close();
                    throw e;
                }
                String preferredTable = restored ? null : SqliteViewerPageOps.pickInitialTable(opened, loaded);
                host.editor = opened;
                boolean ro = opened.isReadOnly();
                AppExecutors.runOnUiIfAlive(host, () -> SqliteViewerPageOps.onDatabaseReady(host, loaded, ro, restored, preferredTable));
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)) {
                    AppExecutors.runOnUiIfAlive(host, () -> {
                        host.setBusy(false);
                        host.hideDependencyProgress();
                        host.finish();
                    });
                    return;
                }
                String message = Exceptions.briefMessage(e);
                final boolean dependency = causeOf(e) instanceof SqlCipherLibraries.UnavailableException;
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.setBusy(false);
                    host.hideDependencyProgress();
                    if (dependency) {
                        showDependencyFailure(host, (SqlCipherLibraries.UnavailableException) causeOf(e));
                    } else if (host.passphrase != null) {
                        showOpenFailure(host, message);
                    } else {
                        host.showDialog(BaseDialog.builder(host)
                                .setTitle(R.string.sqlite_viewer)
                                .setMessage(message)
                                .setPositiveButton(android.R.string.ok, (d, w) -> host.finish()));
                    }
                });
            }
        });
    }

    /** Asks for the SQLCipher key; the working copy stays encrypted on disk. */
    private static void promptPassphrase(SqliteViewerActivity host, @Nullable String error) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();
        TextInputLayout layout = MpFields.outlinedText(dialogContext,
                host.getString(R.string.sqlite_passphrase_hint), null, false);
        layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        int pad = host.dp(20);
        layout.setPadding(pad, host.dp(8), pad, 0);
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        builder.setTitle(R.string.sqlite_passphrase_title)
                .setView(layout)
                .setPositiveButton(R.string.sqlite_unlock, null)
                .setNegativeButton(android.R.string.cancel, (d, w) -> host.finish());
        if (error != null) builder.setMessage(error);
        else if (host.hintedEncrypted) builder.setMessage(R.string.sqlite_passphrase_message);
        AlertDialog dialog = host.showDialog(builder);
        // Keep-open on an empty host.passphrase so the draft entry is not lost (§8.157).
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String entered = input.getText().toString();
            if (entered.isEmpty()) {
                MpFields.setError(layout, host.getString(R.string.sqlite_passphrase_empty));
                return;
            }
            MpFields.setError(layout, null);
            host.passphrase = entered;
            dialog.dismiss();
            openDatabase(host);
        });
    }

    private static void showOpenFailure(SqliteViewerActivity host, String message) {
        host.showDialog(BaseDialog.builder(host)
                .setTitle(R.string.sqlite_viewer)
                .setMessage(message)
                .setPositiveButton(R.string.sqlite_retry_password, (d, w) -> {
                    host.passphrase = null;
                    promptPassphrase(host, host.getString(R.string.sqlite_wrong_passphrase));
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> host.finish()));
    }

    private static void showDependencyFailure(SqliteViewerActivity host, SqlCipherLibraries.UnavailableException failure) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host)
                .setTitle(R.string.sqlite_cipher_title)
                .setMessage(Exceptions.briefMessage(failure))
                .setNegativeButton(android.R.string.cancel, (d, w) -> host.finish());
        if (failure.retryable()) {
            builder.setPositiveButton(R.string.sqlite_cipher_retry, (d, w) -> openDatabase(host));
        } else {
            builder.setPositiveButton(android.R.string.ok, (d, w) -> host.finish());
        }
        host.showDialog(builder);
    }

    private static Throwable causeOf(Throwable throwable) {
        Throwable current = throwable;
        for (int depth = 0; current != null && depth < 8; depth++) {
            if (current instanceof SqlCipherLibraries.UnavailableException) return current;
            current = current.getCause();
        }
        return throwable;
    }

    // --------------------------------------------------- dependency provisioning

}
