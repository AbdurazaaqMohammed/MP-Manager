package io.github.abdu.ui.database;

import android.content.Context;
import android.text.InputType;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdu.feature.sqlite.SqlCipherLibraries;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.util.Exceptions;
import io.github.abdurazaaqmohammed.MPManager.R;

// SqliteViewerActivity passphrase prompt and open-failure dialogs. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerPassphraseOps {

    private SqliteViewerPassphraseOps() {
    }

    /** Asks for the SQLCipher key; the working copy stays encrypted on disk. */
    static void promptPassphrase(SqliteViewerActivity host, @Nullable String error) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();
        TextInputLayout layout = MpFields.outlinedText(dialogContext,
                host.getString(R.string.sqlite_passphrase_hint), null, false);
        layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        int pad = SqliteViewerStyleOps.dp(host, 20);
        layout.setPadding(pad, SqliteViewerStyleOps.dp(host, 8), pad, 0);
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        builder.setTitle(R.string.sqlite_passphrase_title)
                .setView(layout)
                .setPositiveButton(R.string.sqlite_unlock, null)
                .setNegativeButton(android.R.string.cancel, (d, w) -> host.finish());
        if (error != null) builder.setMessage(error);
        else if (host.hintedEncrypted) builder.setMessage(R.string.sqlite_passphrase_message);
        AlertDialog dialog = SqliteViewerDialogOps.showDialog(host, builder);
        // Keep-open on an empty passphrase so the draft entry is not lost (§8.157).
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String entered = input.getText().toString();
            if (entered.isEmpty()) {
                MpFields.setError(layout, host.getString(R.string.sqlite_passphrase_empty));
                return;
            }
            MpFields.setError(layout, null);
            host.passphrase = entered;
            dialog.dismiss();
            SqliteViewerOpenFlow.openDatabase(host);
        });
    }

    static void showOpenFailure(SqliteViewerActivity host, String message) {
        SqliteViewerDialogOps.showDialog(host, BaseDialog.builder(host)
                .setTitle(R.string.sqlite_viewer)
                .setMessage(message)
                .setPositiveButton(R.string.sqlite_retry_password, (d, w) -> {
                    host.passphrase = null;
                    promptPassphrase(host, host.getString(R.string.sqlite_wrong_passphrase));
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> host.finish()));
    }

    static void showDependencyFailure(SqliteViewerActivity host, SqlCipherLibraries.UnavailableException failure) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host)
                .setTitle(R.string.sqlite_cipher_title)
                .setMessage(Exceptions.briefMessage(failure))
                .setNegativeButton(android.R.string.cancel, (d, w) -> host.finish());
        if (failure.retryable()) {
            builder.setPositiveButton(R.string.sqlite_cipher_retry, (d, w) -> SqliteViewerOpenFlow.openDatabase(host));
        } else {
            builder.setPositiveButton(android.R.string.ok, (d, w) -> host.finish());
        }
        SqliteViewerDialogOps.showDialog(host, builder);
    }

    static Throwable causeOf(Throwable throwable) {
        Throwable current = throwable;
        for (int depth = 0; current != null && depth < 8; depth++) {
            if (current instanceof SqlCipherLibraries.UnavailableException) return current;
            current = current.getCause();
        }
        return throwable;
    }
}
