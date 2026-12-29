package io.github.abdurazaaqmohammed.feature.files;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Draggable fast-scroll thumb and section bubble overlaid on the unified
 * settings {@link NestedScrollView}. Displays the current major section and
 * subsection on a single compact line (e.g. {@code Files · Folders}) while the
 * user drags the thumb.
 */
public final class UnifiedSettingsFastScroller {

    private static final String TAG_SECTION_HEADER = "section_header";
    private static final String TAG_SUBSECTION_HEADER = "subsection_header";
    private static final long HIDE_DELAY_MS = 1500L;
    private static final long FADE_IN_MS = 120L;
    private static final long FADE_OUT_MS = 220L;

    private static final class SectionMark {
        final int top;
        final String label;

        SectionMark(int top, String label) {
            this.top = top;
            this.label = label;
        }
    }

    private final FrameLayout host;
    private final NestedScrollView scrollView;
    private final LinearLayout contentColumn;
    private final ThumbView thumbView;
    private final TextView labelBubble;
    private final List<SectionMark> marks = new ArrayList<>();

    private final float density;
    private final int thumbHitWidth;
    private final int thumbHitHeight;
    private final int trackPaddingTop;
    private final int trackPaddingBottom;
    private final int bubbleGapEnd;
    private final int probeOffset;

    private boolean dragging;
    private float dragStartRawY;
    private float dragStartThumbY;
    private boolean thumbVisible;
    private boolean marksDirty = true;
    private boolean bubbleAlignPosted;
    private String lastLabel = "";
    private boolean detached;

    private final Runnable hideThumbRunnable = this::fadeOutThumb;
    private final View.OnLayoutChangeListener layoutListener =
            (v, l, t, r, b, ol, ot, or, ob) -> onLayoutChanged();

    public UnifiedSettingsFastScroller(@NonNull FrameLayout host,
                                       @NonNull NestedScrollView scrollView,
                                       @NonNull LinearLayout contentColumn) {
        this.host = host;
        this.scrollView = scrollView;
        this.contentColumn = contentColumn;

        Context ctx = host.getContext();
        density = ctx.getResources().getDisplayMetrics().density;
        thumbHitWidth = dp(36);
        thumbHitHeight = dp(56);
        trackPaddingTop = dp(8);
        trackPaddingBottom = dp(8);
        bubbleGapEnd = dp(40);
        probeOffset = dp(72);

        int idleColor = ColorUtils.setAlphaComponent(
                MaterialColors.getColor(ctx,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF888888),
                170);
        int activeColor = MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorPrimary, 0xFF6750A4);
        int onPrimary = MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOnPrimary, 0xFFFFFFFF);

        thumbView = new ThumbView(ctx, density, idleColor, activeColor);
        thumbView.setVisibility(View.INVISIBLE);
        thumbView.setAlpha(0f);
        thumbView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams thumbLp = new FrameLayout.LayoutParams(
                thumbHitWidth, thumbHitHeight, Gravity.END | Gravity.TOP);
        host.addView(thumbView, thumbLp);

        labelBubble = new TextView(ctx);
        labelBubble.setSingleLine(true);
        labelBubble.setEllipsize(TextUtils.TruncateAt.END);
        labelBubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        AppFont.applyTo(labelBubble);
        labelBubble.setTypeface(labelBubble.getTypeface(), android.graphics.Typeface.BOLD);
        labelBubble.setTextColor(onPrimary);
        labelBubble.setPaddingRelative(dp(14), dp(8), dp(14), dp(8));
        labelBubble.setElevation(dp(4));
        labelBubble.setVisibility(View.INVISIBLE);
        labelBubble.setAlpha(0f);
        labelBubble.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(18));
        bg.setColor(activeColor);
        labelBubble.setBackground(bg);

        FrameLayout.LayoutParams bubbleLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.TOP);
        bubbleLp.setMarginEnd(bubbleGapEnd);
        bubbleLp.setMarginStart(dp(16));
        host.addView(labelBubble, bubbleLp);

        attachListeners();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachListeners() {
        scrollView.setOnScrollChangeListener(
                (NestedScrollView.OnScrollChangeListener) (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                    if (detached || dragging) return;
                    if (scrollY == oldScrollY) return;
                    if (scrollRange() <= 0) {
                        hideImmediately();
                        return;
                    }
                    positionThumb(scrollY);
                    showThumb();
                    scheduleFadeOut();
                });

        scrollView.addOnLayoutChangeListener(layoutListener);
        contentColumn.addOnLayoutChangeListener(layoutListener);

        thumbView.setOnTouchListener((v, ev) -> {
            if (detached) return false;
            int range = scrollRange();
            if (range <= 0) {
                hideImmediately();
                return false;
            }
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    dragging = true;
                    dragStartRawY = ev.getRawY();
                    dragStartThumbY = thumbView.getTranslationY();
                    thumbView.removeCallbacks(hideThumbRunnable);
                    thumbView.setActive(true);
                    showThumb();
                    requestDisallowIntercept(true);
                    scrollView.stopNestedScroll();
                    scrollView.fling(0);
                    rebuildMarks();
                    if (updateBubble(scrollView.getScrollY())) {
                        showBubble();
                    }
                    return true;
                }
                case MotionEvent.ACTION_MOVE -> {
                    if (!dragging) return false;
                    float track = usableTrack();
                    float nextThumbY = clamp(
                            dragStartThumbY + (ev.getRawY() - dragStartRawY),
                            trackPaddingTop,
                            trackPaddingTop + track);
                    float fraction = track > 0f ? (nextThumbY - trackPaddingTop) / track : 0f;
                    int targetY = Math.round(fraction * range);
                    thumbView.setTranslationY(nextThumbY);
                    scrollView.scrollTo(0, targetY);
                    updateBubble(targetY);
                    return true;
                }
                case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!dragging) return false;
                    dragging = false;
                    thumbView.setActive(false);
                    requestDisallowIntercept(false);
                    fadeOutBubble();
                    scheduleFadeOut();
                    return true;
                }
                default -> {
                    return false;
                }
            }
        });
    }

    public void detach() {
        detached = true;
        thumbView.removeCallbacks(hideThumbRunnable);
        thumbView.animate().cancel();
        labelBubble.animate().cancel();
        scrollView.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener) null);
        scrollView.removeOnLayoutChangeListener(layoutListener);
        contentColumn.removeOnLayoutChangeListener(layoutListener);
    }

    public void invalidateSections() {
        marksDirty = true;
    }

    private void onLayoutChanged() {
        if (detached) return;
        marksDirty = true;
        int maxBubbleWidth = host.getWidth() - bubbleGapEnd - dp(16);
        if (maxBubbleWidth > 0) {
            labelBubble.setMaxWidth(maxBubbleWidth);
        }
        int range = scrollRange();
        if (range <= 0) {
            hideImmediately();
        } else if (thumbVisible || dragging) {
            positionThumb(scrollView.getScrollY());
            if (dragging) {
                rebuildMarks();
                updateBubble(scrollView.getScrollY());
            }
        }
    }

    private void requestDisallowIntercept(boolean disallow) {
        ViewParent parent = thumbView.getParent();
        if (parent != null) parent.requestDisallowInterceptTouchEvent(disallow);
        scrollView.requestDisallowInterceptTouchEvent(disallow);
    }

    private int scrollRange() {
        return Math.max(0, contentColumn.getHeight() - scrollView.getHeight());
    }

    private float usableTrack() {
        return Math.max(1f, host.getHeight() - trackPaddingTop - trackPaddingBottom - thumbHitHeight);
    }

    private void positionThumb(int scrollY) {
        int range = scrollRange();
        float fraction = range > 0 ? clamp(scrollY / (float) range, 0f, 1f) : 0f;
        thumbView.setTranslationY(trackPaddingTop + fraction * usableTrack());
    }

    private void showThumb() {
        thumbView.removeCallbacks(hideThumbRunnable);
        thumbView.animate().cancel();
        if (!thumbVisible || thumbView.getVisibility() != View.VISIBLE) {
            thumbVisible = true;
            thumbView.setVisibility(View.VISIBLE);
            thumbView.animate().alpha(1f).setDuration(FADE_IN_MS).start();
        } else if (thumbView.getAlpha() < 1f) {
            thumbView.animate().alpha(1f).setDuration(FADE_IN_MS).start();
        }
    }

    private void scheduleFadeOut() {
        thumbView.removeCallbacks(hideThumbRunnable);
        thumbView.postDelayed(hideThumbRunnable, HIDE_DELAY_MS);
    }

    private void fadeOutThumb() {
        if (detached || dragging) return;
        thumbView.animate().cancel();
        thumbView.animate()
                .alpha(0f)
                .setDuration(FADE_OUT_MS)
                .withEndAction(() -> {
                    if (!dragging && !detached) {
                        thumbVisible = false;
                        thumbView.setVisibility(View.INVISIBLE);
                    }
                })
                .start();
    }

    private void showBubble() {
        labelBubble.animate().cancel();
        if (labelBubble.getVisibility() != View.VISIBLE) {
            labelBubble.setVisibility(View.VISIBLE);
        }
        labelBubble.animate().alpha(1f).setDuration(FADE_IN_MS).start();
    }

    private void fadeOutBubble() {
        labelBubble.animate().cancel();
        labelBubble.animate()
                .alpha(0f)
                .setDuration(FADE_OUT_MS)
                .withEndAction(() -> {
                    if (!dragging && !detached) {
                        labelBubble.setVisibility(View.INVISIBLE);
                    }
                })
                .start();
    }

    private void hideImmediately() {
        dragging = false;
        thumbVisible = false;
        thumbView.removeCallbacks(hideThumbRunnable);
        thumbView.animate().cancel();
        labelBubble.animate().cancel();
        thumbView.setActive(false);
        thumbView.setAlpha(0f);
        thumbView.setVisibility(View.INVISIBLE);
        labelBubble.setAlpha(0f);
        labelBubble.setVisibility(View.INVISIBLE);
    }

    private void rebuildMarks() {
        marks.clear();
        for (int i = 0; i < contentColumn.getChildCount(); i++) {
            View section = contentColumn.getChildAt(i);
            if (section == null || section.getVisibility() != View.VISIBLE) continue;
            if (!(section instanceof ViewGroup sectionGroup)) continue;

            String mainTitle = findSectionHeaderText(sectionGroup);
            if (!TextUtils.isEmpty(mainTitle)) {
                marks.add(new SectionMark(topRelativeToContent(section), mainTitle));
            }
            collectSubHeaders(sectionGroup, mainTitle);
        }
        marksDirty = false;
    }

    private String findSectionHeaderText(ViewGroup section) {
        for (int i = 0; i < section.getChildCount(); i++) {
            View child = section.getChildAt(i);
            if (child instanceof TextView tv
                    && TAG_SECTION_HEADER.equals(tv.getTag())
                    && tv.getVisibility() == View.VISIBLE) {
                CharSequence text = tv.getText();
                if (!TextUtils.isEmpty(text)) return text.toString().trim();
            }
        }
        return "";
    }

    private void collectSubHeaders(ViewGroup group, String mainTitle) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE) continue;
            if (child instanceof TextView tv && TAG_SUBSECTION_HEADER.equals(tv.getTag())) {
                CharSequence raw = tv.getText();
                if (!TextUtils.isEmpty(raw)) {
                    String sub = raw.toString().trim();
                    String combined = formatCombined(mainTitle, sub);
                    marks.add(new SectionMark(topRelativeToContent(tv), combined));
                }
            } else if (child instanceof ViewGroup nested) {
                collectSubHeaders(nested, mainTitle);
            }
        }
    }

    private static String formatCombined(String mainTitle, String subTitle) {
        if (TextUtils.isEmpty(mainTitle)) return subTitle;
        if (TextUtils.isEmpty(subTitle) || subTitle.equalsIgnoreCase(mainTitle)) return mainTitle;
        return mainTitle + " \u00B7 " + subTitle;
    }

    private int topRelativeToContent(View view) {
        int top = 0;
        View cur = view;
        while (cur != null && cur != contentColumn) {
            top += cur.getTop();
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return top;
    }

    private boolean updateBubble(int scrollY) {
        if (marksDirty) rebuildMarks();
        String label = resolveLabel(scrollY);
        if (TextUtils.isEmpty(label)) {
            if (labelBubble.getVisibility() == View.VISIBLE) {
                labelBubble.setVisibility(View.INVISIBLE);
            }
            return false;
        }
        if (!label.equals(lastLabel)) {
            lastLabel = label;
            labelBubble.setText(label);
        }
        positionBubble();
        return true;
    }

    private String resolveLabel(int scrollY) {
        if (marks.isEmpty()) return "";
        int probe = scrollY + probeOffset;
        String active = marks.get(0).label;
        for (int i = 0; i < marks.size(); i++) {
            SectionMark mark = marks.get(i);
            if (mark.top <= probe) {
                active = mark.label;
            } else {
                break;
            }
        }
        return active;
    }

    private void positionBubble() {
        if (detached) return;
        int bubbleH = labelBubble.getHeight();
        if (bubbleH <= 0) {
            bubbleH = thumbHitHeight;
            if (!bubbleAlignPosted) {
                bubbleAlignPosted = true;
                labelBubble.post(() -> {
                    bubbleAlignPosted = false;
                    positionBubble();
                });
            }
        }
        float center = thumbView.getTranslationY() + thumbHitHeight * 0.5f;
        float maxY = Math.max(trackPaddingTop, host.getHeight() - trackPaddingBottom - bubbleH);
        labelBubble.setTranslationY(clamp(center - bubbleH * 0.5f, trackPaddingTop, maxY));
    }

    private int dp(int value) {
        return Math.round(value * density);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Slim rounded pill centered vertically inside a wider touch target on the END edge. */
    private static final class ThumbView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float density;
        private final int idleColor;
        private final int activeColor;
        private boolean active;

        ThumbView(Context context, float density, int idleColor, int activeColor) {
            super(context);
            this.density = density;
            this.idleColor = idleColor;
            this.activeColor = activeColor;
            paint.setColor(idleColor);
        }

        void setActive(boolean active) {
            if (this.active == active) return;
            this.active = active;
            paint.setColor(active ? activeColor : idleColor);
            invalidate();
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float pillW = (active ? 7f : 5f) * density;
            float pillH = 44f * density;
            float edgeInset = 4f * density;
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            float left = rtl ? edgeInset : w - edgeInset - pillW;
            float top = (h - pillH) * 0.5f;
            rect.set(left, top, left + pillW, top + pillH);
            float radius = pillW * 0.5f;
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
    }
}
