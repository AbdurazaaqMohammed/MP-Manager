package io.github.abdurazaaqmohammed.domain.editor.dex;

/**
 * Pure menu-dispatch rules for the Dex editor.
 * The activity owns views and actions. This class owns the decision logic.
 * The rules come from DexEditorActivity.onOptionsItemSelected (lines 1135-1306).
 */
public class DexMenuActionRules {

    /** Tab type for the graph view. */
    public static final int GRAPH_TAB_TYPE = 2;

    public static final DexMenuActionRules defaultInstance = new DexMenuActionRules();

    /**
     * Tab menu items need a visible tab area and a valid tab index.
     * Source: guard at line 1168.
     */
    public boolean shouldUseTabScopedActions(boolean tabAreaVisible, int tabIndex, int tabCount) {
        return tabAreaVisible && tabIndex != -1 && tabIndex < tabCount;
    }

    /**
     * The graph tab and a missing editor fragment go to the parent handler.
     * Source: lines 1181 and 1186.
     */
    public boolean shouldDelegateToSuper(EditorTabKind tabKind, boolean hasEditorFragment) {
        return tabKind == EditorTabKind.GRAPH || !hasEditorFragment;
    }

    /**
     * Legacy int form of {@link #shouldDelegateToSuper(EditorTabKind, boolean)}.
     * Maps the raw tab type at the rule boundary.
     */
    public boolean shouldDelegateToSuper(int tabType, boolean hasEditorFragment) {
        return shouldDelegateToSuper(EditorTabKind.of(tabType), hasEditorFragment);
    }

    /**
     * A checkable menu item flips its state on selection.
     * Source: wrap_text and read_only handling, lines 1274 and 1281.
     */
    public boolean nextToggleState(boolean current) {
        return !current;
    }

    /**
     * Opening a class in Smali needs a valid tab index.
     * Source: guard at line 1297.
     */
    public boolean canOpenClassInSmali(int tabIndex, int tabCount) {
        return tabIndex >= 0 && tabIndex < tabCount;
    }

    /**
     * The editor title shows the mode label only in Java mode.
     * Source: title format at lines 1149-1152.
     */
    public String nextEditorTitle(String baseTitle, String modeLabel, boolean javaMode) {
        if (javaMode) {
            return baseTitle + " [" + modeLabel + "]";
        }
        return baseTitle;
    }
}
