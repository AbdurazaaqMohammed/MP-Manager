package io.github.abdurazaaqmohammed.feature.files;

import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ButtonId;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.Category;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ShortcutTarget;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Executes customized bottom-bar long-press shortcuts inside {@link MainActivity}.
 */
public final class BottomBarShortcutExecutor {

    private BottomBarShortcutExecutor() {}

    /**
     * Handles long-press on {@code button}. Returns {@code true} if a custom shortcut ran and
     * consumed the event, or {@code false} when left on {@link Category#DEFAULT} so default
     * tooltip handling runs.
     */
    public static boolean handleLongPress(MainActivity activity, View v, ButtonId button) {
        if (activity == null || button == null) return false;
        ShortcutTarget target = BottomBarShortcutCatalog.getTarget(activity, button);
        if (!target.isCustom()) return false;

        Haptics.perform(v, Haptics.Event.LONG_PRESS);
        switch (target.category()) {
            case RIGHT_MENU:
                if (!activity.getRightMenu().executeAction(target.payload())) {
                    Extensions.showMessage(activity, R.string.shortcut_action_unavailable);
                }
                return true;
            case LEFT_MENU:
                if (!activity.getSidebar().executeShortcut(target.payload())) {
                    Extensions.showMessage(activity, R.string.shortcut_action_unavailable);
                }
                return true;
            default:
                return false;
        }
    }
}
