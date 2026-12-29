package io.github.abdurazaaqmohammed.domain.files;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure selection-set logic extracted from MultiSelectController.
 *
 * <p>Source: app/src/main/java/io/github/abdurazaaqmohammed/ui/files/MultiSelectController.java</p>
 * <p>The controller keeps one adapter per pane. The controller reads the
 * per-position selection state through those adapters. This class keeps only
 * the collection rules. It has no adapter and no Android type.</p>
 */
public class SelectionSetRules {

    /** Shared stateless instance. */
    public static final SelectionSetRules defaultInstance = new SelectionSetRules();

    /**
     * Counts the selected entries in a per-position flag list.
     *
     * <p>Mirrors the per-position bookkeeping the controller reads when it
     * checks isMultiSelectMode (MultiSelectController lines 189-208).
     * A null list reports zero.</p>
     *
     * @param isSelectedPerPosition one flag per list position, may be null
     * @return number of true flags
     */
    public int countSelected(List<Boolean> isSelectedPerPosition) {
        int out = 0;
        if (isSelectedPerPosition == null) return out;
        for (Boolean flag : isSelectedPerPosition) {
            if (flag != null && flag) out++;
        }
        return out;
    }

    /**
     * Tells whether every position is selected. This is the select-all condition.
     *
     * <p>The controller runs this idea for each pane when it dispatches the
     * select_all action (MultiSelectController lines 141-163). An empty list
     * reports true, because no position is left unselected.</p>
     *
     * @param isSelectedPerPosition one flag per list position, may be null
     * @return true when every position is selected
     */
    public boolean isAllSelected(List<Boolean> isSelectedPerPosition) {
        if (isSelectedPerPosition == null) return true;
        for (Boolean flag : isSelectedPerPosition) {
            if (flag == null || !flag) return false;
        }
        return true;
    }

    /**
     * Inverts every selection flag. This backs the invert action.
     *
     * <p>Source: MultiSelectController lines 148-150, which call the adapter
     * invertSelection method for each active pane.</p>
     *
     * @param isSelectedPerPosition one flag per list position, may be null
     * @return a new list with each flag inverted, null stays null
     */
    public List<Boolean> invertSelected(List<Boolean> isSelectedPerPosition) {
        if (isSelectedPerPosition == null) return null;
        List<Boolean> out = new ArrayList<>();
        for (Boolean flag : isSelectedPerPosition) {
            out.add(flag == null || !flag);
        }
        return out;
    }

    /**
     * Filters the shown paths and keeps only the paths the caller lists as selected.
     *
     * <p>Source: MultiSelectController lines 202-211, which build a new list of
     * adapters from the pane views. The same loop pattern collects the matching
     * entries and skips the rest.</p>
     *
     * @param allPaths      the full ordered path list, may be null
     * @param selectedPaths the selected paths, may be null
     * @return the selected paths in allPaths order, never null
     */
    public List<String> filterSelected(List<String> allPaths, List<String> selectedPaths) {
        List<String> out = new ArrayList<>();
        if (allPaths == null || selectedPaths == null) return out;
        for (String path : allPaths) {
            if (selectedPaths.contains(path)) out.add(path);
        }
        return out;
    }

    /**
     * Removes the selected paths from a list and returns the remaining paths.
     *
     * <p>Source: MultiSelectController lines 157-159, which run the exit action
     * for every active pane and drop the pane selection.</p>
     *
     * @param allPaths      the full ordered path list, may be null
     * @param selectedPaths the selected paths, may be null
     * @return the paths without the selected ones, never null
     */
    public List<String> removeSelected(List<String> allPaths, List<String> selectedPaths) {
        List<String> out = new ArrayList<>();
        if (allPaths == null) return out;
        if (selectedPaths == null) {
            out.addAll(allPaths);
            return out;
        }
        for (String path : allPaths) {
            if (!selectedPaths.contains(path)) out.add(path);
        }
        return out;
    }
}
