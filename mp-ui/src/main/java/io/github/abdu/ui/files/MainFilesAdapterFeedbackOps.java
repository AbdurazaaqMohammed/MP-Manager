package io.github.abdu.ui.files;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.components.MpFeedback;

// MainFilesArrayAdapter feedback and display-refresh services. Bodies move verbatim from MainFilesArrayAdapter.
public final class MainFilesAdapterFeedbackOps {
    private MainFilesAdapterFeedbackOps() {}

    public static void feedback(MainFilesArrayAdapter host, CharSequence message) {
        if (host.context == null || host.context.isFinishing() || host.context.isDestroyed()) return;
        MpFeedback.show(host.context, message, host.context.findViewById(R.id.bottomBar));
    }

    public static void feedback(MainFilesArrayAdapter host, @androidx.annotation.StringRes int resId) {
        feedback(host, host.context.getString(resId));
    }

    /** Reloads cached row metrics, date format, and permission display after Settings changes. */
    public static void reloadDisplayPrefs(MainFilesArrayAdapter host) {
        host.rowStyle.reload();
        host.iconLoader.reloadDisplayPrefs();
        host.notifyDataSetChanged();
    }

    /** Cancels pending icon/size loads; MainActivity calls this on navigation. */
    public static void cancelIconLoader(MainFilesArrayAdapter host) {
        if (host.iconLoader != null) {
            host.iconLoader.cancel();
        }
    }
}
