package io.github.abdurazaaqmohammed.domain.editor.dex;

/**
 * Pure visibility and enable rules for the dex editor options menu.
 * Extracted from DexEditorActivity.onPrepareOptionsMenu (lines 1060-1131).
 * Methods take plain booleans only. They never touch Menu, MenuItem, or R.id.
 */
public final class OptionsMenuStateRules {

    public static final OptionsMenuStateRules defaultInstance = new OptionsMenuStateRules();

    private OptionsMenuStateRules() {
    }

    /**
     * Smali-only items: undo, redo, save, navigation, edit menu,
     * smali instruction, resource-ids resolve, clean control flow,
     * and the read-only check.
     * Original field: boolean isSmali = tab.type == 0 (line 1069).
     * Used at lines 1073-1074, 1077, 1088-1089, 1092, 1095, 1099, 1102, 1115.
     *
     * @param tabKind the kind of the active tab
     */
    public boolean isSmaliOnlyItemVisible(EditorTabKind tabKind) {
        return tabKind == EditorTabKind.SMALI;
    }

    /**
     * Legacy boolean form of {@link #isSmaliOnlyItemVisible(EditorTabKind)}.
     *
     * @param isSmali true when the active tab is a smali tab
     */
    public boolean isSmaliOnlyItemVisible(boolean isSmali) {
        return isSmali;
    }

    /**
     * The view-smali item shows only for Java tabs.
     * Original field: boolean isJava = tab.type == 1 (line 1070).
     * Used at line 1094.
     *
     * @param tabKind the kind of the active tab
     */
    public boolean isViewSmaliItemVisible(EditorTabKind tabKind) {
        return tabKind == EditorTabKind.JAVA;
    }

    /**
     * Legacy boolean form of {@link #isViewSmaliItemVisible(EditorTabKind)}.
     *
     * @param isJava true when the active tab is a Java tab
     */
    public boolean isViewSmaliItemVisible(boolean isJava) {
        return isJava;
    }

    /**
     * Text-tool items: jump-to-line, search, syntax, previous/next position,
     * start/end of line, search panel, and wrap text. Graph tabs hide them.
     * Original field: boolean isGraph = tab.type == 2 (line 1071).
     * Used at lines 1098, 1109-1112, 1120.
     *
     * @param tabKind the kind of the active tab
     */
    public boolean isTextToolItemVisible(EditorTabKind tabKind) {
        return tabKind != EditorTabKind.GRAPH;
    }

    /**
     * Legacy boolean form of {@link #isTextToolItemVisible(EditorTabKind)}.
     *
     * @param isGraph true when the active tab is a graph tab
     */
    public boolean isTextToolItemVisible(boolean isGraph) {
        return !isGraph;
    }



    /**
     * The mode toggle title flips with the Java mode flag:
     * Java mode shows the switch-to-smali title, otherwise switch-to-Java.
     * Original field: isJavaMode (line 1064).
     *
     * @param isJavaMode true when the editor runs in Java mode
     * @return true when the title must show switch-to-smali
     */
    public boolean isSwitchToSmaliTitle(boolean isJavaMode) {
        return isJavaMode;
    }
}
