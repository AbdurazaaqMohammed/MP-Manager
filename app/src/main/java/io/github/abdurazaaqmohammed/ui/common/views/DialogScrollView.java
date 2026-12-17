package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ScrollView;

import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

/**
 * ScrollView for dialog layouts whose height must follow the window space left
 * above the keyboard. Use it as the root of a dialog layout in place of a
 * plain ScrollView.
 */
public class DialogScrollView extends ScrollView {
    public DialogScrollView(Context context) {
        super(context);
    }

    public DialogScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public DialogScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec,
                KeyboardUtil.boundedHeightSpec(this, heightMeasureSpec, 1f));
    }
}
