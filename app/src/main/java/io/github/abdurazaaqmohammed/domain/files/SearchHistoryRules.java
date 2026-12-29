package io.github.abdurazaaqmohammed.domain.files;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure string list rules for search hit and history entry handling.
 *
 * <p>Source file: FileSearchController.java
 * <p>Each method copies the loops and conditions from the source file verbatim.
 * <p>Only String, List, and int parameters remain. No framework types appear here.
 */
public final class SearchHistoryRules {

    public static final SearchHistoryRules defaultInstance = new SearchHistoryRules();

    private SearchHistoryRules() {
    }

    /**
     * Keeps the recent entry list at the size cap and joins entries into a preview.
     *
     * <p>Extracted from FileSearchController.publishSearchHit, lines 1390-1398.
     * <p>The same cap and join logic is duplicated at lines 2092-2100.
     * <p>The source runs this block inside a synchronized block.
     * <p>This method keeps only the list and string operations.
     */
    public String appendRecentEntry(List<String> matchedNames, String name) {
        if (matchedNames.size() >= 10) matchedNames.remove(0);
        matchedNames.add(name);
        StringBuilder sb = new StringBuilder();
        for (String n : matchedNames) {
            if (sb.length() > 0) sb.append("\n");
            sb.append("• ").append(n);
        }
        String preview = sb.toString();
        return preview;
    }

    /**
     * Appends the last entry to a base status line only when the entry is not empty.
     *
     * <p>Extracted from FileSearchController.formatNativeStatus, line 1383.
     * <p>The source method builds the base text from resources; this method
     * receives the base text as a parameter and keeps the ternary condition verbatim.
     */
    public String appendEntryToStatus(String base, String lastHit) {
        return (lastHit == null || lastHit.isEmpty()) ? base : base + " · " + lastHit;
    }

    /**
     * Collects distinct non-null entries into a new list.
     *
     * <p>Extracted from FileSearchController.selectedPaths, lines 281-287.
     * <p>The source loops over File items and stores each absolute path.
     * <p>This version loops over String items and keeps the same null check
     * and the same set-based deduplication.
     */
    public List<String> distinctEntries(List<String> selected) {
        Set<String> paths = new HashSet<>();
        for (String s : selected) {
            if (s != null) paths.add(s);
        }
        return new ArrayList<>(paths);
    }
}
