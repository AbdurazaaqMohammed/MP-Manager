package io.github.abdurazaaqmohammed.domain.editor.dex;

/**
 * The kind of an editor tab. UI code maps its raw tab int through
 * {@link #of(int)} once, at the rule boundary.
 */
public enum EditorTabKind {
    SMALI,
    JAVA,
    GRAPH;

    /**
     * Maps a raw tab type to a kind: 0 is SMALI, 1 is JAVA, 2 is GRAPH.
     * The editor only creates tabs with these three values. Unknown
     * values map to SMALI.
     */
    public static EditorTabKind of(int tabType) {
        switch (tabType) {
            case 1:
                return JAVA;
            case 2:
                return GRAPH;
            default:
                return SMALI;
        }
    }
}