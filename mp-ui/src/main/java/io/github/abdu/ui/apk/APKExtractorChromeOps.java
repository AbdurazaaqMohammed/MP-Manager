// APKExtractorActivity dialog chrome. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;

import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.misc.AppExecutors;
import androidx.appcompat.app.AlertDialog;

public final class APKExtractorChromeOps {
    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    public static void applyDialogChrome(AlertDialog dialog) {
        DialogUtil.applyAppFont(dialog);
    }

    public static void styleAlertDialog(APKExtractorActivity host, AlertDialog ad) {
        AppExecutors.runOnUiIfAlive(host, () -> {
            ad.show();
            DialogUtil.keepButtonsHorizontal(ad);
            applyDialogChrome(ad);
        });
    }
}
