package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Renders a single Material 3 pill breadcrumb bar with slanted forward-slash
 * dividers and slanted hit testing for each path segment.
 */
public final class PathBreadcrumbBar extends View {

    /** Immutable breadcrumb item with display label and full filesystem path. */
    public record Segment(@NonNull String label, @NonNull String fullPath) {
    }

    /** Listener notified when the user taps a breadcrumb segment. */
    public interface OnSegmentClickListener {
        void onSegmentClick(@NonNull Segment segment);
    }

    private final List<Segment> segments = new ArrayList<>();
    private final Paint activeFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pressedFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inactiveTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pillRect = new RectF();
    private final Path pillClipPath = new Path();
    private final Path segPolyPath = new Path();

    private final float strokeW;
    private final float padH;
    private final float capExtra;
    private final float minSegW;
    private final float pillH;
    private final float viewH;
    private final float slant;
    private final int touchSlop;

    private float[] segLefts = new float[0];
    private float[] segWidths = new float[0];
    private float[] dividerXs = new float[0];

    private int activeIndex = -1;
    private int pressedIndex = -1;
    private float downX;
    private float downY;
    private @Nullable OnSegmentClickListener listener;

    public PathBreadcrumbBar(@NonNull Context context) {
        this(context, null);
    }

    public PathBreadcrumbBar(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public PathBreadcrumbBar(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setClickable(true);
        setFocusable(true);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        strokeW = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1.1f, dm);
        padH = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 14f, dm);
        capExtra = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 6f, dm);
        minSegW = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 42f, dm);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        int outlineColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOutline, 0xFF747775);
        int activeFillColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorSecondaryContainer, 0xFF2B433F);
        int activeTextColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSecondaryContainer, 0xFFD2EEE9);
        int inactiveTextColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSurface, 0xFFE2E5E8);
        int pressedFillColor = ColorUtils.setAlphaComponent(inactiveTextColor, 0x22);

        activeFillPaint.setStyle(Paint.Style.FILL);
        activeFillPaint.setColor(activeFillColor);

        pressedFillPaint.setStyle(Paint.Style.FILL);
        pressedFillPaint.setColor(pressedFillColor);

        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setStrokeWidth(strokeW);
        outlinePaint.setColor(outlineColor);

        float textSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, dm);
        Typeface base = AppFont.typeface(context);
        if (base == null) {
            base = Typeface.SANS_SERIF;
        }

        activeTextPaint.setColor(activeTextColor);
        activeTextPaint.setTextSize(textSizePx);
        activeTextPaint.setTextAlign(Paint.Align.CENTER);
        activeTextPaint.setTypeface(Typeface.create(base, Typeface.BOLD));

        inactiveTextPaint.setColor(inactiveTextColor);
        inactiveTextPaint.setTextSize(textSizePx);
        inactiveTextPaint.setTextAlign(Paint.Align.CENTER);
        inactiveTextPaint.setTypeface(Typeface.create(base, Typeface.NORMAL));

        Paint.FontMetrics fm = inactiveTextPaint.getFontMetrics();
        float textH = fm.descent - fm.ascent;
        pillH = Math.max(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 40f, dm),
                textH + TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 18f, dm));
        viewH = Math.max(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 48f, dm),
                pillH + TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 8f, dm));
        slant = pillH * 0.275f;
    }

    /** Sets breadcrumb segments, the highlighted index, and the click listener. */
    public void setSegments(@NonNull List<Segment> items, int activeIndex,
                            @Nullable OnSegmentClickListener listener) {
        this.segments.clear();
        this.segments.addAll(items);
        this.activeIndex = (activeIndex >= 0 && activeIndex < items.size()) ? activeIndex : -1;
        this.pressedIndex = -1;
        this.listener = listener;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int count = segments.size();
        if (segLefts.length != count) {
            segLefts = new float[count];
            segWidths = new float[count];
            dividerXs = new float[Math.max(0, count - 1)];
        }
        float x = strokeW * 0.5f;
        for (int i = 0; i < count; i++) {
            Paint paint = (i == activeIndex) ? activeTextPaint : inactiveTextPaint;
            float tw = paint.measureText(segments.get(i).label());
            float w = Math.max(minSegW, tw + padH * 2f);
            if (i == 0) {
                w += capExtra;
            }
            if (i == count - 1) {
                w += capExtra;
            }
            segLefts[i] = x;
            segWidths[i] = w;
            x += w;
            if (i < count - 1) {
                dividerXs[i] = x;
            }
        }
        int desiredW = count == 0 ? 0 : Math.round(x + strokeW * 0.5f);
        int desiredH = Math.round(viewH);
        setMeasuredDimension(
                resolveSize(desiredW, widthMeasureSpec),
                resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        int count = segments.size();
        if (count == 0) {
            return;
        }
        float halfStroke = strokeW * 0.5f;
        float top = (getHeight() - pillH) * 0.5f;
        float bottom = top + pillH;
        pillRect.set(halfStroke, top, getWidth() - halfStroke, bottom);
        float radius = pillH * 0.5f;

        pillClipPath.reset();
        pillClipPath.addRoundRect(pillRect, radius, radius, Path.Direction.CW);

        int save = canvas.save();
        canvas.clipPath(pillClipPath);

        if (activeIndex >= 0 && activeIndex < count) {
            buildSegmentPolygon(activeIndex, count);
            canvas.drawPath(segPolyPath, activeFillPaint);
        }
        if (pressedIndex >= 0 && pressedIndex < count) {
            buildSegmentPolygon(pressedIndex, count);
            canvas.drawPath(segPolyPath, pressedFillPaint);
        }

        float halfSlant = slant * 0.5f;
        for (float divX : dividerXs) {
            canvas.drawLine(divX + halfSlant, pillRect.top - strokeW,
                    divX - halfSlant, pillRect.bottom + strokeW, outlinePaint);
        }

        // Use one FontMetrics baseline so all labels align regardless of descenders.
        Paint.FontMetrics fm = inactiveTextPaint.getFontMetrics();
        float baseline = pillRect.centerY() - (fm.ascent + fm.descent) * 0.5f;
        for (int i = 0; i < count; i++) {
            float cx = segLefts[i] + segWidths[i] * 0.5f;
            if (i == 0 && count > 1) {
                cx += capExtra * 0.25f;
            } else if (i == count - 1 && count > 1) {
                cx -= capExtra * 0.25f;
            }
            Paint textPaint = (i == activeIndex) ? activeTextPaint : inactiveTextPaint;
            canvas.drawText(segments.get(i).label(), cx, baseline, textPaint);
        }
        canvas.restoreToCount(save);

        canvas.drawRoundRect(pillRect, radius, radius, outlinePaint);
    }

    private void buildSegmentPolygon(int index, int count) {
        float halfSlant = slant * 0.5f;
        float leftTop = (index == 0) ? pillRect.left : dividerXs[index - 1] + halfSlant;
        float leftBot = (index == 0) ? pillRect.left : dividerXs[index - 1] - halfSlant;
        float rightTop = (index == count - 1) ? pillRect.right : dividerXs[index] + halfSlant;
        float rightBot = (index == count - 1) ? pillRect.right : dividerXs[index] - halfSlant;
        segPolyPath.reset();
        segPolyPath.moveTo(leftTop, pillRect.top);
        segPolyPath.lineTo(rightTop, pillRect.top);
        segPolyPath.lineTo(rightBot, pillRect.bottom);
        segPolyPath.lineTo(leftBot, pillRect.bottom);
        segPolyPath.close();
    }

    private int hitSegment(float x, float y) {
        int count = segments.size();
        if (count == 0 || x < 0f || x > getWidth() || y < 0f || y > getHeight()) {
            return -1;
        }
        float top = (getHeight() - pillH) * 0.5f;
        float t = pillH > 0f ? Math.max(0f, Math.min(1f, (y - top) / pillH)) : 0.5f;
        for (int i = 0; i < dividerXs.length; i++) {
            float boundaryX = dividerXs[i] + slant * (0.5f - t);
            if (x < boundaryX) {
                return i;
            }
        }
        return count - 1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                downX = event.getX();
                downY = event.getY();
                pressedIndex = hitSegment(downX, downY);
                invalidate();
                return pressedIndex >= 0;
            }
            case MotionEvent.ACTION_MOVE -> {
                if (pressedIndex >= 0) {
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    if (dx * dx + dy * dy > touchSlop * touchSlop) {
                        pressedIndex = -1;
                        invalidate();
                    }
                }
                return pressedIndex >= 0;
            }
            case MotionEvent.ACTION_CANCEL -> {
                if (pressedIndex >= 0) {
                    pressedIndex = -1;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                int idx = pressedIndex;
                pressedIndex = -1;
                invalidate();
                if (idx >= 0 && idx < segments.size()) {
                    performClick();
                    if (listener != null) {
                        listener.onSegmentClick(segments.get(idx));
                    }
                    return true;
                }
                return false;
            }
            default -> {
                return super.onTouchEvent(event);
            }
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        playSoundEffect(SoundEffectConstants.CLICK);
        return true;
    }
}
