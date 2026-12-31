package io.github.abdurazaaqmohammed.domain.settings.main;

import java.io.File;
import java.util.List;

/** Typed application settings port with generic key-value access and high-frequency typed items. */
public interface AppSettingsPrefsPort {

    // ------------------------------------------------------------------
    // Generic key-value access over the default preference store
    // ------------------------------------------------------------------

    String getString(String key, String defValue);

    void putString(String key, String value);

    boolean getBoolean(String key, boolean defValue);

    void putBoolean(String key, boolean value);

    int getInt(String key, int defValue);

    void putInt(String key, int value);

    void remove(String key);

    boolean contains(String key);

    // ------------------------------------------------------------------
    // Working mode and privilege channels
    // ------------------------------------------------------------------

    /** Returns the legacy mode key: {@code non_root}, {@code root} or {@code shizuku}. */
    String workingMode();

    /** Returns the human-readable mode label. Mirrors the legacy labels; an unknown key maps to the non-root label. */
    default String workingModeLabel() {
        String mode = workingMode();
        if ("root".equals(mode)) return "Root";
        if ("shizuku".equals(mode)) return "Shizuku";
        return "Non-root";
    }

    void setWorkingMode(String mode);

    void refreshWorkingModeMirror();

    boolean isRootChannelEnabled();

    void setRootChannelEnabled(boolean enabled);

    boolean isDhizukuChannelEnabled();

    void setDhizukuChannelEnabled(boolean enabled);

    boolean isShizukuChannelEnabled();

    void setShizukuChannelEnabled(boolean enabled);

    boolean isPrivilegeChannelEnabled(String channel);

    void setPrivilegeChannelEnabled(String channel, boolean enabled);

    // ------------------------------------------------------------------
    // Permissions, delete, backup, install and navigation switches
    // ------------------------------------------------------------------

    boolean showFilePermissions();

    void setShowFilePermissions(boolean value);

    boolean iconTapTogglesSelection();

    void setIconTapTogglesSelection(boolean value);

    boolean confirmDelete();

    void setConfirmDelete(boolean value);

    boolean showRestoreDialog();

    void setShowRestoreDialog(boolean value);

    boolean deferredArchiveSave();

    void setDeferredArchiveSave(boolean value);

    boolean genBackup();

    void setGenBackup(boolean value);

    boolean preserveMtime();

    void setPreserveMtime(boolean value);

    boolean autosign();

    void setAutosign(boolean value);

    boolean silentInstall();

    void setSilentInstall(boolean value);

    boolean shizukuSilentInstall();

    void setShizukuSilentInstall(boolean value);

    boolean playerOpenInActivity();

    void setPlayerOpenInActivity(boolean value);

    boolean backNavigatesFolders();

    void setBackNavigatesFolders(boolean value);

    // ------------------------------------------------------------------
    // Theme, font, list scale, animation and naming
    // ------------------------------------------------------------------

    int themeStyle();

    void setThemeStyle(int styleRes);

    String appFont();

    void setAppFont(String fontValue);

    String paneHighlightStyle();

    void setPaneHighlightStyle(String style);

    boolean paneHighlightAnimate();

    void setPaneHighlightAnimate(boolean value);

    int fileListScale();

    void setFileListScale(int value);

    int filenameMaxLines();

    void setFilenameMaxLines(int value);

    boolean smallerFontInTightButtons();

    void setSmallerFontInTightButtons(boolean value);

    float nameTextSize(int scale);

    float dateTextSize(int scale);

    int rowPaddingVerticalPx(int scale);

    int rowMinHeightPx(int scale);

    String datePattern();

    void setDatePattern(String pattern);

    String formatDate(long millis);

    String folderAnim();

    void setFolderAnim(String value);

    int folderSizeMode();

    void setFolderSizeMode(int value);

    String fileIconStyle();

    void setFileIconStyle(String style);

    boolean use3dIcons();

    void setUse3dIcons(boolean value);

    boolean multiWindow();

    void setMultiWindow(boolean value);

    boolean soEditorShowExtra();

    void setSoEditorShowExtra(boolean value);

    boolean soEditorReadableNames();

    void setSoEditorReadableNames(boolean value);

    String conflictNamingStyle();

    void setConflictNamingStyle(String style);

    String minimizedProcessesMenuSide();

    void setMinimizedProcessesMenuSide(String side);

    boolean minimizedProcessesIndividual();

    void setMinimizedProcessesIndividual(boolean value);

    // ------------------------------------------------------------------
    // Startup folders, paths and misc text settings
    // ------------------------------------------------------------------

    String startupMode(boolean pane1);

    void setStartupMode(boolean pane1, String mode);

    String homeDir(boolean pane1);

    void setHomeDir(boolean pane1, String path);

    String appPathDir(String defValue);

    void setAppPathDir(String path);

    String defaultAppDir();

    String apkExtractDir(String defValue);

    void setApkExtractDir(String path);

    String defaultApkExtractDir();

    String logsDir(String defValue);

    void setLogsDir(String path);

    File keysDir();

    String suCommand();

    void setSuCommand(String command);

    String compressLevel(String defValue);

    void setCompressLevel(String level);

    int searchHistoryLimit();

    void setSearchHistoryLimit(int limit);

    String installerCustomPackage();

    void setInstallerCustomPackage(String value);

    // ------------------------------------------------------------------
    // Bottom bar button and overflow settings
    // ------------------------------------------------------------------

    /** Ordered raw button tokens (for example {@code nav:...} or {@code file:...}). */
    List<String> bottomBarButtons(boolean selectionBar);

    void setBottomBarButtons(boolean selectionBar, List<String> rawItems);

    int bottomBarMaxButtons();

    /** Overflow mode raw value: {@code scroll}, {@code two_rows} or {@code shrink}. */
    String bottomBarOverflowMode();

    void setBottomBarOverflowMode(String mode);

    // ------------------------------------------------------------------
    // Folder size cache and per-folder list preferences
    // ------------------------------------------------------------------

    Long peekDirSize(File dir);

    void invalidateDirSize(File dir);

    void invalidateDirSizePrefix(File root);

    void resetDirSizeCache();

    int folderSortBy(String folderPath);

    boolean folderSortReverse(String folderPath);

    void saveFolderSort(String folderPath, int sortBy, boolean reverse);

    boolean showSystemHidden();

    boolean showManualHidden();

    /** Writes a boolean and an integer preference key in one atomic commit. */
    default void putBooleanAndInt(String boolKey, boolean boolValue, String intKey, int intValue) {
        putBoolean(boolKey, boolValue);
        putInt(intKey, intValue);
    }
}

