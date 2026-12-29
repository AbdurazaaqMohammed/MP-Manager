package io.github.abdurazaaqmohammed.domain.settings;

/**
 * Value, index, and flag rules for the configurable bar card and the
 * general select wiring. Logic extracted verbatim from SettingsController
 * (wireGeneralSelect L536-558, bindConfigurableBarCard L1097-1217).
 * Shared instance for callers that route through an interface-like handle.
 */
public final class BarCardRules {

    public static final BarCardRules defaultInstance = new BarCardRules();

    private BarCardRules() {
        // utility class
    }

    /**
     * Original: SettingsController L538,
     * selected >= 0 && selected < options.length ? selected : 0.
     */
    public int clampSelectedIndex(int selected, int optionCount) {
        return selected >= 0 && selected < optionCount ? selected : 0;
    }

    /**
     * Original: SettingsController L1130 and L1154, index > 0.
     */
    public boolean canMoveUp(int index) {
        return index > 0;
    }

    /**
     * Original: SettingsController L1131 and L1157, index < items.size() - 1.
     */
    public boolean canMoveDown(int index, int size) {
        return index < size - 1;
    }

    /**
     * Original: SettingsController L1132 and L1160, items.size() <= 1 blocks
     * the remove action. Remove is allowed when size > 1.
     */
    public boolean canRemoveRow(int size) {
        return size > 1;
    }

    /**
     * Original: SettingsController L1172 and L1185, items.size() >= maxButtons
     * blocks the add action. Add is enabled when size < maxButtons.
     */
    public boolean canAddButton(int size, int maxButtons) {
        return size < maxButtons;
    }

    /**
     * Original: SettingsController L1178,
     * !isDefault(scope, items) || hasCustomShortcuts.
     */
    public boolean resetEnabled(boolean isDefault, boolean hasCustomShortcuts) {
        return !isDefault || hasCustomShortcuts;
    }
}
