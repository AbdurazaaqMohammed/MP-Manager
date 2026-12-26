package io.github.abdurazaaqmohammed.feature.files;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RotateDrawable;
import android.util.TypedValue;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;

/**
 * Multi-select state controller and action dispatcher for {@link MainActivity}.
 * Selection bottom-bar buttons and layout modes are bound independently by
 * {@link io.github.abdurazaaqmohammed.ui.main.BottomBarViewBinder}.
 */
public class MultiSelectController {

    public static final int ADD_ROTATION_MAX_LEVEL = 10000;
    private static final int ADD_ROTATION_DURATION_MS = 500;
    private static final DecelerateInterpolator ROTATION_INTERPOLATOR =
            new DecelerateInterpolator();

    private final MainActivity activity;
    private boolean multiSelectUIActive;
    private int uiGeneration;
    private int addRotationLevel;
    private Animator addRotationAnimator;

    public MultiSelectController(MainActivity activity) {
        this.activity = activity;
    }

    public void clearPaneSelection(boolean pane1) {
        try {
            RecyclerView paneView = activity.paneView(pane1);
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
            activity.refreshBottomBar();
        });
    }

    /**
     * Applies the classic plus-to-X transition to the currently bound bottom-bar
     * button. The binder calls this for {@code nav:add} (target 0) and for
     * {@code sel:exit} (target {@link #ADD_ROTATION_MAX_LEVEL}) so the animation
     * survives rebinding and follows whichever button the user configured.
     *
     * <p>Progress is kept on the controller rather than on the view: a rebuild
     * mid-animation re-wraps the drawable at the same level and animates only
     * the remaining distance, so no frame or layout is lost.</p>
     */
    public void bindAddRotation(ImageView target, int targetLevel) {
        if (target == null) return;
        cancelAddRotation();
        int fromLevel = clampRotationLevel(addRotationLevel);
        int toLevel = clampRotationLevel(targetLevel);

        RotateDrawable rotate = new RotateDrawable();
        Drawable plus = plusDrawable();
        if (plus == null) {
            Drawable current = target.getDrawable();
            plus = current instanceof RotateDrawable wrapper ? wrapper.getDrawable() : current;
        }
        if (plus == null) return;
        rotate.setDrawable(plus);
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
        animator.setInterpolator(ROTATION_INTERPOLATOR);
        animator.addUpdateListener(animation ->
                addRotationLevel = (int) animation.getAnimatedValue());
        animator.start();
        addRotationAnimator = animator;
    }

    /** Drops a pending rotation when the active bar has neither Add nor Exit. */
    public void resetAddRotation() {
        cancelAddRotation();
        addRotationLevel = 0;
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

    private int onSurfaceColor() {
        TypedValue value = new TypedValue();
        activity.getTheme().resolveAttribute(
                com.google.android.material.R.attr.colorOnSurface, value, true);
        return value.data;
    }

    private static int clampRotationLevel(int level) {
        return Math.max(0, Math.min(ADD_ROTATION_MAX_LEVEL, level));
    }

    /** Runs a built-in {@code sel:*} selection bar action and returns true if recognized. */
    public boolean executeSelectionAction(String actionId) {
        if (actionId == null) return false;
        switch (actionId) {
            case "select_all":
                for (MainFilesArrayAdapter adapter : activeMultiSelectAdapters()) adapter.selectAll();
                return true;
            case "invert":
                for (MainFilesArrayAdapter adapter : activeMultiSelectAdapters()) adapter.invertSelection();
                return true;
            case "same_type":
                for (MainFilesArrayAdapter adapter : activeMultiSelectAdapters()) adapter.selectSameType();
                return true;
            case "help":
                showHelp();
                return true;
            case "exit":
                exitAll();
                return true;
            default:
                return false;
        }
    }

    private void showHelp() {
        applyChrome(DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.multi_select)
                .setMessage(activity.getString(R.string.multiselect_hint))
                .setPositiveButton(android.R.string.ok, null)));
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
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
            if (pane != null && pane.getAdapter() instanceof MainFilesArrayAdapter adapter && adapter.isMultiSelectMode()) {
                out.add(adapter);
            }
        }
        return out;
    }
}
