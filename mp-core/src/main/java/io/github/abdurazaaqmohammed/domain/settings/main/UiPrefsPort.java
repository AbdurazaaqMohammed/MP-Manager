package io.github.abdurazaaqmohammed.domain.settings.main;

import java.io.File;

/**
 * Pure preference reads for row metrics, folder animation, icon-tap
 * selection, conflict naming, backups, minimized-process layout, date
 * formatting, and storage directories. Values mirror data.prefs.UiPrefs;
 * the implementation delegates there.
 */
public interface UiPrefsPort {

    /** Folder transition animation modes. */
    String FOLDER_ANIM_OFF = "off";
    String FOLDER_ANIM_SLIDE = "slide";
    String FOLDER_ANIM_SLIDE_UP = "slide_up";
    String FOLDER_ANIM_FADE = "fade";

    /** Duplicate-conflict naming styles; see FileUtils.ConflictStyle. */
    String CONFLICT_NAMING_PAREN = "paren";
    String CONFLICT_NAMING_TIMESTAMP = "timestamp";

    /** Folder size display modes and their storage key. */
    String FOLDER_SIZE_KEY = "show_folder_size_mode";
    int FOLDER_SIZE_USER = 0;
    int FOLDER_SIZE_NONE = 2;

    /** Icon style that renders file rows with the modern icon set. */
    String ICON_STYLE_MODERN = "modern";

    /** Row scale percentage, clamped to 60..140. */
    int scale();

    /** Maximum filename lines per row, clamped to 1..8. */
    int maxLines();

    /** Name text size in sp for the given row scale. */
    float nameSize(int scale);

    /** Date text size in sp for the given row scale. */
    float dateSize(int scale);

    /** Icon size in pixels for the given row scale. */
    int iconDp(int scale);

    /** Vertical row padding in pixels for the given row scale. */
    int rowPaddingVerticalPx(int scale);

    /** Minimum row height in pixels for the given row scale. */
    int rowMinHeightPx(int scale);

    /** Saved folder transition animation mode. */
    String folderAnim();

    /** Saved folder size display mode. */
    int folderSizeMode();

    /** Whether tapping a row icon toggles its selection. */
    boolean iconTapTogglesSelection();

    /** Saved duplicate-conflict naming style. */
    String conflictNamingStyle();

    /** Whether copy and move operations create .bak backups. */
    boolean genBackup();

    /** Whether delete operations ask for confirmation first. */
    boolean confirmDelete();

    /** Whether tapping an editor .bak asks to restore it. */
    boolean showRestoreDialog();

    /** Whether file rows show Unix permissions instead of dates. */
    boolean showFilePermissions();

    /** Saved file icon style. */
    String fileIconStyle();

    /** Saved date pattern for date text. */
    String datePattern();

    /** Formats a timestamp with the saved date pattern. */
    String formatDate(long timeMillis);

    /** Formats a timestamp with the given date pattern. */
    String formatDate(String pattern, long timeMillis);

    /** Whether the minimized-processes menu shows in the left pane. */
    boolean isMinimizedProcessesInLeftMenu();

    /** Whether minimized processes show as individual cards. */
    boolean isMinimizedProcessesIndividual();

    /** Bundled framework resources directory (app files dir + "frameworks"). */
    File frameworkDir();

    /** Signing keys directory (app dir + "keys"). */
    File keysDir();

    /** Tight-screen button font shrink flag; mirrors data.prefs.UiPrefs. */
    boolean smallerFontInTightButtons();

    /** Configured app data dir; mirrors UiPrefs.appPathDir(ctx, defaultAppDir()). */
    String appPathDir();

    /** Saved startup pane mode for the given pane; "last" or a folder path. */
    String startupMode(boolean pane1);

    /** Whether archive sessions save back into the archive only on demand. */
    boolean deferredArchiveSave();
}