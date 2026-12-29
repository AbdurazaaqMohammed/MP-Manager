package io.github.abdurazaaqmohammed.domain.files;

/**
 * Pure string rules for bookmark name and path processing.
 * Extracted from {@code BookmarksController}. Zero Android dependency.
 */
public final class BookmarkLabelRules {

    /** Singleton shared by all callers. */
    public static final BookmarkLabelRules defaultInstance = new BookmarkLabelRules();

    private BookmarkLabelRules() {
        // singleton
    }

    // --- Original: BookmarksController.java line 138-143 labelOf() fallback ---

    /**
     * Returns the label if non-empty, otherwise returns the fallback name.
     * Mirrors the {@code labelOf(File)} fallback from BookmarksController.
     *
     * @param label the current label (may be null)
     * @param fallback the name to use when label is empty (may be null)
     * @return label or fallback
     */
    public String labelOrDefault(String label, String fallback) {
        if (label != null && label.length() > 0) {
            return label;
        }
        return fallback != null ? fallback : "";
    }

    // --- Original: BookmarksController.java line 979-980 path trim & normalize ---

    /**
     * Returns the display path with backslashes replaced by forward slashes
     * and surrounding whitespace trimmed.
     * Mirrors the path normalization from the edit-bookmark dialog.
     *
     * @param rawPath the raw path string (may be null)
     * @return normalized display path, never null
     */
    public String normalizeDisplayPath(String rawPath) {
        String trimmed = (rawPath == null) ? "" : rawPath.trim();
        if (trimmed.length() == 0) {
            return "";
        }
        return trimmed.replace('\\', '/');
    }

    // --- Original: BookmarksController.java line 138-143 label null-check + line 596 inner name concat ---

    /**
     * Sanitizes a bookmark label by removing characters that break the
     * label-to-path mapping (forward slash and colon).
     * Also trims surrounding whitespace.
     *
     * @param label the raw label string (may be null)
     * @return sanitized label, never null
     */
    public String sanitizeBookmarkLabel(String label) {
        String trimmed = (label == null) ? "" : label.trim();
        if (trimmed.length() == 0) {
            return "";
        }
        return trimmed.replace('/', '_').replace(':', '_');
    }

    // --- Original: BookmarksController.java line 739 group name trim ---

    /**
     * Normalizes a group name: trims whitespace and returns empty string
     * when the input is null or blanks.
     * Mirrors the group name handling in the add-group dialog.
     *
     * @param raw the raw group name (may be null)
     * @return trimmed name, never null
     */
    public String normalizeGroupName(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        return trimmed.length() > 0 ? trimmed : "";
    }
}
