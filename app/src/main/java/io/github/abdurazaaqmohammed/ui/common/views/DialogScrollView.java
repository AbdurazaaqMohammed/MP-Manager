package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.widget.ScrollView;

import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

/**
 * ScrollView for dialog layouts whose height must follow the window space left
 * above the keyboard. Use it as the root of a dialog layout in place of a
 * plain ScrollView.
 */
public class DialogScrollView extends ScrollView {
    private final KeyboardUtil.ImeHeightWatcher imeWatcher = KeyboardUtil.createImeWatcher(this);

    public DialogScrollView(Context context) {
        super(context);
        initScrollIndicators(context);
    }

    public DialogScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initScrollIndicators(context);
    }

    public DialogScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initScrollIndicators(context);
    }

    private void initScrollIndicators(Context context) {
        setVerticalScrollBarEnabled(true);
        setScrollbarFadingEnabled(false);
        setScrollBarStyle(SCROLLBARS_INSIDE_OVERLAY);
        setVerticalFadingEdgeEnabled(true);
        int fadePx = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 24f, context.getResources().getDisplayMetrics()));
        setFadingEdgeLength(fadePx);
    }

    @Override
    protected void onAttachedToWindow() {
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
        super.onMeasure(widthMeasureSpec,
                KeyboardUtil.boundedHeightSpec(this, heightMeasureSpec, 1f));
    }
}
