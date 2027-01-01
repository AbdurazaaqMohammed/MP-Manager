package io.github.abdurazaaqmohammed.domain.editor.organizer;



public final class OrganizerRuleValidatorImpl implements OrganizerRuleValidator {

    public OrganizerRuleValidatorImpl() {}

    @Override
        public boolean hasText(String value) {
            return value != null && !value.trim().isEmpty();
        }

    @Override
        public boolean needsTargetDir(String action) {
            return ACTION_MOVE.equals(action) || ACTION_COPY.equals(action);
        }

    @Override
        public boolean usesNameTemplate(String action) {
            return ACTION_RENAME.equals(action);
        }

    @Override
        public boolean usesConflict(String action) {
            return !ACTION_DELETE.equals(action);
        }

    @Override
        public boolean usesTrash(String action) {
            return ACTION_DELETE.equals(action);
        }

    @Override
        public boolean trashOnDelete(String action, boolean trashChecked) {
            return usesTrash(action) && trashChecked;
        }

    @Override
        public boolean isNameValid(String name) {
            return hasText(name);
        }

    @Override
        public boolean isSourceDirValid(String sourceDir) {
            return hasText(sourceDir);
        }

    @Override
        public boolean isTargetDirValid(String action, String targetDir) {
            return !needsTargetDir(action) || hasText(targetDir);
        }

    @Override
        public boolean isValid(String name, String sourceDir, String action, String targetDir) {
            return isNameValid(name) && isSourceDirValid(sourceDir)
                    && isTargetDirValid(action, targetDir);
        }

    @Override
        public String effectiveCategoryName(String pattern, String chipCategoryName) {
            if (hasText(pattern)) return CATEGORY_ALL;
            return chipCategoryName == null ? CATEGORY_ALL : chipCategoryName;
        }

    @Override
        public String initialPattern(String pattern, String categoryName, String categoryPattern) {
            String p = pattern == null ? "" : pattern;
            if (!hasText(p) && categoryName != null && !CATEGORY_ALL.equals(categoryName)
                    && categoryPattern != null) {
                return categoryPattern;
            }
            return p;
        }

    @Override
        public long[] withCurrent(long[] presets, long current) {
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

    @Override
        public int indexOfValue(long[] values, long value) {
            if (values != null) {
                for (int i = 0; i < values.length; i++) {
                    if (values[i] == value) return i;
                }
            }
            return 0;
        }

    @Override
        public long valueAt(long[] values, int index) {
            if (values == null || index < 0 || index >= values.length) return 0;
            return Math.max(0, values[index]);
        }

}
