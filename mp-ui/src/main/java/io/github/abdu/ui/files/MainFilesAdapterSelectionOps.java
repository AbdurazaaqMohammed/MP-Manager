package io.github.abdu.ui.files;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import androidx.recyclerview.widget.RecyclerView;

// MainFilesArrayAdapter search-results mode flag and selection sanitizing. Bodies move verbatim from MainFilesArrayAdapter.
public final class MainFilesAdapterSelectionOps {
    private MainFilesAdapterSelectionOps() {}

    public static void setSearchResultsMode(MainFilesArrayAdapter host, boolean mode) {
        host.isSearchResultsMode = mode;
    }

    public static boolean isSearchResultsMode(MainFilesArrayAdapter host) {
        return host.isSearchResultsMode;
    }

    public static MainFilesArrayAdapter.MenuSelectionSnapshot captureMenuSelection(MainFilesArrayAdapter host) {
        Set<Integer> other = new HashSet<>();
        try {
            RecyclerView otherView = host.context.paneView(!host.pane1);
            if (otherView != null && otherView.getAdapter() instanceof MainFilesArrayAdapter otherAdapter) {
                other.addAll(otherAdapter.selectedPositions);
            }
        } catch (RuntimeException ignored) {
        }
        return new MainFilesArrayAdapter.MenuSelectionSnapshot(sanitizeSelectionPositions(host.selectedPositions, host.values.length), other);
    }

    /** Filters restored or recorded selection indices to rows that exist in this listing. */
    public static Set<Integer> sanitizeSelectionPositions(Collection<Integer> positions, int valuesLength) {
        Set<Integer> valid = new TreeSet<>();
        if (positions == null || valuesLength <= 0) return valid;
        for (Integer position : positions) {
            if (position != null && position > 0 && position < valuesLength) {
                valid.add(position);
            }
        }
        return valid;
    }
}
