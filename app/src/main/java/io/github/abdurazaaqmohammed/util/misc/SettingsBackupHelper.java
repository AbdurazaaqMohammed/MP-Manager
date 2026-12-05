package io.github.abdurazaaqmohammed.util.misc;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts;

/**
 * Full-fidelity JSON export & import for all user preferences across MP-Manager,
 * discovering settings SharedPreferences files dynamically while filtering out
 * transient Android/library/cache files and ensuring clean key restoration.
 */
public final class SettingsBackupHelper {

    private static final String CANONICAL_DEFAULT_PREF_KEY = "io.github.abdurazaaqmohammed.MPManager_preferences";
    private static final String DEFAULT_ALIAS_KEY = "__default__";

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

    private static boolean isExcludedPrefFile(String name) {
        if (name == null || name.isEmpty()) return true;
        return name.startsWith("androidx.")
                || name.startsWith("com.google.")
                || name.startsWith("WebView")
                || name.contains("cache")
                || name.endsWith(".bak");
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
                    if (!fileName.endsWith(".xml")) continue;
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
        JSONObject root = new JSONObject();
        root.put("version", 2);
        root.put("timestamp", System.currentTimeMillis());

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
        return root.toString(2);
    }

    public static void exportToFile(Context context, File targetFile) throws Exception {
        String json = exportSettingsToJson(context);
        try (OutputStream os = new FileOutputStream(targetFile)) {
            os.write(json.getBytes(StandardCharsets.UTF_8));
        }
    }

    public static void importSettingsFromJson(Context context, String json) throws Exception {
        JSONObject root = new JSONObject(json);
        if (!root.has("shared_preferences")) {
            throw new IllegalArgumentException("Invalid backup format: missing shared_preferences");
        }

        String defaultPrefName = context.getPackageName() + "_preferences";
        JSONObject prefsObj = root.getJSONObject("shared_preferences");
        Iterator<String> prefKeys = prefsObj.keys();
        while (prefKeys.hasNext()) {
            String prefName = prefKeys.next();
            if (isExcludedPrefFile(prefName)) continue;

            boolean isDefault = isDefaultPrefKey(prefName, defaultPrefName);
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
            editor.apply();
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
                    || key.startsWith(BottomBarShortcuts.DYNAMIC_NORMAL_PREFIX)
                    || key.startsWith(BottomBarShortcuts.SELECTION_SHORTCUT_PREFIX)) {
                keysToReset.add(key);
            }
        }
        for (String key : keysToReset) {
            editor.remove(key);
        }
    }

    public static void importFromFile(Context context, File sourceFile) throws Exception {
        byte[] bytes = new byte[(int) sourceFile.length()];
        try (InputStream is = new FileInputStream(sourceFile)) {
            int offset = 0;
            int numRead;
            while (offset < bytes.length && (numRead = is.read(bytes, offset, bytes.length - offset)) >= 0) {
                offset += numRead;
            }
        }
        String json = new String(bytes, StandardCharsets.UTF_8);
        importSettingsFromJson(context, json);
    }
}
