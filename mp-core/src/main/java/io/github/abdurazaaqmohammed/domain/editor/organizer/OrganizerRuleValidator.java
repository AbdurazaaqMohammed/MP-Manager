package io.github.abdurazaaqmohammed.domain.editor.organizer;



public interface OrganizerRuleValidator {
    String ACTION_MOVE = "MOVE";
    String ACTION_COPY = "COPY";
    String ACTION_RENAME = "RENAME";
    String ACTION_DELETE = "DELETE";
    String CATEGORY_ALL = "ALL";
    boolean hasText(String value);
    boolean needsTargetDir(String action);
    boolean usesNameTemplate(String action);
    boolean usesConflict(String action);
    boolean usesTrash(String action);
    boolean trashOnDelete(String action, boolean trashChecked);
    boolean isNameValid(String name);
    boolean isSourceDirValid(String sourceDir);
    boolean isTargetDirValid(String action, String targetDir);
    boolean isValid(String name, String sourceDir, String action, String targetDir);
    String effectiveCategoryName(String pattern, String chipCategoryName);
    String initialPattern(String pattern, String categoryName, String categoryPattern);
    long[] withCurrent(long[] presets, long current);
    int indexOfValue(long[] values, long value);
    long valueAt(long[] values, int index);
}
