package io.github.abdurazaaqmohammed.domain.settings.navigation;

/** Identifies the five classic customizable bottom bar navigation buttons. */
public enum BottomBarButtonId {
    BACK("bottom_shortcut_back"),
    FORWARD("bottom_shortcut_forward"),
    ADD("bottom_shortcut_add"),
    SYNC("bottom_shortcut_sync"),
    UP("bottom_shortcut_up");

    public final String prefKey;

    BottomBarButtonId(String prefKey) {
        this.prefKey = prefKey;
    }

    public static BottomBarButtonId fromPrefKey(String prefKey) {
        if (prefKey == null) return null;
        for (BottomBarButtonId id : values()) {
            if (id.prefKey.equals(prefKey)) return id;
        }
        return null;
    }
}
