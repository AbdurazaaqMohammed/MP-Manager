package io.github.abdurazaaqmohammed.feature.files;

import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Item;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ButtonId;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.Category;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ShortcutTarget;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Executes customized bottom-bar long-press shortcuts inside {@link MainActivity}
 * for both classic/dynamic normal buttons and selection-mode buttons.
 */
public final class BottomBarShortcutExecutor {

    private BottomBarShortcutExecutor() {}

    private static void feedback(MainActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(MainActivity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    public static boolean handleLongPress(MainActivity activity, View v, ButtonId button) {
        if (activity == null || button == null) return false;
        return executeNormalTarget(activity, v, BottomBarShortcutCatalog.getTarget(activity, button));
    }

    public static boolean handleNormalItemLongPress(MainActivity activity, View v, Item item) {
        if (activity == null || item == null) return false;
        return executeNormalTarget(activity, v, BottomBarShortcutCatalog.getTarget(activity, item));
    }

    private static boolean executeNormalTarget(MainActivity activity, View v, ShortcutTarget target) {
        if (target == null || !target.isCustom()) return false;

        Haptics.perform(v, Haptics.Event.LONG_PRESS);
        switch (target.category()) {
            case RIGHT_MENU:
                if (!activity.getRightMenu().executeAction(target.payload())) {
                    feedback(activity, R.string.shortcut_action_unavailable);
                }
                return true;
            case LEFT_MENU:
                if (!activity.getSidebar().executeShortcut(target.payload())) {
                    feedback(activity, R.string.shortcut_action_unavailable);
                }
                return true;
            default:
                return false;
        }
    }

    public static boolean handleSelectionLongPress(MainActivity activity, View v,
                                                     Item slotItem, MultiSelectController controller) {
        if (activity == null || slotItem == null) return false;
        Item target = BottomBarShortcutCatalog.getSelectionTarget(activity, slotItem);
        if (target == null) return false;

        Haptics.perform(v, Haptics.Event.LONG_PRESS);
        if (target.kind() == BottomBarItems.Kind.SEL) {
            return controller != null && controller.executeSelectionAction(target.id());
        }
        if (target.kind() == BottomBarItems.Kind.FILE) {
            return BottomBarFileActionExecutor.execute(activity, target.id());
        }
        return false;
    }
}
