package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;
import android.graphics.drawable.Icon;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.net.DnsManager;

/**
 * Ui adapters for the util port seams. The composition root binds these so
 * the util classes never import the ui layer.
 */
public final class UtilPortBindings {

    private UtilPortBindings() {
    }

    /** Wires both ui adapters at the composition root. */
    public static void bind() {
        ErrorUtil.setDialogPort(errorDialogPort());
        DnsManager.setUiPort(dnsUiPort());
    }

    /** Adapts the error dialog and feedback surface to the ui components. */
    public static ErrorUtil.DialogPort errorDialogPort() {
        return new ErrorUtil.DialogPort() {
            @Override
            public void feedback(Activity activity, CharSequence message) {
                MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
            }

            @Override
            public void showErrorDialog(Activity activity, String title, String body,
                                        String copyLabel, Runnable onCopy) {
                MaterialAlertDialogBuilder b = BaseDialog.builder(activity)
                        .setTitle(title)
                        .setMessage(body)
                        .setPositiveButton(android.R.string.ok, null)
                        .setNeutralButton(copyLabel, (dialog, which) -> onCopy.run());
                AppExecutors.runOnUiIfAlive(activity, () -> applyDialogChrome(DialogUtil.showStyled(b)));
            }
        };
    }

    /** Adapts the DNS feedback and shortcut-icon surface to the ui components. */
    public static DnsManager.UiPort dnsUiPort() {
        return new DnsManager.UiPort() {
            @Override
            public void feedback(Activity activity, CharSequence message) {
                MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
            }

            @Override
            public Icon dnsShortcutIcon(Activity activity) {
                return ShortcutIcons.create(activity, R.drawable.wifi_24px, R.mipmap.ic_launcher);
            }
        };
    }

    /**
     * Applies the styled-dialog font chrome plus selectable message text.
     * Font application mirrors {@link DialogUtil#applyAppFont}; the extra
     * selectable flag comes from the former util-side local copy.
     */
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        DialogUtil.applyAppFont(dialog);
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) message.setTextIsSelectable(true);
    }
}
