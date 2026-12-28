package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.preference.PreferenceManager;

import com.reandroid.apk.framework.InternalFrameworks;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class UiPrefs {

    public static final String[] DATE_PRESETS = {
            "yy-MM-dd HH:mm",
            "yyyy-MM-dd HH:mm",
            "dd/MM/yyyy HH:mm",
            "MM-dd-yyyy hh:mm a",
            "EEE, dd MMM yyyy HH:mm"
    };

    public static final String FOLDER_ANIM_KEY = "folder_transition";
    public static final String FOLDER_ANIM_OFF = "off";
    public static final String FOLDER_ANIM_SLIDE = "slide";
    public static final String FOLDER_ANIM_SLIDE_UP = "slide_up";
    public static final String FOLDER_ANIM_FADE = "fade";
    public static final String FOLDER_ANIM_SLIDE_FADE = "slide_fade";
    public static final String FOLDER_ANIM_DEFAULT = FOLDER_ANIM_FADE;

    /** Stateless decelerate curve reused across folder transitions to avoid
     * allocating a new interpolator on every directory change. */
    private static final DecelerateInterpolator FOLDER_TRANSITION_INTERPOLATOR =
            new DecelerateInterpolator();

    /** Duplicate-conflict naming styles; see FileUtils.ConflictStyle. */
    public static final String CONFLICT_NAMING_KEY = "conflict_naming_style";
    public static final String CONFLICT_NAMING_UNDERSCORE = "underscore";
    public static final String CONFLICT_NAMING_PAREN = "paren";
    public static final String CONFLICT_NAMING_TIMESTAMP = "timestamp";
    public static final String CONFLICT_NAMING_DEFAULT = CONFLICT_NAMING_UNDERSCORE;

    private UiPrefs() {
    }

    /**
     * Verifying a date pattern means building a {@link SimpleDateFormat}, which is
     * expensive. formatDate() runs once per bound row, so the verdict is memoized
     * instead of re-allocating a throwaway formatter on every call.
     */
    private static final Map<String, Boolean> VALID_DATE_PATTERNS = new ConcurrentHashMap<>();

    private static boolean isDatePatternValid(String pattern) {
        Boolean known = VALID_DATE_PATTERNS.get(pattern);
        if (known != null) return known;
        boolean valid;
        try {
            new SimpleDateFormat(pattern, Locale.getDefault());
            valid = true;
        } catch (Exception e) {
            valid = false;
        }
        VALID_DATE_PATTERNS.put(pattern, valid);
        return valid;
    }

    /**
     * Reusable formatter per thread. SimpleDateFormat is not thread safe and
     * constructing one is costly, so each thread keeps its own instance keyed by
     * the pattern it was built for.
     */
    private static final ThreadLocal<SimpleDateFormat> THREAD_DATE_FORMAT = new ThreadLocal<>();
    private static final ThreadLocal<String> THREAD_DATE_PATTERN = new ThreadLocal<>();

    public static int getScale(Context context) {
        try {
            int v = PreferenceManager.getDefaultSharedPreferences(context).getInt("file_list_scale", 100);
            return Math.max(60, Math.min(140, v));
        } catch (Exception e) {
            return 100;
        }
    }

    public static int getMaxLines(Context context) {
        try {
            int v = PreferenceManager.getDefaultSharedPreferences(context).getInt("filename_max_lines", 2);
            return Math.max(1, Math.min(8, v));
        } catch (Exception e) {
            return 2;
        }
    }

    public static String getDatePattern(Context context) {
        try {
            String p = PreferenceManager.getDefaultSharedPreferences(context).getString("date_format", DATE_PRESETS[0]);
            if (p == null || p.isEmpty()) return DATE_PRESETS[0];
            if (isDatePatternValid(p)) return p;
            return DATE_PRESETS[0];
        } catch (Exception e) {
            return DATE_PRESETS[0];
        }
    }

    /** Saved duplicate-conflict naming style, defaulting to underscore. */
    public static String conflictNamingStyle(Context context) {
        try {
            String saved = PreferenceManager.getDefaultSharedPreferences(context)
                    .getString(CONFLICT_NAMING_KEY, CONFLICT_NAMING_DEFAULT);
            if (saved == null || saved.isEmpty()) return CONFLICT_NAMING_DEFAULT;
            return saved;
        } catch (Exception e) {
            return CONFLICT_NAMING_DEFAULT;
        }
    }

    public static String formatDate(Context context, long millis) {
        return formatDate(getDatePattern(context), millis);
    }

    /** Formats with an already-resolved pattern, reusing this thread's formatter. */
    public static String formatDate(String pattern, long millis) {
        String effective = pattern;
        SimpleDateFormat fmt = THREAD_DATE_FORMAT.get();
        if (fmt == null || !effective.equals(THREAD_DATE_PATTERN.get())) {
            if (!isDatePatternValid(effective)) effective = DATE_PRESETS[0];
            try {
                fmt = new SimpleDateFormat(effective, Locale.getDefault());
            } catch (Exception e) {
                effective = DATE_PRESETS[0];
                try {
                    fmt = new SimpleDateFormat(effective, Locale.getDefault());
                } catch (Exception e2) {
                    return "";
                }
            }
            THREAD_DATE_FORMAT.set(fmt);
            THREAD_DATE_PATTERN.set(effective);
        }
        try {
            return fmt.format(new Date(millis));
        } catch (Exception e) {
            return "";
        }
    }

    public static float nameSize(int scale) {
        return 14f * scale / 100f;
    }

    public static float dateSize(int scale) {
        return 10f * scale / 100f;
    }

    public static int iconDp(Context context, int scale) {
        float density = context.getResources().getDisplayMetrics().density;
        return (int) (30f * scale / 100f * density + 0.5f);
    }

    public static int rowPaddingVerticalPx(Context context, int scale) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.max(1, Math.round(4f * scale / 100f * density));
    }

    public static int rowMinHeightPx(Context context, int scale) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.max(1, Math.round(36f * scale / 100f * density));
    }

    public static String startupMode(Context context, boolean pane1) {
        try {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            return prefs.getString(pane1 ? "startup_1" : "startup_2", "home");
        } catch (Exception e) {
            return "home";
        }
    }

    public static String appPathDir(Context context, String def) {
        try {
            String p = PreferenceManager.getDefaultSharedPreferences(context).getString("app_path_dir", "");
            if (p != null && !p.trim().isEmpty()) return p.trim();
        } catch (Exception ignored) {
        }
        return def;
    }

    public static String apkExtractDir(Context context, String def) {
        try {
            String p = PreferenceManager.getDefaultSharedPreferences(context).getString("apk_extract_dir", "");
            if (p != null && !p.trim().isEmpty()) return p.trim();
        } catch (Exception ignored) {
        }
        return def;
    }

    /** Logs directory override; falls back to {@code <app dir>/logs} when unset. */
    public static String logsDir(Context context, String def) {
        try {
            String p = PreferenceManager.getDefaultSharedPreferences(context).getString("logs_dir", "");
            if (p != null && !p.trim().isEmpty()) return p.trim();
        } catch (Exception ignored) {
        }
        return def;
    }

    /** Default working directory base ("MP Manager" on the sdcard). */
    public static String defaultAppDir() {
        return new File(Environment.getExternalStorageDirectory(), "MP Manager").getPath();
    }

    /** Default APK extract directory (inside app files directory or sdcard). */
    public static String defaultApkExtractDir(Context context) {
        String base = appPathDir(context, defaultAppDir());
        return new File(base, "Extracted APKs").getPath();
    }

    /**
     * Bundled framework resources belong in private app data, independently of
     * the user-selected working directory. Decode/build use this same location.
     * Legacy external copies are left intact; bundled APKs are extracted here
     * on startup without requiring shared-storage permission.
     */
    public static File frameworkDir(Context context) {
        File fw = new File(context.getFilesDir(), "frameworks");
        try {
            InternalFrameworks.setAndroidResourceDirectory(fw.getPath());
        } catch (Throwable ignored) {
        }
        return fw;
    }

    /** Keys directory (<app dir>/keys). */
    public static File keysDir(Context context) {
        return new File(appPathDir(context, defaultAppDir()), "keys");
    }

    public static boolean genBackup(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context).getBoolean("gen_backup", true);
        } catch (Exception e) {
            return true;
        }
    }

    /** Whether deleting files asks for confirmation first (default true). */
    public static final String CONFIRM_DELETE_KEY = "confirm_delete_dialog";

    public static boolean confirmDelete(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(CONFIRM_DELETE_KEY, true);
        } catch (Exception e) {
            return true;
        }
    }

    /** Whether tapping an editor .bak asks to restore it instead of opening its original format. */
    public static final String SHOW_RESTORE_DIALOG_KEY = "show_restore_dialog";

    public static boolean showRestoreDialog(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(SHOW_RESTORE_DIALOG_KEY, true);
        } catch (Exception e) {
            return true;
        }
    }

    public static String folderAnim(Context context) {
        try {
            String v = PreferenceManager.getDefaultSharedPreferences(context).getString(FOLDER_ANIM_KEY, FOLDER_ANIM_DEFAULT);
            if (v == null) return FOLDER_ANIM_DEFAULT;
            switch (v) {
                case FOLDER_ANIM_OFF:
                case FOLDER_ANIM_SLIDE:
                case FOLDER_ANIM_SLIDE_UP:
                case FOLDER_ANIM_FADE:
                case FOLDER_ANIM_SLIDE_FADE:
                    return v;
                default:
                    return FOLDER_ANIM_DEFAULT;
            }
        } catch (Exception e) {
            return FOLDER_ANIM_DEFAULT;
        }
    }

    public static void playFolderTransition(View pane) {
        if (pane == null) return;
        String mode = folderAnim(pane.getContext());
        if (FOLDER_ANIM_OFF.equals(mode)) return;
        try {
            pane.animate().cancel();
            float density = pane.getResources().getDisplayMetrics().density;
            long dur = 170;
            DecelerateInterpolator interp = FOLDER_TRANSITION_INTERPOLATOR;
            if (FOLDER_ANIM_FADE.equals(mode)) {
                pane.setAlpha(0.35f);
                pane.setTranslationX(0f);
                pane.setTranslationY(0f);
                pane.animate().alpha(1f).setDuration(dur).setInterpolator(interp).start();
            } else if (FOLDER_ANIM_SLIDE_UP.equals(mode)) {
                pane.setAlpha(0.4f);
                pane.setTranslationX(0f);
                pane.setTranslationY(22f * density);
                pane.animate().alpha(1f).translationY(0f).setDuration(dur).setInterpolator(interp).start();
            } else {
                pane.setAlpha(FOLDER_ANIM_SLIDE.equals(mode) ? 0.55f : 0f);
                pane.setTranslationX(26f * density);
                pane.setTranslationY(0f);
                pane.animate().alpha(1f).translationX(0f).setDuration(dur).setInterpolator(interp).start();
            }
        } catch (Exception ignored) {
            try {
                pane.setAlpha(1f);
                pane.setTranslationX(0f);
                pane.setTranslationY(0f);
            } catch (Exception ignored2) {
            }
        }
    }

    public static final String FOLDER_SIZE_KEY = "show_folder_size_mode";
    public static final int FOLDER_SIZE_USER = 0;
    public static final int FOLDER_SIZE_ALL = 1;
    public static final int FOLDER_SIZE_NONE = 2;

    /** Whether file rows in system (non-user-storage) folders show Unix permissions instead of dates. */
    public static final String SHOW_FILE_PERMISSIONS_KEY = "show_file_permissions";

    public static boolean showFilePermissions(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(SHOW_FILE_PERMISSIONS_KEY, false);
        } catch (Exception e) {
            return false;
        }
    }

    public static void setShowFilePermissions(Context context, boolean value) {
        try {
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit().putBoolean(SHOW_FILE_PERMISSIONS_KEY, value).apply();
        } catch (Exception ignored) {
        }
    }

    /** When on, tapping a file row's icon toggles its selection instead of opening it. */
    public static final String ICON_TAP_TOGGLE_KEY = "icon_tap_toggles_selection";

    public static boolean iconTapTogglesSelection(Context context) {
        if (context == null) return false;
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(ICON_TAP_TOGGLE_KEY, false);
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void setIconTapTogglesSelection(Context context, boolean value) {
        if (context == null) return;
        try {
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit().putBoolean(ICON_TAP_TOGGLE_KEY, value).apply();
        } catch (Exception ignored) {
        }
    }

    public static final String USE_3D_ICONS_KEY = "use_3d_icons";
    public static final String FILE_ICON_STYLE_KEY = "file_icon_style";
    public static final String ICON_STYLE_CLASSIC = "classic";
    public static final String ICON_STYLE_MODERN = "modern";
    public static final String ICON_STYLE_3D = "3d";

    public static String fileIconStyle(Context context) {
        if (context == null) return ICON_STYLE_CLASSIC;
        try {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            String saved = prefs.getString(FILE_ICON_STYLE_KEY, null);
            if (ICON_STYLE_CLASSIC.equals(saved)
                    || ICON_STYLE_MODERN.equals(saved)
                    || ICON_STYLE_3D.equals(saved)) {
                return saved;
            }
            return prefs.getBoolean(USE_3D_ICONS_KEY, false) ? ICON_STYLE_3D : ICON_STYLE_CLASSIC;
        } catch (Exception ignored) {
            return ICON_STYLE_CLASSIC;
        }
    }

    public static void setFileIconStyle(Context context, String style) {
        if (context == null) return;
        String normalized = (ICON_STYLE_MODERN.equals(style) || ICON_STYLE_3D.equals(style))
                ? style
                : ICON_STYLE_CLASSIC;
        try {
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit()
                    .putString(FILE_ICON_STYLE_KEY, normalized)
                    .putBoolean(USE_3D_ICONS_KEY, ICON_STYLE_3D.equals(normalized))
                    .apply();
        } catch (Exception ignored) {
        }
    }

    public static boolean use3dIcons(Context context) {
        return ICON_STYLE_3D.equals(fileIconStyle(context));
    }

    public static void setUse3dIcons(Context context, boolean value) {
        setFileIconStyle(context, value ? ICON_STYLE_3D : ICON_STYLE_CLASSIC);
    }

    public static int folderSizeMode(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getInt(FOLDER_SIZE_KEY, FOLDER_SIZE_NONE);
        } catch (Exception ignored) {
            return FOLDER_SIZE_NONE;
        }
    }

    /**
     * Independent-window (multi-window) mode. When enabled, every opened file becomes
     * its own document task, shown as a separate, titled card in the system Recents
     * screen and usable side by side in split screen. Switching between files is then
     * handled entirely by the system (Recents / split screen) - no in-app tab manager.
     * Defaults to false to preserve the original single-window behaviour.
     */
    public static final String MULTI_WINDOW_KEY = "multi_window";

    public static boolean isMultiWindow(Context context) {
        if (context == null) return false;
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(MULTI_WINDOW_KEY, false);
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void setMultiWindow(Context context, boolean enabled) {
        if (context == null) return;
        try {
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit().putBoolean(MULTI_WINDOW_KEY, enabled).apply();
        } catch (Exception ignored) {
        }
    }

    public static final String DEFERRED_ARCHIVE_SAVE_KEY = "deferred_archive_save";

    public static boolean deferredArchiveSave(Context context) {
        if (context == null) return false;
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(DEFERRED_ARCHIVE_SAVE_KEY, false);
        } catch (Exception ignored) {
            return false;
        }
    }

    public static final String MINIMIZED_MENU_SIDE_KEY = "minimized_processes_menu_side";
    public static final String MINIMIZED_MENU_RIGHT = "right";
    public static final String MINIMIZED_MENU_LEFT = "left";

    public static final String MINIMIZED_DISPLAY_MODE_KEY = "minimized_processes_display_mode";
    public static final String MINIMIZED_DISPLAY_GROUPED = "grouped";
    public static final String MINIMIZED_DISPLAY_INDIVIDUAL = "individual";

    public static boolean isMinimizedLeftMenuValue(String value) {
        return MINIMIZED_MENU_LEFT.equals(value);
    }

    public static boolean isMinimizedIndividualValue(String value) {
        return MINIMIZED_DISPLAY_INDIVIDUAL.equals(value);
    }

    public static boolean isMinimizedProcessesInLeftMenu(Context context) {
        if (context == null) return false;
        try {
            String value = PreferenceManager.getDefaultSharedPreferences(context)
                    .getString(MINIMIZED_MENU_SIDE_KEY, MINIMIZED_MENU_RIGHT);
            return isMinimizedLeftMenuValue(value);
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void setMinimizedProcessesMenuSide(Context context, String side) {
        if (context == null) return;
        String normalized = MINIMIZED_MENU_LEFT.equals(side) ? MINIMIZED_MENU_LEFT : MINIMIZED_MENU_RIGHT;
        try {
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit().putString(MINIMIZED_MENU_SIDE_KEY, normalized).apply();
        } catch (Exception ignored) {
        }
    }

    public static boolean isMinimizedProcessesIndividual(Context context) {
        if (context == null) return false;
        try {
            String value = PreferenceManager.getDefaultSharedPreferences(context)
                    .getString(MINIMIZED_DISPLAY_MODE_KEY, MINIMIZED_DISPLAY_GROUPED);
            return isMinimizedIndividualValue(value);
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void setMinimizedProcessesDisplayMode(Context context, String mode) {
        if (context == null) return;
        String normalized = MINIMIZED_DISPLAY_INDIVIDUAL.equals(mode)
                ? MINIMIZED_DISPLAY_INDIVIDUAL : MINIMIZED_DISPLAY_GROUPED;
        try {
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit().putString(MINIMIZED_DISPLAY_MODE_KEY, normalized).apply();
        } catch (Exception ignored) {
        }
    }
    /** Preference key for the SO editor Extra section in the Structure tab. */
    public static final String SO_EDITOR_SHOW_EXTRA_KEY = "so_editor_show_extra";

    public static boolean soEditorShowExtra(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(SO_EDITOR_SHOW_EXTRA_KEY, true);
        } catch (Exception e) {
            return true;
        }
    }

    public static void setSoEditorShowExtra(Context context, boolean show) {
        try {
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                    .putBoolean(SO_EDITOR_SHOW_EXTRA_KEY, show).apply();
        } catch (Exception ignored) {
        }
    }

    /** Preference key for raw versus demangled C++ function names in the SO editor. */
    public static final String SO_EDITOR_READABLE_NAMES_KEY = "so_editor_readable_names";

    public static boolean soEditorReadableNames(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(SO_EDITOR_READABLE_NAMES_KEY, false);
        } catch (Exception e) {
            return false;
        }
    }

    public static void setSoEditorReadableNames(Context context, boolean readable) {
        try {
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                    .putBoolean(SO_EDITOR_READABLE_NAMES_KEY, readable).apply();
        } catch (Exception ignored) {
        }
    }

    /** Shrink overflowing single-line labels in tight buttons and stop horizontal marquee. */
    public static final String SMALLER_FONT_TIGHT_BUTTONS_KEY = "smaller_font_tight_buttons";

    public static boolean smallerFontInTightButtons(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(SMALLER_FONT_TIGHT_BUTTONS_KEY, false);
        } catch (Exception e) {
            return false;
        }
    }

    public static void setSmallerFontInTightButtons(Context context, boolean enabled) {
        try {
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                    .putBoolean(SMALLER_FONT_TIGHT_BUTTONS_KEY, enabled).apply();
        } catch (Exception ignored) {
        }
    }

}
