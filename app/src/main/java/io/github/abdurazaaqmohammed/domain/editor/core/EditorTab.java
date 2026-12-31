package io.github.abdurazaaqmohammed.domain.editor.core;

/**
 * Explorer pager tab of the DEX editor. The raw "openTab" int codes and
 * the -1 unset value are frozen wire format.
 */
public enum EditorTab {
    UNSET(-1),
    TREE(0),
    HISTORY(1),
    SEARCH(2),
    STRINGS(3);

    private final int wireCode;

    EditorTab(int wireCode) {
        this.wireCode = wireCode;
    }

    public int wireCode() {
        return wireCode;
    }

    /** Maps a raw wire code; unknown codes (including -1) map to UNSET. */
    public static EditorTab fromCode(int code) {
        for (EditorTab tab : values()) {
            if (tab.wireCode == code) return tab;
        }
        return UNSET;
    }
}