package io.github.abdu.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsPrefs {
    private UiPortsPrefs() {}
    public static io.github.abdu.domain.prefs.UiStorePort uiStore() { return ServiceBridge.services().uiStore(); }
    public static io.github.abdu.domain.settings.main.AppSettingsPrefsPort appSettingsPrefs() { return ServiceBridge.services().appSettingsPrefs(); }
    public static io.github.abdu.domain.settings.main.UiPrefsPort uiPrefs() { return ServiceBridge.services().uiPrefs(); }
    public static io.github.abdu.domain.settings.main.ListPrefsPort listPrefs() { return ServiceBridge.services().listPrefs(); }
    public static io.github.abdu.domain.settings.main.SearchHistoryPrefsPort searchHistoryPrefs() { return ServiceBridge.services().searchHistoryPrefs(); }
    public static io.github.abdu.privilege.api.WorkingModePrefsPort workingModePrefs() { return ServiceBridge.services().workingModePrefs(); }
    public static io.github.abdu.privilege.api.PrivilegeChannelPrefsPort privilegeChannelPrefs() { return ServiceBridge.services().privilegeChannelPrefs(); }
    public static io.github.abdu.domain.settings.InstalledExtraPacks installedExtraPacks() { return ServiceBridge.services().installedExtraPacks(); }
    public static io.github.abdu.domain.settings.navigation.BottomBarShortcutsPort bottomBarShortcuts() { return ServiceBridge.services().bottomBarShortcuts(); }
    public static io.github.abdu.domain.settings.navigation.BottomBarItemsPort bottomBarItems() { return ServiceBridge.services().bottomBarItems(); }
    public static io.github.abdu.domain.settings.navigation.SidebarPinsPort sidebarPins() { return ServiceBridge.services().sidebarPins(); }
    public static io.github.abdu.domain.settings.navigation.BookmarkPrefsPort bookmarkPrefs() { return ServiceBridge.services().bookmarkPrefs(); }
    public static io.github.abdu.domain.settings.theme.ThemePrefsPort themePrefs() { return ServiceBridge.services().themePrefs(); }
    public static io.github.abdu.domain.settings.theme.HapticsPrefsPort hapticsPrefs() { return ServiceBridge.services().hapticsPrefs(); }
    public static io.github.abdu.domain.settings.theme.ShortcutPrefsPort shortcutPrefs() { return ServiceBridge.services().shortcutPrefs(); }
    public static io.github.abdu.mcp.api.McpPrefsPort mcpPrefs() { return ServiceBridge.services().mcpPrefs(); }
    public static boolean genBackup() { return ServiceBridge.services().genBackup(); }
}
