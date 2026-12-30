package io.github.abdurazaaqmohammed.ui.files;

import android.content.Context;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionIcons;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;

public final class FileMenuOrder {

    public static final String COPY = "copy";
    public static final String MOVE = "move";
    public static final String RENAME = "rename";
    public static final String DELETE = "delete";
    public static final String TOOLS = "tools";
    public static final String COMPRESS = "compress";
    public static final String PACK_IMG = "pack_img";
    public static final String PROPERTIES = "properties";
    public static final String SHARE = "share";
    public static final String OPEN_WITH = "open_with";
    public static final String COMPILE = "compile";
    public static final String COMPILE_RES = "compile_res";
    public static final String COMPILE_SMALI = "compile_smali";
    public static final String OPEN_DATABASE = "open_database";
    public static final String BOOKMARK = "bookmark";
    public static final String LOCATE = "locate";
    public static final String LOCATE_OTHER_PANE = "locate_other_pane";
    public static final String PIN_FOLDER = "pin_folder";
    public static final String SYMLINK = "symlink";
    public static final String BATCH_CHMOD = "batch_chmod";
    public static final String CMD = "cmd";
    public static final String CHECK = "check";
    public static final String VERIFY_ARCHIVE = "verify_archive";
    public static final String BATCH_SIGN = "batch_sign";
    public static final String SIGN_FILE = "sign_file";
    public static final String BATCH_OPT = "batch_opt";
    public static final String BATCH_INSTALL = "batch_install";
    public static final String EXTRACT = "extract";
    public static final String CMP_ZIP = "cmp_zip";
    public static final String CMP_ARSC = "cmp_arsc";
    public static final String CMP_AXML = "cmp_axml";
    public static final String CMP_TEXT = "cmp_text";
    public static final String CMP_HEX = "cmp_hex";
    public static final String CMP_HASH = "cmp_hash";
    public static final String CMP_APK = "cmp_apk";
    public static final String CMP_DEX = "cmp_dex";
    public static final String BATCH_CROP = "batch_crop";
    public static final String BATCH_EXIF = "batch_exif";
    public static final String BATCH_STRIP_META = "batch_strip_meta";
    public static final String HIDE = "hide";
    public static final String RESTORE = "restore";
    public static final String SPLIT = "split";
    public static final String MERGE_SPLIT = "merge_split";
    public static final String WEB_PREVIEW_OPEN = "web_preview_open";
    public static final String WEB_PREVIEW_PROJECT = "web_preview_project";
    public static final String WEB_PREVIEW_ADD_LIBRARY = "web_preview_add_library";
    public static final String WEB_PREVIEW_INSPECT = "web_preview_inspect";
    public static final String WEB_PREVIEW_REFRESH = "web_preview_refresh";

    public static final String[] DEFAULT_ORDER = {
            COPY, MOVE, DELETE, RENAME, TOOLS, COMPRESS, PROPERTIES, SHARE, EXTRACT, SIGN_FILE,
            OPEN_WITH, BOOKMARK, LOCATE_OTHER_PANE, LOCATE, PIN_FOLDER, SYMLINK, SPLIT, MERGE_SPLIT, BATCH_CHMOD,
            OPEN_DATABASE, CHECK, VERIFY_ARCHIVE, RESTORE, CMD, HIDE,
            BATCH_SIGN, BATCH_OPT, BATCH_INSTALL,
            WEB_PREVIEW_OPEN, WEB_PREVIEW_PROJECT, WEB_PREVIEW_ADD_LIBRARY,
            WEB_PREVIEW_INSPECT, WEB_PREVIEW_REFRESH,
            CMP_ZIP, CMP_ARSC, CMP_AXML, CMP_TEXT, CMP_HEX, CMP_HASH, CMP_APK, CMP_DEX, COMPILE,
            COMPILE_RES, COMPILE_SMALI,
            BATCH_CROP, BATCH_EXIF, BATCH_STRIP_META, PACK_IMG
    };

    private FileMenuOrder() {
    }

    private static AppSettingsPrefsPort appSettingsPrefs(Context context) {
        return ServiceLocator.get().appSettingsPrefs();
    }

    /**
     * Opens the default preference store by name for string-set keys. The name
     * matches the default settings file, so reads and writes stay
     * byte-identical.
     */
    private static UiStorePort.Store defaultStore(Context context) {
        return ServiceLocator.get().uiStore().open(context.getPackageName() + "_preferences");
    }

    public static boolean isTwoColumn(Context context) {
        try {
            return appSettingsPrefs(context).getBoolean("filemenu_two_column", true);
        } catch (Exception e) {
            return true;
        }
    }

    public static void setTwoColumn(Context context, boolean twoColumn) {
        try {
            appSettingsPrefs(context).putBoolean("filemenu_two_column", twoColumn);
        } catch (Exception ignored) {
        }
    }

    public static List<String> load(Context context) {
        List<String> order = new ArrayList<>();
        try {
            AppSettingsPrefsPort prefs = appSettingsPrefs(context);
            String saved = prefs.getString("filemenu_order", "");
            if (saved != null && !saved.isEmpty()) {
                for (String id : saved.split(",")) {
                    id = id.trim();
                    if (!id.isEmpty() && !order.contains(id)) order.add(id);
                }
            }
        } catch (Exception ignored) {
        }
        // Saved menus predate Tools, so the slot has to be reserved before the
        // defaults are appended; appending defaults first would put Tools at
        // the very bottom of every upgraded user's menu instead of after Rename.
        if (!order.isEmpty()) {
            ensureToolsSlot(order);
            ensureExtractAndSignSlot(order);
        }
        for (String id : DEFAULT_ORDER) {
            if (!order.contains(id)) order.add(id);
        }
        // Third-party actions join the order list so they show up in the
        // "File menu order" organizer and keep user arrangement across loads.
        try {
            for (String id : ExtensionRegistry.fileMenuIds()) {
                if (id != null && !order.contains(id)) order.add(id);
            }
        } catch (Exception ignored) {
        }
        // External (out-of-process) actions likewise persist and organize.
        try {
            for (String id : ExternalActions.fileMenuIds(context)) {
                if (id != null && !order.contains(id)) order.add(id);
            }
        } catch (Exception ignored) {
        }
        return order;
    }

    public static void save(Context context, List<String> order) {
        try {
            StringBuilder sb = new StringBuilder();
            for (String id : order) {
                if (sb.length() > 0) sb.append(',');
                sb.append(id);
            }
            appSettingsPrefs(context).putString("filemenu_order", sb.toString());
        } catch (Exception ignored) {
        }
    }

    /**
     * Menus saved before Tools existed keep their user arrangement; the new
     * row joins the group it belongs to in MT Manager, directly after
     * Copy/Move/Delete/Rename.
     */
    // Package-private for FileMenuOrderToolsSlotTest.
    static void ensureToolsSlot(List<String> order) {
        if (order.contains(TOOLS)) return;
        int insert = 0;
        String[] group = {COPY, MOVE, DELETE, RENAME};
        for (String id : group) {
            int index = order.indexOf(id);
            if (index >= 0 && index + 1 > insert) insert = index + 1;
        }
        order.add(Math.min(insert, order.size()), TOOLS);
    }

    /**
     * Saved menus that predate Sign file keep their user arrangement while
     * placing Extract and Sign file together in Row 5 directly beneath
     * Properties | Share, shifting Open with | Bookmark and later rows down.
     */
    // Package-private for FileMenuOrderSignSlotTest.
    static void ensureExtractAndSignSlot(List<String> order) {
        if (order.contains(SIGN_FILE)) return;
        order.remove(EXTRACT);
        int insert = 0;
        String[] group = {COPY, MOVE, DELETE, RENAME, TOOLS, COMPRESS, PROPERTIES, SHARE};
        for (String id : group) {
            int index = order.indexOf(id);
            if (index >= 0 && index + 1 > insert) insert = index + 1;
        }
        insert = Math.min(insert, order.size());
        order.add(insert, EXTRACT);
        order.add(insert + 1, SIGN_FILE);
    }

    private static final String LONG_PRESS_HINT_PREF = "filemenu_long_press_hint_dismissed";
    private static final String PREF_HIDDEN = "filemenu_hidden";
    private static final String PREF_DEFAULT_HIDDEN_TOOLS_APPLIED = "filemenu_default_hidden_tools_v1";
    private static final Set<String> DEFAULT_HIDDEN_IDS = Set.of(SYMLINK, SPLIT, MERGE_SPLIT);

    /** Returns the action ids that start hidden by default until the user enables them. */
    public static Set<String> defaultHiddenIds() {
        return new HashSet<>(DEFAULT_HIDDEN_IDS);
    }

    /**
     * Merges {@link #DEFAULT_HIDDEN_IDS} into {@code stored} once before the user has
     * explicitly configured visibility or migrated onto this version.
     */
    static Set<String> resolveHiddenIds(Set<String> stored, boolean defaultsApplied) {
        Set<String> out = stored == null ? new HashSet<>() : new HashSet<>(stored);
        if (!defaultsApplied) {
            out.addAll(DEFAULT_HIDDEN_IDS);
        }
        return out;
    }

    /** The MT hint under the menu title stays until the user closes it. */
    public static boolean showLongPressHint(Context context) {
        try {
            return !appSettingsPrefs(context).getBoolean(LONG_PRESS_HINT_PREF, false);
        } catch (Exception e) {
            return true;
        }
    }

    public static void dismissLongPressHint(Context context) {
        try {
            appSettingsPrefs(context).putBoolean(LONG_PRESS_HINT_PREF, true);
        } catch (Exception ignored) {
        }
    }

    public static Set<String> getHiddenIds(Context context) {
        try {
            // The generic settings port has no string-set access; this set key
            // reads the default store through the named-store port instead.
            UiStorePort.Store prefs = defaultStore(context);
            boolean applied = prefs.getBoolean(PREF_DEFAULT_HIDDEN_TOOLS_APPLIED, false);
            Set<String> resolved = resolveHiddenIds(prefs.getStringSet(PREF_HIDDEN, new HashSet<>()), applied);
            if (!applied) {
                prefs.edit()
                        .putStringSet(PREF_HIDDEN, new HashSet<>(resolved))
                        .putBoolean(PREF_DEFAULT_HIDDEN_TOOLS_APPLIED, true)
                        .apply();
            }
            return resolved;
        } catch (Exception e) {
            return new HashSet<>(DEFAULT_HIDDEN_IDS);
        }
    }

    public static void setHiddenIds(Context context, Set<String> hidden) {
        try {
            UiStorePort.Store prefs = defaultStore(context);
            prefs.edit()
                    .putStringSet(PREF_HIDDEN, new HashSet<>(hidden))
                    .putBoolean(PREF_DEFAULT_HIDDEN_TOOLS_APPLIED, true)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    public static void toggleHidden(Context context, String id) {
        Set<String> hidden = getHiddenIds(context);
        if (hidden.contains(id)) hidden.remove(id);
        else hidden.add(id);
        setHiddenIds(context, hidden);
    }

    public static boolean hasExplicitLocateSlot(Context context) {
        try {
            String saved = appSettingsPrefs(context).getString("filemenu_order", "");
            if (saved == null || saved.isEmpty()) return false;
            for (String id : saved.split(",")) {
                String trimmed = id.trim();
                if (LOCATE.equals(trimmed) || LOCATE_OTHER_PANE.equals(trimmed)) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static List<MenuItem> sortItems(Context context, List<MenuItem> visible) {
        List<String> order = load(context);
        Set<String> hidden = getHiddenIds(context);
        Map<String, Integer> rank = new HashMap<>();
        for (int i = 0; i < order.size(); i++) rank.put(order.get(i), i);
        List<MenuItem> sorted = new ArrayList<>();
        for (MenuItem item : visible) {
            if (!hidden.contains(item.id)) sorted.add(item);
        }
        sorted.sort((a, b) -> {
            int ra = rank.containsKey(a.id) ? rank.get(a.id) : 999;
            int rb = rank.containsKey(b.id) ? rank.get(b.id) : 999;
            return Integer.compare(ra, rb);
        });
        return sorted;
    }

    public static String labelFor(Context context, String id, String direction) {
        return switch (id) {
            case COPY -> context.getString(android.R.string.copy) + ' ' + direction;
            case MOVE -> context.getString(R.string.move) + ' ' + direction;
            case RENAME -> context.getString(R.string.rename);
            case DELETE -> context.getString(R.string.delete);
            case TOOLS -> context.getString(R.string.file_tools_title);
            case COMPRESS -> context.getString(R.string.compress);
            case PACK_IMG -> context.getString(R.string.pack_img_title);
            case PROPERTIES -> context.getString(R.string.properties);
            case SHARE -> context.getString(R.string.share);
            case OPEN_WITH -> context.getString(R.string.open_with);
            case COMPILE -> context.getString(R.string.compile);
            case COMPILE_RES -> context.getString(R.string.compile_resources);
            case COMPILE_SMALI -> context.getString(R.string.compile_smali);
            case OPEN_DATABASE -> context.getString(R.string.database_open_folder);
            case BOOKMARK -> context.getString(R.string.bookmark);
            case LOCATE -> context.getString(R.string.locate);
            case LOCATE_OTHER_PANE -> context.getString(R.string.locate) + ' ' + direction;
            case PIN_FOLDER -> context.getString(R.string.pin_folder);
            case SYMLINK -> context.getString(R.string.symlink);
            case BATCH_CHMOD -> context.getString(R.string.batch_permissions);
            case CMD -> context.getString(R.string.command_helper);
            case CHECK -> context.getString(R.string.checksums);
            case VERIFY_ARCHIVE -> context.getString(R.string.archive_integrity_title);
            case BATCH_SIGN -> context.getString(R.string.batch_sign);
            case SIGN_FILE -> context.getString(R.string.sign_file);
            case BATCH_OPT -> context.getString(R.string.batch_optimize);
            case BATCH_INSTALL -> context.getString(R.string.batch_install);
            case EXTRACT -> context.getString(R.string.extract);
            case CMP_ZIP -> context.getString(R.string.compare_zip);
            case CMP_ARSC -> context.getString(R.string.compare_arsc);
            case CMP_AXML -> context.getString(R.string.compare_axml);
            case CMP_TEXT -> context.getString(R.string.compare_text);
            case CMP_HEX -> context.getString(R.string.compare_hex);
            case CMP_HASH -> context.getString(R.string.compare_hashes);
            case CMP_APK -> context.getString(R.string.compare_apks);
            case CMP_DEX -> context.getString(R.string.compare_dex);
            case BATCH_CROP -> context.getString(R.string.crop_images);
            case BATCH_EXIF -> context.getString(R.string.set_exif_tags);
            case BATCH_STRIP_META -> context.getString(R.string.remove_metadata);
            case HIDE -> context.getString(R.string.hide);
            case RESTORE -> context.getString(R.string.restore);
            case SPLIT -> context.getString(R.string.split_file);
            case MERGE_SPLIT -> context.getString(R.string.merge_split_files);
            case WEB_PREVIEW_OPEN -> context.getString(R.string.wp_action_open_preview);
            case WEB_PREVIEW_PROJECT -> context.getString(R.string.wp_action_open_project_preview);
            case WEB_PREVIEW_ADD_LIBRARY -> context.getString(R.string.wp_action_add_library);
            case WEB_PREVIEW_INSPECT -> context.getString(R.string.wp_action_inspect_structure);
            case WEB_PREVIEW_REFRESH -> context.getString(R.string.wp_action_refresh_detection);
            default -> {
                String pluginTitle = null;
                try {
                    pluginTitle = ExtensionRegistry.fileMenuTitle(id);
                } catch (Exception ignored) {
                }
                if ((pluginTitle == null || pluginTitle.isEmpty())
                        && id != null && id.startsWith("ext:")) {
                    try {
                        pluginTitle = ExternalActions.fileMenuLabel(context, id);
                    } catch (Exception ignored) {
                    }
                }
                yield pluginTitle == null || pluginTitle.isEmpty() ? id : pluginTitle;
            }
        };
    }

    public static int iconFor(Context context, String id, boolean moveDisabled, boolean zipDisabled) {
        return switch (id) {
            case COPY -> R.drawable.baseline_content_copy_24;
            case MOVE -> R.drawable.baseline_content_cut_24;
            case RENAME -> R.drawable.baseline_drive_file_rename_outline_24;
            case DELETE -> R.drawable.baseline_delete_24;
            case TOOLS -> R.drawable.tools_24px;
            case COMPRESS -> R.drawable.baseline_compress_24;
            case PACK_IMG -> R.drawable.ic_disk_drive_24px;
            case PROPERTIES -> R.drawable.baseline_info_24;
            case SHARE -> R.drawable.baseline_share_24;
            case OPEN_WITH -> R.drawable.baseline_open_in_new_24;
            case COMPILE, COMPILE_RES, COMPILE_SMALI -> R.drawable.gavel_24px;
            case OPEN_DATABASE -> R.drawable.ic_database_24px;
            case BOOKMARK -> android.R.drawable.ic_input_get;
            case LOCATE, LOCATE_OTHER_PANE -> R.drawable.ic_locate;
            case PIN_FOLDER -> R.drawable.keep_24px;
            case SYMLINK -> R.drawable.ic_link_24;
            case BATCH_CHMOD -> R.drawable.lock_24px;
            case CMD -> R.drawable.terminal_24px;
            case CHECK -> R.drawable.tag_24px;
            case VERIFY_ARCHIVE -> R.drawable.baseline_check_circle_24;
            case BATCH_SIGN, SIGN_FILE, BATCH_OPT, BATCH_INSTALL -> R.drawable.apk_document_24px;
            case EXTRACT -> R.drawable.baseline_compress_24;
            case SPLIT -> R.drawable.call_split_24px;
            case MERGE_SPLIT -> R.drawable.baseline_compress_24;
            case CMP_ZIP, CMP_ARSC, CMP_AXML -> R.drawable.baseline_swap_horiz_24;
            case CMP_TEXT, CMP_HASH, CMP_APK, CMP_DEX -> R.drawable.baseline_swap_horiz_24;
            case CMP_HEX -> R.drawable.hex_keyboard_24px;
            case BATCH_CROP -> R.drawable.edit_24px;
            case BATCH_EXIF -> R.drawable.baseline_text_snippet_24;
            case BATCH_STRIP_META -> R.drawable.baseline_delete_24;
            case HIDE -> R.drawable.visibility_off_24px;
            case RESTORE -> R.drawable.undo_24px;
            case WEB_PREVIEW_OPEN -> R.drawable.ic_web_browser_code_24;
            case WEB_PREVIEW_PROJECT -> R.drawable.ic_web_layers_24;
            case WEB_PREVIEW_ADD_LIBRARY -> R.drawable.add_24px;
            case WEB_PREVIEW_INSPECT -> R.drawable.ic_inspect;
            case WEB_PREVIEW_REFRESH -> R.drawable.ic_refresh;
            default -> {
                try {
                    int icon = ExtensionIcons.resId(context,
                            ExtensionRegistry.fileMenuIconName(id), 0);
                    // Plugins cannot ship icons, and any id missing from the
                    // switch above must never yield 0: DialogAdapter crashes
                    // loading drawable resource 0 for such rows.
                    if (icon == 0) {
                        icon = R.drawable.tools_24px;
                    }
                    yield icon;
                } catch (Exception ignored) {
                    yield R.drawable.tools_24px;
                }
            }
        };
    }

    public record MenuItem(String id, String label) {
    }
}
