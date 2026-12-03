package io.github.abdurazaaqmohammed.feature.files;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RotateDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ButtonId;
import io.github.abdurazaaqmohammed.ui.main.BottomBarViewBinder;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.util.ArrayList;
import java.util.List;

/**
 * Bottom-bar multi-select mode UI extracted from MainActivity.
 *
 * <p>Selection helpers replace the configured navigation buttons <em>in place</em>:
 * each helper is inserted immediately before the nav view it stands in for and
 * copies that view's exact layout parameters, so entering, changing or leaving
 * selection mode never moves, resizes or re-spaces any button and never changes
 * the horizontal scroll offset. File-action buttons are never replaced, so a
 * configured Copy/Delete/... button stays available while files are selected.</p>
 *
 * <p>Helpers keep the classic contextual positions by button identity: Back is
 * Select all, Forward is Invert, Sync is Select same type, Up is Help and Add is
 * Exit. Without Add, Up's slot becomes Exit; without Up too, the last navigation
 * slot exits. Helpers that have no slot stay reachable from Exit's long-press
 * menu, and file-action buttons are never repurposed.</p>
 */
public class MultiSelectController {

    private static final int ADD_ROTATION_MAX_LEVEL = 10000;
    private static final int ADD_ROTATION_DURATION_MS = 500;

    private final MainActivity activity;
    private final BottomBarViewBinder.SelectionOverlay selectionOverlay =
            this::applySelectionSlots;
    private final List<Slot> slots = new ArrayList<>();
    private boolean multiSelectUIActive;
    private int uiGeneration;
    private int addRotationLevel;
    private Animator addRotationAnimator;

    private record Slot(View primary, ImageView helper) {}

    private enum SelectionAction {
        SELECT_ALL(ButtonId.BACK, R.drawable.baseline_select_all_24,
                android.R.string.selectAll),
        INVERT(ButtonId.FORWARD, R.drawable.tab_inactive_24px,
                R.string.invert_selection),
        SAME_TYPE(ButtonId.SYNC, R.drawable.flip_24px,
                R.string.select_same_type),
        HELP(ButtonId.UP, R.drawable.baseline_info_24,
                R.string.multi_select),
        EXIT(ButtonId.ADD, R.drawable.close_24px,
                R.string.exit);

        final ButtonId button;
        final int icon;
        final int label;

        SelectionAction(ButtonId button, int icon, int label) {
            this.button = button;
            this.icon = icon;
            this.label = label;
        }

        static SelectionAction forButton(ButtonId button) {
            for (SelectionAction action : values()) {
                if (action.button == button) return action;
            }
            return null;
        }
    }

    public MultiSelectController(MainActivity activity) {
        this.activity = activity;
    }

    public void clearPaneSelection(boolean pane1) {
        try {
            RecyclerView paneView = activity.findViewById(pane1 ? R.id.listViewPane1 : R.id.listViewPane2);
            if (paneView != null && paneView.getAdapter() instanceof MainFilesArrayAdapter a) a.clearSelection();
            else setMultiSelectModeUI(false);
        } catch (Exception ignored) {
        }
    }

    public void setMultiSelectModeUI(boolean enabled) {
        if (multiSelectUIActive == enabled) return;
        multiSelectUIActive = enabled;
        final int generation = ++uiGeneration;
        activity.handler.post(() -> {
            if (generation != uiGeneration) return;
            LinearLayout bottomBar = activity.findViewById(R.id.bottomBar);
            if (bottomBar == null) return;
            if (enabled) {
                // A rebuild from the binder during selection asks the controller
                // to put the helpers back in the same slots.
                bottomBar.setTag(R.id.bottomBar, selectionOverlay);
                applySelectionSlots(bottomBar);
            } else {
                bottomBar.setTag(R.id.bottomBar, null);
                restoreSelectionSlots();
                if (!animateAddButtonToPlus(bottomBar)) addRotationLevel = 0;
            }
        });
    }

    /**
     * Replaces navigation slots with helpers without touching their bounds,
     * order, visibility count or the bar's measured width.
     */
    private void applySelectionSlots(LinearLayout bottomBar) {
        restoreSelectionSlots();

        List<View> navSlots = navigationSlots(bottomBar);
        if (navSlots.isEmpty()) {
            cancelAddRotation();
            addRotationLevel = 0;
            return;
        }

        ButtonId exitButton = chooseExitButton(navSlots);
        List<SelectionAction> omitted = new ArrayList<>();
        boolean addExitAnimated = false;
        for (SelectionAction action : SelectionAction.values()) {
            if (action == SelectionAction.EXIT) continue;
            if (action.button == exitButton || !containsButton(navSlots, action.button)) {
                omitted.add(action);
            }
        }

        for (View slot : navSlots) {
            ButtonId button = buttonId(slot);
            if (button == null) continue;
            SelectionAction action = button == exitButton
                    ? SelectionAction.EXIT
                    : SelectionAction.forButton(button);
            if (action == null) continue;
            boolean animateAdd = action == SelectionAction.EXIT && button == ButtonId.ADD;
            overlaySlot(bottomBar, slot, action,
                    action == SelectionAction.EXIT ? omitted : null, animateAdd);
            addExitAnimated |= animateAdd;
        }
        if (!addExitAnimated) {
            cancelAddRotation();
            addRotationLevel = 0;
        }
    }

    private void overlaySlot(LinearLayout bottomBar, View primary, SelectionAction action,
                             List<SelectionAction> omitted, boolean animateAdd) {
        ImageView helper = createHelper(action);
        if (omitted != null && !omitted.isEmpty()) {
            List<SelectionAction> reachable = new ArrayList<>(omitted);
            helper.setOnLongClickListener(v -> {
                showOmittedHelpers(reachable);
                return true;
            });
        }
        int index = bottomBar.indexOfChild(primary);
        if (index < 0) return;
        helper.setLayoutParams(copyLayoutParams(bottomBar, primary));
        // Insert before the slot and collapse the original in the same message,
        // so a single layout pass produces exactly the old bounds.
        bottomBar.addView(helper, index);
        primary.setVisibility(View.GONE);
        slots.add(new Slot(primary, helper));
        // The visible Exit helper owns the plus -> X rotation; the hidden Add
        // view is never rotated, so no layout or hitbox can change.
        if (animateAdd) startAddRotation(helper, ADD_ROTATION_MAX_LEVEL);
    }

    private void restoreSelectionSlots() {
        // Drop the running helper animator but keep its current level so a
        // binder rebuild or rapid re-entry continues instead of restarting.
        cancelAddRotation();
        for (Slot slot : slots) {
            ViewGroup parent = (ViewGroup) slot.helper().getParent();
            if (parent != null) parent.removeView(slot.helper());
            restorePrimary(slot.primary());
        }
        slots.clear();
    }

    /**
     * Rotates the plus drawable to 45 degrees (X) over 500 ms. The level is
     * tracked independently of the view so a recreated overlay can resume from
     * the exact frame it was on.
     */
    private void startAddRotation(ImageView target, int toLevel) {
        cancelAddRotation();
        int fromLevel = clampRotationLevel(addRotationLevel);
        toLevel = clampRotationLevel(toLevel);
        RotateDrawable rotate = new RotateDrawable();
        rotate.setDrawable(plusDrawable());
        rotate.setFromDegrees(0f);
        rotate.setToDegrees(45f);
        rotate.setLevel(fromLevel);
        target.setImageDrawable(rotate);
        addRotationLevel = fromLevel;
        if (fromLevel == toLevel) return;

        int remaining = Math.max(1, ADD_ROTATION_DURATION_MS
                * Math.abs(toLevel - fromLevel) / ADD_ROTATION_MAX_LEVEL);
        ObjectAnimator animator = ObjectAnimator.ofInt(rotate, "level", fromLevel, toLevel);
        animator.setDuration(remaining);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation ->
                addRotationLevel = (int) animation.getAnimatedValue());
        animator.start();
        addRotationAnimator = animator;
    }

    /** Reverses the visible Add view's drawable from X back to plus. */
    private boolean animateAddButtonToPlus(LinearLayout bottomBar) {
        View add = activity.findViewById(R.id.addButton);
        if (!(add instanceof ImageView image)
                || add.getParent() != bottomBar
                || add.getVisibility() != View.VISIBLE
                || add.getLayoutParams() == null
                || add.getLayoutParams().width <= 0) {
            return false;
        }
        startAddRotation(image, 0);
        return true;
    }

    private void cancelAddRotation() {
        if (addRotationAnimator != null) {
            addRotationAnimator.cancel();
            addRotationAnimator = null;
        }
    }

    private Drawable plusDrawable() {
        Drawable plus = ContextCompat.getDrawable(activity, R.drawable.add_24px);
        if (plus == null) return null;
        plus = plus.mutate();
        DrawableCompat.setTint(plus, onSurfaceColor());
        return plus;
    }

    private static int clampRotationLevel(int level) {
        return Math.max(0, Math.min(ADD_ROTATION_MAX_LEVEL, level));
    }

    private void restorePrimary(View primary) {
        if (primary.getParent() == null) return;
        ViewGroup.LayoutParams params = primary.getLayoutParams();
        // Collapsed leftovers from the binder keep 0x0 params and must stay GONE.
        if (params == null || params.width <= 0) return;
        primary.setVisibility(View.VISIBLE);
    }

    private LinearLayout.LayoutParams copyLayoutParams(LinearLayout bottomBar, View primary) {
        ViewGroup.LayoutParams source = primary.getLayoutParams();
        if (source instanceof LinearLayout.LayoutParams linear
                && linear.width > 0 && linear.height > 0) {
            return new LinearLayout.LayoutParams(linear);
        }
        int barWidth = bottomBar.getWidth();
        if (barWidth <= 0) barWidth = activity.getResources().getDisplayMetrics().widthPixels;
        int width = primary.getWidth() > 0 ? primary.getWidth()
                : Math.max(1, barWidth / Math.max(5, bottomBar.getChildCount()));
        int height = primary.getHeight() > 0 ? primary.getHeight() : dp(44);
        return new LinearLayout.LayoutParams(width, height);
    }

    private ImageView createHelper(SelectionAction action) {
        ImageView helper = new ImageView(activity);
        helper.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int padding = dp(8);
        helper.setPadding(padding, padding, padding, padding);
        helper.setBackgroundResource(selectableBorderless());
        helper.setImageResource(action.icon);
        ImageViewCompat.setImageTintList(helper, ColorStateList.valueOf(onSurfaceColor()));
        helper.setContentDescription(activity.rss.getString(action.label));
        helper.setOnClickListener(v -> run(action));
        helper.setOnLongClickListener(v -> {
            Extensions.showMessage(activity, action.label);
            return true;
        });
        helper.setOnTouchListener(activity.bottomBarTouchListener());
        return helper;
    }

    private void run(SelectionAction action) {
        switch (action) {
            case SELECT_ALL -> {
                for (MainFilesArrayAdapter adapter : activeMultiSelectAdapters()) adapter.selectAll();
            }
            case INVERT -> {
                for (MainFilesArrayAdapter adapter : activeMultiSelectAdapters()) adapter.invertSelection();
            }
            case SAME_TYPE -> {
                for (MainFilesArrayAdapter adapter : activeMultiSelectAdapters()) adapter.selectSameType();
            }
            case HELP -> showHelp();
            case EXIT -> exitAll();
        }
    }

    private void showHelp() {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.multi_select)
                .setMessage(activity.getString(R.string.multiselect_hint))
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    /** Helpers that had no navigation slot remain available from the Exit button. */
    private void showOmittedHelpers(List<SelectionAction> omitted) {
        CharSequence[] labels = new CharSequence[omitted.size()];
        for (int i = 0; i < omitted.size(); i++) {
            labels[i] = activity.rss.getString(omitted.get(i).label);
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.multi_select)
                .setItems(labels, (dialog, which) -> run(omitted.get(which)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * Add keeps the classic center Exit slot. Without Add, Up's Help slot is
     * reused for Exit (Help is informational and stays on Exit long-press);
     * otherwise the last configured navigation slot exits. Sacrificing Help
     * keeps Select all, Invert and Select same type on their usual buttons.
     */
    private static ButtonId chooseExitButton(List<View> navSlots) {
        for (ButtonId preferred : new ButtonId[]{ButtonId.ADD, ButtonId.UP}) {
            for (View slot : navSlots) {
                if (buttonId(slot) == preferred) return preferred;
            }
        }
        return buttonId(navSlots.get(navSlots.size() - 1));
    }

    private static boolean containsButton(List<View> navSlots, ButtonId button) {
        if (button == null) return false;
        for (View slot : navSlots) {
            if (buttonId(slot) == button) return true;
        }
        return false;
    }

    private static List<View> navigationSlots(LinearLayout bottomBar) {
        List<View> out = new ArrayList<>();
        for (int i = 0; i < bottomBar.getChildCount(); i++) {
            View child = bottomBar.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (buttonId(child) != null) out.add(child);
        }
        return out;
    }

    private static ButtonId buttonId(View view) {
        int id = view.getId();
        if (id == R.id.backButton) return ButtonId.BACK;
        if (id == R.id.forwardButton) return ButtonId.FORWARD;
        if (id == R.id.addButton) return ButtonId.ADD;
        if (id == R.id.syncPaneButton) return ButtonId.SYNC;
        if (id == R.id.upButton) return ButtonId.UP;
        return null;
    }

    private int onSurfaceColor() {
        TypedValue value = new TypedValue();
        activity.getTheme().resolveAttribute(
                com.google.android.material.R.attr.colorOnSurface, value, true);
        return value.data;
    }

    private int selectableBorderless() {
        TypedValue value = new TypedValue();
        activity.getTheme().resolveAttribute(
                android.R.attr.selectableItemBackgroundBorderless, value, true);
        return value.resourceId;
    }

    private int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private MainFilesArrayAdapter getMainFilesAdapter(int pane) {
        RecyclerView paneView = activity.findViewById(pane == 1 ? R.id.listViewPane1 : R.id.listViewPane2);
        RecyclerView.Adapter a = paneView.getAdapter();
        return a instanceof MainFilesArrayAdapter ? (MainFilesArrayAdapter) a : null;
    }

    public void onPaneTouched(int pane) {
        MainFilesArrayAdapter a = getMainFilesAdapter(pane);
        setMultiSelectModeUI(a != null && a.isMultiSelectMode());
    }

    public boolean isActive() {
        return multiSelectUIActive;
    }

    public void exitAll() {
        for (MainFilesArrayAdapter a : activeMultiSelectAdapters()) a.exitMultiSelectMode();
    }

    private List<MainFilesArrayAdapter> activeMultiSelectAdapters() {
        List<MainFilesArrayAdapter> out = new ArrayList<>();
        for (int id : new int[]{R.id.listViewPane1, R.id.listViewPane2}) {
            RecyclerView pane = activity.findViewById(id);
            if (pane.getAdapter() instanceof MainFilesArrayAdapter adapter && adapter.isMultiSelectMode())
                out.add(adapter);
        }
        return out;
    }
}
