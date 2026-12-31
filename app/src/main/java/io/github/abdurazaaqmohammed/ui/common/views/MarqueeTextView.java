package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.TransformationMethod;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.accessibility.AccessibilityManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.text.TextDirectionHeuristicsCompat;
import androidx.core.widget.TextViewCompat;

import io.github.abdurazaaqmohammed.app.UiPortsPrefs;

/**
 * Single-line text view with custom horizontal marquee scrolling at 45 dp/s (+50% over
 * stock {@link android.widget.TextView}) and hardware-accelerated fading edges.
 * <p>
 * Runs only while {@code marqueeActive} is enabled and the view is attached, shown, and
 * visible in its window; uses {@link #postDelayed(Runnable, long)} during the initial pause
 * so zero animation frames execute when idle or off-screen.
 */
public class MarqueeTextView extends AppCompatTextView {

    private static final float SPEED_DP_PER_SEC = 45f;
    private static final long START_DELAY_MS = 850L;
    private static final float FADING_EDGE_DP = 12f;
    private static final float MIN_GAP_DP = 24f;
    private static final long MAX_FRAME_DT_MS = 64L;
    private static final int DEFAULT_MAX_CYCLES = 1;

    private final float speedPxPerMs;
    private final float minGapPx;

    private int maxCycles = DEFAULT_MAX_CYCLES;
    private int completedCycles;
    private boolean marqueeActive;
    private boolean scrolling;
    private boolean waitingStart;
    private float scrollOffsetPx;
    private long lastFrameTimeMs;
    // Reduced-motion / touch-exploration gate (§8.58): refreshed on attach.
    private boolean motionSuppressed;
    private boolean tightAutoSize;
    private float baseTextSizePx = -1f;

    @Nullable
    private CharSequence cachedMeasuredText;
    private float cachedMeasuredTextSize = -1f;
    @Nullable
    private Typeface cachedMeasuredTypeface;
    private float cachedTextWidth = -1f;

    private final Runnable startRunnable = () -> {
        waitingStart = false;
        if (!canScrollNow()) {
            return;
        }
        scrolling = true;
        lastFrameTimeMs = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    };

    public MarqueeTextView(@NonNull Context context) {
        this(context, null);
    }

    public MarqueeTextView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, android.R.attr.textViewStyle);
    }

    public MarqueeTextView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;
        this.speedPxPerMs = SPEED_DP_PER_SEC * density / 1000f;
        this.minGapPx = MIN_GAP_DP * density;
        this.motionSuppressed = computeMotionSuppressed(context);
        configureForMarquee();
    }

    /**
     * True when scrolling must stay off: the system animator-duration scale is
     * 0 (animations disabled / reduced motion) or touch exploration (screen
     * reader) is active, so auto-scrolling text never fights the user.
     */
    public static boolean computeMotionSuppressed(Context context) {
        try {
            float scale = Settings.Global.getFloat(context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            if (scale == 0f) return true;
        } catch (Exception ignored) {
        }
        AccessibilityManager manager = (AccessibilityManager)
                context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        return manager != null && manager.isTouchExplorationEnabled();
    }

    public void configureForMarquee() {
        float density = getResources().getDisplayMetrics().density;
        if (baseTextSizePx <= 0f) {
            baseTextSizePx = getTextSize();
        }
        setEllipsize(TextUtils.TruncateAt.END);
        setFadingEdgeLength(Math.round(FADING_EDGE_DP * density));
        // Never activate native TextView$Marquee alongside custom scrolling.
        setSelected(false);
        if (UiPortsPrefs.uiPrefs().smallerFontInTightButtons()) {
            refreshTightButtonMode();
        } else {
            setSingleLine(true);
            setMaxLines(1);
            setHorizontalFadingEdgeEnabled(true);
            refreshTightButtonMode();
        }
    }

    /**
     * When "Smaller font in tight buttons" is enabled, stops marquee scrolling,
     * disables horizontal scrolling (required for Android auto-size to measure
     * against the real view width), and auto-sizes down to 8sp on one line.
     */
    private void refreshTightButtonMode() {
        boolean smaller = UiPortsPrefs.uiPrefs().smallerFontInTightButtons();
        if (smaller) {
            if (!tightAutoSize) {
                if (baseTextSizePx <= 0f) baseTextSizePx = getTextSize();
                tightAutoSize = true;
                stopAndReset();
                setHorizontalFadingEdgeEnabled(false);
                // setSingleLine(true) enables horizontallyScrolling, which makes
                // TextView auto-size measure against VERY_WIDE instead of view width.
                setSingleLine(false);
                setHorizontallyScrolling(false);
                setMaxLines(1);
                setEllipsize(TextUtils.TruncateAt.END);
                int maxPx = Math.round(baseTextSizePx);
                int minPx = Math.max(1, Math.round(TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_SP, 8f, getResources().getDisplayMetrics())));
                if (maxPx > minPx) {
                    TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                            this, minPx, maxPx, 1, TypedValue.COMPLEX_UNIT_PX);
                }
            }
        } else if (tightAutoSize) {
            tightAutoSize = false;
            TextViewCompat.setAutoSizeTextTypeWithDefaults(
                    this, TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE);
            if (baseTextSizePx > 0f) {
                super.setTextSize(TypedValue.COMPLEX_UNIT_PX, baseTextSizePx);
            }
            setSingleLine(true);
            setMaxLines(1);
            setEllipsize(TextUtils.TruncateAt.END);
            setHorizontalFadingEdgeEnabled(true);
        }
    }

    public void setMaxCycles(int maxCycles) {
        this.maxCycles = Math.max(1, maxCycles);
        this.completedCycles = 0;
        if (marqueeActive && canScrollNow()) {
            scheduleStartIfNeeded();
        }
    }

    public void setMarqueeActive(boolean active) {
        if (this.marqueeActive == active) {
            if (active && !scrolling && !waitingStart && completedCycles < maxCycles && canScrollNow()) {
                scheduleStartIfNeeded();
            }
            return;
        }
        this.marqueeActive = active;
        if (active) {
            motionSuppressed = computeMotionSuppressed(getContext());
            refreshTightButtonMode();
            resetScroll();
            scheduleStartIfNeeded();
            invalidate();
        } else {
            stopAndReset();
        }
    }

    public void setTextPreservingMarquee(@Nullable CharSequence text, boolean active) {
        if (!TextUtils.equals(getText(), text)) {
            stopAndReset();
            setText(text);
        }
        setMarqueeActive(active);
    }

    private boolean canScrollNow() {
        return marqueeActive
                && !motionSuppressed
                && !tightAutoSize
                && completedCycles < maxCycles
                && isAttachedToWindow()
                && getWindowVisibility() == VISIBLE
                && getVisibility() == VISIBLE
                && isShown()
                && needsScroll();
    }

    private void scheduleStartIfNeeded() {
        if (waitingStart || scrolling || !canScrollNow()) {
            return;
        }
        waitingStart = true;
        removeCallbacks(startRunnable);
        postDelayed(startRunnable, START_DELAY_MS);
    }

    private void resetScroll() {
        removeCallbacks(startRunnable);
        waitingStart = false;
        scrolling = false;
        completedCycles = 0;
        scrollOffsetPx = 0f;
        lastFrameTimeMs = 0L;
    }

    private void stopAndReset() {
        boolean hadOffset = scrollOffsetPx != 0f || scrolling || waitingStart;
        resetScroll();
        if (hadOffset) {
            invalidate();
        }
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter);
        cachedTextWidth = -1f;
        // Super constructor calls setText before field initializers run.
        if (startRunnable != null) {
            if (marqueeActive) {
                resetScroll();
                scheduleStartIfNeeded();
            } else {
                stopAndReset();
            }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw) {
            if (marqueeActive) {
                resetScroll();
                scheduleStartIfNeeded();
            } else {
                stopAndReset();
            }
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        motionSuppressed = computeMotionSuppressed(getContext());
        refreshTightButtonMode();
        if (marqueeActive && !tightAutoSize
                && getWindowVisibility() == VISIBLE && getVisibility() == VISIBLE) {
            scheduleStartIfNeeded();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAndReset();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && marqueeActive && getVisibility() == VISIBLE) {
            scheduleStartIfNeeded();
        } else {
            stopAndReset();
        }
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && isShown() && marqueeActive && getWindowVisibility() == VISIBLE) {
            scheduleStartIfNeeded();
        } else if (visibility != VISIBLE || !isShown()) {
            stopAndReset();
        }
    }

    @NonNull
    private CharSequence getDisplayText() {
        CharSequence raw = getText();
        if (raw == null) {
            return "";
        }
        TransformationMethod tm = getTransformationMethod();
        if (tm != null) {
            CharSequence transformed = tm.getTransformation(raw, this);
            if (transformed != null) {
                return transformed;
            }
        }
        return raw;
    }

    private int getAvailableTextWidth() {
        return getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
    }

    private float getMeasuredTextWidth(@NonNull CharSequence displayText) {
        TextPaint paint = getPaint();
        float textSize = paint.getTextSize();
        Typeface typeface = paint.getTypeface();
        if (cachedTextWidth >= 0f
                && cachedMeasuredTextSize == textSize
                && cachedMeasuredTypeface == typeface
                && TextUtils.equals(cachedMeasuredText, displayText)) {
            return cachedTextWidth;
        }
        cachedMeasuredText = displayText;
        cachedMeasuredTextSize = textSize;
        cachedMeasuredTypeface = typeface;
        cachedTextWidth = paint.measureText(displayText, 0, displayText.length());
        return cachedTextWidth;
    }

    private boolean needsScroll() {
        int avail = getAvailableTextWidth();
        if (avail <= 0) {
            return false;
        }
        CharSequence displayText = getDisplayText();
        return displayText.length() > 0 && getMeasuredTextWidth(displayText) > avail + 0.5f;
    }

    private boolean isTextRtl(@NonNull CharSequence text) {
        boolean layoutRtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        return (layoutRtl ? TextDirectionHeuristicsCompat.FIRSTSTRONG_RTL : TextDirectionHeuristicsCompat.FIRSTSTRONG_LTR)
                .isRtl(text, 0, text.length());
    }

    @Override
    protected float getLeftFadingEdgeStrength() {
        if (!marqueeActive || tightAutoSize || completedCycles >= maxCycles || !needsScroll()) {
            return 0f;
        }
        boolean rtl = isTextRtl(getDisplayText());
        return rtl ? 1f : (scrollOffsetPx > 0f ? 1f : 0f);
    }

    @Override
    protected float getRightFadingEdgeStrength() {
        if (!marqueeActive || tightAutoSize || completedCycles >= maxCycles || !needsScroll()) {
            return 0f;
        }
        boolean rtl = isTextRtl(getDisplayText());
        return rtl ? (scrollOffsetPx > 0f ? 1f : 0f) : 1f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!marqueeActive || motionSuppressed || tightAutoSize || completedCycles >= maxCycles || !needsScroll()) {
            super.onDraw(canvas);
            return;
        }

        CharSequence displayText = getDisplayText();
        Drawable[] drawables = getCompoundDrawables();
        int compoundTop = getCompoundPaddingTop();
        int vspace = getHeight() - compoundTop - getCompoundPaddingBottom();

        Drawable left = drawables[0];
        if (left != null) {
            canvas.save();
            canvas.translate(getPaddingLeft(), compoundTop + (vspace - left.getBounds().height()) / 2f);
            left.draw(canvas);
            canvas.restore();
        }
        Drawable right = drawables[2];
        if (right != null) {
            canvas.save();
            canvas.translate(
                    getWidth() - getPaddingRight() - right.getBounds().width(),
                    compoundTop + (vspace - right.getBounds().height()) / 2f);
            right.draw(canvas);
            canvas.restore();
        }

        int clipLeft = getCompoundPaddingLeft();
        int clipRight = getWidth() - getCompoundPaddingRight();
        int availWidth = clipRight - clipLeft;
        float textWidth = getMeasuredTextWidth(displayText);
        float gap = Math.max(minGapPx, availWidth / 3f);
        float loopLen = textWidth + gap;

        TextPaint paint = getPaint();
        paint.setColor(getCurrentTextColor());
        paint.drawableState = getDrawableState();

        int baseline = getBaseline();
        if (baseline < 0) {
            TextPaint.FontMetricsInt fm = paint.getFontMetricsInt();
            baseline = compoundTop + (vspace - (fm.descent - fm.ascent)) / 2 - fm.ascent;
        }

        boolean rtl = isTextRtl(displayText);
        canvas.save();
        canvas.clipRect(clipLeft, 0, clipRight, getHeight());
        if (!rtl) {
            float x1 = clipLeft - scrollOffsetPx;
            canvas.drawText(displayText, 0, displayText.length(), x1, baseline, paint);
            float x2 = x1 + loopLen;
            if (x2 < clipRight) {
                canvas.drawText(displayText, 0, displayText.length(), x2, baseline, paint);
            }
        } else {
            float x1 = (clipRight - textWidth) + scrollOffsetPx;
            canvas.drawText(displayText, 0, displayText.length(), x1, baseline, paint);
            float x2 = x1 - loopLen;
            if (x2 + textWidth > clipLeft) {
                canvas.drawText(displayText, 0, displayText.length(), x2, baseline, paint);
            }
        }
        canvas.restore();

        if (scrolling) {
            long now = SystemClock.uptimeMillis();
            long dt = now - lastFrameTimeMs;
            lastFrameTimeMs = now;
            if (dt > MAX_FRAME_DT_MS) {
                dt = MAX_FRAME_DT_MS;
            }
            if (dt > 0L) {
                scrollOffsetPx += dt * speedPxPerMs;
            }
            if (scrollOffsetPx >= loopLen) {
                scrollOffsetPx = 0f;
                scrolling = false;
                completedCycles++;
                if (completedCycles < maxCycles) {
                    scheduleStartIfNeeded();
                } else {
                    invalidate();
                }
            } else {
                postInvalidateOnAnimation();
            }
        }
    }
}
