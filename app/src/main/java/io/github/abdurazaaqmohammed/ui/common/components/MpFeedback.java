package io.github.abdurazaaqmohammed.ui.common.components;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.snackbar.Snackbar;

/**
 * One entry point for short transient feedback: a Snackbar when the page has
 * a visible bottom bar or an open keyboard, a short Toast otherwise.
 *
 * <p>The bottom-bar anchor is explicit: pass the page's own footer view or
 * {@code null} when the page has no bottom bar. Nothing is looked up by app ID
 * here, so screens can adopt the helper one at a time without changing their
 * layout or stored state. Insets stay owned by
 * {@link io.github.abdurazaaqmohammed.ui.common.base.BaseActivity}; this
 * helper adds no margins or padding of its own.
 */
public final class MpFeedback {

    private MpFeedback() {
    }

    /**
     * Shows {@code message} once: an anchored Snackbar when the supplied
     * bottom bar is visible, otherwise a Snackbar above an open keyboard,
     * otherwise a short Toast.
     *
     * @param activity        the calling activity; supplies the applied theme
     *                        and the window used to detect the keyboard
     * @param message         the transient text
     * @param bottomBarAnchor the page's visible bottom bar/footer, or
     *                        {@code null} when the page does not have one
     */
    public static void show(@NonNull Activity activity,
                            @NonNull CharSequence message,
                            @Nullable View bottomBarAnchor) {
        // A hidden (GONE/INVISIBLE) or detached bar is not a usable anchor;
        // treat it the same as "no bottom bar" and fall through to the
        // keyboard check instead of pinning feedback to an invisible view.
        // A dead window cannot host a Snackbar; keep the message as a Toast.
        if (activity.isFinishing() || activity.isDestroyed()) {
            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
            return;
        }
        View anchor = bottomBarAnchor != null && bottomBarAnchor.isShown() ? bottomBarAnchor : null;
        if (anchor == null && !imeVisible(activity)) {
            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
            return;
        }

        View decor = activity.getWindow().getDecorView();
        if (anchor != null) {
            View content = activity.findViewById(android.R.id.content);
            Snackbar snackbar = Snackbar.make(
                    content != null ? content : decor, message, Snackbar.LENGTH_SHORT);
            snackbar.setAnchorView(anchor);
            snackbar.show();
            return;
        }

        // No bottom bar: Material applies the keyboard/system-bar bottom inset
        // to the Snackbar itself. The decor is outside BaseActivity's padded
        // content, so that inset lands once. Inside the padded content the same
        // inset is applied a second time and lifts the message far above the
        // keyboard.
        Snackbar.make(decor, message, Snackbar.LENGTH_SHORT).show();
    }

    /**
     * Shows {@code message} as a short Toast when the caller has no activity window.
     */
    public static void show(@NonNull Context context,
                            @NonNull CharSequence message,
                            @Nullable View anchor) {
        if (context instanceof Activity) {
            show((Activity) context, message, anchor);
            return;
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    /**
     * True only when the keyboard is visible <em>and</em> actually occupies
     * screen space. The visibility flag alone can be true with a zero inset
     * on emulators with a hardware keyboard, in which case the Toast path is
     * the safer choice.
     */
    private static boolean imeVisible(@NonNull Activity activity) {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(activity.getWindow().getDecorView());
        if (insets == null || !insets.isVisible(WindowInsetsCompat.Type.ime())) return false;
        return insets.getInsets(WindowInsetsCompat.Type.ime()).bottom > 0;
    }
}
