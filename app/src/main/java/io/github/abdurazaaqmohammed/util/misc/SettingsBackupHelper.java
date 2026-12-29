package io.github.abdurazaaqmohammed.util.misc;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort;

/**
 * Full-fidelity JSON export & import for all user preferences across MP-Manager,
 * discovering settings SharedPreferences files dynamically while filtering out
 * transient Android/library/cache files and ensuring clean key restoration.
 */
public final class SettingsBackupHelper {

    private static final String CANONICAL_DEFAULT_PREF_KEY = "io.github.abdurazaaqmohammed.MPManager_preferences";
    private static final String DEFAULT_ALIAS_KEY = "__default__";
    public static final String INTERNAL_STATE_PREF = "mp_auto_backup_internal";
    public static final String PREF_AUTO_BACKUP_ENABLED = "auto_settings_backup_enabled";
    public static final String AUTO_BACKUP_FILENAME = "auto_settings_backup.json";
    public static final String AUTO_BACKUP_PREV_FILENAME = "auto_settings_backup.prev.json";
    private static final long MAX_BACKUP_FILE_BYTES = 10L * 1024L * 1024L;

    public static final class BackupMetadata {
        public final File file;
        public final long timestamp;
        public final int prefGroupCount;

        public BackupMetadata(File file, long timestamp, int prefGroupCount) {
            this.file = file;
            this.timestamp = timestamp;
            this.prefGroupCount = prefGroupCount;
        }
    }

    private static final List<String> KNOWN_PREF_FILES = Arrays.asList(
            "set",
            "open_with_prefs",
            "editor_prefs",
            "search_prefs",
            "advanced_symbol_prefs",
            "app_details_config",
            "dexPref",
            "translation_prefs",
            "smali_nav_menu_prefs",
            "command_shell_prefs",
            "custom_syntax_prefs",
            "Aapt2Profiles",
            "network_profiles",
            "setedit_prefs",
            "file_crypto_ui"
    );

    private SettingsBackupHelper() {
    }

    public static boolean isExcludedPrefFile(String name) {
        if (name == null || name.isEmpty()) return true;
        return INTERNAL_STATE_PREF.equals(name)
                || name.startsWith("androidx.")
                || name.startsWith("com.google.")
                || name.startsWith("WebView")
                || name.contains("cache")
                || name.toLowerCase(java.util.Locale.ROOT).endsWith(".bak");
    }

    public static Set<String> discoverAllPrefNames(Context context) {
        return discoverAllPrefNames(context, context.getPackageName() + "_preferences");
    }

    private static Set<String> discoverAllPrefNames(Context context, String defaultPrefName) {
        Set<String> names = new LinkedHashSet<>();
        names.add(defaultPrefName);
        names.addAll(KNOWN_PREF_FILES);
        try {
            File dataDir = new File(context.getApplicationInfo().dataDir);
            File prefsDir = new File(dataDir, "shared_prefs");
            File[] files = prefsDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f == null || !f.isFile()) continue;
                    String fileName = f.getName();
                    if (!fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".xml")) continue;
                    String prefName = fileName.substring(0, fileName.length() - 4);
                    if (!isExcludedPrefFile(prefName)) {
                        names.add(prefName);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return names;
    }

    private static boolean isDefaultPrefKey(String prefName, String activeDefaultName) {
        return CANONICAL_DEFAULT_PREF_KEY.equals(prefName)
                || DEFAULT_ALIAS_KEY.equals(prefName)
                || (activeDefaultName != null && activeDefaultName.equals(prefName));
    }

    public static String exportSettingsToJson(Context context) throws Exception {
        return buildExportJson(context, true).toString(2);
    }

    /** Builds the backup payload without a timestamp for change-comparison in auto-backup. */
    public static String exportComparablePayload(Context context) throws Exception {
        return buildExportJson(context, false).toString();
    }

    private static JSONObject buildExportJson(Context context, boolean includeTimestamp) throws Exception {
        JSONObject root = new JSONObject();
        root.put("version", 2);
        if (includeTimestamp) {
            root.put("timestamp", System.currentTimeMillis());
        }
        String locales = getCurrentAppLocaleTags();
        if (!locales.isEmpty()) {
            root.put("app_locales", locales);
        }

        String defaultPrefName = context.getPackageName() + "_preferences";
        JSONObject prefsObj = new JSONObject();

        for (String prefName : discoverAllPrefNames(context, defaultPrefName)) {
            boolean isDefault = isDefaultPrefKey(prefName, defaultPrefName);
            SharedPreferences sp = isDefault
                    ? PreferenceManager.getDefaultSharedPreferences(context)
                    : context.getSharedPreferences(prefName, Context.MODE_PRIVATE);

            Map<String, ?> all = sp.getAll();
            if (all.isEmpty()) continue;

            JSONObject singlePref = new JSONObject();
            for (Map.Entry<String, ?> entry : all.entrySet()) {
                String key = entry.getKey();
                Object val = entry.getValue();
                if (key == null || val == null) continue;

                JSONObject valWrapper = new JSONObject();
                if (val instanceof Boolean) {
                    valWrapper.put("t", "b");
                    valWrapper.put("v", val);
                } else if (val instanceof Integer) {
                    valWrapper.put("t", "i");
                    valWrapper.put("v", val);
                } else if (val instanceof Long) {
                    valWrapper.put("t", "l");
                    valWrapper.put("v", val);
                } else if (val instanceof Float) {
                    valWrapper.put("t", "f");
                    valWrapper.put("v", ((Float) val).doubleValue());
                } else if (val instanceof String) {
                    valWrapper.put("t", "s");
                    valWrapper.put("v", val);
                } else if (val instanceof Set) {
                    valWrapper.put("t", "ss");
                    JSONArray arr = new JSONArray();
                    for (Object item : (Set<?>) val) {
                        if (item != null) arr.put(item.toString());
                    }
                    valWrapper.put("v", arr);
                } else {
                    continue;
                }
                singlePref.put(key, valWrapper);
            }
            if (singlePref.length() > 0) {
                prefsObj.put(isDefault ? CANONICAL_DEFAULT_PREF_KEY : prefName, singlePref);
            }
        }
        root.put("shared_preferences", prefsObj);
        return root;
    }

    private static String getCurrentAppLocaleTags() {
        try {
            String tags = AppCompatDelegate.getApplicationLocales().toLanguageTags();
            return tags == null ? "" : tags.trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static void exportToFile(Context context, File targetFile) throws Exception {
        byte[] bytes = exportSettingsToJson(context).getBytes(StandardCharsets.UTF_8);
        File parent = targetFile.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Failed to create directory: " + parent.getAbsolutePath());
        }
        File temp = parent != null
                ? new File(parent, "." + targetFile.getName() + ".tmp")
                : null;
        if (temp != null) {
            try {
                try (FileOutputStream fos = new FileOutputStream(temp)) {
                    fos.write(bytes);
                    fos.flush();
                    fos.getFD().sync();
                }
                if (temp.renameTo(targetFile)) {
                    return;
                }
            } finally {
                if (temp.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                }
            }
        }
        try (FileOutputStream fos = new FileOutputStream(targetFile)) {
            fos.write(bytes);
            fos.flush();
            fos.getFD().sync();
        }
    }

    public static BackupMetadata inspectBackupFile(File file) {
        if (file == null || !file.isFile() || !file.canRead()) return null;
        long len = file.length();
        if (len <= 0L || len > MAX_BACKUP_FILE_BYTES) return null;
        try {
            String json = readUtf8FileBounded(file);
            JSONObject root = new JSONObject(json);
            if (!root.has("shared_preferences")) return null;
            JSONObject prefsObj = root.optJSONObject("shared_preferences");
            if (prefsObj == null || prefsObj.length() <= 0) return null;
            long ts = root.optLong("timestamp", 0L);
            if (ts <= 0L) ts = file.lastModified();
            return new BackupMetadata(file, ts, prefsObj.length());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String readUtf8FileBounded(File sourceFile) throws IOException {
        if (sourceFile == null || !sourceFile.isFile()) {
            throw new IOException("Backup file does not exist");
        }
        long length = sourceFile.length();
        if (length <= 0L || length > MAX_BACKUP_FILE_BYTES) {
            throw new IOException("Backup file size is invalid");
        }
        try (InputStream is = new FileInputStream(sourceFile);
             ByteArrayOutputStream out = new ByteArrayOutputStream((int) length)) {
            byte[] buf = new byte[8192];
            long total = 0L;
            int read;
            while ((read = is.read(buf)) >= 0) {
                total += read;
                if (total > MAX_BACKUP_FILE_BYTES) {
                    throw new IOException("Backup file exceeds maximum supported size");
                }
                if (read > 0) out.write(buf, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    public static void importSettingsFromJson(Context context, String json) throws Exception {
        JSONObject root = new JSONObject(json);
        if (!root.has("shared_preferences")) {
            throw new IllegalArgumentException("Invalid backup format: missing shared_preferences");
        }

        String defaultPrefName = context.getPackageName() + "_preferences";
        JSONObject prefsObj = root.getJSONObject("shared_preferences");
        SettingsAutoBackupManager.beginSuppress();
        try {
            Set<String> importedNamedPrefs = new HashSet<>();
            Iterator<String> prefKeys = prefsObj.keys();
            while (prefKeys.hasNext()) {
                String prefName = prefKeys.next();
                if (isExcludedPrefFile(prefName)) continue;

                boolean isDefault = isDefaultPrefKey(prefName, defaultPrefName);
                if (!isDefault) {
                    importedNamedPrefs.add(prefName);
                }
                JSONObject singlePref = prefsObj.getJSONObject(prefName);
                SharedPreferences sp = isDefault
                        ? PreferenceManager.getDefaultSharedPreferences(context)
                        : context.getSharedPreferences(prefName, Context.MODE_PRIVATE);

                SharedPreferences.Editor editor = sp.edit();
                if (!isDefault) {
                    editor.clear();
                } else {
                    clearConfigurableDefaultKeysBeforeImport(sp, editor);
                }

                Iterator<String> keys = singlePref.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    JSONObject valWrapper = singlePref.getJSONObject(key);
                    String type = valWrapper.getString("t");
                    switch (type) {
                        case "b":
                            editor.putBoolean(key, valWrapper.getBoolean("v"));
                            break;
                        case "i":
                            editor.putInt(key, valWrapper.getInt("v"));
                            break;
                        case "l":
                            editor.putLong(key, valWrapper.getLong("v"));
                            break;
                        case "f":
                            editor.putFloat(key, (float) valWrapper.getDouble("v"));
                            break;
                        case "s":
                            editor.putString(key, valWrapper.getString("v"));
                            break;
                        case "ss":
                            JSONArray arr = valWrapper.getJSONArray("v");
                            Set<String> set = new HashSet<>();
                            for (int i = 0; i < arr.length(); i++) {
                                set.add(arr.getString(i));
                            }
                            editor.putStringSet(key, set);
                            break;
                    }
                }
                editor.commit();
            }
            for (String existingPref : discoverAllPrefNames(context, defaultPrefName)) {
                if (defaultPrefName.equals(existingPref) || isExcludedPrefFile(existingPref)) {
                    continue;
                }
                if (!importedNamedPrefs.contains(existingPref)) {
                    SharedPreferences existingSp = context.getSharedPreferences(existingPref, Context.MODE_PRIVATE);
                    if (!existingSp.getAll().isEmpty()) {
                        existingSp.edit().clear().commit();
                    }
                }
            }
        } finally {
            SettingsAutoBackupManager.endSuppress();
        }
    }

    /**
     * Removes dynamic bottom/selection bar & shortcut keys before re-applying JSON values so
     * backups captured in default states properly restore defaults instead of keeping newer edits.
     */
    private static void clearConfigurableDefaultKeysBeforeImport(SharedPreferences sp,
                                                                 SharedPreferences.Editor editor) {
        List<String> keysToReset = new ArrayList<>();
        for (String key : sp.getAll().keySet()) {
            if (key == null) continue;
            if (key.startsWith("bottom_bar_")
                    || key.startsWith("bottom_shortcut_")
                    || key.startsWith("bottom_selection_shortcut_")
                    || key.startsWith(BottomBarShortcutsPort.DYNAMIC_NORMAL_PREFIX)
                    || key.startsWith(BottomBarShortcutsPort.SELECTION_SHORTCUT_PREFIX)) {
                keysToReset.add(key);
            }
        }
        for (String key : keysToReset) {
            editor.remove(key);
        }
    }

    public static void importFromFile(Context context, File sourceFile) throws Exception {
        importFromFileReturningLocales(context, sourceFile);
    }

    /**
     * Imports settings from {@code sourceFile} and returns any saved per-app locale tag
     * (or an empty string when absent) so the caller can apply it on the main thread.
     */
    public static String importFromFileReturningLocales(Context context, File sourceFile) throws Exception {
        String json = readUtf8FileBounded(sourceFile);
        JSONObject root = new JSONObject(json);
        String locales = root.optString("app_locales", "");
        importSettingsFromJson(context, json);
        return locales == null ? "" : locales.trim();
    }

    /** Applies saved per-app locales on the main thread when different from the active locales. */
    public static boolean applyAppLocalesIfNeeded(String localesTag) {
        if (localesTag == null) return false;
        String target = localesTag.trim();
        String current = getCurrentAppLocaleTags();
        if (target.equals(current)) return false;
        AppCompatDelegate.setApplicationLocales(target.isEmpty()
                ? LocaleListCompat.getEmptyLocaleList()
                : LocaleListCompat.forLanguageTags(target));
        return true;
    }
}
