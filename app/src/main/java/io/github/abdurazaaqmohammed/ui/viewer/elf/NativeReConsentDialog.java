package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.ReNativeDetail;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/**
 * First-use download consent prompt and anchored feedback for the native RE
 * libraries. The dialog body moved verbatim from
 * {@code ReNativeDetail.ensureLibrariesAtEntry} so re/ keeps no ui.* imports;
 * the load and decision logic stays on the re/ side.
 */
public final class NativeReConsentDialog {

    private NativeReConsentDialog() {}

    /**
     * Shows the consent prompt. {@code onAccept} starts the verified
     * download; {@code onDecline} runs on the negative button and on
     * dialog cancel.
     */
    public static void show(Activity activity, String sizeLabel,
                            Runnable onAccept, Runnable onDecline) {
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(activity)
                .setTitle(activity.getString(R.string.re_native_download_title))
                .setMessage(activity.getString(R.string.re_native_download_message, sizeLabel))
                .setNegativeButton(activity.getString(R.string.re_native_continue_without),
                        (d, which) -> onDecline.run())
                .setPositiveButton(activity.getString(R.string.download),
                        (d, which) -> onAccept.run()));
        dialog.setOnCancelListener(d -> onDecline.run());
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    // Anchored at the host bottom bar when the host has one; hosts
    // without one fall through to MpFeedback's unanchored path.
    public static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    /** Entry gate adapter that routes re/ callbacks to this dialog. */
    public static ReNativeDetail.EntryUi entryUi(Activity activity) {
        return new ReNativeDetail.EntryUi() {
            @Override
            public void showConsent(String sizeLabel,
                                    Runnable onAccept, Runnable onDecline) {
                NativeReConsentDialog.show(activity, sizeLabel, onAccept, onDecline);
            }

            @Override
            public void feedback(CharSequence message) {
                NativeReConsentDialog.feedback(activity, message);
            }
        };
    }
}