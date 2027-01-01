package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * W-13 pass 1 (R14): legacy theme storage upgrade extracted from MainActivity.
 * Bodies byte-identical; instance access goes through {@code main}.
 */
final class ThemeUpgradeOps {
    private ThemeUpgradeOps() {
    }

    /**
     * One-time upgrade from legacy theme storage (boolean "systemTheme" +
     * int style-res "theme") to ThemeRegistry's string id. Runs before
     * BaseActivity applies the theme so first launch after update is correct.
     */
    static void upgradeThemePrefsIfNeeded(MainActivity main) {
        try {
            io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort prefs = UiPortsPrefs.appSettingsPrefs();
            if (prefs.contains(ThemeRegistry.PREF_KEY)) return;
            String id;
            if (prefs.getBoolean("systemTheme", true)) {
                id = BuiltInThemes.SYSTEM_DEFAULT_ID;
            } else {
                int legacy = prefs.getInt("theme", 0);
                if (legacy == R.style.Theme_MyApp_Light) id = BuiltInThemes.LIGHT_ID;
                else if (legacy == R.style.Theme_MyApp_Black) id = BuiltInThemes.BLACK_ID;
                else id = BuiltInThemes.DARK_ID;
            }
            ThemeRegistry.setCurrentId(main, id);
        } catch (Exception ignored) {
        }
    }
}