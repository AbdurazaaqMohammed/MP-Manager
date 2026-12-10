package io.github.abdurazaaqmohammed.ui.common.util;

import android.text.TextUtils;
import android.widget.TextView;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.ui.common.views.MarqueeTextView;

/**
 * Configures smooth single-line horizontal marquee scrolling on {@link TextView} labels
 * and ties execution strictly to drawer visibility so no Choreographer callbacks run
 * while the drawer is closed or the Activity is paused/stopped.
 */
public final class MarqueeTextHelper {

    private static final float FADING_EDGE_DP = 12f;

    private MarqueeTextHelper() {
    }

    public static void configure(@Nullable TextView tv) {
        if (tv == null) return;
        if (tv instanceof MarqueeTextView mtv) {
            mtv.configureForMarquee();
            return;
        }
        tv.setSingleLine(true);
        tv.setHorizontallyScrolling(true);
        tv.setMarqueeRepeatLimit(-1);
        tv.setHorizontalFadingEdgeEnabled(true);
        tv.setFadingEdgeLength(Math.round(FADING_EDGE_DP * tv.getResources().getDisplayMetrics().density));
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setSelected(false);
    }

    public static void setActive(@Nullable TextView tv, boolean active) {
        if (tv == null) return;
        if (tv instanceof MarqueeTextView mtv) {
            mtv.setMarqueeActive(active);
            return;
        }
        if (active) {
            if (tv.getEllipsize() != TextUtils.TruncateAt.MARQUEE) {
                tv.setEllipsize(TextUtils.TruncateAt.MARQUEE);
            }
            if (!tv.isSelected()) {
                tv.setSelected(true);
            }
        } else {
            if (tv.isSelected()) {
                tv.setSelected(false);
            }
            if (tv.getEllipsize() != TextUtils.TruncateAt.END) {
                tv.setEllipsize(TextUtils.TruncateAt.END);
            }
        }
    }

    public static void setTextPreservingMarquee(@Nullable TextView tv,
                                                @Nullable CharSequence text,
                                                boolean active) {
        if (tv == null) return;
        if (tv instanceof MarqueeTextView mtv) {
            mtv.setTextPreservingMarquee(text, active);
            return;
        }
        if (!TextUtils.equals(tv.getText(), text)) {
            if (tv.isSelected()) {
                tv.setSelected(false);
            }
            tv.setText(text);
        }
        setActive(tv, active);
    }
}
