package io.github.abdu.ui.database;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdu.ui.common.util.DialogUtil;

// SqliteViewerActivity dialog show and chrome. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerDialogOps {

    private SqliteViewerDialogOps() {
    }

    static AlertDialog showDialog(SqliteViewerActivity host, MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        applyDialogChrome(host, dialog);
        return dialog;
    }

    static void applyDialogChrome(SqliteViewerActivity host, AlertDialog dialog) {
        DialogUtil.applyAppFont(dialog);
    }
}
