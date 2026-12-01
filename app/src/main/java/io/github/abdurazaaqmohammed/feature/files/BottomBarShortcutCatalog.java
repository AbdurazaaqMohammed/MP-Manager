package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.BookmarkStore;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ButtonId;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.Category;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ShortcutTarget;
import io.github.abdurazaaqmohammed.data.prefs.SidebarPins;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfileStore;
import io.github.abdurazaaqmohammed.feature.system.DocumentsBrowserActivity;
import io.github.abdurazaaqmohammed.feature.system.SidebarToolSelection;
import io.github.abdurazaaqmohammed.feature.system.ToolRegistry;
import io.github.abdurazaaqmohammed.plugins.api.PluginRegistry;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionIcons;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SidebarAction;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.ui.main.SidebarAdapter;
import io.github.abdurazaaqmohammed.util.io.StorageUtil;

/**
 * Android-side SharedPreferences access and categorized action inventory
 * (Right menu and Left menu) for bottom-bar long-press shortcuts.
 */
public final class BottomBarShortcutCatalog {

    public record ActionItem(
            Category category,
            String payload,
            String encodedValue,
            String title,
            String subtitle,
            int iconRes) {}

    private BottomBarShortcutCatalog() {}

    public static ShortcutTarget getTarget(Context context, ButtonId button) {
        if (context == null || button == null) return BottomBarShortcuts.DEFAULT_TARGET;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return BottomBarShortcuts.decode(prefs.getString(button.prefKey, null));
    }

    public static boolean hasCustom(Context context, ButtonId button) {
        return getTarget(context, button).isCustom();
    }

    public static boolean hasAnyCustom(Context context) {
        for (ButtonId id : ButtonId.values()) {
            if (hasCustom(context, id)) return true;
        }
        return false;
    }

    public static void setTarget(Context context, ButtonId button, Category category, String payload) {
        if (context == null || button == null) return;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String encoded = BottomBarShortcuts.encode(category, payload);
        if (encoded == null) {
            prefs.edit().remove(button.prefKey).apply();
        } else {
            prefs.edit().putString(button.prefKey, encoded).apply();
        }
    }

    public static void clearTarget(Context context, ButtonId button) {
        if (context == null || button == null) return;
        PreferenceManager.getDefaultSharedPreferences(context).edit().remove(button.prefKey).apply();
    }

    public static void resetAll(Context context) {
        if (context == null) return;
        SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(context).edit();
        for (ButtonId id : ButtonId.values()) {
            editor.remove(id.prefKey);
        }
        editor.apply();
    }

    public static int buttonLabelRes(ButtonId button) {
        return switch (button) {
            case BACK -> R.string.back;
            case FORWARD -> R.string.forward;
            case ADD -> R.string.newFileOrFolder;
            case SYNC -> R.string.sync;
            case UP -> R.string.parent_dir;
        };
    }

    public static int buttonIconRes(ButtonId button) {
        return switch (button) {
            case BACK -> R.drawable.chevron_left_24px;
            case FORWARD -> R.drawable.chevron_right_24px;
            case ADD -> R.drawable.add_24px;
            case SYNC -> R.drawable.baseline_swap_horiz_24;
            case UP -> R.drawable.arrow_drop_up_24px;
        };
    }

    public static String categoryLabel(Context context, Category category) {
        if (category == null) return context.getString(R.string.shortcut_default_short);
        return switch (category) {
            case RIGHT_MENU -> context.getString(R.string.shortcut_cat_right);
            case LEFT_MENU -> context.getString(R.string.shortcut_cat_left);
            case DEFAULT -> context.getString(R.string.shortcut_default_short);
        };
    }

    public static String describeTarget(Context context, ShortcutTarget target) {
        if (target == null || !target.isCustom()) {
            return context.getString(R.string.shortcut_default);
        }
        String raw = target.rawValue();
        for (ActionItem item : collectAllActions(context)) {
            if (raw.equals(item.encodedValue)) {
                return categoryLabel(context, item.category) + " · " + item.title;
            }
        }
        return categoryLabel(context, target.category()) + " · " + fallbackLabel(context, target);
    }

    private static String fallbackLabel(Context context, ShortcutTarget target) {
        String payload = target.payload();
        if (target.category() == Category.LEFT_MENU) {
            String path = BottomBarShortcuts.stripLeftPrefix(payload, BottomBarShortcuts.LEFT_BOOKMARK_PREFIX);
            if (path == null) path = BottomBarShortcuts.stripLeftPrefix(payload, BottomBarShortcuts.LEFT_STORAGE_PREFIX);
            if (path != null) {
                File f = new File(path);
                String name = f.getName();
                return TextUtils.isEmpty(name) ? path : name;
            }
            String pin = BottomBarShortcuts.stripLeftPrefix(payload, BottomBarShortcuts.LEFT_PIN_PREFIX);
            if (pin != null) return pin;
            String tool = BottomBarShortcuts.stripLeftPrefix(payload, BottomBarShortcuts.LEFT_TOOL_PREFIX);
            if (tool != null) {
                ToolRegistry.ToolItem ti = ToolRegistry.findById(context, tool);
                return ti != null ? ti.title() : tool;
            }
        } else if (target.category() == Category.RIGHT_MENU) {
            return RightMenuOrder.labelFor(context, payload);
        }
        return payload;
    }

    public static List<ActionItem> collectAllActions(Context context) {
        List<ActionItem> items = new ArrayList<>();
        collectRightMenuActions(context, items);
        collectLeftMenuActions(context, items);
        return items;
    }

    private static void collectRightMenuActions(Context context, List<ActionItem> out) {
        String cat = categoryLabel(context, Category.RIGHT_MENU);
        for (String id : RightMenuOrder.DEFAULT_ORDER) {
            String title = RightMenuOrder.labelFor(context, id);
            String encoded = BottomBarShortcuts.encode(Category.RIGHT_MENU, id);
            out.add(new ActionItem(Category.RIGHT_MENU, id, encoded, title, cat, RightMenuOrder.iconFor(id)));
        }
    }

    private static void collectLeftMenuActions(Context context, List<ActionItem> out) {
        String subTool = context.getString(R.string.shortcut_sub_tool);
        String subStorage = context.getString(R.string.shortcut_sub_storage);
        String subBookmark = context.getString(R.string.shortcut_sub_bookmark);
        String subPin = context.getString(R.string.shortcut_sub_pin);
        String subPlugin = context.getString(R.string.shortcut_sub_plugin);

        // 1. Tools Hub + all visible built-in tools
        addLeftAction(out, BottomBarShortcuts.LEFT_TOOL_PREFIX + "tools",
                context.getString(R.string.sidebar_tools), subTool, R.drawable.tools_24px);
        for (ToolRegistry.ToolItem tool : ToolRegistry.visibleTools(context)) {
            addLeftAction(out, BottomBarShortcuts.LEFT_TOOL_PREFIX + tool.id(),
                    tool.title(), subTool + " · " + tool.category(), tool.iconRes());
        }

        // 2. Installed plugin pack tools, custom tools, and external sidebar hooks
        Set<String> seenTools = new HashSet<>();
        try {
            for (PluginRegistry.PackTools pack : PluginRegistry.installedPacks()) {
                if (pack == null || pack.tools == null) continue;
                for (ToolPlugin tool : pack.tools) {
                    if (tool == null || tool.id() == null || ToolRegistry.findById(context, tool.id()) != null) continue;
                    String toolId = SidebarAdapter.PACK_TOOL_PREFIX + pack.packId + "." + tool.id();
                    if (!seenTools.add(toolId)) continue;
                    String label = tool.title(context);
                    if (TextUtils.isEmpty(label)) label = tool.id();
                    int icon;
                    try {
                        icon = tool.iconRes(context);
                    } catch (Exception e) {
                        icon = R.drawable.tools_24px;
                    }
                    addLeftAction(out, BottomBarShortcuts.LEFT_TOOL_PREFIX + toolId, label, subPlugin, icon);
                }
            }
        } catch (Exception ignored) {}

        try {
            for (ToolPlugin plugin : PluginRegistry.customPlugins()) {
                if (plugin == null || plugin.id() == null || ToolRegistry.findById(context, plugin.id()) != null) continue;
                String toolId = SidebarToolSelection.CUSTOM_TOOL_PREFIX + plugin.id();
                if (!seenTools.add(toolId)) continue;
                String label = plugin.title(context);
                if (TextUtils.isEmpty(label)) label = plugin.id();
                int icon;
                try {
                    icon = plugin.iconRes(context);
                } catch (Exception e) {
                    icon = R.drawable.tools_24px;
                }
                addLeftAction(out, BottomBarShortcuts.LEFT_TOOL_PREFIX + toolId, label, subPlugin, icon);
            }
        } catch (Exception ignored) {}

        try {
            for (SidebarAction ext : ExtensionRegistry.sidebarActions()) {
                if (ext == null || ext.id() == null || !seenTools.add(ext.id())) continue;
                String label = TextUtils.isEmpty(ext.title()) ? ext.id() : ext.title();
                int icon = ExtensionIcons.resId(context, ext.iconName(), R.drawable.tools_24px);
                addLeftAction(out, BottomBarShortcuts.LEFT_TOOL_PREFIX + ext.id(), label, subPlugin, icon);
            }
        } catch (Exception ignored) {}

        try {
            for (ExternalActions.Entry ext : ExternalActions.sidebarEntries(context)) {
                if (ext == null || ext.id == null || !seenTools.add(ext.id)) continue;
                String label = TextUtils.isEmpty(ext.title) ? ext.id : ext.title;
                addLeftAction(out, BottomBarShortcuts.LEFT_TOOL_PREFIX + ext.id, label, subPlugin, R.drawable.tools_24px);
            }
        } catch (Exception ignored) {}

        // 3. Storage volumes
        try {
            List<StorageUtil.StorageInfo> storages = StorageUtil.getStorageInfos(context);
            if (storages != null) {
                Set<String> seenStorage = new HashSet<>();
                for (StorageUtil.StorageInfo info : storages) {
                    if (info == null || TextUtils.isEmpty(info.path) || !seenStorage.add(info.path)) continue;
                    String title = TextUtils.isEmpty(info.name) ? info.path : info.name;
                    addLeftAction(out, BottomBarShortcuts.LEFT_STORAGE_PREFIX + info.path,
                            title, subStorage + " · " + info.path, R.drawable.ic_disk_drive_24px);
                }
            }
        } catch (Exception ignored) {}

        // 4. Bookmarks & bookmark groups
        try {
            BookmarkStore store = new BookmarkStore(context);
            Map<String, String> labels = store.loadLabels();
            Set<String> seenBookmarks = new HashSet<>();
            addBookmarkItems(out, subBookmark, store.loadBookmarks(), labels, seenBookmarks);
            for (String group : store.loadGroups()) {
                addBookmarkItems(out, subBookmark + " (" + group + ")",
                        store.loadGroup(group), labels, seenBookmarks);
            }
        } catch (Exception ignored) {}

        // 5. Pinned SAF trees & network profiles
        try {
            Map<String, NetworkProfile> networkProfiles = new LinkedHashMap<>();
            try {
                for (NetworkProfile profile : new NetworkProfileStore(context).load()) {
                    networkProfiles.put(profile.pinId(), profile);
                }
            } catch (Exception ignored) {}

            for (String pin : SidebarPins.get(context)) {
                if (TextUtils.isEmpty(pin)) continue;
                String label = pin;
                int icon = R.drawable.keep_24px;
                if (pin.startsWith(SidebarPins.SAF_PREFIX)) {
                    String uri = pin.substring(SidebarPins.SAF_PREFIX.length());
                    try {
                        String parsed = DocumentsBrowserActivity.treeDisplayName(context, Uri.parse(uri));
                        label = TextUtils.isEmpty(parsed) ? uri : parsed;
                    } catch (Exception ignored) {
                        label = uri;
                    }
                    icon = R.drawable.folder_24px;
                } else if (pin.startsWith(SidebarPins.FTP_PREFIX)) {
                    label = pin.substring(SidebarPins.FTP_PREFIX.length());
                    icon = R.drawable.cloud_upload_24px;
                } else {
                    NetworkProfile profile = networkProfiles.get(pin);
                    if (profile != null && !TextUtils.isEmpty(profile.name)) {
                        label = profile.name;
                    }
                    icon = R.drawable.cloud_download_24px;
                }
                addLeftAction(out, BottomBarShortcuts.LEFT_PIN_PREFIX + pin, label, subPin, icon);
            }
        } catch (Exception ignored) {}
    }

    private static void addBookmarkItems(List<ActionItem> out, String subLabel, List<File> files,
                                         Map<String, String> labels, Set<String> seenPaths) {
        if (files == null) return;
        for (File f : files) {
            if (f == null || TextUtils.isEmpty(f.getPath()) || !seenPaths.add(f.getPath())) continue;
            String customLabel = labels != null ? labels.get(f.getPath()) : null;
            String name = !TextUtils.isEmpty(customLabel) ? customLabel
                    : (TextUtils.isEmpty(f.getName()) ? f.getPath() : f.getName());
            int icon = f.isDirectory() ? R.drawable.folder_24px : R.drawable.baseline_bookmark_24;
            addLeftAction(out, BottomBarShortcuts.LEFT_BOOKMARK_PREFIX + f.getPath(),
                    name, subLabel + " · " + f.getPath(), icon);
        }
    }

    private static void addLeftAction(List<ActionItem> out, String payload, String title,
                                      String subtitle, int iconRes) {
        String encoded = BottomBarShortcuts.encode(Category.LEFT_MENU, payload);
        out.add(new ActionItem(Category.LEFT_MENU, payload, encoded, title, subtitle,
                iconRes != 0 ? iconRes : R.drawable.tools_24px));
    }
}
