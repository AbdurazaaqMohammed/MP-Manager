package io.github.abdurazaaqmohammed.domain.editor.organizer;

/**
 * Pure validation and field rules for the organizer rule editor. Action and
 * category parameters are enum {@code name()} strings so this class depends
 * only on Java primitives and Strings.
 */
public final class OrganizerRuleValidator {

    public static final String ACTION_MOVE = "MOVE";
    public static final String ACTION_COPY = "COPY";
    public static final String ACTION_RENAME = "RENAME";
    public static final String ACTION_DELETE = "DELETE";
    public static final String CATEGORY_ALL = "ALL";

    private OrganizerRuleValidator() {}

    public static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    /** True when the action needs a destination folder (MOVE or COPY). */
    public static boolean needsTargetDir(String action) {
        return ACTION_MOVE.equals(action) || ACTION_COPY.equals(action);
    }

    public static boolean usesNameTemplate(String action) {
        return ACTION_RENAME.equals(action);
    }

    public static boolean usesConflict(String action) {
        return !ACTION_DELETE.equals(action);
    }

    public static boolean usesTrash(String action) {
        return ACTION_DELETE.equals(action);
    }

    public static boolean trashOnDelete(String action, boolean trashChecked) {
        return usesTrash(action) && trashChecked;
    }

    public static boolean isNameValid(String name) {
        return hasText(name);
    }

    public static boolean isSourceDirValid(String sourceDir) {
        return hasText(sourceDir);
    }

    public static boolean isTargetDirValid(String action, String targetDir) {
        return !needsTargetDir(action) || hasText(targetDir);
    }

    public static boolean isValid(String name, String sourceDir, String action,
                                  String targetDir) {
        return isNameValid(name) && isSourceDirValid(sourceDir)
                && isTargetDirValid(action, targetDir);
    }

    /** Non-empty pattern replaces the chip category with ALL; blank keeps the chip. */
    public static String effectiveCategoryName(String pattern, String chipCategoryName) {
        if (hasText(pattern)) return CATEGORY_ALL;
        return chipCategoryName == null ? CATEGORY_ALL : chipCategoryName;
    }

    /**
     * Initial pattern text on open: the stored pattern, or the category's
     * wildcard list when an older rule stored only a non-ALL category.
     */
    public static String initialPattern(String pattern, String categoryName,
                                        String categoryPattern) {
        String p = pattern == null ? "" : pattern;
        if (!hasText(p) && categoryName != null && !CATEGORY_ALL.equals(categoryName)
                && categoryPattern != null) {
            return categoryPattern;
        }
        return p;
    }

    /** Presets plus the rule's own value (clamped to >= 0) in sorted position. */
    public static long[] withCurrent(long[] presets, long current) {
        long value = Math.max(0, current);
        if (presets == null) return new long[]{value};
        for (long preset : presets) {
            if (preset == value) return presets.clone();
        }
        long[] merged = new long[presets.length + 1];
        int at = 0;
        while (at < presets.length && presets[at] < value) {
            merged[at] = presets[at];
            at++;
        }
        merged[at] = value;
        for (int i = at; i < presets.length; i++) merged[i + 1] = presets[i];
        return merged;
    }

    public static int indexOfValue(long[] values, long value) {
        if (values != null) {
            for (int i = 0; i < values.length; i++) {
                if (values[i] == value) return i;
            }
        }
        return 0;
    }

    public static long valueAt(long[] values, int index) {
        if (values == null || index < 0 || index >= values.length) return 0;
        return Math.max(0, values[index]);
    }
}
