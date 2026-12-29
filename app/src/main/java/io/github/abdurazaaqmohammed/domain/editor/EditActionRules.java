package io.github.abdurazaaqmohammed.domain.editor;

/** Pure decisions from UnifiedEditorFragment.executeEditAction (L2165, L2198-L2201). */
public final class EditActionRules {

    public static final EditActionRules defaultInstance = new EditActionRules();

    private EditActionRules() {
    }

    /**
     * L2165: {@code if (which != 0 && which != EDIT_ACTION_CUSTOMIZE && !editor.isEditable()) return;}.
     * Returns true when the edit action may run.
     */
    public boolean canRunEditAction(boolean editorEditable, int which, int customizeActionId) {
        return editorEditable || which == 0 || which == customizeActionId;
    }

    /**
     * Case 8 title-case expression: when the line is non-empty, upper-case the
     * first character and lower-case the remainder.
     */
    public String toTitleCaseLine(String lineText) {
        if (lineText == null || lineText.isEmpty()) {
            return lineText;
        }
        return lineText.substring(0, 1).toUpperCase(java.util.Locale.ROOT)
                + lineText.substring(1).toLowerCase(java.util.Locale.ROOT);
    }
}
