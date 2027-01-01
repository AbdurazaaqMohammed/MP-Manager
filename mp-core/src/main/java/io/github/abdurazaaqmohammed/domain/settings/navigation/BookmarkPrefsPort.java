package io.github.abdurazaaqmohammed.domain.settings.navigation;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Bookmark persistence port: the main bookmark list, group membership,
 * labels, tab order, and last tab index. Implementations live in data.
 *
 * <p>Callers keep their own in-memory caches. The adapter only does IO.
 * Preference keys and legacy storage formats stay behind the port.</p>
 */
public interface BookmarkPrefsPort {

    /** Loads the main bookmark list, including legacy storage formats. */
    ArrayList<File> loadBookmarks();

    /** Saves the main bookmark list. */
    void saveBookmarks(List<File> files);

    /** Loads custom display labels keyed by file path. */
    Map<String, String> loadLabels();

    /** Saves custom display labels keyed by file path. */
    void saveLabels(Map<String, String> labels);

    /** Loads group names in saved order. */
    List<String> loadGroups();

    /** Saves group names in saved order. */
    void saveGroups(List<String> groups);

    /** Loads the bookmark list of one group. */
    ArrayList<File> loadGroup(String group);

    /** Saves the bookmark list of one group. */
    void saveGroup(String group, List<File> files);

    /** Removes the stored list of one group. */
    void deleteGroup(String group);

    /** Loads the tab order; empty when never saved. */
    List<String> loadTabOrder();

    /** Saves the tab order. */
    void saveTabOrder(List<String> order);

    /** Returns the last used tab index, clamped to the valid range. */
    int lastTabIndex(int groupCount);
}