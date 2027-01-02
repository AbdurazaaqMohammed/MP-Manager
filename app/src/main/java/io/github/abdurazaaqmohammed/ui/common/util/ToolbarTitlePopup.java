package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.ActionMenuView;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.color.MaterialColors;

import java.lang.ref.WeakReference;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Floating popup that temporarily overlays the exact bounds of a {@link Toolbar}
 * to show a full class or resource title without covering editor content below.
 * Quick-tapping the popup copies the full text; holding (even while moving)
 * keeps it pinned to read; lifting after a hold restarts the 3-second timer;
 * tapping outside dismisses it immediately.
 */
public final class ToolbarTitlePopup {

    private static final long AUTO_DISMISS_MS = 3000L;
    private static final float MAX_TEXT_SP = 15f;
    private static final float MIN_TEXT_SP = 9f;
    private static final int MAX_LINES = 2;

    private final WeakReference<Activity> activityRef;
    private final WeakReference<View> anchorRef;
    private final Supplier<CharSequence> textSupplier;
    private final Handler handler = AppExecutors.mainHandler();
    private final int touchSlop;
    private final long longPressTimeout;

    private PopupWindow popup;
    private CharSequence activeFullText;
    private boolean holding;
    private boolean moved;
    private long downTime;
    private float downRawX;
    private float downRawY;
    private boolean toolbarTapCandidate;
    private float toolbarDownX;
    private float toolbarDownY;
    private int shownX;
    private int shownY;
    private int shownWidth;
    private int shownHeight;
    private View.OnLayoutChangeListener toolbarLayoutListener;
    private View.OnAttachStateChangeListener toolbarAttachListener;

    private final Runnable dismissTask = this::dismiss;

    private ToolbarTitlePopup(@NonNull Activity activity,
                              @NonNull View anchor,
                              @NonNull Supplier<CharSequence> textSupplier,
                              boolean attachTouchListener) {
        this.activityRef = new WeakReference<>(activity);
        this.anchorRef = new WeakReference<>(anchor);
        this.textSupplier = textSupplier;
        ViewConfiguration vc = ViewConfiguration.get(activity);
        this.touchSlop = vc.getScaledTouchSlop();
        this.longPressTimeout = ViewConfiguration.getLongPressTimeout();
        if (attachTouchListener && anchor instanceof Toolbar toolbar) {
            toolbar.setOnTouchListener(this::handleToolbarTouch);
        }
        if (activity instanceof LifecycleOwner owner) {
            owner.getLifecycle().addObserver((LifecycleEventObserver) (source, event) -> {
                if (event == Lifecycle.Event.ON_PAUSE
                        || event == Lifecycle.Event.ON_DESTROY) {
                    dismiss();
                }
            });
        }
    }

    /** Attaches a title-area tap handler to {@code toolbar} using dynamic text from {@code textSupplier}. */
    @NonNull
    public static ToolbarTitlePopup attach(@NonNull Activity activity,
                                           @NonNull Toolbar toolbar,
                                           @NonNull Supplier<CharSequence> textSupplier) {
        return new ToolbarTitlePopup(activity, toolbar, textSupplier, true);
    }

    /** Creates a popup anchored over {@code anchor} without overriding its touch listener. */
    @NonNull
    public static ToolbarTitlePopup forAnchor(@NonNull Activity activity,
                                              @NonNull View anchor,
                                              @NonNull Supplier<CharSequence> textSupplier) {
        return new ToolbarTitlePopup(activity, anchor, textSupplier, false);
    }

    private boolean handleToolbarTouch(View v, MotionEvent event) {
        if (!(v instanceof Toolbar toolbar)) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                toolbarTapCandidate = isInTitleArea(toolbar, event.getX());
                toolbarDownX = event.getX();
                toolbarDownY = event.getY();
                return toolbarTapCandidate;
            case MotionEvent.ACTION_MOVE:
                if (toolbarTapCandidate
                        && Math.hypot(event.getX() - toolbarDownX, event.getY() - toolbarDownY) > touchSlop) {
                    toolbarTapCandidate = false;
                }
                return toolbarTapCandidate;
            case MotionEvent.ACTION_UP:
                boolean fire = toolbarTapCandidate;
                toolbarTapCandidate = false;
                if (fire && Math.hypot(event.getX() - toolbarDownX, event.getY() - toolbarDownY) <= touchSlop) {
                    show();
                    return true;
                }
                return fire;
            case MotionEvent.ACTION_CANCEL:
                toolbarTapCandidate = false;
                return false;
            default:
                return false;
        }
    }

    private static boolean isInTitleArea(@NonNull Toolbar toolbar, float x) {
        int leftBound = toolbar.getPaddingLeft();
        int rightBound = toolbar.getWidth() - toolbar.getPaddingRight();
        int mid = toolbar.getWidth() / 2;
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            View child = toolbar.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || child instanceof TextView) continue;
            if (child instanceof ImageButton) {
                int center = (child.getLeft() + child.getRight()) / 2;
                if (center < mid) leftBound = Math.max(leftBound, child.getRight());
                else rightBound = Math.min(rightBound, child.getLeft());
            } else if (child instanceof ActionMenuView || child instanceof ViewGroup) {
                int center = (child.getLeft() + child.getRight()) / 2;
                if (center > mid) rightBound = Math.min(rightBound, child.getLeft());
                else leftBound = Math.max(leftBound, child.getRight());
            }
        }
        return x >= leftBound && x <= rightBound && rightBound > leftBound;
    }

    public void show() {
        Activity activity = activityRef.get();
        View anchor = anchorRef.get();
        if (activity == null || anchor == null
                || activity.isFinishing() || activity.isDestroyed()
                || !anchor.isAttachedToWindow()) {
            return;
        }
        CharSequence raw = textSupplier.get();
        if (TextUtils.isEmpty(raw)) return;
        int width = anchor.getWidth();
        int height = anchor.getHeight();
        if (width <= 0 || height <= 0) return;

        dismiss();
        activeFullText = raw;

        int padH = dp(activity, 12);
        int padV = dp(activity, 4);
        int availW = Math.max(1, width - padH * 2);
        int availH = Math.max(1, height - padV * 2);

        FrameLayout container = new FrameLayout(activity);
        container.setPaddingRelative(padH, padV, padH, padV);
        int bgColor = ThemeRegistry.elevatedSurfaceColor(activity);
        int strokeColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY);
        int textColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setStroke(Math.max(1, dp(activity, 1)), strokeColor);
        container.setBackground(bg);

        TextView tv = new TextView(activity);
        tv.setTextColor(textColor);
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        tv.setIncludeFontPadding(false);
        tv.setText(raw);
        AppFont.applyTo(tv);
        fitText(tv, raw, availW, availH, activity);

        container.addView(tv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        container.setOnTouchListener((v, event) -> handlePopupTouch(event));

        PopupWindow window = new PopupWindow(container, width, height, false);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setOutsideTouchable(true);
        window.setClippingEnabled(true);
        window.setElevation(dp(activity, 4));
        window.setOnDismissListener(() -> {
            handler.removeCallbacks(dismissTask);
            detachWindowWatchers();
            holding = false;
            moved = false;
            if (popup == window) {
                popup = null;
                activeFullText = null;
            }
        });

        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        shownX = loc[0];
        shownY = loc[1];
        shownWidth = width;
        shownHeight = height;
        popup = window;
        try {
            window.showAtLocation(anchor, Gravity.NO_GRAVITY, loc[0], loc[1]);
            attachWindowWatchers(anchor);
            scheduleDismiss();
        } catch (Exception ignored) {
            popup = null;
            activeFullText = null;
        }
    }

    private void attachWindowWatchers(@NonNull View anchor) {
        detachWindowWatchers();
        toolbarLayoutListener = (v, l, t, r, b, ol, ot, or, ob) -> {
            if (popup == null) return;
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            if (v.getWidth() != shownWidth || v.getHeight() != shownHeight
                    || loc[0] != shownX || loc[1] != shownY) {
                dismiss();
            }
        };
        toolbarAttachListener = new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                dismiss();
            }
        };
        anchor.addOnLayoutChangeListener(toolbarLayoutListener);
        anchor.addOnAttachStateChangeListener(toolbarAttachListener);
    }

    private void detachWindowWatchers() {
        View anchor = anchorRef.get();
        if (anchor != null) {
            if (toolbarLayoutListener != null) {
                anchor.removeOnLayoutChangeListener(toolbarLayoutListener);
            }
            if (toolbarAttachListener != null) {
                anchor.removeOnAttachStateChangeListener(toolbarAttachListener);
            }
        }
        toolbarLayoutListener = null;
        toolbarAttachListener = null;
    }

    private boolean handlePopupTouch(@NonNull MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                holding = true;
                moved = false;
                downTime = event.getEventTime();
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                handler.removeCallbacks(dismissTask);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!moved && Math.hypot(event.getRawX() - downRawX, event.getRawY() - downRawY) > touchSlop) {
                    moved = true;
                }
                // Keep pinned while the finger stays down, even after moving.
                handler.removeCallbacks(dismissTask);
                return true;
            case MotionEvent.ACTION_UP:
                holding = false;
                long elapsed = event.getEventTime() - downTime;
                if (!moved && elapsed < longPressTimeout) {
                    Activity activity = activityRef.get();
                    CharSequence toCopy = activeFullText;
                    dismiss();
                    if (activity != null && !TextUtils.isEmpty(toCopy)) {
                        CopyUtil.copyToClipboard(activity, toCopy);
                    }
                } else {
                    scheduleDismiss();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                holding = false;
                scheduleDismiss();
                return true;
            default:
                return true;
        }
    }

    private void fitText(@NonNull TextView tv, @NonNull CharSequence text,
                         int availW, int availH, @NonNull Activity activity) {
        float maxPx = sp(activity, MAX_TEXT_SP);
        float minPx = sp(activity, MIN_TEXT_SP);
        TextPaint paint = new TextPaint(tv.getPaint());

        float chosenPx;
        boolean fits;
        if (fitsInside(tv, paint, text, availW, availH, maxPx)) {
            chosenPx = maxPx;
            fits = true;
        } else if (!fitsInside(tv, paint, text, availW, availH, minPx)) {
            chosenPx = minPx;
            fits = false;
        } else {
            float lo = minPx;
            float hi = maxPx;
            for (int i = 0; i < 8 && (hi - lo) > 0.5f; i++) {
                float mid = (lo + hi) * 0.5f;
                if (fitsInside(tv, paint, text, availW, availH, mid)) lo = mid;
                else hi = mid;
            }
            chosenPx = lo;
            fits = true;
        }

        tv.setSingleLine(false);
        tv.setHorizontallyScrolling(false);
        tv.setMaxLines(MAX_LINES);
        tv.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        if (fits) {
            tv.setEllipsize(null);
            tv.setText(text);
        } else {
            // Trim only the start so both lines at MIN_TEXT_SP stay filled; copy still uses full text.
            tv.setEllipsize(null);
            tv.setText(ellipsizeStartForTwoLines(tv, paint, text, availW, availH, chosenPx));
        }
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, chosenPx);
    }

    private static CharSequence ellipsizeStartForTwoLines(@NonNull TextView tv,
                                                          @NonNull TextPaint paint,
                                                          @NonNull CharSequence text,
                                                          int availW, int availH,
                                                          float sizePx) {
        int len = text.length();
        int lo = 1;
        int hi = len;
        CharSequence best = "…";
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int start = mid;
            if (start < len && Character.isLowSurrogate(text.charAt(start))) start++;
            CharSequence candidate = "…" + text.subSequence(start, len);
            if (fitsInside(tv, paint, candidate, availW, availH, sizePx)) {
                best = candidate;
                hi = mid - 1;
            } else {
                lo = mid + 1;
            }
        }
        return best;
    }

    private static boolean fitsInside(@NonNull TextView tv, @NonNull TextPaint paint,
                                      @NonNull CharSequence text, int availW, int availH, float sizePx) {
        paint.setTextSize(sizePx);
        StaticLayout layout = StaticLayout.Builder
                .obtain(text, 0, text.length(), paint, availW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
                .setBreakStrategy(tv.getBreakStrategy())
                .setHyphenationFrequency(tv.getHyphenationFrequency())
                .setIncludePad(false)
                .setMaxLines(Integer.MAX_VALUE)
                .build();
        if (layout.getLineCount() > MAX_LINES || layout.getHeight() > availH + 1) return false;
        for (int i = 0; i < layout.getLineCount(); i++) {
            if (layout.getLineWidth(i) > availW + 0.5f) return false;
        }
        return true;
    }

    private void scheduleDismiss() {
        handler.removeCallbacks(dismissTask);
        if (!holding && popup != null) {
            handler.postDelayed(dismissTask, AUTO_DISMISS_MS);
        }
    }

    public void dismiss() {
        handler.removeCallbacks(dismissTask);
        detachWindowWatchers();
        holding = false;
        moved = false;
        PopupWindow current = popup;
        popup = null;
        activeFullText = null;
        if (current != null) {
            try {
                if (current.isShowing()) current.dismiss();
            } catch (Exception ignored) {
            }
        }
    }

    private static int dp(@NonNull Activity activity, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics()));
    }

    private static float sp(@NonNull Activity activity, float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, value, activity.getResources().getDisplayMetrics());
    }
}
