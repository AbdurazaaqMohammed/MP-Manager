package io.github.abdurazaaqmohammed.feature.system;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.tools.registry.BuiltinToolCatalog;
import io.github.abdurazaaqmohammed.domain.tools.registry.ToolDefinition;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

/**
 * Compatibility facade over the domain tool catalog. The authoritative
 * definitions live in domain/tools/registry/BuiltinToolCatalog. The maps
 * below resolve the catalog's semantic keys to resource ids; each pair is
 * copied verbatim from the catalog it replaces.
 */
public final class ToolRegistry {
    public record ToolItem(String id, String title, String subtitle, String iconKey, String category) {
        public int iconRes() { return ToolIconPorts.res(iconKey); }
    }

    private static ToolItem localize(Context context, ToolDefinition d) {
        return new ToolItem(d.id(), context.getString(ToolIconPorts.title(d.titleKey())),
                context.getString(ToolIconPorts.subtitle(d.subtitleKey())),
                d.iconKey(), context.getString(ToolIconPorts.category(d.categoryKey())));
    }

    private static List<ToolItem> localizeAll(Context context, List<ToolDefinition> defs) {
        List<ToolItem> tools = new ArrayList<>();
        for (ToolDefinition d : defs) tools.add(localize(context, d));
        return tools;
    }

    public static List<ToolItem> getTools(Context context) {
        return localizeAll(context, BuiltinToolCatalog.all());
    }

    public static List<ToolItem> visibleTools(Context context) {
        // Only probe su when the user already picked Root mode in Settings;
        // listing tools must never trigger a first-launch root prompt.
        return visibleTools(context, PrivilegeManager.Root.isRootMode(context)
                && PrivilegeManager.Root.isRootAvailable(context));
    }

    public static List<ToolItem> visibleToolsCached(Context context) {
        return visibleTools(context, PrivilegeManager.Root.isRootAvailableCached(context));
    }

    private static List<ToolItem> visibleTools(Context context, boolean root) {
        List<ToolItem> tools = new ArrayList<>();
        for (ToolDefinition d : BuiltinToolCatalog.all()) {
            if (!d.rootOnly() || root) tools.add(localize(context, d));
        }
        return tools;
    }

    public static List<String> sidebarIds(String section) {
        return BuiltinToolCatalog.sidebarIds(section);
    }

    public static boolean isDefaultSidebarTool(String id) {
        return BuiltinToolCatalog.isDefaultSidebarTool(id);
    }

    public static boolean isInSidebarSection(String id, String section) {
        return BuiltinToolCatalog.isInSidebarSection(id, section);
    }

    public static String sidebarSectionOf(String id) {
        return BuiltinToolCatalog.sidebarSectionOf(id);
    }

    public static boolean isAvailable(Context context, String id) {
        ToolDefinition d = BuiltinToolCatalog.find(id);
        if (d == null) return false;
        return !d.rootOnly() || (PrivilegeManager.Root.isRootMode(context)
                && PrivilegeManager.Root.isRootAvailable(context));
    }

    public static ToolItem findById(Context context, String id) {
        ToolDefinition d = BuiltinToolCatalog.find(id);
        return d != null ? localize(context, d) : null;
    }

    public static String canonicalId(String id) {
        return BuiltinToolCatalog.canonicalId(id);
    }

    public static String[] categoriesInOrder(Context context) {
        String[] keys = BuiltinToolCatalog.categoriesInOrderKeys();
        String[] out = new String[keys.length];
        for (int i = 0; i < keys.length; i++) out[i] = context.getString(ToolIconPorts.category(keys[i]));
        return out;
    }

    public static String localizeCategory(Context context, String category) {
        String key = BuiltinToolCatalog.categoryKeyForLabel(category);
        return key == null ? category : context.getString(ToolIconPorts.category(key));
    }
}
