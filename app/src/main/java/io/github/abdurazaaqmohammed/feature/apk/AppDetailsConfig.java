package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import com.google.gson.reflect.TypeToken;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.util.text.AppGson;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class AppDetailsConfig {

    public static final String PREF_NAME = "app_details_config";
    public static final String KEY_ORDER = "details_order";
    public static final String KEY_HIDDEN = "details_hidden";

    /** Opens the named preference file that holds the order and hidden keys. */
    private static UiStorePort.Store openStore() {
        return FeaturePortsHolder.get().uiStore().open(PREF_NAME);
    }

    // Item category
    public enum ItemCategory {
        DETAIL,
        ACTION
    }

    public static class ConfigItem {
        public final String id;
        public final ItemCategory category;
        public final boolean isExpandablePath;

        public ConfigItem(String id, ItemCategory category, boolean isExpandablePath) {
            this.id = id;
            this.category = category;
            this.isExpandablePath = isExpandablePath;
        }
    }

    public static final List<ConfigItem> ALL_ITEMS = Arrays.asList(
            // --- Basic Details ---
            new ConfigItem("detail:version", ItemCategory.DETAIL, false),
            new ConfigItem("detail:apk_size", ItemCategory.DETAIL, false),
            new ConfigItem("detail:signature", ItemCategory.DETAIL, false),
            new ConfigItem("detail:first_install", ItemCategory.DETAIL, false),
            new ConfigItem("detail:last_updated", ItemCategory.DETAIL, false),
            new ConfigItem("detail:apk_dir", ItemCategory.DETAIL, true),
            new ConfigItem("detail:data_dir", ItemCategory.DETAIL, true),
            new ConfigItem("detail:ext_data", ItemCategory.DETAIL, true),
            new ConfigItem("detail:target_sdk", ItemCategory.DETAIL, false),
            new ConfigItem("detail:min_sdk", ItemCategory.DETAIL, false),
            new ConfigItem("detail:installer", ItemCategory.DETAIL, false),
            new ConfigItem("detail:initiator", ItemCategory.DETAIL, false),
            new ConfigItem("detail:origin", ItemCategory.DETAIL, false),
            new ConfigItem("detail:status", ItemCategory.DETAIL, false),

            // --- Standard Actions ---
            new ConfigItem("action:extract", ItemCategory.ACTION, false),
            new ConfigItem("action:share", ItemCategory.ACTION, false),
            new ConfigItem("action:play_store", ItemCategory.ACTION, false),
            new ConfigItem("action:launch", ItemCategory.ACTION, false),
            new ConfigItem("action:app_info", ItemCategory.ACTION, false),
            new ConfigItem("action:uninstall", ItemCategory.ACTION, false),

            // --- Extraction & Extra Actions (formerly under toggles) ---
            new ConfigItem("action:extract_icon", ItemCategory.ACTION, false),
            new ConfigItem("action:extract_res", ItemCategory.ACTION, false),
            new ConfigItem("action:extract_dex", ItemCategory.ACTION, false),
            new ConfigItem("action:extract_manifest", ItemCategory.ACTION, false),
            new ConfigItem("action:extract_base", ItemCategory.ACTION, false),
            new ConfigItem("action:extract_split", ItemCategory.ACTION, false),
            new ConfigItem("action:extract_libs", ItemCategory.ACTION, false),
            new ConfigItem("action:launch_activity", ItemCategory.ACTION, false),

            // --- Folder Open Actions ---
            new ConfigItem("action:open_apk_dir", ItemCategory.ACTION, false),
            new ConfigItem("action:open_data_dir", ItemCategory.ACTION, false),
            new ConfigItem("action:open_ext_data_dir", ItemCategory.ACTION, false),

            // --- Elevated Actions ---
            new ConfigItem("action:clear_data", ItemCategory.ACTION, false),
            new ConfigItem("action:force_stop", ItemCategory.ACTION, false),
            new ConfigItem("action:enable_app", ItemCategory.ACTION, false),
            new ConfigItem("action:disable_app", ItemCategory.ACTION, false),
            new ConfigItem("action:uninstall_root", ItemCategory.ACTION, false)
    );

    // Default hidden items: the toggled functions + seldom needed fields
    public static final Set<String> DEFAULT_HIDDEN = new HashSet<>(Arrays.asList(
            "detail:initiator",
            "detail:origin",
            "action:extract_icon",
            "action:extract_res",
            "action:extract_dex",
            "action:extract_manifest",
            "action:extract_base",
            "action:extract_split",
            "action:extract_libs",
            "action:launch_activity"
    ));

    public static ConfigItem findItem(String id) {
        for (ConfigItem item : ALL_ITEMS) {
            if (item.id.equals(id)) return item;
        }
        return null;
    }

    public static List<String> getOrder(Context context) {
        String json = openStore().getString(KEY_ORDER, null);
        List<String> list = new ArrayList<>();
        if (json != null) {
            try {
                Type type = new TypeToken<List<String>>() {}.getType();
                List<String> loaded = AppGson.get().fromJson(json, type);
                if (loaded != null) list.addAll(loaded);
            } catch (Exception ignored) {}
        }
        // Fill missing items
        for (ConfigItem item : ALL_ITEMS) {
            if (!list.contains(item.id)) list.add(item.id);
        }
        return list;
    }

    public static void setOrder(Context context, List<String> order) {
        openStore().edit().putString(KEY_ORDER, AppGson.get().toJson(order)).apply();
    }

    public static Set<String> getHiddenKeys(Context context) {
        Set<String> saved = openStore().getStringSet(KEY_HIDDEN, null);
        if (saved == null) {
            return new HashSet<>(DEFAULT_HIDDEN);
        }
        return new HashSet<>(saved);
    }

    public static void setHiddenKeys(Context context, Set<String> hidden) {
        openStore().edit().putStringSet(KEY_HIDDEN, new HashSet<>(hidden)).apply();
    }

    public static boolean isHidden(Context context, String id) {
        return getHiddenKeys(context).contains(id);
    }

    public static void toggleHidden(Context context, String id) {
        Set<String> set = getHiddenKeys(context);
        if (set.contains(id)) set.remove(id);
        else set.add(id);
        setHiddenKeys(context, set);
    }
}
