package io.github.abdurazaaqmohammed.data.settings.main;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.data.prefs.DirSizeCache;
import io.github.abdurazaaqmohammed.data.prefs.ListPrefs;
import io.github.abdurazaaqmohammed.data.prefs.PrivilegeChannelPrefs;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.data.prefs.WorkingModePrefs;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarOverflowMode;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SelectionBarItems;

/** Preference adapter delegating typed settings to the existing preference helpers. */
public final class AppSettingsPrefsAdapter implements AppSettingsPrefsPort {

    private final Context appContext;
    private final SharedPreferences prefs;
    private final ListPrefs listPrefs;

    public AppSettingsPrefsAdapter(Context context) {
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
        this.prefs = PreferenceManager.getDefaultSharedPreferences(this.appContext);
        this.listPrefs = new ListPrefs(this.appContext);
    }

    @Override
    public String getString(String key, String defValue) {
        return prefs.getString(key, defValue);
    }

    @Override
    public void putString(String key, String value) {
        prefs.edit().putString(key, value).apply();
    }

    @Override
    public boolean getBoolean(String key, boolean defValue) {
        return prefs.getBoolean(key, defValue);
    }

    @Override
    public void putBoolean(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    @Override
    public void putBooleanAndInt(String boolKey, boolean boolValue, String intKey, int intValue) {
        prefs.edit().putBoolean(boolKey, boolValue).putInt(intKey, intValue).apply();
    }

    @Override
    public int getInt(String key, int defValue) {
        return prefs.getInt(key, defValue);
    }

    @Override
    public void putInt(String key, int value) {
        prefs.edit().putInt(key, value).apply();
    }

    @Override
    public void remove(String key) {
        prefs.edit().remove(key).apply();
    }

    @Override
    public boolean contains(String key) {
        return prefs.contains(key);
    }

    @Override
    public String workingMode() {
        WorkingModePrefs.WorkingMode mode = WorkingModePrefs.get(appContext);
        return mode != null ? mode.key : WorkingModePrefs.WorkingMode.NON_ROOT.key;
    }

    @Override
    public void setWorkingMode(String mode) {
        WorkingModePrefs.WorkingMode target;
        if (WorkingModePrefs.WorkingMode.ROOT.key.equals(mode)) {
            target = WorkingModePrefs.WorkingMode.ROOT;
        } else if (WorkingModePrefs.WorkingMode.SHIZUKU.key.equals(mode)) {
            target = WorkingModePrefs.WorkingMode.SHIZUKU;
        } else {
            target = WorkingModePrefs.WorkingMode.NON_ROOT;
        }
        WorkingModePrefs.set(appContext, target);
    }

    @Override
    public void refreshWorkingModeMirror() {
        WorkingModePrefs.refreshMirror(appContext);
    }

    @Override
    public boolean isRootChannelEnabled() {
        return PrivilegeChannelPrefs.enabled(appContext, PrivilegeChannelPrefs.Channel.ROOT);
    }

    @Override
    public void setRootChannelEnabled(boolean enabled) {
        PrivilegeChannelPrefs.setEnabled(appContext, PrivilegeChannelPrefs.Channel.ROOT, enabled);
    }

    @Override
    public boolean isDhizukuChannelEnabled() {
        return PrivilegeChannelPrefs.enabled(appContext, PrivilegeChannelPrefs.Channel.DHIZUKU);
    }

    @Override
    public void setDhizukuChannelEnabled(boolean enabled) {
        PrivilegeChannelPrefs.setEnabled(appContext, PrivilegeChannelPrefs.Channel.DHIZUKU, enabled);
    }

    @Override
    public boolean isShizukuChannelEnabled() {
        return PrivilegeChannelPrefs.enabled(appContext, PrivilegeChannelPrefs.Channel.SHIZUKU);
    }

    @Override
    public void setShizukuChannelEnabled(boolean enabled) {
        PrivilegeChannelPrefs.setEnabled(appContext, PrivilegeChannelPrefs.Channel.SHIZUKU, enabled);
    }

    @Override
    public boolean isPrivilegeChannelEnabled(String channel) {
        PrivilegeChannelPrefs.Channel ch = channelOf(channel);
        return ch != null && PrivilegeChannelPrefs.enabled(appContext, ch);
    }

    @Override
    public void setPrivilegeChannelEnabled(String channel, boolean enabled) {
        PrivilegeChannelPrefs.Channel ch = channelOf(channel);
        if (ch != null) PrivilegeChannelPrefs.setEnabled(appContext, ch, enabled);
    }

    private static PrivilegeChannelPrefs.Channel channelOf(String channel) {
        if (channel == null) return null;
        String c = channel.trim().toLowerCase(java.util.Locale.ROOT);
        switch (c) {
            case "root":
                return PrivilegeChannelPrefs.Channel.ROOT;
            case "dhizuku":
                return PrivilegeChannelPrefs.Channel.DHIZUKU;
            case "shizuku":
                return PrivilegeChannelPrefs.Channel.SHIZUKU;
            default:
                return null;
        }
    }

    @Override
    public boolean showFilePermissions() {
        return UiPrefs.showFilePermissions(appContext);
    }

    @Override
    public void setShowFilePermissions(boolean value) {
        UiPrefs.setShowFilePermissions(appContext, value);
    }

    @Override
    public boolean iconTapTogglesSelection() {
        return UiPrefs.iconTapTogglesSelection(appContext);
    }

    @Override
    public void setIconTapTogglesSelection(boolean value) {
        UiPrefs.setIconTapTogglesSelection(appContext, value);
    }

    @Override
    public boolean confirmDelete() {
        return UiPrefs.confirmDelete(appContext);
    }

    @Override
    public void setConfirmDelete(boolean value) {
        putBoolean(UiPrefs.CONFIRM_DELETE_KEY, value);
    }

    @Override
    public boolean showRestoreDialog() {
        return UiPrefs.showRestoreDialog(appContext);
    }

    @Override
    public void setShowRestoreDialog(boolean value) {
        putBoolean(UiPrefs.SHOW_RESTORE_DIALOG_KEY, value);
    }

    @Override
    public boolean deferredArchiveSave() {
        return UiPrefs.deferredArchiveSave(appContext);
    }

    @Override
    public void setDeferredArchiveSave(boolean value) {
        putBoolean(UiPrefs.DEFERRED_ARCHIVE_SAVE_KEY, value);
    }

    @Override
    public boolean genBackup() {
        return UiPrefs.genBackup(appContext);
    }

    @Override
    public void setGenBackup(boolean value) {
        putBoolean("gen_backup", value);
    }

    @Override
    public boolean preserveMtime() {
        return getBoolean("preserve_mtime", true);
    }

    @Override
    public void setPreserveMtime(boolean value) {
        putBoolean("preserve_mtime", value);
    }

    @Override
    public boolean autosign() {
        return getBoolean("autosign", true);
    }

    @Override
    public void setAutosign(boolean value) {
        putBoolean("autosign", value);
    }

    @Override
    public boolean silentInstall() {
        return getBoolean("silent_install", false);
    }

    @Override
    public void setSilentInstall(boolean value) {
        putBoolean("silent_install", value);
    }

    @Override
    public boolean shizukuSilentInstall() {
        return getBoolean("shizuku_silent_install", false);
    }

    @Override
    public void setShizukuSilentInstall(boolean value) {
        putBoolean("shizuku_silent_install", value);
    }

    @Override
    public boolean playerOpenInActivity() {
        return getBoolean("player_open_activity", false);
    }

    @Override
    public void setPlayerOpenInActivity(boolean value) {
        putBoolean("player_open_activity", value);
    }

    @Override
    public boolean backNavigatesFolders() {
        return getBoolean("back_navigates_folders", true);
    }

    @Override
    public void setBackNavigatesFolders(boolean value) {
        putBoolean("back_navigates_folders", value);
    }

    @Override
    public int themeStyle() {
        return getInt("theme", 0);
    }

    @Override
    public void setThemeStyle(int styleRes) {
        putInt("theme", styleRes);
    }

    @Override
    public String appFont() {
        return getString("app_font", "");
    }

    @Override
    public void setAppFont(String fontValue) {
        putString("app_font", fontValue == null ? "" : fontValue);
    }

    @Override
    public String paneHighlightStyle() {
        return getString("pane_highlight_style", "underline");
    }

    @Override
    public void setPaneHighlightStyle(String style) {
        putString("pane_highlight_style", style == null ? "underline" : style);
    }

    @Override
    public boolean paneHighlightAnimate() {
        return getBoolean("pane_highlight_animate", true);
    }

    @Override
    public void setPaneHighlightAnimate(boolean value) {
        putBoolean("pane_highlight_animate", value);
    }

    @Override
    public int fileListScale() {
        return UiPrefs.getScale(appContext);
    }

    @Override
    public void setFileListScale(int value) {
        putInt("file_list_scale", value);
    }

    @Override
    public int filenameMaxLines() {
        return UiPrefs.getMaxLines(appContext);
    }

    @Override
    public void setFilenameMaxLines(int value) {
        putInt("filename_max_lines", value);
    }

    @Override
    public boolean smallerFontInTightButtons() {
        return UiPrefs.smallerFontInTightButtons(appContext);
    }

    @Override
    public void setSmallerFontInTightButtons(boolean value) {
        UiPrefs.setSmallerFontInTightButtons(appContext, value);
    }

    @Override
    public float nameTextSize(int scale) {
        return UiPrefs.nameSize(scale);
    }

    @Override
    public float dateTextSize(int scale) {
        return UiPrefs.dateSize(scale);
    }

    @Override
    public int rowPaddingVerticalPx(int scale) {
        return UiPrefs.rowPaddingVerticalPx(appContext, scale);
    }

    @Override
    public int rowMinHeightPx(int scale) {
        return UiPrefs.rowMinHeightPx(appContext, scale);
    }

    @Override
    public String datePattern() {
        return UiPrefs.getDatePattern(appContext);
    }

    @Override
    public void setDatePattern(String pattern) {
        putString("date_format", pattern == null ? "" : pattern);
    }

    @Override
    public String formatDate(long millis) {
        return UiPrefs.formatDate(appContext, millis);
    }

    @Override
    public String folderAnim() {
        return UiPrefs.folderAnim(appContext);
    }

    @Override
    public void setFolderAnim(String value) {
        putString(UiPrefs.FOLDER_ANIM_KEY, value == null ? UiPrefs.FOLDER_ANIM_DEFAULT : value);
    }

    @Override
    public int folderSizeMode() {
        return UiPrefs.folderSizeMode(appContext);
    }

    @Override
    public void setFolderSizeMode(int value) {
        putInt(UiPrefs.FOLDER_SIZE_KEY, value);
    }

    @Override
    public String fileIconStyle() {
        return UiPrefs.fileIconStyle(appContext);
    }

    @Override
    public void setFileIconStyle(String style) {
        UiPrefs.setFileIconStyle(appContext, style);
    }

    @Override
    public boolean use3dIcons() {
        return UiPrefs.use3dIcons(appContext);
    }

    @Override
    public void setUse3dIcons(boolean value) {
        UiPrefs.setUse3dIcons(appContext, value);
    }

    @Override
    public boolean multiWindow() {
        return UiPrefs.isMultiWindow(appContext);
    }

    @Override
    public void setMultiWindow(boolean value) {
        UiPrefs.setMultiWindow(appContext, value);
    }

    @Override
    public boolean soEditorShowExtra() {
        return UiPrefs.soEditorShowExtra(appContext);
    }

    @Override
    public void setSoEditorShowExtra(boolean value) {
        UiPrefs.setSoEditorShowExtra(appContext, value);
    }

    @Override
    public boolean soEditorReadableNames() {
        return UiPrefs.soEditorReadableNames(appContext);
    }

    @Override
    public void setSoEditorReadableNames(boolean value) {
        UiPrefs.setSoEditorReadableNames(appContext, value);
    }

    @Override
    public String conflictNamingStyle() {
        return UiPrefs.conflictNamingStyle(appContext);
    }

    @Override
    public void setConflictNamingStyle(String style) {
        putString(UiPrefs.CONFLICT_NAMING_KEY,
                style == null ? UiPrefs.CONFLICT_NAMING_DEFAULT : style);
    }

    @Override
    public String minimizedProcessesMenuSide() {
        return UiPrefs.isMinimizedProcessesInLeftMenu(appContext)
                ? UiPrefs.MINIMIZED_MENU_LEFT : UiPrefs.MINIMIZED_MENU_RIGHT;
    }

    @Override
    public void setMinimizedProcessesMenuSide(String side) {
        UiPrefs.setMinimizedProcessesMenuSide(appContext, side);
    }

    @Override
    public boolean minimizedProcessesIndividual() {
        return UiPrefs.isMinimizedProcessesIndividual(appContext);
    }

    @Override
    public void setMinimizedProcessesIndividual(boolean value) {
        UiPrefs.setMinimizedProcessesDisplayMode(appContext,
                value ? UiPrefs.MINIMIZED_DISPLAY_INDIVIDUAL : UiPrefs.MINIMIZED_DISPLAY_GROUPED);
    }

    @Override
    public String startupMode(boolean pane1) {
        return UiPrefs.startupMode(appContext, pane1);
    }

    @Override
    public void setStartupMode(boolean pane1, String mode) {
        putString(pane1 ? "startup_1" : "startup_2", mode == null ? "home" : mode);
    }

    @Override
    public String homeDir(boolean pane1) {
        return getString(pane1 ? "home1" : "home2", "");
    }

    @Override
    public void setHomeDir(boolean pane1, String path) {
        putString(pane1 ? "home1" : "home2", path == null ? "" : path);
    }

    @Override
    public String appPathDir(String defValue) {
        return UiPrefs.appPathDir(appContext, defValue);
    }

    @Override
    public void setAppPathDir(String path) {
        putString("app_path_dir", path == null ? "" : path);
    }

    @Override
    public String defaultAppDir() {
        return UiPrefs.defaultAppDir();
    }

    @Override
    public String apkExtractDir(String defValue) {
        return UiPrefs.apkExtractDir(appContext, defValue);
    }

    @Override
    public void setApkExtractDir(String path) {
        putString("apk_extract_dir", path == null ? "" : path);
    }

    @Override
    public String defaultApkExtractDir() {
        return UiPrefs.defaultApkExtractDir(appContext);
    }

    @Override
    public String logsDir(String defValue) {
        return UiPrefs.logsDir(appContext, defValue);
    }

    @Override
    public void setLogsDir(String path) {
        putString("logs_dir", path == null ? "" : path);
    }

    @Override
    public File keysDir() {
        return UiPrefs.keysDir(appContext);
    }

    @Override
    public String suCommand() {
        return getString("su_command", "");
    }

    @Override
    public void setSuCommand(String command) {
        putString("su_command", command == null ? "" : command);
    }

    @Override
    public String compressLevel(String defValue) {
        return getString("compressLevel", defValue);
    }

    @Override
    public void setCompressLevel(String level) {
        putString("compressLevel", level == null ? "" : level);
    }

    @Override
    public int searchHistoryLimit() {
        return getInt("search_history_limit", 50);
    }

    @Override
    public void setSearchHistoryLimit(int limit) {
        putInt("search_history_limit", limit);
    }

    @Override
    public String installerCustomPackage() {
        return getString("installer_custom_pkg", "");
    }

    @Override
    public void setInstallerCustomPackage(String value) {
        putString("installer_custom_pkg", value == null ? "" : value);
    }

    @Override
    public List<String> bottomBarButtons(boolean selectionBar) {
        List<BottomBarItem> parsed = selectionBar
                ? SelectionBarItems.parse(prefs.getString(SelectionBarItems.PREF_KEY, null))
                : BottomBarItemRules.defaultInstance.parse(prefs.getString(BottomBarItemsPort.PREF_KEY, null));
        List<String> out = new ArrayList<>(parsed.size());
        for (BottomBarItem item : parsed) {
            if (item != null) out.add(item.rawValue());
        }
        return out;
    }

    @Override
    public void setBottomBarButtons(boolean selectionBar, List<String> rawItems) {
        setBottomBarButtons(prefs, selectionBar, rawItems);
    }

    public static void setBottomBarButtons(SharedPreferences prefs, boolean selectionBar,
                                           List<String> rawItems) {
        List<BottomBarItem> items = new ArrayList<>();
        if (rawItems != null) {
            for (String raw : rawItems) {
                BottomBarItem item = BottomBarItemRules.defaultInstance.parseItem(raw);
                if (item == null) continue;
                if (selectionBar && !BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(item.kind())) continue;
                items.add(item);
            }
        }
        SharedPreferences.Editor editor = prefs.edit();
        if (selectionBar) {
            if (SelectionBarItems.isDefault(items)) {
                editor.remove(SelectionBarItems.PREF_KEY);
            } else {
                editor.putString(SelectionBarItems.PREF_KEY, SelectionBarItems.serialize(items));
            }
        } else {
            if (BottomBarItemRules.defaultInstance.isDefault(items)) {
                editor.remove(BottomBarItemsPort.PREF_KEY);
            } else {
                editor.putString(BottomBarItemsPort.PREF_KEY, BottomBarItemRules.defaultInstance.serialize(items));
            }
        }
        editor.apply();
    }

    @Override
    public int bottomBarMaxButtons() {
        return BottomBarItemRules.MAX_BUTTONS;
    }

    @Override
    public String bottomBarOverflowMode() {
        return BottomBarOverflowMode.fromRaw(
                prefs.getString(BottomBarOverflowMode.PREF_KEY, null)).rawValue;
    }

    @Override
    public void setBottomBarOverflowMode(String mode) {
        BottomBarOverflowMode parsed = BottomBarOverflowMode.fromRaw(mode);
        SharedPreferences.Editor editor = prefs.edit();
        if (parsed == BottomBarOverflowMode.SCROLL) {
            editor.remove(BottomBarOverflowMode.PREF_KEY);
        } else {
            editor.putString(BottomBarOverflowMode.PREF_KEY, parsed.rawValue);
        }
        editor.apply();
    }

    @Override
    public Long peekDirSize(File dir) {
        return DirSizeCache.peek(dir);
    }

    @Override
    public void invalidateDirSize(File dir) {
        DirSizeCache.invalidate(dir);
    }

    @Override
    public void invalidateDirSizePrefix(File root) {
        DirSizeCache.invalidatePrefix(root);
    }

    @Override
    public void resetDirSizeCache() {
        DirSizeCache.resetAll();
    }

    @Override
    public int folderSortBy(String folderPath) {
        return listPrefs.sortBy(folderPath);
    }

    @Override
    public boolean folderSortReverse(String folderPath) {
        return listPrefs.sortReverse(folderPath);
    }

    @Override
    public void saveFolderSort(String folderPath, int sortBy, boolean reverse) {
        listPrefs.saveSort(folderPath, sortBy, reverse);
    }

    @Override
    public boolean showSystemHidden() {
        return listPrefs.showSystemHidden();
    }

    @Override
    public boolean showManualHidden() {
        return listPrefs.showManualHidden();
    }
}
