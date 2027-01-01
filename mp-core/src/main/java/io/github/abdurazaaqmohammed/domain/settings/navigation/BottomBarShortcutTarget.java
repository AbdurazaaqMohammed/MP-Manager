package io.github.abdurazaaqmohammed.domain.settings.navigation;

/** Decoded long-press shortcut target for a bottom bar button. */
public record BottomBarShortcutTarget(BottomBarShortcutCategory category,
                                      String payload,
                                      String rawValue) {
    public boolean isCustom() {
        return category != null
                && category != BottomBarShortcutCategory.DEFAULT
                && payload != null
                && !payload.isEmpty();
    }
}
