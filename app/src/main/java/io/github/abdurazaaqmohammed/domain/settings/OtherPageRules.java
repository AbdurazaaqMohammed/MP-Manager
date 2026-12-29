package io.github.abdurazaaqmohammed.domain.settings;

/**
 * Pure rules extracted from SettingsController. Each method maps a UI decision
 * to a simple condition. No imports. No Android types.
 */
public final class OtherPageRules {

    public static final OtherPageRules defaultInstance = new OtherPageRules();

    private OtherPageRules() {
    }

    /**
     * SettingsController.bindOtherPage, line 991. The check-now row is hidden
     * when check-for-updates is on.
     */
    public boolean shouldCheckNowRowVisible(boolean checkForUpdates) {
        return !checkForUpdates;
    }

    /**
     * SettingsController.bindGeneralPage, lines 325-328. The accent row is
     * enabled and clickable only when the theme is not pure black.
     */
    public boolean isAccentRowEnabled(boolean pureBlack) {
        return !pureBlack;
    }

    /**
     * SettingsController.setupFontSettings, lines 2511-2514. Fall back to the
     * first font when the current font value is not in the list.
     */
    public int fontIndexOrFirst(int index) {
        return index >= 0 ? index : 0;
    }

    /**
     * SettingsController.bindGeneralPage, lines 421-429. Map a theme id to the
     * theme button index. Unknown ids select the system button.
     */
    public int themeButtonIndex(String themeId) {
        if ("light".equals(themeId)) {
            return 0;
        }
        if ("dark".equals(themeId)) {
            return 1;
        }
        if ("black".equals(themeId)) {
            return 2;
        }
        return 3;
    }

    /**
     * SettingsController.bindGeneralPage, lines 418-420. Selection becomes
     * mandatory when no pack is active.
     */
    public boolean isSelectionRequired(boolean hasActivePack) {
        return !hasActivePack;
    }
}
