package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure filter and sort conditions for one plain folder listing.
 *
 * <p>Source conditions come from MainActivity.listPlainFolder (L3065-3175)
 * and the helpers it routes through:
 * SortFilterController.isNotHidden (L209-214),
 * SortFilterController.filterNotHidden (L216-233),
 * SortFilterController.applyFilterToPane (L168, L185),
 * FileSorting.sortFiles (L164-188),
 * FileSorting.getExt (L37-41).
 *
 * <p>Pass plain values instead of File calls.
 * Use fileName for getName(), dirFlag for isDirectory(), and
 * pathManuallyHidden for manuallyHidden().contains(getPath()).
 * Keep each expression identical to the original condition.
 */
public final class FolderListFilterRules {

    /** Shared instance for callers that hold a rules handle. */
    public static final FolderListFilterRules defaultInstance = new FolderListFilterRules();

    private FolderListFilterRules() {
        // Singleton handle only.
    }

    // ── hidden-name filtering ──────────────────────────────────────────

    /** System hidden-name test. Original: name != null && name.startsWith("."). */
    public boolean isSystemHiddenName(String fileName) {
        return fileName != null && fileName.startsWith(".");
    }

    /** System-hidden gate. Original: showSystemHidden || name == null || !name.startsWith("."). */
    public boolean isSystemHiddenVisible(boolean showSystemHidden, String fileName) {
        return showSystemHidden || fileName == null || !fileName.startsWith(".");
    }

    /** Manual-hidden gate. Original: showManualHidden || !manuallyHidden.contains(path). */
    public boolean isManualHiddenVisible(boolean showManualHidden, boolean pathManuallyHidden) {
        return showManualHidden || !pathManuallyHidden;
    }

    /** Entry gate. Original: system gate && manual gate (isNotHidden L212-213). */
    public boolean isEntryVisible(boolean showSystemHidden, String fileName,
                                  boolean showManualHidden, boolean pathManuallyHidden) {
        return (showSystemHidden || fileName == null || !fileName.startsWith("."))
                && (showManualHidden || !pathManuallyHidden);
    }

    /** Drop test for the kept list. Original: L225-229. */
    public boolean shouldDropFromListing(boolean showSystemHidden, String fileName,
                                         boolean showManualHidden, boolean pathManuallyHidden) {
        return (!showSystemHidden && fileName != null && fileName.startsWith("."))
                || (!showManualHidden && pathManuallyHidden);
    }

    // ── name text filter ───────────────────────────────────────────────

    /** Filter-bar match. Original: name.toLowerCase().contains(filter) || name.equals(".."). */
    public boolean matchesNameFilter(String fileName, String filter) {
        if (fileName == null) return false;
        return fileName.toLowerCase().contains(filter) || fileName.equals("..");
    }

    // ── directory/file ordering ────────────────────────────────────────

    /** Folder-first order. Original: sortFiles L185-186. */
    public int compareDirFirst(boolean dirA, boolean dirB) {
        if (dirA && !dirB) return -1;
        if (!dirA && dirB) return 1;
        return 0;
    }

    // ── sort comparisons ───────────────────────────────────────────────

    /** Original: Long.compare(sizes[a], sizes[b]) (sortFiles L170). */
    public int compareSize(long sizeA, long sizeB) {
        return Long.compare(sizeA, sizeB);
    }

    /** Original: Long.compare(times[a], times[b]) (sortFiles L174). */
    public int compareDate(long timeA, long timeB) {
        return Long.compare(timeA, timeB);
    }

    /** Original: exts[a].compareToIgnoreCase(exts[b]) (sortFiles L178). */
    public int compareType(String extA, String extB) {
        return extA.compareToIgnoreCase(extB);
    }

    /** Original: reverse ? -result : result (sortFiles L187). */
    public int applyReverse(int result, boolean reverse) {
        return reverse ? -result : result;
    }

    /** Extension for type sort. Original: getExt L37-41. */
    public String extensionOf(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot == -1 ? "" : name.substring(dot + 1);
    }
}
