package io.github.abdurazaaqmohammed.domain.image;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure sibling-order decisions for the image viewer swipe queue.
 * Handles archive and folder path parts, saved sort-key lookup, and start index resolution.
 */
public final class ImageSiblingOrderRules {

    public static final ImageSiblingOrderRules defaultInstance = new ImageSiblingOrderRules();

    private ImageSiblingOrderRules() {
    }

    /** Returns the file name after the last slash, or an empty string for null input. */
    public String baseNameOf(String path) {
        if (path == null) return "";
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    /** Returns the parent path before the last slash, or an empty string at the root. */
    public String parentPathOf(String entryPath) {
        if (entryPath == null) return "";
        int slash = entryPath.lastIndexOf('/');
        return slash >= 0 ? entryPath.substring(0, slash) : "";
    }

    /** Returns true when entryPath sits directly inside parentFolder and not deeper. */
    public boolean isDirectChildOf(String entryPath, String parentFolder) {
        if (entryPath == null) return false;
        String expected = parentFolder == null ? "" : parentFolder;
        return parentPathOf(entryPath).equals(expected);
    }

    /**
     * Resolves the archive folder sort key in zip!parent form.
     * The exact key wins ties over the slash-suffixed key.
     * The slash-suffixed key is used only for non-root folders when no exact sort is saved.
     */
    public String resolveArchiveSortFolderKey(String zipPath, String parentFolder,
                                              boolean hasExactSort, boolean hasSlashSort) {
        String zip = zipPath == null ? "" : zipPath;
        String parent = parentFolder == null ? "" : parentFolder;
        String base = zip + "!" + parent;
        if (!parent.isEmpty() && !hasExactSort && hasSlashSort) {
            return base + "/";
        }
        return base;
    }

    /**
     * Returns a new list that preserves orderedPaths and appends startPath only when absent.
     * An existing position of startPath wins over appending a duplicate at the end.
     */
    public List<String> ensureStartPathInOrder(List<String> orderedPaths, String startPath) {
        List<String> result = orderedPaths == null ? new ArrayList<>() : new ArrayList<>(orderedPaths);
        if (!result.contains(startPath)) {
            result.add(startPath);
        }
        return result;
    }

    /**
     * Resolves the initial viewer page from the ordered sibling list.
     * A non-negative restoredIndex takes precedence over the startPath position and is clamped to size - 1.
     * A missing startPath falls back to index 0. Null or empty lists return -1.
     */
    public int resolveStartIndex(List<String> orderedPaths, String startPath, int restoredIndex) {
        if (orderedPaths == null || orderedPaths.isEmpty()) return -1;
        int idx = orderedPaths.indexOf(startPath);
        if (idx < 0) idx = 0;
        if (restoredIndex >= 0) {
            return Math.min(restoredIndex, orderedPaths.size() - 1);
        }
        return idx;
    }
}
