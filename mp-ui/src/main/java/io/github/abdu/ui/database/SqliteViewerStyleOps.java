package io.github.abdu.ui.database;

import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.google.android.material.color.MaterialColors;

// SqliteViewerActivity theme color and layout size helpers. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerStyleOps {

    private SqliteViewerStyleOps() {
    }

    static int color(final SqliteViewerActivity host, int attr, int fallback) {
        return MaterialColors.getColor(host.getWindow().getDecorView(), attr, fallback);
    }

    static int dp(final SqliteViewerActivity host, int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    static int match(final SqliteViewerActivity host) {
        return ViewGroup.LayoutParams.MATCH_PARENT;
    }

    static int wrap(final SqliteViewerActivity host) {
        return ViewGroup.LayoutParams.WRAP_CONTENT;
    }

    static LinearLayout.LayoutParams matchWrap(final SqliteViewerActivity host) {
        return new LinearLayout.LayoutParams(match(host), wrap(host));
    }

    static LinearLayout.LayoutParams wrapWrap(final SqliteViewerActivity host) {
        return new LinearLayout.LayoutParams(wrap(host), wrap(host));
    }

    static FrameLayout.LayoutParams matchMatch(final SqliteViewerActivity host) {
        return new FrameLayout.LayoutParams(match(host), match(host));
    }
}
