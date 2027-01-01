package io.github.abdurazaaqmohammed.ui.system.appops;

import android.os.Bundle;
import android.view.View;
import androidx.core.widget.NestedScrollView;

/** Retains the scroll position until asynchronous content can reach it. */
final class AppOpsDetailScrollState {
    private static final String KEY = "app_ops_detail_scroll_y";
    private final NestedScrollView scroll;
    private int pendingY;

    AppOpsDetailScrollState(NestedScrollView scroll, Bundle state) {
        this.scroll = scroll;
        pendingY = state == null ? -1 : state.getInt(KEY, -1);
        scroll.setSaveEnabled(false);
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(this::restore);
    }

    void save(Bundle state) {
        state.putInt(KEY, pendingY >= 0 ? pendingY : scroll.getScrollY());
    }

    private void restore() {
        if (pendingY < 0 || scroll.getChildCount() == 0) return;
        View content = scroll.getChildAt(0);
        int range = content.getHeight() - scroll.getHeight()
                + scroll.getPaddingTop() + scroll.getPaddingBottom();
        if (range < pendingY) return;
        int target = pendingY;
        pendingY = -1;
        scroll.scrollTo(0, target);
    }
}
