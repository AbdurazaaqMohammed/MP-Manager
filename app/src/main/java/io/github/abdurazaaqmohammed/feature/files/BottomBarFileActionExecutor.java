package io.github.abdurazaaqmohammed.feature.files;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;

/**
 * Runs a file long-press menu action from a bottom-bar button.
 *
 * <p>Execution deliberately goes through {@link MainFilesArrayAdapter}'s own
 * row-menu state and dispatcher, so archive mutability, same-folder move,
 * SAF/remote guards, plugin hooks and multi-selection semantics stay identical
 * to the long-press menu. With no selection the button starts selection mode
 * and explains what to do instead of silently failing.</p>
 */
public final class BottomBarFileActionExecutor {

    private BottomBarFileActionExecutor() {}

    private static void feedback(MainActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(MainActivity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    public static boolean execute(MainActivity activity, String actionId) {
        if (activity == null || actionId == null) return false;
        RecyclerView pane = activity.getCurrentPane();
        RecyclerView.Adapter<?> adapter = pane == null ? null : pane.getAdapter();
        if (!(adapter instanceof MainFilesArrayAdapter files)) {
            feedback(activity, R.string.shortcut_action_unavailable);
            return false;
        }
        if (files.selectedPositions.isEmpty()) {
            if (!files.isMultiSelectMode()) {
                files.setMultiSelectMode(true);
                // Rows bind a selection-aware click listener; refresh them so
                // the next tap selects instead of navigating.
                files.notifyDataSetChanged();
            }
            feedback(activity, R.string.bottom_bar_select_items_first);
            return true;
        }
        if (!files.executeFileMenuAction(actionId)) {
            feedback(activity, R.string.shortcut_action_unavailable);
            return false;
        }
        return true;
    }
}
