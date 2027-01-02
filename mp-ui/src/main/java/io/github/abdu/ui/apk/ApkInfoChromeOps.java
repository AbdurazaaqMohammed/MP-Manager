package io.github.abdu.ui.apk;

import io.github.abdu.feature.apk.MultiplexLauncher;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.common.util.AppFont;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import java.io.File;
import java.io.IOException;

// ApkInfoDialogs dialog chrome, output discard, and multiplex entry. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoChromeOps {
    private ApkInfoChromeOps() {}

    /**
     * APK data multiplexing (full flavor): redirects entries that are identical
     * to entries inside a stored embedded APK so the duplicated data is stored
     * once, then signs with the raw-file V2/V3 signer. Lite shows an info
     * dialog instead.
     */
    static void showMultiplexDialog(ApkInfoDialogs host, File file, String fileName) {
        MultiplexLauncher.open(host.context, host.dialogUtil, host.pane1, file, fileName);
    }

    /** Deletes a half-written output folder, through the active backend. */
    static void discardOutput(ApkInfoDialogs host, File output) {
        try {
            String path = output.getAbsolutePath();
            PrivilegeManager.Files.delete(host.context, path,
                    PrivilegeManager.Files.needsElevated(host.context, path));
        } catch (IOException ignored) {
        }
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    static void applyBodyChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyBodyChrome(group.getChildAt(i));
            }
        }
    }
}
