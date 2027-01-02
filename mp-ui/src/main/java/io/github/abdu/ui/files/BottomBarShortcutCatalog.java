package io.github.abdu.ui.files;

import io.github.abdu.ui.files.RightMenuOrder;
import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsNetPlayer;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.settings.navigation.BookmarkPrefsPort;
import io.github.abdu.domain.settings.navigation.BottomBarButtonId;
import io.github.abdu.domain.settings.navigation.BottomBarItem;
import io.github.abdu.domain.settings.navigation.BottomBarShortcutCategory;
import io.github.abdu.domain.settings.navigation.BottomBarShortcutRules;
import io.github.abdu.domain.settings.navigation.BottomBarShortcutTarget;
import io.github.abdu.domain.settings.navigation.BottomBarShortcutsPort;
import io.github.abdu.domain.settings.navigation.SidebarPinsPort;
import io.github.abdu.feature.files.network.NetworkProfile;
import io.github.abdu.domain.network.common.NetworkProfileStorePort;
import io.github.abdu.ui.system.DocumentsBrowserActivity;
import io.github.abdu.feature.system.SidebarToolSelection;
import io.github.abdu.feature.system.ToolRegistry;
import io.github.abdu.plugins.api.PluginRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SidebarAction;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdu.plugins.ext.ExtensionIcons;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SidebarAction;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SidebarAction;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdu.plugins.ipc.ExternalActions;
import io.github.abdu.util.io.SafFile;
import io.github.abdu.util.io.SafFs;
import io.github.abdu.util.io.StorageUtil;
import io.github.abdu.util.misc.PackageMetaCache;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SidebarAction;

/**
 * Android-side SharedPreferences access and categorized action inventory
 * (Right menu and Left menu) for bottom-bar long-press shortcuts.
 */
public final class BottomBarShortcutCatalog {

    public record ActionItem(
            BottomBarShortcutCategory category,
            String payload,
            String encodedValue,
            String title,
            String subtitle,
            int iconRes) {}

    private static final long ACTIONS_CACHE_TTL_MS = 15_000L;
    private static final Object ACTIONS_CACHE_LOCK = new Object();
    private static volatile List<ActionItem> sCachedActions;
    private static volatile long sCachedActionsAt;
    private static volatile int sCachedPackageEpoch = -1;

    private BottomBarShortcutCatalog() {}

    private static SidebarPinsPort sidebarPins() {
        return UiPortsPrefs.sidebarPins();
    }

    private static NetworkProfileStorePort profileStore() {
        return UiPortsNetPlayer.netProfileStorePort();
    }

    private static BottomBarShortcutsPort shortcutsPort() {
        return UiPortsPrefs.bottomBarShortcuts();
    }

    public static void invalidateCache() {
        synchronized (ACTIONS_CACHE_LOCK) {
            sCachedActions = null;
            sCachedActionsAt = 0L;
            sCachedPackageEpoch = -1;
        }
    }

    public static List<ActionItem> peekCachedActions() {
        List<ActionItem> cached = sCachedActions;
        if (cached != null && sCachedPackageEpoch == PackageMetaCache.packageEpoch()) {
            return new ArrayList<>(cached);
        }
        return null;
    }

    public static List<ActionItem> getActionsCached(Context context) {
        long now;
        try {
            now = android.os.SystemClock.elapsedRealtime();
        } catch (Throwable ignored) {
            now = System.currentTimeMillis();
        }
        int epoch = PackageMetaCache.packageEpoch();
        List<ActionItem> cached = sCachedActions;
        if (cached != null && sCachedPackageEpoch == epoch
                && now - sCachedActionsAt >= 0 && now - sCachedActionsAt < ACTIONS_CACHE_TTL_MS) {
            return new ArrayList<>(cached);
        }
        return collectAllActions(context);
    }

    public static BottomBarShortcutTarget getTarget(Context context, BottomBarButtonId button) {
        if (context == null) return BottomBarShortcutRules.DEFAULT_TARGET;
        return shortcutsPort().getTarget(button);
    }

    public static BottomBarShortcutTarget getTarget(Context context, BottomBarItem item) {
        if (context == null) return BottomBarShortcutRules.DEFAULT_TARGET;
        return shortcutsPort().getTarget(item);
    }

    public static boolean hasCustom(Context context, BottomBarButtonId button) {
        return getTarget(context, button).isCustom();
    }

    public static boolean hasCustom(Context context, BottomBarItem item) {
        return getTarget(context, item).isCustom();
    }

    public static boolean hasAnyCustom(Context context) {
        if (context == null) return false;
        return shortcutsPort().hasAnyCustom();
    }

    public static void setTarget(Context context, BottomBarButtonId button, BottomBarShortcutCategory category, String payload) {
        if (context == null) return;
        shortcutsPort().setTarget(button, category, payload);
    }

    public static void setTarget(Context context, BottomBarItem item, BottomBarShortcutCategory category, String payload) {
        if (context == null) return;
        shortcutsPort().setTarget(item, category, payload);
    }

    public static void clearTarget(Context context, BottomBarButtonId button) {
        if (context == null) return;
        shortcutsPort().clearTarget(button);
    }

    public static void clearTarget(Context context, BottomBarItem item) {
        if (context == null) return;
        shortcutsPort().clearTarget(item);
    }

    public static void resetAll(Context context) {
        if (context == null) return;
        shortcutsPort().resetAll();
    }

    public static BottomBarItem getSelectionTarget(Context context, BottomBarItem slotItem) {
        if (context == null) return null;
        return shortcutsPort().getSelectionTarget(slotItem);
    }

    public static void setSelectionTarget(Context context, BottomBarItem slotItem, BottomBarItem target) {
        if (context == null) return;
        shortcutsPort().setSelectionTarget(slotItem, target);
    }

    public static void clearSelectionTarget(Context context, BottomBarItem slotItem) {
        setSelectionTarget(context, slotItem, null);
    }

    public static boolean hasAnyCustomSelection(Context context) {
        if (context == null) return false;
        return shortcutsPort().hasAnyCustomSelection();
    }

    public static void resetAllSelection(Context context) {
        if (context == null) return;
        shortcutsPort().resetAllSelection();
    }

    public static int buttonLabelRes(BottomBarButtonId button) {
        return switch (button) {
            case BACK -> R.string.back;
            case FORWARD -> R.string.forward;
            case ADD -> R.string.newFileOrFolder;
            case SYNC -> R.string.sync;
            case UP -> R.string.parent_dir;
        };
    }

    public static int buttonIconRes(BottomBarButtonId button) {
        return switch (button) {
            case BACK -> R.drawable.chevron_left_24px;
            case FORWARD -> R.drawable.chevron_right_24px;
            case ADD -> R.drawable.add_24px;
            case SYNC -> R.drawable.baseline_swap_horiz_24;
            case UP -> R.drawable.arrow_drop_up_24px;
        };
    }

    public static String categoryLabel(Context context, BottomBarShortcutCategory category) {
        if (category == null) return context.getString(R.string.shortcut_default_short);
        return switch (category) {
            case RIGHT_MENU -> context.getString(R.string.shortcut_cat_right);
            case LEFT_MENU -> context.getString(R.string.shortcut_cat_left);
            case DEFAULT -> context.getString(R.string.shortcut_default_short);
        };
    }

    public static String describeTarget(Context context, BottomBarShortcutTarget target) {
        return describeTarget(context, target, null);
    }

    public static String describeTarget(Context context, BottomBarShortcutTarget target, List<ActionItem> prebuiltActions) {
        if (target == null || !target.isCustom()) {
            return context.getString(R.string.shortcut_default);
        }
        String raw = target.rawValue();
        List<ActionItem> actions = prebuiltActions != null ? prebuiltActions : getActionsCached(context);
        for (ActionItem item : actions) {
            if (raw.equals(item.encodedValue)) {
                return categoryLabel(context, item.category) + " · " + item.title;
            }
        }
        return describeTargetFast(context, target);
    }

    /** Fast non-blocking description using cached/local target info without scanning storage or PM. */
    public static String describeTargetFast(Context context, BottomBarShortcutTarget target) {
        if (target == null || !target.isCustom()) {
            return context.getString(R.string.shortcut_default);
        }
        return categoryLabel(context, target.category()) + " · " + fallbackLabel(context, target);
    }

    public static String fallbackLabel(Context context, BottomBarShortcutCategory category, String payload) {
        if (context == null || payload == null) return "";
        if (category == BottomBarShortcutCategory.LEFT_MENU) {
            if (BottomBarShortcutRules.LEFT_EXPAND_PAYLOAD.equals(payload)) {
                return context.getString(R.string.shortcut_expand_left_menu);
            }
            String path = BottomBarShortcutRules.defaultInstance.stripLeftPrefix(payload, BottomBarShortcutRules.LEFT_BOOKMARK_PREFIX);
            if (path == null) path = BottomBarShortcutRules.defaultInstance.stripLeftPrefix(payload, BottomBarShortcutRules.LEFT_STORAGE_PREFIX);
            if (path != null) {
                File f = SafFs.wrap(new File(path));
                String name = f.getName();
                return TextUtils.isEmpty(name) ? SafFile.displayPathOf(f) : name;
            }
            String pin = BottomBarShortcutRules.defaultInstance.stripLeftPrefix(payload, BottomBarShortcutRules.LEFT_PIN_PREFIX);
            if (pin != null) return pin;
            String tool = BottomBarShortcutRules.defaultInstance.stripLeftPrefix(payload, BottomBarShortcutRules.LEFT_TOOL_PREFIX);
            if (tool != null) {
                if ("tools".equals(tool)) return context.getString(R.string.sidebar_tools);
                ToolRegistry.ToolItem ti = ToolRegistry.findById(context, tool);
                return ti != null ? ti.title() : tool;
            }
        } else if (category == BottomBarShortcutCategory.RIGHT_MENU) {
            if (BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD.equals(payload)) {
                return context.getString(R.string.shortcut_expand_right_menu);
            }
            return RightMenuOrder.labelFor(context, payload);
        }
        return payload;
    }

    public static int fallbackIcon(Context context, BottomBarShortcutCategory category, String payload) {
        if (payload == null) return R.drawable.baseline_info_24;
        if (category == BottomBarShortcutCategory.RIGHT_MENU) {
            if (BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD.equals(payload)) {
                return R.drawable.keyboard_double_arrow_left_24px;
            }
            return RightMenuOrder.iconFor(payload);
        }
        if (category == BottomBarShortcutCategory.LEFT_MENU) {
            if (BottomBarShortcutRules.LEFT_EXPAND_PAYLOAD.equals(payload)) {
                return R.drawable.keyboard_double_arrow_right_24px;
            }
            String tool = BottomBarShortcutRules.defaultInstance.stripLeftPrefix(payload, BottomBarShortcutRules.LEFT_TOOL_PREFIX);
            if (tool != null) {
                ToolRegistry.ToolItem ti = context != null ? ToolRegistry.findById(context, tool) : null;
                return ti != null && ti.iconRes() != 0 ? ti.iconRes() : R.drawable.tools_24px;
            }
            if (BottomBarShortcutRules.defaultInstance.stripLeftPrefix(payload, BottomBarShortcutRules.LEFT_STORAGE_PREFIX) != null) {
                return R.drawable.ic_disk_drive_24px;
            }
            if (BottomBarShortcutRules.defaultInstance.stripLeftPrefix(payload, BottomBarShortcutRules.LEFT_BOOKMARK_PREFIX) != null) {
                return R.drawable.baseline_bookmark_24;
            }
            if (BottomBarShortcutRules.defaultInstance.stripLeftPrefix(payload, BottomBarShortcutRules.LEFT_PIN_PREFIX) != null) {
                return R.drawable.keep_24px;
            }
            return R.drawable.tools_24px;
        }
        return R.drawable.baseline_info_24;
    }

    private static String fallbackLabel(Context context, BottomBarShortcutTarget target) {
        return fallbackLabel(context, target.category(), target.payload());
    }

    public static List<ActionItem> collectAllActions(Context context) {
        int epoch = PackageMetaCache.packageEpoch();
        List<ActionItem> items = new ArrayList<>();
        collectRightMenuActions(context, items);
        collectLeftMenuActions(context, items);
        long now;
        try {
            now = android.os.SystemClock.elapsedRealtime();
        } catch (Throwable ignored) {
            now = System.currentTimeMillis();
        }
        synchronized (ACTIONS_CACHE_LOCK) {
            sCachedActions = java.util.Collections.unmodifiableList(new ArrayList<>(items));
            sCachedActionsAt = now;
            sCachedPackageEpoch = epoch;
        }
        return items;
    }

    private static void collectRightMenuActions(Context context, List<ActionItem> out) {
        String cat = categoryLabel(context, BottomBarShortcutCategory.RIGHT_MENU);
        out.add(new ActionItem(
                BottomBarShortcutCategory.RIGHT_MENU,
                BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD,
                BottomBarShortcutRules.defaultInstance.encode(BottomBarShortcutCategory.RIGHT_MENU, BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD),
                context.getString(R.string.shortcut_expand_right_menu),
                cat,
                R.drawable.keyboard_double_arrow_left_24px));
        for (String id : RightMenuOrder.DEFAULT_ORDER) {
            String title = RightMenuOrder.labelFor(context, id);
            String encoded = BottomBarShortcutRules.defaultInstance.encode(BottomBarShortcutCategory.RIGHT_MENU, id);
            out.add(new ActionItem(BottomBarShortcutCategory.RIGHT_MENU, id, encoded, title, cat, RightMenuOrder.iconFor(id)));
        }
    }

    private static void collectLeftMenuActions(Context context, List<ActionItem> out) {
        String subTool = context.getString(R.string.shortcut_sub_tool);
        String subStorage = context.getString(R.string.shortcut_sub_storage);
        String subBookmark = context.getString(R.string.shortcut_sub_bookmark);
        String subPin = context.getString(R.string.shortcut_sub_pin);
        String subPlugin = context.getString(R.string.shortcut_sub_plugin);

        // 0. Expand left menu first inside Left Menu options
        addLeftAction(out, BottomBarShortcutRules.LEFT_EXPAND_PAYLOAD,
                context.getString(R.string.shortcut_expand_left_menu),
                categoryLabel(context, BottomBarShortcutCategory.LEFT_MENU),
                R.drawable.keyboard_double_arrow_right_24px);

        // 1. Tools Hub + all visible built-in tools. Cached visibility only:
        // building this catalog must never exec su to probe for root.
        addLeftAction(out, BottomBarShortcutRules.LEFT_TOOL_PREFIX + "tools",
                context.getString(R.string.sidebar_tools), subTool, R.drawable.tools_24px);
        for (ToolRegistry.ToolItem tool : ToolRegistry.visibleToolsCached(context)) {
            addLeftAction(out, BottomBarShortcutRules.LEFT_TOOL_PREFIX + tool.id(),
                    tool.title(), subTool + " · " + tool.category(), tool.iconRes());
        }

        // 2. Installed plugin pack tools, custom tools, and external sidebar hooks
        Set<String> seenTools = new HashSet<>();
        try {
            for (PluginRegistry.PackTools pack : PluginRegistry.installedPacks()) {
                if (pack == null || pack.tools == null) continue;
                for (ToolPlugin tool : pack.tools) {
                    if (tool == null || tool.id() == null || ToolRegistry.findById(context, tool.id()) != null) continue;
                    String toolId = SidebarToolSelection.PACK_TOOL_PREFIX + pack.packId + "." + tool.id();
                    if (!seenTools.add(toolId)) continue;
                    String label = tool.title(context);
                    if (TextUtils.isEmpty(label)) label = tool.id();
                    int icon;
                    try {
                        icon = tool.iconRes(context);
                    } catch (Exception e) {
                        icon = R.drawable.tools_24px;
                    }
                    addLeftAction(out, BottomBarShortcutRules.LEFT_TOOL_PREFIX + toolId, label, subPlugin, icon);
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
                addLeftAction(out, BottomBarShortcutRules.LEFT_TOOL_PREFIX + toolId, label, subPlugin, icon);
            }
        } catch (Exception ignored) {}

        try {
            for (SidebarAction ext : ExtensionRegistry.sidebarActions()) {
                if (ext == null || ext.id() == null || !seenTools.add(ext.id())) continue;
                String label = TextUtils.isEmpty(ext.title()) ? ext.id() : ext.title();
                int icon = ExtensionIcons.resId(context, ext.iconName(), R.drawable.tools_24px);
                addLeftAction(out, BottomBarShortcutRules.LEFT_TOOL_PREFIX + ext.id(), label, subPlugin, icon);
            }
        } catch (Exception ignored) {}

        try {
            for (ExternalActions.Entry ext : ExternalActions.sidebarEntries(context)) {
                if (ext == null || ext.id == null || !seenTools.add(ext.id)) continue;
                String label = TextUtils.isEmpty(ext.title) ? ext.id : ext.title;
                addLeftAction(out, BottomBarShortcutRules.LEFT_TOOL_PREFIX + ext.id, label, subPlugin, R.drawable.tools_24px);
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
                    addLeftAction(out, BottomBarShortcutRules.LEFT_STORAGE_PREFIX + info.path,
                            title, subStorage + " · " + info.path, R.drawable.ic_disk_drive_24px);
                }
            }
        } catch (Exception ignored) {}

        // 4. Bookmarks & bookmark groups
        try {
            BookmarkPrefsPort store = UiPortsPrefs.bookmarkPrefs();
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
                for (var dto : profileStore().load()) {
                    networkProfiles.put(dto.pinId(), io.github.abdu.feature.files.network.NetworkProfileMapper.toFeature(dto));
                }
            } catch (Exception ignored) {}

            for (String pin : sidebarPins().pins()) {
                if (TextUtils.isEmpty(pin)) continue;
                String label = pin;
                int icon = R.drawable.keep_24px;
                if (pin.startsWith(SidebarPinsPort.SAF_PREFIX)) {
                    String uri = pin.substring(SidebarPinsPort.SAF_PREFIX.length());
                    try {
                        String parsed = DocumentsBrowserActivity.treeDisplayName(context, Uri.parse(uri));
                        label = TextUtils.isEmpty(parsed) ? uri : parsed;
                    } catch (Exception ignored) {
                        label = uri;
                    }
                    icon = R.drawable.folder_24px;
                } else if (pin.startsWith(SidebarPinsPort.FTP_PREFIX)) {
                    label = pin.substring(SidebarPinsPort.FTP_PREFIX.length());
                    icon = R.drawable.cloud_upload_24px;
                } else {
                    NetworkProfile profile = networkProfiles.get(pin);
                    if (profile != null && !TextUtils.isEmpty(profile.name)) {
                        label = profile.name;
                    }
                    icon = R.drawable.cloud_download_24px;
                }
                addLeftAction(out, BottomBarShortcutRules.LEFT_PIN_PREFIX + pin, label, subPin, icon);
            }
        } catch (Exception ignored) {}
    }

    private static void addBookmarkItems(List<ActionItem> out, String subLabel, List<File> files,
                                         Map<String, String> labels, Set<String> seenPaths) {
        if (files == null) return;
        for (File rawFile : files) {
            if (rawFile == null || TextUtils.isEmpty(rawFile.getPath()) || !seenPaths.add(rawFile.getPath())) continue;
            File f = SafFs.wrap(rawFile);
            String customLabel = labels != null ? labels.get(f.getPath()) : null;
            String displayPath = SafFile.displayPathOf(f);
            String name = !TextUtils.isEmpty(customLabel) ? customLabel
                    : (TextUtils.isEmpty(f.getName()) ? displayPath : f.getName());
            int icon = f.isDirectory() ? R.drawable.folder_24px : R.drawable.baseline_bookmark_24;
            addLeftAction(out, BottomBarShortcutRules.LEFT_BOOKMARK_PREFIX + f.getPath(),
                    name, subLabel + " · " + displayPath, icon);
        }
    }

    private static void addLeftAction(List<ActionItem> out, String payload, String title,
                                      String subtitle, int iconRes) {
        String encoded = BottomBarShortcutRules.defaultInstance.encode(BottomBarShortcutCategory.LEFT_MENU, payload);
        out.add(new ActionItem(BottomBarShortcutCategory.LEFT_MENU, payload, encoded, title, subtitle,
                iconRes != 0 ? iconRes : R.drawable.tools_24px));
    }
}
