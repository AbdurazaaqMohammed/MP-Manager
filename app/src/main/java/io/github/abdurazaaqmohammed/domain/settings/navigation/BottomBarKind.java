package io.github.abdurazaaqmohammed.domain.settings.navigation;

/** Identifies the action category of a bottom bar item. */
public enum BottomBarKind {
    NAV("nav:"),
    FILE("file:"),
    RIGHT("right:"),
    LEFT("left:"),
    SEL("sel:");

    public final String prefix;

    BottomBarKind(String prefix) {
        this.prefix = prefix;
    }
}
