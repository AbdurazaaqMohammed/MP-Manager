package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ListView;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

/**
 * Vertical body for {@link DialogListContainer}. Measures all fixed header or
 * footer children first, then gives the designated smart list child (tagged
 * {@value #SMART_LIST_TAG}, or the unique direct RecyclerView/ListView) all
 * remaining height above the keyboard while preserving a usable minimum height.
 */
public class DialogListBody extends LinearLayout {

    public static final String SMART_LIST_TAG = "dialog_smart_list";
    private static final int DEFAULT_MIN_LIST_HEIGHT_DP = 132;

    private int heightBudget;
    private int minListHeightDp = DEFAULT_MIN_LIST_HEIGHT_DP;
    private boolean smartMeasured;

    public DialogListBody(Context context) {
        super(context);
        setOrientation(VERTICAL);
    }

    public DialogListBody(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
    }

    public DialogListBody(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setOrientation(VERTICAL);
    }

    void setHeightBudget(int budget) {
        this.heightBudget = budget;
    }

    public void setMinListHeightDp(int minListHeightDp) {
        this.minListHeightDp = Math.max(48, minListHeightDp);
        requestLayout();
    }

    @Nullable
    private View findSmartListChild() {
        View uniqueList = null;
        int listCount = 0;
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            if (SMART_LIST_TAG.equals(child.getTag())) {
                return child;
            }
            if (child instanceof RecyclerView || child instanceof ListView) {
                uniqueList = child;
                listCount++;
            }
        }
        return listCount == 1 ? uniqueList : null;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        View listChild = findSmartListChild();
        if (heightBudget <= 0 || listChild == null) {
            smartMeasured = false;
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }
        smartMeasured = true;

        int horizPad = getPaddingLeft() + getPaddingRight();
        int vertPad = getPaddingTop() + getPaddingBottom();
        int fixedHeight = vertPad;
        int maxWidth = 0;
        int childState = 0;

        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child == listChild || child.getVisibility() == GONE) continue;
            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            int startM = lp.getMarginStart();
            int endM = lp.getMarginEnd();
            int childWSpec = getChildMeasureSpec(widthMeasureSpec, horizPad + startM + endM, lp.width);
            int childHSpec = lp.height >= 0
                    ? MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY)
                    : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            child.measure(childWSpec, childHSpec);
            fixedHeight += child.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
            maxWidth = Math.max(maxWidth, child.getMeasuredWidth() + startM + endM);
            childState = combineMeasuredStates(childState, child.getMeasuredState());
        }

        LayoutParams listLp = (LayoutParams) listChild.getLayoutParams();
        int listStartM = listLp.getMarginStart();
        int listEndM = listLp.getMarginEnd();
        int listVertMargins = listLp.topMargin + listLp.bottomMargin;
        int remaining = heightBudget - fixedHeight - listVertMargins;
        int minListPx = KeyboardUtil.dp(getContext(), minListHeightDp);
        int listMaxHeight = Math.max(minListPx, remaining);

        int listWSpec = getChildMeasureSpec(widthMeasureSpec, horizPad + listStartM + listEndM, listLp.width);
        int listHSpec = MeasureSpec.makeMeasureSpec(listMaxHeight, MeasureSpec.AT_MOST);
        listChild.measure(listWSpec, listHSpec);

        int totalHeight = fixedHeight + listChild.getMeasuredHeight() + listVertMargins;
        maxWidth = Math.max(maxWidth, listChild.getMeasuredWidth() + listStartM + listEndM) + horizPad;
        childState = combineMeasuredStates(childState, listChild.getMeasuredState());

        setMeasuredDimension(
                resolveSizeAndState(Math.max(maxWidth, getSuggestedMinimumWidth()),
                        widthMeasureSpec, childState),
                resolveSizeAndState(Math.max(totalHeight, getSuggestedMinimumHeight()),
                        heightMeasureSpec, childState << MEASURED_HEIGHT_STATE_SHIFT));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (!smartMeasured) {
            super.onLayout(changed, l, t, r, b);
            return;
        }
        int layoutDir = getLayoutDirection();
        boolean rtl = layoutDir == LAYOUT_DIRECTION_RTL;
        int parentLeft = getPaddingLeft();
        int parentRight = (r - l) - getPaddingRight();
        int availWidth = Math.max(0, parentRight - parentLeft);
        int childTop = getPaddingTop();

        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            int startM = lp.getMarginStart();
            int endM = lp.getMarginEnd();
            int leftM = rtl ? endM : startM;
            int rightM = rtl ? startM : endM;
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();

            int grav = lp.gravity;
            if (grav == -1) grav = Gravity.START | Gravity.TOP;
            int absH = Gravity.getAbsoluteGravity(grav, layoutDir) & Gravity.HORIZONTAL_GRAVITY_MASK;
            int childLeft;
            if (absH == Gravity.CENTER_HORIZONTAL) {
                childLeft = parentLeft + leftM + (availWidth - leftM - rightM - cw) / 2;
            } else if (absH == Gravity.RIGHT) {
                childLeft = parentRight - cw - rightM;
            } else {
                childLeft = parentLeft + leftM;
            }

            childTop += lp.topMargin;
            child.layout(childLeft, childTop, childLeft + cw, childTop + ch);
            childTop += ch + lp.bottomMargin;
        }
    }
}
