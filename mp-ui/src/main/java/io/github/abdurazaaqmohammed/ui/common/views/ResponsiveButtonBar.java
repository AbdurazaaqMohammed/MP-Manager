package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Horizontal button row that adapts automatically when system font scaling
 * or long translations exceed the available width, wrapping buttons cleanly
 * onto balanced secondary rows instead of clipping or crushing text.
 */
public class ResponsiveButtonBar extends ViewGroup {

    private int horizontalGapPx;
    private int verticalGapPx;
    private boolean alignEnd;
    private boolean fillRowWidth = true;

    private final List<List<View>> rows = new ArrayList<>();
    private final List<Integer> rowHeights = new ArrayList<>();
    private final List<Integer> rowWidths = new ArrayList<>();

    public ResponsiveButtonBar(Context context) {
        this(context, null);
    }

    public ResponsiveButtonBar(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ResponsiveButtonBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        int defaultGap = getResources().getDimensionPixelSize(R.dimen.mp_space_sm);
        horizontalGapPx = defaultGap;
        verticalGapPx = defaultGap;
        if (attrs != null) {
            TypedArray ta = context.obtainStyledAttributes(attrs, new int[]{android.R.attr.gravity});
            try {
                int gravity = ta.getInt(0, Gravity.NO_GRAVITY);
                int hGravity = gravity & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK;
                int absGravity = gravity & Gravity.HORIZONTAL_GRAVITY_MASK;
                if (hGravity == Gravity.END || absGravity == Gravity.RIGHT) {
                    alignEnd = true;
                    fillRowWidth = false;
                }
            } finally {
                ta.recycle();
            }
        }
    }

    public void setAlignEnd(boolean alignEnd) {
        this.alignEnd = alignEnd;
        this.fillRowWidth = !alignEnd;
        requestLayout();
    }

    public void setFillRowWidth(boolean fillRowWidth) {
        this.fillRowWidth = fillRowWidth;
        requestLayout();
    }

    public void setGapsDp(int horizontalGapDp, int verticalGapDp) {
        this.horizontalGapPx = dp(horizontalGapDp);
        this.verticalGapPx = dp(verticalGapDp);
        requestLayout();
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int padH = getPaddingLeft() + getPaddingRight();
        int padV = getPaddingTop() + getPaddingBottom();
        int availWidth = widthMode == MeasureSpec.UNSPECIFIED
                ? Integer.MAX_VALUE / 2
                : Math.max(0, widthSize - padH);

        rows.clear();
        rowHeights.clear();
        rowWidths.clear();

        List<View> currentRow = new ArrayList<>();
        int currentWidth = 0;

        int childWidthSpec = availWidth == Integer.MAX_VALUE / 2
                ? MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                : MeasureSpec.makeMeasureSpec(availWidth, MeasureSpec.AT_MOST);
        int childHeightSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);

        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;

            child.measure(childWidthSpec, childHeightSpec);
            int w = child.getMeasuredWidth();

            int needed = currentRow.isEmpty() ? w : (currentWidth + horizontalGapPx + w);
            if (!currentRow.isEmpty() && needed > availWidth) {
                rows.add(currentRow);
                currentRow = new ArrayList<>();
                currentWidth = 0;
            }
            if (!currentRow.isEmpty()) currentWidth += horizontalGapPx;
            currentRow.add(child);
            currentWidth += w;
        }
        if (!currentRow.isEmpty()) {
            rows.add(currentRow);
        }

        int totalHeight = padV;
        int maxRowWidth = 0;
        boolean expandRows = fillRowWidth && availWidth < Integer.MAX_VALUE / 2 && widthMode == MeasureSpec.EXACTLY;

        for (int r = 0; r < rows.size(); r++) {
            List<View> row = rows.get(r);
            int count = row.size();
            int gaps = Math.max(0, count - 1) * horizontalGapPx;
            int sumNatural = 0;
            for (View c : row) sumNatural += c.getMeasuredWidth();

            if (expandRows && count > 0) {
                int extra = Math.max(0, availWidth - gaps - sumNatural);
                int perChildExtra = extra / count;
                int remainder = extra % count;
                for (int cIdx = 0; cIdx < count; cIdx++) {
                    View c = row.get(cIdx);
                    int targetW = Math.min(availWidth,
                            c.getMeasuredWidth() + perChildExtra + (cIdx < remainder ? 1 : 0));
                    c.measure(MeasureSpec.makeMeasureSpec(targetW, MeasureSpec.EXACTLY), childHeightSpec);
                }
            }

            int rowMaxH = 0;
            int finalRowW = gaps;
            for (View c : row) {
                rowMaxH = Math.max(rowMaxH, c.getMeasuredHeight());
                finalRowW += c.getMeasuredWidth();
            }

            if (rowMaxH > 0) {
                for (View c : row) {
                    if (c.getMeasuredHeight() != rowMaxH) {
                        c.measure(
                                MeasureSpec.makeMeasureSpec(c.getMeasuredWidth(), MeasureSpec.EXACTLY),
                                MeasureSpec.makeMeasureSpec(rowMaxH, MeasureSpec.EXACTLY));
                    }
                }
            }

            rowHeights.add(rowMaxH);
            rowWidths.add(finalRowW);
            maxRowWidth = Math.max(maxRowWidth, finalRowW);
            totalHeight += rowMaxH;
            if (r > 0) totalHeight += verticalGapPx;
        }

        int resolvedW = widthMode == MeasureSpec.EXACTLY
                ? widthSize
                : resolveSize(maxRowWidth + padH, widthMeasureSpec);
        int resolvedH = resolveSize(totalHeight, heightMeasureSpec);
        setMeasuredDimension(resolvedW, resolvedH);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int contentLeft = getPaddingLeft();
        int contentRight = (r - l) - getPaddingRight();
        int contentWidth = Math.max(0, contentRight - contentLeft);
        int top = getPaddingTop();

        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<View> row = rows.get(rowIndex);
            int rowH = rowHeights.get(rowIndex);
            int rowW = rowWidths.get(rowIndex);

            if (!rtl) {
                int x = alignEnd ? Math.max(contentLeft, contentRight - rowW) : contentLeft;
                for (View child : row) {
                    int cw = child.getMeasuredWidth();
                    int ch = child.getMeasuredHeight();
                    int cy = top + (rowH - ch) / 2;
                    child.layout(x, cy, x + cw, cy + ch);
                    x += cw + horizontalGapPx;
                }
            } else {
                int rightEdge = alignEnd
                        ? Math.min(contentRight, contentLeft + rowW)
                        : contentRight;
                if (alignEnd && rowW <= contentWidth) {
                    rightEdge = contentLeft + rowW;
                }
                int xRight = rightEdge;
                for (View child : row) {
                    int cw = child.getMeasuredWidth();
                    int ch = child.getMeasuredHeight();
                    int cy = top + (rowH - ch) / 2;
                    child.layout(xRight - cw, cy, xRight, cy + ch);
                    xRight -= cw + horizontalGapPx;
                }
            }
            top += rowH + verticalGapPx;
        }
    }
}
