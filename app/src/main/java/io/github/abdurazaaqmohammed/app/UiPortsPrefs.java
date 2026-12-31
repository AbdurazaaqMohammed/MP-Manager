package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsPrefs {
    private UiPortsPrefs() {}
    public static io.github.abdurazaaqmohammed.domain.prefs.UiStorePort uiStore() { return ServiceLocator.get().uiStore(); }
    public static io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort appSettingsPrefs() { return ServiceLocator.get().appSettingsPrefs(); }
    public static io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort uiPrefs() { return ServiceLocator.get().uiPrefs(); }
    public static io.github.abdurazaaqmohammed.domain.settings.main.ListPrefsPort listPrefs() { return ServiceLocator.get().listPrefs(); }
    public static io.github.abdurazaaqmohammed.domain.settings.main.SearchHistoryPrefsPort searchHistoryPrefs() { return ServiceLocator.get().searchHistoryPrefs(); }
    public static io.github.abdurazaaqmohammed.domain.settings.main.WorkingModePrefsPort workingModePrefs() { return ServiceLocator.get().workingModePrefs(); }
    public static io.github.abdurazaaqmohammed.domain.settings.main.PrivilegeChannelPrefsPort privilegeChannelPrefs() { return ServiceLocator.get().privilegeChannelPrefs(); }
    public static io.github.abdurazaaqmohammed.domain.settings.InstalledExtraPacks installedExtraPacks() { return ServiceLocator.get().installedExtraPacks(); }
    public static io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort bottomBarShortcuts() { return ServiceLocator.get().bottomBarShortcuts(); }
    public static io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemsPort bottomBarItems() { return ServiceLocator.get().bottomBarItems(); }
    public static io.github.abdurazaaqmohammed.domain.settings.navigation.SidebarPinsPort sidebarPins() { return ServiceLocator.get().sidebarPins(); }
    public static io.github.abdurazaaqmohammed.domain.settings.navigation.BookmarkPrefsPort bookmarkPrefs() { return ServiceLocator.get().bookmarkPrefs(); }
    public static io.github.abdurazaaqmohammed.domain.settings.theme.ThemePrefsPort themePrefs() { return ServiceLocator.get().themePrefs(); }
    public static io.github.abdurazaaqmohammed.domain.settings.theme.HapticsPrefsPort hapticsPrefs() { return ServiceLocator.get().hapticsPrefs(); }
    public static io.github.abdurazaaqmohammed.domain.settings.theme.ShortcutPrefsPort shortcutPrefs() { return ServiceLocator.get().shortcutPrefs(); }
}
