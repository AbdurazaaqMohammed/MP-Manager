package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

/**
 * Bounded scroll wrapper for dialogs that contain fixed controls plus a single
 * scrollable list child inside {@link DialogListBody}. When the space above the
 * keyboard fits the headers and a usable list, headers stay pinned and only the
 * list scrolls; on very short screens or in landscape with the keyboard open,
 * the wrapper scrolls seamlessly so nothing is clipped or crushed.
 */
public class DialogListContainer extends NestedScrollView {

    private static final float DEFAULT_SCREEN_FRACTION = 0.85f;

    private final KeyboardUtil.ImeHeightWatcher imeWatcher = KeyboardUtil.createImeWatcher(this);
    private float screenFraction = DEFAULT_SCREEN_FRACTION;

    public DialogListContainer(@NonNull Context context) {
        super(context);
        initScrollIndicators(context);
    }

    public DialogListContainer(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        initScrollIndicators(context);
    }

    public DialogListContainer(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initScrollIndicators(context);
    }

    private void initScrollIndicators(Context context) {
        setFillViewport(false);
        // Do not force vertical scrollbars on NestedScrollView without initialized
        // scrollbar drawables from XML, which throws NPE in View.onDrawScrollBars.
        setVerticalFadingEdgeEnabled(true);
        int fadePx = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 24f, context.getResources().getDisplayMetrics()));
        setFadingEdgeLength(fadePx);
    }

    public void setScreenFraction(float fraction) {
        this.screenFraction = fraction > 0f && fraction <= 1f ? fraction : DEFAULT_SCREEN_FRACTION;
        requestLayout();
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        imeWatcher.attach();
    }

    @Override
    protected void onDetachedFromWindow() {
        imeWatcher.detach();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int cap = Math.round(getResources().getDisplayMetrics().heightPixels * screenFraction);
        int minViewport = Math.min(KeyboardUtil.dp(getContext(), 48), Math.max(1, cap));
        int budget = KeyboardUtil.availableContentHeight(
                this, heightMeasureSpec, screenFraction, minViewport);
        if (getChildCount() > 0 && getChildAt(0) instanceof DialogListBody body) {
            body.setHeightBudget(budget);
        }
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(budget, MeasureSpec.AT_MOST));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        int maxScroll = getChildCount() > 0
                ? Math.max(0, getChildAt(0).getHeight() - (getHeight() - getPaddingTop() - getPaddingBottom()))
                : 0;
        if (getScrollY() > maxScroll) {
            scrollTo(getScrollX(), maxScroll);
        }
    }
}
