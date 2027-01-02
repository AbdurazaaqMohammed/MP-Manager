package io.github.abdu.ui.main;

import android.app.Activity;
import android.text.TextUtils;
import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.settings.navigation.BottomBarButtonId;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.util.Haptics;

/**
 * Bottom-bar long-press wiring, moved verbatim from MainActivity
 * (app/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java:4192-4214).
 * Host-based so the Activity keeps no private copies of the handlers.
 */
public final class BottomBarLongPressHelper {

    private BottomBarLongPressHelper() {
    }

    /** Binds the shared long-press behavior to a bottom bar button. */
    public static void bindBottomLongPress(MainActivity host, View view, BottomBarButtonId buttonId) {
        if (view == null) return;
        view.setOnLongClickListener(v -> {
            if (BottomBarShortcutExecutor.handleLongPress(host, v, buttonId)) {
                return true;
            }
            return showMsgOnLongPress(host, v);
        });
    }

    /** Applies the enabled state honoring per-button custom shortcuts. */
    public static void applyBottomButtonEnabled(Activity host, int viewId, boolean normalEnabled, BottomBarButtonId buttonId) {
        View v = host.findViewById(viewId);
        if (v != null) {
            v.setEnabled(normalEnabled || UiPortsPrefs.bottomBarShortcuts().hasCustom(buttonId));
        }
    }

    /** Shows long-press feedback for a bottom bar button. */
    public static boolean showMsgOnLongPress(Activity host, View v) {
        Haptics.perform(v, Haptics.Event.LONG_PRESS);
        CharSequence contentDescription = v.getContentDescription();
        if(!TextUtils.isEmpty(contentDescription)) MpFeedback.show(host, contentDescription, host.findViewById(R.id.bottomBar));
        return false;
    }
}
