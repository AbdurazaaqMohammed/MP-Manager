package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

public final class KeyboardUtil {
    private KeyboardUtil() {
    }

    public static void focusOnShow(AlertDialog dialog, EditText input, boolean selectAll) {
        if (dialog == null || input == null) return;
        try {
            if (dialog.getWindow() != null) {
                // ADJUST_RESIZE makes the window shrink to the space above the
                // keyboard (the ScrollView inside then scrolls) instead of the
                // device default, which on several ROMs pans the full-height
                // window up and hides everything below the focused field.
                dialog.getWindow().setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                DialogInsetController.registerDialogWindow(dialog.getWindow());
            }
        } catch (Exception ignored) {
        }
        dialog.setOnShowListener(d -> {
            try {
                input.requestFocus();
                if (selectAll && input.length() > 0) input.setSelection(0, input.length());
                InputMethodManager imm = (InputMethodManager) input.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            } catch (Exception ignored) {
            }
        });
    }

    /**
     * Lets the dialog window shrink to the space above the keyboard. The scroll
     * body then re-measures against the smaller height and stays scrollable.
     * The current soft input state flag is preserved.
     */
    public static void resizeForIme(AlertDialog dialog) {
        if (dialog == null) return;
        try {
            Window window = dialog.getWindow();
            if (window == null) return;
            int mode = window.getAttributes().softInputMode;
            int state = mode & WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE;
            window.setSoftInputMode(state | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            DialogInsetController.registerDialogWindow(window);
        } catch (Exception ignored) {
        }
    }

    static int setDialogHorizontalInset(Window window, int maxHorizPx) {
        return DialogInsetController.setDialogHorizontalInset(window, maxHorizPx);
    }

    static void restoreDialogHorizontalInset(Window window) {
        DialogInsetController.restoreDialogHorizontalInset(window);
    }

    /**
     * Bounded scroll container for dialog forms. The viewport never exceeds
     * 55% of the screen and never exceeds the space the dialog has above the
     * keyboard. It also leaves room for the title, tabs and the dialog button
     * bar. An open keyboard reduces that space, so every field stays reachable
     * by scrolling.
     */
    public static NestedScrollView boundedScroll(Context context, View body) {
        return boundedScroll(context, body, 0.55f);
    }

    /**
     * Same as {@link #boundedScroll(Context, View)}, with a custom share of
     * the screen height for the closed-keyboard cap. Use 1.0 for a full-height
     * body that should only scroll when the keyboard reduces the space.
     */
    public static NestedScrollView boundedScroll(Context context, View body,
                                                 float screenFraction) {
        final float fraction = screenFraction;
        NestedScrollView scroll = new NestedScrollView(context) {
            private final ImeHeightWatcher imeWatcher = createImeWatcher(this);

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
                super.onMeasure(widthMeasureSpec,
                        boundedHeightSpec(this, heightMeasureSpec, fraction));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(body, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    /**
     * Height measure spec for a scroll body inside a dialog. Caps the viewport
     * at {@code screenFraction} of the screen and at the window space left
     * above the keyboard after the dialog chrome (title, message, tabs, button
     * bar, background insets).
     */
    public static int boundedHeightSpec(View scroll, int heightMeasureSpec,
                                        float screenFraction) {
        int cap = Math.round(scroll.getResources().getDisplayMetrics().heightPixels
                * screenFraction);
        int minViewport = Math.min(dp(scroll.getContext(), 48), Math.max(1, cap));
        int maxHeight = availableContentHeight(scroll, heightMeasureSpec, screenFraction, minViewport);
        return View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST);
    }

    /**
     * Maximum content height for a dialog body capped at {@code screenFraction}
     * of the screen and at the window space left above the keyboard after
     * surrounding dialog chrome.
     */
    public static int availableContentHeight(View view, int heightMeasureSpec,
                                             float screenFraction, int minViewportPx) {
        int cap = Math.round(view.getResources().getDisplayMetrics().heightPixels
                * screenFraction);
        int maxHeight = cap;
        int windowHeight = DialogInsetController.availableWindowHeight(view.getContext(), view);
        if (windowHeight > 0) {
            maxHeight = Math.min(maxHeight,
                    Math.max(0, windowHeight - chromeHeight(view)));
        }
        if (View.MeasureSpec.getMode(heightMeasureSpec) != View.MeasureSpec.UNSPECIFIED) {
            int available = View.MeasureSpec.getSize(heightMeasureSpec);
            // AlertDialogLayout initially reserves only the footer minimum; apply overflow to the spec bound.
            View root = view.getRootView();
            View buttons = root == null ? null : root.findViewById(androidx.appcompat.R.id.buttonPanel);
            if (buttons != null && buttons.getVisibility() != View.GONE) {
                available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
            }
            maxHeight = Math.min(maxHeight, Math.max(0, available));
        }
        int minViewport = Math.min(Math.max(0, minViewportPx), Math.max(1, cap));
        return Math.max(maxHeight, minViewport);
    }

    private static final WeakHashMap<Activity, List<WeakReference<ImeHeightWatcher>>> HOST_WATCHERS =
            new WeakHashMap<>();

    /**
     * Notifies any active {@link ImeHeightWatcher} attached to {@code activity}
     * that host window insets changed (even when the host activity kept its own
     * bottom padding pinned while a dialog held focus).
     */
    public static void notifyHostImeChanged(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        List<WeakReference<ImeHeightWatcher>> list = HOST_WATCHERS.get(activity);
        if (list == null || list.isEmpty()) return;
        List<ImeHeightWatcher> snapshot = new ArrayList<>(list.size());
        for (int i = list.size() - 1; i >= 0; i--) {
            ImeHeightWatcher watcher = list.get(i).get();
            if (watcher == null) {
                list.remove(i);
            } else {
                snapshot.add(watcher);
            }
        }
        if (list.isEmpty()) HOST_WATCHERS.remove(activity);
        for (ImeHeightWatcher watcher : snapshot) {
            watcher.scheduleCheck();
        }
    }

    /**
     * Creates a watcher that triggers a coalesced relayout on {@code target}
     * whenever the space above the keyboard changes.
     */
    public static ImeHeightWatcher createImeWatcher(View target) {
        return new ImeHeightWatcher(target);
    }

    public static final class ImeHeightWatcher implements ViewTreeObserver.OnGlobalLayoutListener {
        private final View target;
        private final Runnable pendingCheck;
        private WeakReference<Activity> hostRef;
        private ViewTreeObserver hostObserver;
        private ViewTreeObserver targetObserver;
        private int lastWindowHeight;
        private int lastVisibleFrameHeight;
        private boolean lastImeOpen;
        private boolean checkQueued;

        private ImeHeightWatcher(View target) {
            this.target = target;
            this.pendingCheck = () -> {
                checkQueued = false;
                checkAndRelayout(false);
            };
        }

        public void attach() {
            detach();
            Activity activity = DialogInsetController.findActivity(target.getContext());
            lastWindowHeight = DialogInsetController.availableWindowHeight(target.getContext(), target);
            lastVisibleFrameHeight = DialogInsetController.visibleFrameHeight(target);
            lastImeOpen = DialogInsetController.isImeOpen(target.getContext(), target);
            DialogInsetController.syncDialogVerticalInset(target, lastImeOpen, lastWindowHeight);
            DialogInsetController.registerChildWatcher(target, this);
            if (activity != null) {
                hostRef = new WeakReference<>(activity);
                List<WeakReference<ImeHeightWatcher>> list = HOST_WATCHERS.get(activity);
                if (list == null) {
                    list = new ArrayList<>(2);
                    HOST_WATCHERS.put(activity, list);
                }
                list.add(new WeakReference<>(this));
                Window window = activity.getWindow();
                if (window != null && window.getDecorView() != null) {
                    ViewTreeObserver vto = window.getDecorView().getViewTreeObserver();
                    if (vto.isAlive()) {
                        hostObserver = vto;
                        vto.addOnGlobalLayoutListener(this);
                    }
                }
            }
            View root = target.getRootView();
            if (root != null) {
                ViewTreeObserver tvto = root.getViewTreeObserver();
                if (tvto.isAlive() && tvto != hostObserver) {
                    targetObserver = tvto;
                    tvto.addOnGlobalLayoutListener(this);
                }
            }
        }

        public void detach() {
            DialogInsetController.unregisterChildWatcher(target, this);
            target.removeCallbacks(pendingCheck);
            checkQueued = false;
            if (hostObserver != null && hostObserver.isAlive()) {
                hostObserver.removeOnGlobalLayoutListener(this);
            }
            hostObserver = null;
            if (targetObserver != null && targetObserver.isAlive()) {
                targetObserver.removeOnGlobalLayoutListener(this);
            }
            targetObserver = null;
            if (hostRef != null) {
                Activity activity = hostRef.get();
                hostRef = null;
                if (activity != null) {
                    List<WeakReference<ImeHeightWatcher>> list = HOST_WATCHERS.get(activity);
                    if (list != null) {
                        for (int i = list.size() - 1; i >= 0; i--) {
                            ImeHeightWatcher w = list.get(i).get();
                            if (w == null || w == this) list.remove(i);
                        }
                        if (list.isEmpty()) HOST_WATCHERS.remove(activity);
                    }
                }
            }
        }

        void scheduleCheck() {
            if (checkQueued) return;
            checkQueued = true;
            // Defer outside any active layout traversal so requestLayout() is never dropped.
            target.post(pendingCheck);
        }

        void forceCheckAndRelayout() {
            target.removeCallbacks(pendingCheck);
            checkQueued = false;
            checkAndRelayout(true);
        }

        private void checkAndRelayout(boolean force) {
            if (!target.isAttachedToWindow()) {
                detach();
                return;
            }
            boolean imeOpen = DialogInsetController.isImeOpen(target.getContext(), target);
            int current = DialogInsetController.availableWindowHeight(target.getContext(), target);
            int frameHeight = DialogInsetController.visibleFrameHeight(target);
            boolean insetChanged = DialogInsetController.syncDialogVerticalInset(target, imeOpen, current);
            if (force || current != lastWindowHeight || imeOpen != lastImeOpen
                    || frameHeight != lastVisibleFrameHeight || insetChanged) {
                lastWindowHeight = current;
                lastImeOpen = imeOpen;
                lastVisibleFrameHeight = frameHeight;
                DialogInsetController.requestRelayoutTree(target);
            }
        }

        @Override
        public void onGlobalLayout() {
            scheduleCheck();
        }
    }

    /**
     * Height of the host window that is visible above the keyboard.
     */
    public static int availableWindowHeight(Context context) {
        return DialogInsetController.availableWindowHeight(context, null);
    }

    /**
     * Vertical space already used outside this scroll view: padding and
     * measured siblings of every ancestor up to the window decor (dialog
     * title, message, tab row, button bar, background insets).
     */
    private static int chromeHeight(View scroll) {
        int used = 0;
        ViewGroup.LayoutParams own = scroll.getLayoutParams();
        if (own instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) own;
            used += margins.topMargin + margins.bottomMargin;
        }
        View child = scroll;
        ViewParent parent = scroll.getParent();
        while (parent instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) parent;
            used += group.getPaddingTop() + group.getPaddingBottom();
            for (int i = 0; i < group.getChildCount(); i++) {
                View sibling = group.getChildAt(i);
                if (sibling == child || sibling.getVisibility() == View.GONE) continue;
                int height = sibling.getMeasuredHeight();
                if (height <= 0 && sibling.getId() == androidx.appcompat.R.id.buttonPanel) {
                    // A message body makes AlertDialogLayout fall back to a plain
                    // LinearLayout measure, which measures this panel later.
                    height = Math.max(minimumHeight(sibling), dp(group.getContext(), 64));
                }
                used += height;
                ViewGroup.LayoutParams lp = sibling.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) lp;
                    used += margins.topMargin + margins.bottomMargin;
                }
            }
            if (group == scroll.getRootView()) break;
            child = group;
            parent = group.getParent();
        }
        return used;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    public static int dp(Context context, int value) {
        return DialogInsetController.dp(context, value);
    }
}
