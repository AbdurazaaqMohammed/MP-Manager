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



}
