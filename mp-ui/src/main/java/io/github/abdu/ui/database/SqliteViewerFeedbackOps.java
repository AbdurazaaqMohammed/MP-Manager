package io.github.abdu.ui.database;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.components.MpFeedback;

// SqliteViewerActivity bottom bar feedback helpers. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerFeedbackOps {

    private SqliteViewerFeedbackOps() {
    }

    static void feedback(final SqliteViewerActivity host, CharSequence message) {
        if (host.isFinishing() || host.isDestroyed()) return;
        MpFeedback.show(host, message, host.findViewById(R.id.bottomBar));
    }

    static void feedback(final SqliteViewerActivity host, @androidx.annotation.StringRes int resId) {
        feedback(host, host.getString(resId));
    }
}
