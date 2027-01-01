package io.github.abdurazaaqmohammed.domain.settings.navigation;

/** One primary or selection button entry in a bottom bar. */
public record BottomBarItem(BottomBarKind kind, String id) {
    public BottomBarItem {
        if (kind == null || id == null || id.isEmpty()) {
            throw new IllegalArgumentException("Bottom bar item needs a kind and id");
        }
    }

    public boolean isNav() {
        return kind == BottomBarKind.NAV;
    }

    public String rawValue() {
        return kind.prefix + id;
    }
}
