package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Pure-boolean UI state rules extracted from UnifiedEditorFragment.updateEditorUI.
 * Every method takes only primitive or String arguments and returns boolean or String.
 * No Android, data, feature, or third-party imports.
 */
public final class EditorUiStateRules {

    public static final EditorUiStateRules defaultInstance = new EditorUiStateRules();

    private EditorUiStateRules() {
    }

    /**
     * Line 1066 — returns true when the editor is in smali mode.
     */
    public boolean isSmaliEditor(boolean isSmali) {
        return isSmali;
    }

    /**
     * Line 1114 — returns true when the editor type is TYPE_JAVA.
     */
    public boolean isJavaEditor(int type) {
        return type == 1;
    }

    /**
     * Line 1093 — returns true when the given scope string targets smali syntax.
     */
    public boolean hasSmaliScope(String scope) {
        return scope != null && scope.contains("smali");
    }

    /**
     * Line 1068-1074 — returns the resolved scope for a smali editor.
     * Null when no scope information is available.
     */
    public String resolveSmaliScope(int currentGeneration, String requestedScope,
                                    boolean isBuiltInHidden) {
        if (currentGeneration > 0) {
            return requestedScope;
        }
        if (isBuiltInHidden) {
            return null;
        }
        return "source.smali";
    }

    /**
     * Line 1112/1117/1121 — returns true when the linear header should be visible.
     * Currently only smali mode shows the header.
     */
    public boolean isHeaderVisible(boolean isSmali) {
        return isSmali;
    }

    /**
     * Line 1113/1118/1122 — returns true when the editor is editable.
     * Only smali mode is editable; Java and default modes are read-only.
     */
    public boolean isEditorEditable(boolean isSmali, int type) {
        return isSmali;
    }
}
