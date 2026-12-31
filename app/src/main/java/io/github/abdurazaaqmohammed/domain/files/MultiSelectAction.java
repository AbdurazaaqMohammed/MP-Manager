package io.github.abdurazaaqmohammed.domain.files;

/**
 * Typed key for multi-select actions. Wire format strings are frozen.
 */
public enum MultiSelectAction {
    SELECT_ALL("select_all"),
    INVERT("invert"),
    SAME_TYPE("same_type"),
    HELP("help"),
    EXIT("exit");

    private final String key;

    MultiSelectAction(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }

    /** Maps a raw action id; unknown or null ids map to null. */
    public static MultiSelectAction fromKey(String id) {
        for (MultiSelectAction action : values()) {
            if (action.key.equals(id)) return action;
        }
        return null;
    }
}