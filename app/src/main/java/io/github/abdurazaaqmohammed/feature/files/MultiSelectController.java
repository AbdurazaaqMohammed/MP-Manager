package io.github.abdurazaaqmohammed.feature.files;

import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;

/**
 * Multi-select state controller and action dispatcher for {@link MainActivity}.
 * Selection bottom-bar buttons and layout modes are bound independently by
 * {@link io.github.abdurazaaqmohammed.ui.main.BottomBarViewBinder}.
 */
public class MultiSelectController {

    private final MainActivity activity;
    private boolean multiSelectUIActive;
    private int uiGeneration;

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
            activity.refreshBottomBar();
        });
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
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.multi_select)
                .setMessage(activity.getString(R.string.multiselect_hint))
                .setPositiveButton(android.R.string.ok, null)
                .show();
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
