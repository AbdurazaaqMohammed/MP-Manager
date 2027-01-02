package io.github.abdu.ui.files;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.tools.registry.BuiltinToolCatalog;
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
import io.github.abdu.util.io.SafFs;
import io.github.abdu.util.io.StorageUtil;

import android.text.TextUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdu.ui.files.SidebarAdapter.EntryType;
import io.github.abdu.ui.files.SidebarAdapter.SidebarEntry;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SidebarAction;

/** Sidebar entry-list construction (rebuild plus section and tool row builders) extracted from {@link SidebarAdapter}. */
final class SidebarBuildOps {

    private SidebarBuildOps() {
    }

    static void rebuild(SidebarAdapter a) {
        boolean showHeaders = a.organizeMode || !a.hideSectionHeaders;
        a.entries.clear();
        for (String section : a.sectionOrder) {
            if ("bookmarks".equals(section) && !a.showBookmarks) continue;
            if (section.startsWith(SidebarAdapter.BOOKMARK_GROUP_PREFIX) && !a.showGroups) continue;
            SidebarEntry headerEntry = new SidebarEntry(EntryType.HEADER, section, section,
                    sectionTitle(a, section), 0, null, null);
            boolean headerHidden = a.hiddenItems.contains(a.entryKey(headerEntry));
            if (!a.organizeMode && headerHidden) continue;
            if (showHeaders) {
                a.entries.add(headerEntry);
                if (!a.organizeMode && Boolean.TRUE.equals(a.collapsed.get(section))) continue;
            }
            if ("storage".equals(section)) {
                for (StorageUtil.StorageInfo info : a.storage) {
                    a.entries.add(new SidebarEntry(EntryType.STORAGE, section, info.path,
                            info.name, 0, null, info));
                }
                for (SidebarEntry pin : a.pinned) {
                    if (a.organizeMode || !a.hiddenItems.contains(a.entryKey(pin))) a.entries.add(pin);
                }
            } else if ("bookmarks".equals(section)) {
                addBookmarks(a, "bookmarks", section, a.defaultBookmarks);
                for (SidebarEntry builtin : a.builtinBookmarks) {
                    if (a.organizeMode || !a.hiddenItems.contains(a.entryKey(builtin))) a.entries.add(builtin);
                }
            } else if (section.startsWith(SidebarAdapter.BOOKMARK_GROUP_PREFIX)) {
                String group = section.substring(SidebarAdapter.BOOKMARK_GROUP_PREFIX.length());
                addBookmarks(a, group, section, a.groups.getOrDefault(group, new ArrayList<>()));
            } else if ("plugins".equals(section)) {
                int before = a.entries.size();
                addPluginsAndTools(a);
                // Nothing followed the header (no extras, packs hidden and no
                // external plugin actions): drop the empty section header.
                if (showHeaders && a.entries.size() == before && before > 0) a.entries.remove(before - 1);
            } else {
                addTools(a);
            }
        }
        a.dispatchEntriesDiff();
    }

    static String sectionTitle(SidebarAdapter a, String section) {
        if ("storage".equals(section)) return a.context.getString(R.string.storage);
        if ("bookmarks".equals(section)) return a.context.getString(R.string.bookmarks);
        if ("plugins".equals(section)) return a.context.getString(R.string.tools_hub_advanced_plugins);
        if (section.startsWith(SidebarAdapter.BOOKMARK_GROUP_PREFIX)) return section.substring(SidebarAdapter.BOOKMARK_GROUP_PREFIX.length());
        return a.context.getString(R.string.tools_section);
    }

    private static void addBookmarks(SidebarAdapter a, String group, String section, List<File> files) {
        for (File rawFile : files) {
            File file = SafFs.wrap(rawFile);
            String label = a.labels.get(file.getPath());
            if (TextUtils.isEmpty(label)) label = file.getName();
            SidebarEntry entry = new SidebarEntry(EntryType.BOOKMARK, section,
                    "bookmark\u0001" + group + "\u0001" + file.getPath(), label,
                    file.isDirectory() ? R.drawable.folder_24px : R.drawable.baseline_bookmark_24,
                    file, null);
            if (a.organizeMode || !a.hiddenItems.contains(a.entryKey(entry))) a.entries.add(entry);
        }
    }

    /**
     * Plugins/Tools section body: built-in extra tools first (dev/auxiliary
     * utilities kept out of the main Tools section, plus any hub-only tools
     * the user explicitly added), then pack tools when the "Show plugins in
     * sidebar" setting is on (explicitly added packs always show), then
     * custom plugin tools chosen from the hub, then external plugin sidebar
     * actions. Flat rows, no group headers; each row uses the tool's own
     * icon. Ordering round-trips through the shared a.toolOrder like built-in
     * tools; newly installed a.entries are appended.
     */
    private static void addPluginsAndTools(SidebarAdapter a) {
        List<String> order = SidebarToolSelection.mergeOrder(a.toolOrder,
                BuiltinToolCatalog.sidebarIds("plugins"), a.addedTools);
        for (String id : order) {
            if (isRenderableRegistryTool(a, id, "plugins")) addRegisteredTool(a, "plugins", id);
        }
        addPluginGroups(a);
        addCustomTools(a);
        addExternalPluginActions(a);
    }

    private static boolean isPluginsSectionTool(String id) {
        return BuiltinToolCatalog.isInSidebarSection(id, "plugins");
    }

    /**
     * Registry tool rendered in a section: shipped default or explicitly
     * added from the hub. Added tools without a shipped section
     * (storagemanager, adb, jiagu_dumper) land in the advanced plugins
     * section.
     */
    private static boolean isRenderableRegistryTool(SidebarAdapter a, String id, String section) {
        if (BuiltinToolCatalog.isInSidebarSection(id, section)) {
            return BuiltinToolCatalog.isDefaultSidebarTool(id) || a.addedTools.contains(id);
        }
        return "plugins".equals(section) && a.addedTools.contains(id)
                && BuiltinToolCatalog.sidebarSectionOf(id) == null;
    }

    /**
     * Pack tools part of the section: one row per installed pack tool. Gated
     * by the "Show plugins in sidebar" setting, except tools the user added
     * from the hub, which always show; the rest of the section shows
     * regardless.
     */
    private static void addPluginGroups(SidebarAdapter a) {
        List<PluginRegistry.PackTools> packs = PluginRegistry.installedPacks();
        if (packs.isEmpty()) return;
        // index of "packtool:<pack>.<tool>" for order lookups.
        Map<String, ToolPlugin> byId = new LinkedHashMap<>();
        for (PluginRegistry.PackTools pack : packs) {
            for (ToolPlugin tool : pack.tools) {
                if (tool == null || tool.id() == null) continue;
                // OCR has a discoverable host entry even before its runtime is installed.
                if (ToolRegistry.findById(a.context, tool.id()) != null) continue;
                byId.put(SidebarAdapter.PACK_TOOL_PREFIX + pack.packId + "." + tool.id(), tool);
            }
        }
        List<String> order = new ArrayList<>();
        for (String id : a.toolOrder) if (byId.containsKey(id) && !order.contains(id)) order.add(id);
        for (String id : byId.keySet()) if (!order.contains(id)) order.add(id);
        for (String id : order) {
            if (!a.showPlugins && !a.addedTools.contains(id)) continue;
            ToolPlugin tool = byId.get(id);
            String label = tool.title(a.context);
            if (label == null || label.isEmpty()) label = tool.id();
            int icon;
            try {
                icon = tool.iconRes(a.context);
            } catch (Exception e) {
                icon = 0;
            }
            if (icon == 0) icon = R.drawable.tools_24px;
            SidebarEntry entry = new SidebarEntry(EntryType.TOOL, "plugins", id, label,
                    icon, null, null);
            if (a.organizeMode || !a.hiddenItems.contains(a.entryKey(entry))) a.entries.add(entry);
        }
    }

    /**
     * Host-registered custom (non-pack, non-registry) plugin tools the user
     * added from the hub. Rows use a {@code custom:<pluginId>} id, follow the
     * saved drag order like pack rows, and launch through the shared tool
     * runner.
     */
    private static void addCustomTools(SidebarAdapter a) {
        Map<String, ToolPlugin> byId = new LinkedHashMap<>();
        for (ToolPlugin plugin : PluginRegistry.customPlugins()) {
            if (plugin == null || plugin.id() == null) continue;
            if (ToolRegistry.findById(a.context, plugin.id()) != null) continue;
            byId.put(SidebarToolSelection.CUSTOM_TOOL_PREFIX + plugin.id(), plugin);
        }
        List<String> order = new ArrayList<>();
        for (String id : a.toolOrder) if (byId.containsKey(id) && !order.contains(id)) order.add(id);
        for (String id : byId.keySet()) if (!order.contains(id)) order.add(id);
        for (String id : order) {
            if (!a.addedTools.contains(id)) continue;
            ToolPlugin plugin = byId.get(id);
            String label = plugin.title(a.context);
            if (label == null || label.isEmpty()) label = plugin.id();
            int icon;
            try {
                icon = plugin.iconRes(a.context);
            } catch (Exception e) {
                icon = 0;
            }
            if (icon == 0) icon = R.drawable.tools_24px;
            SidebarEntry entry = new SidebarEntry(EntryType.TOOL, "plugins", id, label,
                    icon, null, null);
            if (a.organizeMode || !a.hiddenItems.contains(a.entryKey(entry))) a.entries.add(entry);
        }
    }

    /**
     * Core file-manager tools; the main Tools section of the sidebar.
     *
     * A saved custom order still wins; hub-only tools the user explicitly
     * added are appended. Metadata comes from the same registry as the hub,
     * so adding a tool can never leave one entry point behind.
     */
    private static void addTools(SidebarAdapter a) {
        List<String> order = SidebarToolSelection.mergeOrder(a.toolOrder,
                BuiltinToolCatalog.sidebarIds("tools"), a.addedTools);
        for (String id : order) {
            if ("tools".equals(id)) addTool(a, id, R.string.sidebar_tools, R.drawable.tools_24px);
            else if (isRenderableRegistryTool(a, id, "tools")) addRegisteredTool(a, "tools", id);
        }
    }

    private static void addRegisteredTool(SidebarAdapter a, String section, String id) {
        ToolRegistry.ToolItem tool = ToolRegistry.findById(a.context, id);
        if (tool == null || !ToolRegistry.isAvailable(a.context, id)) return;
        SidebarEntry entry = new SidebarEntry(EntryType.TOOL, section, id, tool.title(),
                tool.iconRes(), null, null);
        if (a.organizeMode || !a.hiddenItems.contains(a.entryKey(entry))) a.entries.add(entry);
    }

    private static void addTool(SidebarAdapter a, String id, int text, int icon) {
        addToolTo(a, "tools", id, text, icon);
    }

    private static void addToolTo(SidebarAdapter a, String section, String id, int text, int icon) {
        SidebarEntry entry = new SidebarEntry(EntryType.TOOL, section, id, a.context.getString(text), icon, null, null);
        if (a.organizeMode || !a.hiddenItems.contains(a.entryKey(entry))) a.entries.add(entry);
    }

    /**
     * External (out-of-process) plugin sidebar actions and in-process
     * extension actions, shown after the pack tools. Ids already in the
     * saved order come first; a.entries installed after that order was
     * written are appended once, then round-trip like built-ins.
     */
    private static void addExternalPluginActions(SidebarAdapter a) {
        List<String> order = new ArrayList<>();
        for (String id : a.toolOrder) {
            if (!order.contains(id) && !isPluginsSectionTool(id) && !id.startsWith(SidebarAdapter.PACK_TOOL_PREFIX)) order.add(id);
        }
        for (String id : order) {
            SidebarAction inProc = ExtensionRegistry.findSidebar(id);
            if (inProc != null) {
                addToolEntry(a, "plugins", id, inProc);
                continue;
            }
            ExternalActions.Entry ext =
                    ExternalActions.findById(ExternalActions.sidebarEntries(a.context), id);
            if (ext != null) addExternalTool(a, "plugins", ext);
        }
        for (ExternalActions.Entry e : ExternalActions.sidebarEntries(a.context)) {
            if (e == null || e.id == null) continue;
            if (!presentAsTool(a, e.id)) addExternalTool(a, "plugins", e);
        }
        for (SidebarAction ext : ExtensionRegistry.sidebarActions()) {
            if (ext == null || ext.id() == null) continue;
            if (!presentAsTool(a, ext.id())) addToolEntry(a, "plugins", ext.id(), ext);
        }
    }

    private static boolean presentAsTool(SidebarAdapter a, String id) {
        for (SidebarEntry se : a.entries) {
            if (se.type() == EntryType.TOOL && id.equals(se.id())) return true;
        }
        return false;
    }

    private static void addToolEntry(SidebarAdapter a, String section, String id, SidebarAction ext) {
        String label = ext.title() == null || ext.title().isEmpty() ? id : ext.title();
        int icon = ExtensionIcons.resId(a.context, ext.iconName(), R.drawable.tools_24px);
        SidebarEntry entry = new SidebarEntry(EntryType.TOOL, section, id, label, icon, null, null);
        if (a.organizeMode || !a.hiddenItems.contains(a.entryKey(entry))) a.entries.add(entry);
    }

    private static void addExternalTool(SidebarAdapter a, String section, ExternalActions.Entry e) {
        String label = e.title == null || e.title.isEmpty() ? e.id : e.title;
        SidebarEntry entry = new SidebarEntry(EntryType.TOOL, section, e.id,
                label, R.drawable.tools_24px, null, null);
        if (a.organizeMode || !a.hiddenItems.contains(a.entryKey(entry))) a.entries.add(entry);
    }
}
