// ArscEditorPlusActivity density conversion and transient feedback helpers. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class ArscPlusFeedbackOps {

    private ArscPlusFeedbackOps() {
    }

    public static int dp(ArscEditorPlusActivity host, int v) {
        return (int) (v * host.getResources().getDisplayMetrics().density);
    }

    public static void feedback(ArscEditorPlusActivity host, CharSequence message) {
        if (host.isFinishing() || host.isDestroyed()) return;
        MpFeedback.show(host, message, host.findViewById(R.id.bottomBar));
    }

    public static void feedback(ArscEditorPlusActivity host, @androidx.annotation.StringRes int resId) {
        feedback(host, host.getString(resId));
    }
}
