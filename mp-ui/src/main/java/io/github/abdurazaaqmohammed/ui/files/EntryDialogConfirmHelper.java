package io.github.abdurazaaqmohammed.ui.files;

import androidx.annotation.StringRes;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/**
 * Delete confirmation for hosts outside the file panes. The caller
 * supplies the builder. Skip a null title or message. The positive
 * button runs the action. Cancel closes the dialog.
 */
public final class EntryDialogConfirmHelper {
    private EntryDialogConfirmHelper() {
    }

    public static void confirmDelete(MaterialAlertDialogBuilder builder, CharSequence title,
            CharSequence message, @StringRes int positiveLabel, Runnable action) {
        if (title != null) builder.setTitle(title);
        if (message != null) builder.setMessage(message);
        builder.setPositiveButton(positiveLabel, (dialog, which) -> action.run())
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.confirm(builder);
    }
}
