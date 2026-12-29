package io.github.abdurazaaqmohammed.ui.editor.core;

import androidx.appcompat.app.AlertDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/** Cap helper for FilePickerDialog. It holds one extracted static body. */
final class FilePickerDialogCapHelper {

    private FilePickerDialogCapHelper() {
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    public static void applyChrome(AlertDialog dialog) {
        DialogUtil.applyAppFont(dialog);
    }
}