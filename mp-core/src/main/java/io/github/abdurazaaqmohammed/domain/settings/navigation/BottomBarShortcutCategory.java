package io.github.abdurazaaqmohammed.domain.settings.navigation;

/** Identifies the source menu category of a custom long-press shortcut. */
public enum BottomBarShortcutCategory {
    DEFAULT(""),
    RIGHT_MENU("right:"),
    LEFT_MENU("left:");

    public final String prefix;

    BottomBarShortcutCategory(String prefix) {
        this.prefix = prefix;
    }
}
