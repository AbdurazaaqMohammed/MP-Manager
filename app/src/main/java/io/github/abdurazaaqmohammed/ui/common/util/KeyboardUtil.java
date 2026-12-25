package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Rect;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

public final class KeyboardUtil {
    private KeyboardUtil() {
    }

    public static void focusOnShow(AlertDialog dialog, EditText input, boolean selectAll) {
        if (dialog == null || input == null) return;
        try {
            if (dialog.getWindow() != null)
                // ADJUST_RESIZE makes the window shrink to the space above the
                // keyboard (the ScrollView inside then scrolls) instead of the
                // device default, which on several ROMs pans the full-height
                // window up and hides everything below the focused field.
                dialog.getWindow().setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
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
        } catch (Exception ignored) {
        }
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
        int maxHeight = cap;
        int windowHeight = availableWindowHeight(scroll.getContext());
        if (windowHeight > 0) {
            maxHeight = Math.min(maxHeight,
                    Math.max(0, windowHeight - chromeHeight(scroll)));
        }
        if (View.MeasureSpec.getMode(heightMeasureSpec) != View.MeasureSpec.UNSPECIFIED) {
            int available = View.MeasureSpec.getSize(heightMeasureSpec);
            if (windowHeight <= 0) {
                View buttons = scroll.getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                if (buttons != null && buttons.getVisibility() != View.GONE) {
                    // AlertDialogLayout initially reserves only the footer minimum.
                    available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                }
            }
            maxHeight = Math.min(maxHeight, Math.max(0, available));
        }
        int minViewport = Math.min(dp(scroll.getContext(), 48), Math.max(1, cap));
        maxHeight = Math.max(maxHeight, minViewport);
        return View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST);
    }

    /**
     * Height of the host window that is visible above the keyboard. Dialog
     * windows do not report IME insets reliably on every platform version, so
     * read the host activity window instead.
     */
    private static int availableWindowHeight(Context context) {
        Activity activity = findActivity(context);
        if (activity == null || activity.getWindow() == null) return 0;
        View decor = activity.getWindow().getDecorView();
        if (decor == null) return 0;
        Rect frame = new Rect();
        decor.getWindowVisibleDisplayFrame(frame);
        int height = frame.height();
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
        if (insets != null) {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            int windowHeight;
            if (Build.VERSION.SDK_INT >= 30) {
                WindowMetrics metrics = activity.getWindowManager().getCurrentWindowMetrics();
                windowHeight = metrics.getBounds().height();
            } else {
                windowHeight = decor.getResources().getDisplayMetrics().heightPixels;
            }
            int fromInsets = windowHeight - bars.top - Math.max(ime, bars.bottom);
            if (height <= 0 || fromInsets < height) height = fromInsets;
        }
        return Math.max(height, 0);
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

    private static Activity findActivity(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper) {
            if (current instanceof Activity) return (Activity) current;
            current = ((ContextWrapper) current).getBaseContext();
        }
        return null;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }
}
