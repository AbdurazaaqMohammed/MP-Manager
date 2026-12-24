package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;


import android.graphics.Rect;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import androidx.annotation.NonNull;
import androidx.core.view.GestureDetectorCompat;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;


public class SwipeTouchListener implements View.OnTouchListener {

    private static final float SWIPE_SLOP_DP = 16f;
    private static final float SWIPE_CONFIRM_DP = 60f;

    /**
     * The row may follow the finger only this far. MT Manager's swipe
     * selection reads as a compact gesture: a quarter of the row is enough
     * feedback, and pulling further must not slide the row into the next pane.
     */
    private static final float SWIPE_MAX_FRACTION = 0.25f;

    /**
     * A confirmed swipe only ticks the row by this much before settling back.
     * The previous 1.15x confirmation threshold (69dp) read as a full-row
     * slide; a few dp keeps the feedback noticeable without moving content
     * into the neighbouring column.
     */
    private static final float SWIPE_NUDGE_DP = 5f;
    private static final long SWIPE_NUDGE_MS = 50L;
    private static final long SWIPE_SETTLE_MS = 110L;
    private static final long SWIPE_CANCEL_MS = 140L;

    private final GestureDetectorCompat gestureDetector;
    private final View.OnClickListener originalClickListener;
    private final View.OnLongClickListener originalLongClickListener;
    private final int position;
    private final PositionSource positionSource;

    private Object arrayAdapter;
    private int pane;

    public interface PositionSource {
        int currentPosition();
    }

    /**
     * Selecting the already-active pane re-applies its path to the header.
     * That restarts the marquee and can flash a compressed/ellipsized form
     * even though the location did not change, so only switch when needed.
     */
    static boolean shouldSelectPane(int activePane, int rowPane) {
        return activePane != rowPane;
    }

    private final float swipeSlopPx;
    private final float swipeConfirmPx;
    private final float swipeNudgePx;

    private float initialX;
    private float initialY;
    private boolean isSwiping;
    private boolean gestureHandled;

    private boolean swipeDecided;
    private float parentXSign = 1f;
    private final MainActivity context;
    /** Row view currently touched; needed for the long-press haptic feedback. */
    private View touchView;

    public SwipeTouchListener(MainActivity context,
                              View.OnClickListener clickListener,
                              View.OnLongClickListener longClickListener,
                              int position,
                              Object arrayAdapter, int pane) {
        this(context, clickListener, longClickListener, null, position, arrayAdapter, pane);
    }

    /**
     * Variant that resolves the row position at event time. Recycling a row no
     * longer needs a new detector, so one can be built per row view instead of
     * one per bind.
     */
    public SwipeTouchListener(MainActivity context,
                              View.OnClickListener clickListener,
                              View.OnLongClickListener longClickListener,
                              PositionSource positionSource,
                              Object arrayAdapter, int pane) {
        this(context, clickListener, longClickListener, positionSource, RecyclerView.NO_POSITION, arrayAdapter, pane);
    }

    private SwipeTouchListener(MainActivity context,
                               View.OnClickListener clickListener,
                               View.OnLongClickListener longClickListener,
                               PositionSource positionSource,
                               int position,
                               Object arrayAdapter, int pane) {
        this.originalClickListener = clickListener;
        this.originalLongClickListener = longClickListener;
        this.position = position;
        this.positionSource = positionSource;
        this.context = context;
        this.arrayAdapter = arrayAdapter;
        this.pane = pane;

        float density = context.getResources().getDisplayMetrics().density;
        swipeSlopPx = SWIPE_SLOP_DP * density;
        swipeConfirmPx = SWIPE_CONFIRM_DP * density;
        swipeNudgePx = SWIPE_NUDGE_DP * density;

        gestureDetector = new GestureDetectorCompat(context,
                new GestureDetector.SimpleOnGestureListener() {

                    @Override
                    public boolean onSingleTapUp(@NonNull MotionEvent e) {
                        if (shouldSelectPane(context.shownPane(), pane)) {
                            context.setCurrentPane(pane);
                        }
                        if (!isSwiping) {
                            MainFilesArrayAdapter live = liveAdapter();
                            int pos = resolvePosition();
                            if (live != null && live.isMultiSelectMode()) {
                                if (pos != RecyclerView.NO_POSITION) live.handleMultiSelect(pos);
                            } else if (live != null && pos > 0
                                    && UiPrefs.iconTapTogglesSelection(context)
                                    && isOverIcon(e)) {
                                // Optional icon-tap selection: icon toggles, name opens.
                                // Read at tap time so Settings changes apply immediately.
                                live.handleMultiSelect(pos);
                            } else {
                                originalClickListener.onClick(null);
                            }
                            gestureHandled = true;
                            return true;
                        }
                        return false;
                    }

                    @Override
                    public void onLongPress(@NonNull MotionEvent e) {
                        if (shouldSelectPane(context.shownPane(), pane)) {
                            context.setCurrentPane(pane);
                        }
                        if (!isSwiping) {
                            if (touchView != null) {
                                Haptics.perform(touchView,
                                        Haptics.Event.LONG_PRESS);
                            }
                            originalLongClickListener.onLongClick(touchView);
                        }
                    }
                });
    }

    /** True when the tap landed on the row's icon area (incl. badge/pin overlays). */
    private boolean isOverIcon(MotionEvent e) {
        View row = touchView;
        if (row == null) return false;
        View icon = row.findViewById(R.id.fileIcon);
        if (icon == null) return false;
        Rect rect = new Rect();
        if (!icon.getGlobalVisibleRect(rect)) return false;
        return rect.contains((int) e.getRawX(), (int) e.getRawY());
    }

    private int resolvePosition() {
        if (positionSource != null) {
            try {
                return positionSource.currentPosition();
            } catch (Exception ignored) {
                return RecyclerView.NO_POSITION;
            }
        }
        return position;
    }

    /**
     * A recycled row view keeps its detector, but the adapter it drives is a
     * different instance on every folder change. Rebinding here keeps swipes and
     * taps acting on the adapter that is actually on screen.
     */
    public void rebind(Object arrayAdapter, int pane) {
        this.arrayAdapter = arrayAdapter;
        this.pane = pane;
    }

    private MainFilesArrayAdapter liveAdapter() {
        return arrayAdapter instanceof MainFilesArrayAdapter a ? a : null;
    }

    /**
     * Null-safe requestDisallowInterceptTouchEvent. A row can be detached from
     * its parent mid-gesture when the list refreshes under the finger; the
     * detached view has no parent, and the raw call would throw.
     */
    private static void requestDisallowIntercept(View v, boolean disallow) {
        ViewParent parent = v.getParent();
        if (parent != null) parent.requestDisallowInterceptTouchEvent(disallow);
    }

    @Override
    public boolean onTouch(View v, MotionEvent event) {
        // Taps and long-presses select here; MainActivity commits completed
        // scrolls. Cancelled back/drawer gestures must never switch panes.
        gestureDetector.onTouchEvent(event);

        switch (event.getActionMasked()) {

            case MotionEvent.ACTION_DOWN:
                touchView = v;
                // A recycled row can still be settling from the swipe that
                // bound it last; drop that animation so this gesture starts clean.
                v.animate().cancel();
                v.setTranslationX(0f);
                parentXSign = resolveParentXSign(v);
                // Rows route clicks through this listener and have no
                // OnClickListener, so View.onTouchEvent never marks them
                // pressed and the selectableItemBackground ripple would never
                // show. Drive the pressed state here instead.
                v.drawableHotspotChanged(event.getX(), event.getY());
                v.setPressed(true);
                initialX = event.getRawX();
                initialY = event.getRawY();
                isSwiping = false;
                swipeDecided = false;
                gestureHandled = false;
                requestDisallowIntercept(v, false);
                v.onTouchEvent(event);
                return true;

            case MotionEvent.ACTION_MOVE: {
                float dx = event.getRawX() - initialX;
                float dy = event.getRawY() - initialY;

                if (!swipeDecided) {
                    if (Math.abs(dx) > swipeSlopPx || Math.abs(dy) > swipeSlopPx) {
                        swipeDecided = true;
                        if (Math.abs(dx) > Math.abs(dy)) {
                            isSwiping = true;
                            v.setPressed(false);
                            requestDisallowIntercept(v, true);
                            MotionEvent cancel = MotionEvent.obtain(event);
                            cancel.setAction(MotionEvent.ACTION_CANCEL);
                            v.onTouchEvent(cancel);
                            cancel.recycle();
                        } else {
                            isSwiping = false;
                            requestDisallowIntercept(v, false);
                            return false;
                        }
                    }
                }

                if (isSwiping) {
                    float clamped = clampSwipe(rubberBand(dx, swipeConfirmPx), maxSwipePx(v));
                    // Convert screen-space drag direction into the parent's
                    // coordinate space so mirrored/rotated ancestors still
                    // translate the row in the finger's visual direction.
                    float signed = dx < 0f ? -Math.abs(clamped) : Math.abs(clamped);
                    v.setTranslationX(signed * parentXSign);
                    return true;
                }
                return false;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                v.setPressed(false);
                if (isSwiping) {
                    v.onTouchEvent(event);
                    float translation = Math.abs(v.getTranslationX());
                    boolean confirmed = translation
                            >= confirmThresholdPx(swipeConfirmPx, maxSwipePx(v));

                    if (confirmed && event.getActionMasked() == MotionEvent.ACTION_UP) {
                        float direction = v.getTranslationX() > 0 ? 1f : -1f;
                        // Return through a small 5dp tick in the swipe
                        // direction, then a slightly longer eased settle to
                        // rest. The selection haptic is fired by handleSwipe
                        // below, so motion and vibration read as one response.
                        v.animate()
                                .translationX(direction * swipeNudgePx)
                                .setDuration(SWIPE_NUDGE_MS)
                                .setInterpolator(new DecelerateInterpolator(2f))
                                .withEndAction(() -> v.animate()
                                        .translationX(0f)
                                        .setDuration(SWIPE_SETTLE_MS)
                                        .setInterpolator(new FastOutSlowInInterpolator())
                                        .start())
                                .start();

                        int pos = resolvePosition();
                        MainFilesArrayAdapter live = liveAdapter();
                        if (live != null && pos != RecyclerView.NO_POSITION)
                            live.handleSwipe(pos);
                    } else {
                        v.animate()
                                .translationX(0f)
                                .setDuration(SWIPE_CANCEL_MS)
                                .setInterpolator(new FastOutSlowInInterpolator())
                                .start();
                    }
                    isSwiping = false;
                    return true;
                } else if (!gestureHandled) {
                    v.onTouchEvent(event);
                }
                return true;
            }
        }
        return false;
    }

    /**
     * Release translation that counts as a confirmed swipe. The absolute
     * 0.75x-confirmation distance governs normal and wide rows — scaling it
     * with row width would demand an impossible drag on tablets/landscape —
     * but a narrow pane whose quarter-row cap sits below that distance must
     * still be able to confirm, at 80% of its cap.
     */
    static float confirmThresholdPx(float confirmPx, float maxSwipePx) {
        return Math.min(confirmPx * 0.75f, maxSwipePx * 0.8f);
    }

    private static float resolveParentXSign(View v) {
        float[] vec = new float[]{1f, 0f};
        ViewParent parent = v.getParent();
        while (parent instanceof View anc) {
            anc.getMatrix().mapVectors(vec);
            float rotY = anc.getRotationY();
            if (rotY != 0f) {
                vec[0] *= (float) Math.cos(Math.toRadians(rotY));
            }
            parent = anc.getParent();
        }
        return vec[0] < 0f ? -1f : 1f;
    }

    private float maxSwipePx(View view) {
        return Math.max(1f, view.getWidth() * SWIPE_MAX_FRACTION);
    }

    private float clampSwipe(float dx, float max) {
        return Math.max(-max, Math.min(max, dx));
    }

    private float rubberBand(float dx, float threshold) {
        float abs = Math.abs(dx);
        float sign = dx >= 0 ? 1f : -1f;
        if (abs <= threshold) {
            return dx;
        }
        float excess = abs - threshold;
        float damped = threshold + (float) Math.sqrt(excess * threshold * 0.5f);
        return sign * damped;
    }
}
