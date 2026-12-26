package io.github.abdurazaaqmohammed.ui.common.util;

import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.widget.TextViewCompat;

import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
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
        tv.setMarqueeRepeatLimit(1);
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
        // Native fallback flips ellipsize to MARQUEE and selects the view;
        // under reduced motion / touch exploration / tight-button auto-size,
        // stay on the static END ellipsis (full text remains in getText()).
        if (active && (MarqueeTextView.computeMotionSuppressed(tv.getContext())
                || UiPrefs.smallerFontInTightButtons(tv.getContext()))) {
            active = false;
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

    /**
     * Applies "Smaller font in tight buttons" to standard {@link TextView}
     * menu buttons: when enabled, switches to single-line auto-sizing down to
     * 8sp; when disabled, restores the original maxLines and text size.
     */
    public static void applyTightButtonText(@Nullable TextView tv,
                                            int defaultMaxLines,
                                            float baseTextSizePx) {
        if (tv == null) return;
        if (UiPrefs.smallerFontInTightButtons(tv.getContext())) {
            // setSingleLine(true) turns on horizontal scrolling, preventing
            // TextView auto-size from shrinking against the real view width.
            tv.setSingleLine(false);
            tv.setHorizontallyScrolling(false);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            int maxPx = Math.round(baseTextSizePx);
            int minPx = Math.max(1, Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP, 8f, tv.getResources().getDisplayMetrics())));
            if (maxPx > minPx) {
                TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                        tv, minPx, maxPx, 1, TypedValue.COMPLEX_UNIT_PX);
            }
        } else {
            TextViewCompat.setAutoSizeTextTypeWithDefaults(
                    tv, TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE);
            tv.setSingleLine(defaultMaxLines == 1);
            tv.setHorizontallyScrolling(defaultMaxLines == 1);
            tv.setMaxLines(defaultMaxLines);
            tv.setEllipsize(defaultMaxLines == 1 ? TextUtils.TruncateAt.END : null);
            if (baseTextSizePx > 0f) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, baseTextSizePx);
            }
        }
    }
}
