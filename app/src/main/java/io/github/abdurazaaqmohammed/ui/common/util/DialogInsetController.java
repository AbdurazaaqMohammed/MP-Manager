package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowMetrics;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsAnimationCompat;
import androidx.core.view.WindowInsetsCompat;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Coordinates dynamic dialog window background insets (vertical for IME and
 * screen size, horizontal for overflowing titles) and computes authoritative
 * available height above the keyboard without getting stuck on stale host
 * activity insets after the keyboard closes.
 */
final class DialogInsetController {

    private static final float CLOSED_MARGIN_FRACTION = 0.05f;
    private static final int CLOSED_MARGIN_MIN_DP = 12;
    private static final int CLOSED_MARGIN_MAX_DP = 48;
    private static final int OPEN_IME_MARGIN_DP = 4;
    private static final int LEGACY_IME_THRESHOLD_DP = 100;

    private DialogInsetController() {
    }

    static final class DialogInsetState {
        final WeakReference<Window> windowRef;
        final List<WeakReference<KeyboardUtil.ImeHeightWatcher>> childWatchers = new ArrayList<>(2);
        boolean hasInset;
        boolean hooksAttached;
        boolean sawTargetIme;
        Drawable origBg;
        Drawable inner;
        int origLeft, origTop, origRight, origBottom;
        int curLeft, curTop, curRight, curBottom;
        int lastLeft, lastTop, lastRight, lastBottom;

        DialogInsetState(Window window) {
            this.windowRef = new WeakReference<>(window);
        }

        void captureIfNeeded(@Nullable View decor) {
            if (hasInset || decor == null) return;
            Drawable bg = decor.getBackground();
            if (!(bg instanceof InsetDrawable inset)) return;
            Drawable innerDrawable = inset.getDrawable();
            if (innerDrawable == null) return;
            Rect pad = new Rect();
            if (!inset.getPadding(pad)) return;
            hasInset = true;
            origBg = bg;
            inner = innerDrawable;
            origLeft = curLeft = lastLeft = pad.left;
            origTop = curTop = lastTop = pad.top;
            origRight = curRight = lastRight = pad.right;
            origBottom = curBottom = lastBottom = pad.bottom;
        }

        void addWatcher(@NonNull KeyboardUtil.ImeHeightWatcher watcher) {
            for (int i = childWatchers.size() - 1; i >= 0; i--) {
                KeyboardUtil.ImeHeightWatcher existing = childWatchers.get(i).get();
                if (existing == null || existing == watcher) childWatchers.remove(i);
            }
            childWatchers.add(new WeakReference<>(watcher));
        }

        void removeWatcher(@NonNull KeyboardUtil.ImeHeightWatcher watcher) {
            for (int i = childWatchers.size() - 1; i >= 0; i--) {
                KeyboardUtil.ImeHeightWatcher existing = childWatchers.get(i).get();
                if (existing == null || existing == watcher) childWatchers.remove(i);
            }
        }

        void notifyWatchers(boolean force) {
            List<KeyboardUtil.ImeHeightWatcher> snapshot = new ArrayList<>(childWatchers.size());
            for (int i = childWatchers.size() - 1; i >= 0; i--) {
                KeyboardUtil.ImeHeightWatcher existing = childWatchers.get(i).get();
                if (existing == null) {
                    childWatchers.remove(i);
                } else {
                    snapshot.add(existing);
                }
            }
            for (KeyboardUtil.ImeHeightWatcher watcher : snapshot) {
                if (force) watcher.forceCheckAndRelayout();
                else watcher.scheduleCheck();
            }
        }

        boolean apply() {
            Window window = windowRef.get();
            if (window == null || !hasInset || inner == null) return false;
            if (curLeft == lastLeft && curTop == lastTop
                    && curRight == lastRight && curBottom == lastBottom) {
                return false;
            }
            lastLeft = curLeft;
            lastTop = curTop;
            lastRight = curRight;
            lastBottom = curBottom;
            if (curLeft == origLeft && curTop == origTop
                    && curRight == origRight && curBottom == origBottom && origBg != null) {
                window.setBackgroundDrawable(origBg);
            } else {
                window.setBackgroundDrawable(
                        new InsetDrawable(inner, curLeft, curTop, curRight, curBottom));
            }
            return true;
        }
    }

    @Nullable
    private static DialogInsetState findState(@Nullable View view) {
        if (view == null) return null;
        View root = view.getRootView();
        if (root == null) return null;
        Object existing = root.getTag(R.id.tag_dialog_inset_state);
        return existing instanceof DialogInsetState state ? state : null;
    }

    @Nullable
    private static DialogInsetState ensureState(@Nullable Window window) {
        if (window == null || window.getDecorView() == null) return null;
        View decor = window.getDecorView();
        Object existing = decor.getTag(R.id.tag_dialog_inset_state);
        DialogInsetState state = existing instanceof DialogInsetState s
                ? s : new DialogInsetState(window);
        if (!(existing instanceof DialogInsetState)) {
            decor.setTag(R.id.tag_dialog_inset_state, state);
        }
        state.captureIfNeeded(decor);
        return state;
    }

    static void registerDialogWindow(@Nullable Window window) {
        DialogInsetState state = ensureState(window);
        if (state == null || window == null || window.getDecorView() == null) return;
        View decor = window.getDecorView();
        if (state.hooksAttached) return;
        state.hooksAttached = true;

        KeyboardUtil.ImeHeightWatcher watcher = KeyboardUtil.createImeWatcher(decor);
        decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                watcher.attach();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                watcher.detach();
            }
        });
        ViewCompat.setWindowInsetsAnimationCallback(decor,
                new WindowInsetsAnimationCompat.Callback(
                        WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                    @NonNull
                    @Override
                    public WindowInsetsCompat onProgress(@NonNull WindowInsetsCompat insets,
                                                         @NonNull List<WindowInsetsAnimationCompat> running) {
                        recordTargetIme(state, insets);
                        state.notifyWatchers(false);
                        return insets;
                    }

                    @Override
                    public void onEnd(@NonNull WindowInsetsAnimationCompat animation) {
                        if ((animation.getTypeMask() & WindowInsetsCompat.Type.ime()) != 0) {
                            WindowInsetsCompat latest = ViewCompat.getRootWindowInsets(decor);
                            recordTargetIme(state, latest);
                            // Re-check after the current frame so committed IME=0 insets always restore full height.
                            decor.post(() -> state.notifyWatchers(true));
                        }
                    }
                });
        if (decor.isAttachedToWindow()) {
            watcher.attach();
        }
    }

    static int setDialogHorizontalInset(@Nullable Window window, int maxHorizPx) {
        DialogInsetState state = ensureState(window);
        if (state == null || !state.hasInset) return 0;
        int newLeft = Math.min(state.origLeft, maxHorizPx);
        int newRight = Math.min(state.origRight, maxHorizPx);
        int gain = (state.origLeft - newLeft) + (state.origRight - newRight);
        state.curLeft = newLeft;
        state.curRight = newRight;
        state.apply();
        return Math.max(0, gain);
    }

    static void restoreDialogHorizontalInset(@Nullable Window window) {
        DialogInsetState state = ensureState(window);
        if (state == null || !state.hasInset) return;
        state.curLeft = state.origLeft;
        state.curRight = state.origRight;
        state.apply();
    }

    static void registerChildWatcher(@NonNull View target,
                                     @NonNull KeyboardUtil.ImeHeightWatcher watcher) {
        DialogInsetState state = findState(target);
        if (state != null) state.addWatcher(watcher);
    }

    static void unregisterChildWatcher(@NonNull View target,
                                       @NonNull KeyboardUtil.ImeHeightWatcher watcher) {
        DialogInsetState state = findState(target);
        if (state != null) state.removeWatcher(watcher);
    }

    static boolean syncDialogVerticalInset(@NonNull View target, boolean imeOpen, int availHeight) {
        DialogInsetState state = findState(target);
        if (state == null) return false;
        state.captureIfNeeded(target.getRootView());
        if (!state.hasInset) return false;
        int refHeight = availHeight > 0
                ? availHeight
                : Math.max(1, target.getResources().getDisplayMetrics().heightPixels / (imeOpen ? 2 : 1));
        if (imeOpen) {
            int minImeInset = dp(target.getContext(), OPEN_IME_MARGIN_DP);
            state.curTop = Math.min(state.origTop, minImeInset);
            state.curBottom = Math.min(state.origBottom, minImeInset);
        } else {
            int minInset = dp(target.getContext(), CLOSED_MARGIN_MIN_DP);
            int maxInset = dp(target.getContext(), CLOSED_MARGIN_MAX_DP);
            int dynamicInset = Math.min(maxInset,
                    Math.max(minInset, Math.round(refHeight * CLOSED_MARGIN_FRACTION)));
            state.curTop = Math.min(state.origTop, dynamicInset);
            state.curBottom = Math.min(state.origBottom, dynamicInset);
        }
        return state.apply();
    }

    private static void recordTargetIme(@Nullable DialogInsetState state,
                                        @Nullable WindowInsetsCompat insets) {
        if (state == null || insets == null) return;
        if (insets.getInsets(WindowInsetsCompat.Type.ime()).bottom > 0) {
            state.sawTargetIme = true;
        }
    }

    static boolean isImeOpen(@NonNull Context context, @Nullable View target) {
        DialogInsetState state = findState(target);
        WindowInsetsCompat targetInsets = target == null ? null : ViewCompat.getRootWindowInsets(target);
        if (targetInsets != null) {
            recordTargetIme(state, targetInsets);
            boolean targetVisible = targetInsets.isVisible(WindowInsetsCompat.Type.ime());
            int targetIme = targetInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            if (targetVisible || targetIme > 0) return true;
            // Once the dialog window proves it reports real IME insets, trust 0 over stale host state.
            if (state != null && state.sawTargetIme) return false;
        }
        Activity activity = findActivity(context);
        if (activity == null || activity.getWindow() == null) return false;
        View decor = activity.getWindow().getDecorView();
        if (decor == null) return false;
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
        if (insets != null) {
            boolean hostVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            int hostIme = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            if (hostVisible || hostIme > 0) return true;
            if (Build.VERSION.SDK_INT >= 30) return false;
        }
        Rect frame = new Rect();
        decor.getWindowVisibleDisplayFrame(frame);
        int decorHeight = decor.getHeight();
        if (decorHeight <= 0 || frame.height() <= 0) return false;
        int barsTop = insets == null ? 0 : insets.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()).top;
        int barsBottom = insets == null ? 0 : insets.getInsets(
                WindowInsetsCompat.Type.systemBars()).bottom;
        return (decorHeight - barsTop - barsBottom) - frame.height() > dp(context, LEGACY_IME_THRESHOLD_DP);
    }

    static int availableWindowHeight(@NonNull Context context, @Nullable View target) {
        Activity activity = findActivity(context);
        if (activity == null || activity.getWindow() == null) return 0;
        View hostDecor = activity.getWindow().getDecorView();
        if (hostDecor == null) return 0;

        int windowHeight;
        boolean hasExactDecorHeight;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics metrics = activity.getWindowManager().getCurrentWindowMetrics();
            windowHeight = metrics.getBounds().height();
            hasExactDecorHeight = true;
        } else {
            windowHeight = hostDecor.getHeight();
            hasExactDecorHeight = windowHeight > 0;
        }

        DialogInsetState state = findState(target);
        WindowInsetsCompat targetInsets = target == null ? null : ViewCompat.getRootWindowInsets(target);
        if (targetInsets != null) {
            recordTargetIme(state, targetInsets);
            if (state != null && state.sawTargetIme && hasExactDecorHeight) {
                Insets bars = targetInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                        | WindowInsetsCompat.Type.displayCutout());
                int ime = targetInsets.isVisible(WindowInsetsCompat.Type.ime())
                        ? targetInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom : 0;
                return Math.max(0, windowHeight - bars.top - Math.max(ime, bars.bottom));
            }
        }

        Rect frame = new Rect();
        hostDecor.getWindowVisibleDisplayFrame(frame);
        int height = frame.height();
        if (hasExactDecorHeight) {
            WindowInsetsCompat hostInsets = ViewCompat.getRootWindowInsets(hostDecor);
            if (hostInsets != null) {
                Insets bars = hostInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                        | WindowInsetsCompat.Type.displayCutout());
                int ime = hostInsets.isVisible(WindowInsetsCompat.Type.ime())
                        ? hostInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom : 0;
                int fromInsets = windowHeight - bars.top - Math.max(ime, bars.bottom);
                if (height <= 0 || fromInsets < height) height = fromInsets;
            }
        } else if (height <= 0) {
            height = hostDecor.getResources().getDisplayMetrics().heightPixels;
        }
        return Math.max(height, 0);
    }

    /** Returns the visible display frame height for {@code target}'s root window (0 if unavailable). */
    static int visibleFrameHeight(@Nullable View target) {
        if (target == null) return 0;
        View root = target.getRootView();
        if (root == null) return 0;
        Rect frame = new Rect();
        root.getWindowVisibleDisplayFrame(frame);
        return Math.max(0, frame.height());
    }

    /** Requests layout on {@code target} and walks up to its window root so dialog height expands immediately. */
    static void requestRelayoutTree(@NonNull View target) {
        View cursor = target;
        while (true) {
            cursor.requestLayout();
            ViewParent parent = cursor.getParent();
            if (!(parent instanceof View parentView)) break;
            cursor = parentView;
        }
    }

    @Nullable
    static Activity findActivity(@Nullable Context context) {
        Context current = context;
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return null;
    }

    static int dp(@NonNull Context context, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }
}
