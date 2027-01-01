package io.github.abdurazaaqmohammed.ui.editor.diff;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.difflib.text.DiffRow;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackEditorColors;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * Right-edge diff overview minimap and draggable fast-scroll slider for {@link RecyclerView}-backed
 * diff views (such as Unified mode in {@link CompareTextActivity} and {@link CompareDexActivity}).
 */
public class DiffMinimapScrollerView extends View {

    public static final int MINIMAP_BUCKETS = DiffMinimapMath.MINIMAP_BUCKETS;

    private final int[] buckets = new int[MINIMAP_BUCKETS];
    private final Paint trackBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint();
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF thumbRect = new RectF();

    private final float stripWidthPx;
    private final float minThumbHeightPx;
    private final float thumbCornerPx;
    private final float thumbPaddingPx;
    private final int insertColor;
    private final int deleteColor;
    private final int changeColor;
    private final int thumbIdleColor;
    private final int thumbDragColor;

    @Nullable
    private RecyclerView attachedRecycler;
    private boolean dragging = false;
    private float dragAnchorOffset = 0f;
    private float dragFraction = 0f;
    private int itemCount = 0;

    private final RecyclerView.OnScrollListener scrollListener = new RecyclerView.OnScrollListener() {
        @Override
        public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
            if (!dragging) {
                postInvalidateOnAnimation();
            }
        }
    };

    public DiffMinimapScrollerView(@NonNull Context context) {
        this(context, null);
    }

    public DiffMinimapScrollerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public DiffMinimapScrollerView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        stripWidthPx = dp(context, 10f);
        minThumbHeightPx = dp(context, 28f);
        thumbCornerPx = dp(context, 4f);
        thumbPaddingPx = dp(context, 1f);

        int surface = ThemeRegistry.elevatedSurfaceColor(context);
        boolean darkTheme = ThemePackEditorColors.isColorDark(surface);
        if (darkTheme) {
            trackBgPaint.setColor(0xFF141518);
            thumbIdleColor = 0x55FFFFFF;
            thumbDragColor = 0x88FFFFFF;
            insertColor = 0xFF3FB950;
            deleteColor = 0xFFE5534B;
            changeColor = 0xFF4C8ED9;
        } else {
            trackBgPaint.setColor(0xFFE9EBEE);
            thumbIdleColor = 0x4D000000;
            thumbDragColor = 0x80000000;
            insertColor = 0xFF2E7D32;
            deleteColor = 0xFFD32F2F;
            changeColor = 0xFF2176D2;
        }
    }

    private static float dp(Context context, float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }

    /** Attaches this minimap scroller to {@code recyclerView} to synchronize scrolling. */
    public void attach(@NonNull RecyclerView recyclerView) {
        if (this.attachedRecycler == recyclerView) return;
        if (this.attachedRecycler != null) {
            this.attachedRecycler.removeOnScrollListener(scrollListener);
        }
        this.attachedRecycler = recyclerView;
        recyclerView.addOnScrollListener(scrollListener);
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (this.attachedRecycler != null) {
            this.attachedRecycler.removeOnScrollListener(scrollListener);
        }
        super.onDetachedFromWindow();
    }

    /** Rebuilds the diff marker buckets from the ordered visible diff tags. */
    public void setDiffTags(@Nullable List<DiffRow.Tag> tags) {
        this.itemCount = tags == null ? 0 : tags.size();
        DiffMinimapMath.populateBuckets(toMarkerKinds(tags), buckets, insertColor, deleteColor, changeColor);
        if (!dragging) {
            dragFraction = 0f;
        }
        invalidate();
        if (attachedRecycler != null && itemCount > 0) {
            attachedRecycler.post(this::invalidate);
        }
    }

    public static void populateBuckets(@Nullable List<DiffRow.Tag> tags,
                                       @NonNull int[] bucketsOut,
                                       int insertColor,
                                       int deleteColor,
                                       int changeColor) {
        DiffMinimapMath.populateBuckets(toMarkerKinds(tags), bucketsOut, insertColor, deleteColor, changeColor);
    }

    @Nullable
    private static List<DiffMinimapMath.MarkerKind> toMarkerKinds(@Nullable List<DiffRow.Tag> tags) {
        if (tags == null || tags.isEmpty()) return null;
        List<DiffMinimapMath.MarkerKind> kinds = new ArrayList<>(tags.size());
        for (DiffRow.Tag tag : tags) {
            if (tag == null || tag == DiffRow.Tag.EQUAL) {
                kinds.add(DiffMinimapMath.MarkerKind.NONE);
            } else {
                kinds.add(switch (tag) {
                    case INSERT -> DiffMinimapMath.MarkerKind.INSERT;
                    case DELETE -> DiffMinimapMath.MarkerKind.DELETE;
                    default -> DiffMinimapMath.MarkerKind.CHANGE;
                });
            }
        }
        return kinds;
    }

    public static float clampFraction(float fraction) {
        return DiffMinimapMath.clampFraction(fraction);
    }

    public static int targetAdapterPosition(float fraction, int itemCount) {
        return DiffMinimapMath.targetAdapterPosition(fraction, itemCount);
    }

    public static float computeThumbHeight(float trackHeight, int scrollExtent, int scrollRange, float minThumbHeight) {
        return DiffMinimapMath.computeThumbHeight(trackHeight, scrollExtent, scrollRange, minThumbHeight);
    }

    private boolean isScrollable() {
        if (attachedRecycler == null || itemCount <= 0) return false;
        return attachedRecycler.computeVerticalScrollRange() > attachedRecycler.computeVerticalScrollExtent();
    }

    private float resolveScrollFraction() {
        if (dragging) return dragFraction;
        if (attachedRecycler == null) return 0f;
        int range = attachedRecycler.computeVerticalScrollRange();
        int extent = attachedRecycler.computeVerticalScrollExtent();
        int maxOffset = Math.max(0, range - extent);
        if (maxOffset <= 0) return 0f;
        int offset = Math.max(0, attachedRecycler.computeVerticalScrollOffset());
        return clampFraction((float) offset / maxOffset);
    }

    private float currentThumbHeight(int viewHeight) {
        if (attachedRecycler == null) return Math.min(viewHeight, minThumbHeightPx);
        return computeThumbHeight(
                viewHeight,
                attachedRecycler.computeVerticalScrollExtent(),
                attachedRecycler.computeVerticalScrollRange(),
                minThumbHeightPx);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || itemCount <= 0) return;

        float stripLeft = Math.max(0f, w - stripWidthPx);
        canvas.drawRect(stripLeft, 0f, w, h, trackBgPaint);

        float bucketH = Math.max(2f, (float) h / MINIMAP_BUCKETS);
        for (int b = 0; b < MINIMAP_BUCKETS; b++) {
            int color = buckets[b];
            if (color != 0) {
                markerPaint.setColor(color);
                float y = (float) b * h / MINIMAP_BUCKETS;
                canvas.drawRect(stripLeft + 1f, y, w - 1f, y + bucketH, markerPaint);
            }
        }

        if (isScrollable()) {
            float thumbH = currentThumbHeight(h);
            float frac = resolveScrollFraction();
            float thumbTop = frac * Math.max(0f, h - thumbH);
            thumbRect.set(
                    stripLeft + thumbPaddingPx,
                    thumbTop + thumbPaddingPx,
                    w - thumbPaddingPx,
                    Math.min(h - thumbPaddingPx, thumbTop + thumbH - thumbPaddingPx));
            thumbPaint.setColor(dragging ? thumbDragColor : thumbIdleColor);
            canvas.drawRoundRect(thumbRect, thumbCornerPx, thumbCornerPx, thumbPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (attachedRecycler == null || !isScrollable()) {
            return false;
        }
        int h = Math.max(1, getHeight());
        int action = event.getActionMasked();
        float touchY = event.getY();

        if (action == MotionEvent.ACTION_DOWN) {
            dragging = true;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            float thumbH = currentThumbHeight(h);
            float currentTop = resolveCurrentNonDragTop(h, thumbH);
            float hitSlop = thumbPaddingPx * 6f;
            if (touchY >= currentTop - hitSlop && touchY <= currentTop + thumbH + hitSlop) {
                dragAnchorOffset = touchY - currentTop;
            } else {
                dragAnchorOffset = thumbH * 0.5f;
            }
            updateDrag(touchY, h, thumbH);
            return true;
        }

        if (dragging) {
            if (action == MotionEvent.ACTION_MOVE) {
                float thumbH = currentThumbHeight(h);
                updateDrag(touchY, h, thumbH);
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                invalidate();
                return true;
            }
        }
        return false;
    }

    private float resolveCurrentNonDragTop(int h, float thumbH) {
        dragging = false;
        float frac = resolveScrollFraction();
        dragging = true;
        return frac * Math.max(0f, h - thumbH);
    }

    private void updateDrag(float touchY, int viewHeight, float thumbHeight) {
        float travel = Math.max(1f, viewHeight - thumbHeight);
        dragFraction = clampFraction((touchY - dragAnchorOffset) / travel);
        scrollToFraction(dragFraction);
        invalidate();
    }

    private void scrollToFraction(float frac) {
        if (attachedRecycler == null || itemCount <= 0) return;
        RecyclerView.LayoutManager lm = attachedRecycler.getLayoutManager();
        if (frac >= 0.995f) {
            attachedRecycler.scrollToPosition(itemCount - 1);
            return;
        }
        int targetPos = targetAdapterPosition(frac, itemCount);
        if (lm instanceof LinearLayoutManager linearLm) {
            linearLm.scrollToPositionWithOffset(targetPos, 0);
        } else {
            attachedRecycler.scrollToPosition(targetPos);
        }
    }
}
