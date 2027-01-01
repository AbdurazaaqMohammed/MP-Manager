package io.github.abdurazaaqmohammed.feature.system;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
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
    public record ToolItem(String id, String title, String subtitle, int iconRes, String category) {}

    private static final Map<String, Integer> TITLE_RES = Map.ofEntries(
            Map.entry("screen_ocr_title", R.string.screen_ocr_title),
            Map.entry("sidebar_extract", R.string.sidebar_extract),
            Map.entry("docs_tool_title", R.string.docs_tool_title),
            Map.entry("recycle_bin", R.string.recycle_bin),
            Map.entry("library_tool_title", R.string.library_tool_title),
            Map.entry("storage_manager", R.string.storage_manager),
            Map.entry("archive_passwords_tool_title", R.string.archive_passwords_tool_title),
            Map.entry("ftp_server", R.string.ftp_server),
            Map.entry("http_file_server", R.string.http_file_server),
            Map.entry("lan_transfer_title", R.string.lan_transfer_title),
            Map.entry("network_connections", R.string.network_connections),
            Map.entry("wifi_manager", R.string.wifi_manager),
            Map.entry("mcp_server", R.string.mcp_server),
            Map.entry("sqlite_viewer", R.string.sqlite_viewer),
            Map.entry("native_re_title", R.string.native_re_title),
            Map.entry("tool_partition_dumper", R.string.tool_partition_dumper),
            Map.entry("app_ops", R.string.app_ops),
            Map.entry("set_edit", R.string.set_edit),
            Map.entry("process_monitor_title", R.string.process_monitor_title),
            Map.entry("command_shell", R.string.command_shell),
            Map.entry("cortex_shell_title", R.string.cortex_shell_title),
            Map.entry("sidebar_logcat", R.string.sidebar_logcat),
            Map.entry("sidebar_layout_inspector", R.string.sidebar_layout_inspector),
            Map.entry("frida_console", R.string.frida_console),
            Map.entry("jiagu_dumper_title", R.string.jiagu_dumper_title),
            Map.entry("color_picker", R.string.color_picker),
            Map.entry("file_crypto_title", R.string.file_crypto_title),
            Map.entry("web_preview_studio_title", R.string.web_preview_studio_title),
            Map.entry("tool_web_live_reload_title", R.string.tool_web_live_reload_title),
            Map.entry("tool_web_responsive_title", R.string.tool_web_responsive_title),
            Map.entry("tool_web_console_title", R.string.tool_web_console_title),
            Map.entry("tool_web_project_preview_title", R.string.tool_web_project_preview_title),
            Map.entry("organizer_title", R.string.organizer_title));

    private static final Map<String, Integer> SUBTITLE_RES = Map.ofEntries(
            Map.entry("screen_ocr_subtitle", R.string.screen_ocr_subtitle),
            Map.entry("tool_extract_subtitle", R.string.tool_extract_subtitle),
            Map.entry("docs_tool_subtitle", R.string.docs_tool_subtitle),
            Map.entry("tool_recycle_subtitle", R.string.tool_recycle_subtitle),
            Map.entry("library_tool_subtitle", R.string.library_tool_subtitle),
            Map.entry("storage_subtitle", R.string.storage_subtitle),
            Map.entry("archive_passwords_tool_subtitle", R.string.archive_passwords_tool_subtitle),
            Map.entry("tool_ftp_subtitle", R.string.tool_ftp_subtitle),
            Map.entry("http_file_server_subtitle", R.string.http_file_server_subtitle),
            Map.entry("lan_transfer_subtitle", R.string.lan_transfer_subtitle),
            Map.entry("tool_network_subtitle", R.string.tool_network_subtitle),
            Map.entry("wifi_subtitle", R.string.wifi_subtitle),
            Map.entry("mcp_subtitle", R.string.mcp_subtitle),
            Map.entry("tool_sqlite_subtitle", R.string.tool_sqlite_subtitle),
            Map.entry("native_re_subtitle", R.string.native_re_subtitle),
            Map.entry("tool_partition_dumper_subtitle", R.string.tool_partition_dumper_subtitle),
            Map.entry("app_ops_subtitle", R.string.app_ops_subtitle),
            Map.entry("set_edit_subtitle", R.string.set_edit_subtitle),
            Map.entry("process_monitor_subtitle", R.string.process_monitor_subtitle),
            Map.entry("command_shell_subtitle", R.string.command_shell_subtitle),
            Map.entry("cortex_shell_subtitle", R.string.cortex_shell_subtitle),
            Map.entry("logcat_subtitle", R.string.logcat_subtitle),
            Map.entry("tool_layout_subtitle", R.string.tool_layout_subtitle),
            Map.entry("frida_console_subtitle", R.string.frida_console_subtitle),
            Map.entry("jiagu_dumper_subtitle", R.string.jiagu_dumper_subtitle),
            Map.entry("tool_color_subtitle", R.string.tool_color_subtitle),
            Map.entry("file_crypto_subtitle", R.string.file_crypto_subtitle),
            Map.entry("web_preview_studio_subtitle", R.string.web_preview_studio_subtitle),
            Map.entry("tool_web_live_reload_subtitle", R.string.tool_web_live_reload_subtitle),
            Map.entry("tool_web_responsive_subtitle", R.string.tool_web_responsive_subtitle),
            Map.entry("tool_web_console_subtitle", R.string.tool_web_console_subtitle),
            Map.entry("tool_web_project_preview_subtitle", R.string.tool_web_project_preview_subtitle),
            Map.entry("organizer_tool_subtitle", R.string.organizer_tool_subtitle));

    private static final Map<String, Integer> ICON_RES = Map.ofEntries(
            Map.entry("screen_ocr_24px", R.drawable.screen_ocr_24px),
            Map.entry("apk_document_24px", R.drawable.apk_document_24px),
            Map.entry("folder_24px", R.drawable.folder_24px),
            Map.entry("baseline_delete_24", R.drawable.baseline_delete_24),
            Map.entry("pdf_24px", R.drawable.pdf_24px),
            Map.entry("archive_24px", R.drawable.archive_24px),
            Map.entry("lock_24px", R.drawable.lock_24px),
            Map.entry("cloud_upload_24px", R.drawable.cloud_upload_24px),
            Map.entry("cloud_download_24px", R.drawable.cloud_download_24px),
            Map.entry("wifi_24px", R.drawable.wifi_24px),
            Map.entry("code_24px", R.drawable.code_24px),
            Map.entry("ic_disk_drive_24px", R.drawable.ic_disk_drive_24px),
            Map.entry("ic_inspect", R.drawable.ic_inspect),
            Map.entry("ic_shield_24", R.drawable.ic_shield_24),
            Map.entry("baseline_settings_24", R.drawable.baseline_settings_24),
            Map.entry("terminal_24px", R.drawable.terminal_24px),
            Map.entry("colorize_24px", R.drawable.colorize_24px),
            Map.entry("ic_web_browser_code_24", R.drawable.ic_web_browser_code_24),
            Map.entry("ic_rotate_cw_24", R.drawable.ic_rotate_cw_24),
            Map.entry("ic_web_devices_24", R.drawable.ic_web_devices_24),
            Map.entry("ic_web_layers_24", R.drawable.ic_web_layers_24),
            Map.entry("baseline_sort_24", R.drawable.baseline_sort_24));

    private static final Map<String, Integer> CATEGORY_RES = Map.ofEntries(
            Map.entry("cat_text", R.string.cat_text),
            Map.entry("cat_storage", R.string.cat_storage),
            Map.entry("cat_network", R.string.cat_network),
            Map.entry("cat_device", R.string.cat_device),
            Map.entry("cat_media", R.string.cat_media),
            Map.entry("cat_web_preview", R.string.cat_web_preview),
            Map.entry("cat_math", R.string.cat_math),
            Map.entry("cat_time", R.string.cat_time),
            Map.entry("cat_rand", R.string.cat_rand));

    private static ToolItem localize(Context context, ToolDefinition d) {
        return new ToolItem(d.id(), context.getString(TITLE_RES.get(d.titleKey())),
                context.getString(SUBTITLE_RES.get(d.subtitleKey())),
                ICON_RES.get(d.iconKey()), context.getString(CATEGORY_RES.get(d.categoryKey())));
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
        for (int i = 0; i < keys.length; i++) out[i] = context.getString(CATEGORY_RES.get(keys[i]));
        return out;
    }

    public static String localizeCategory(Context context, String category) {
        String key = BuiltinToolCatalog.categoryKeyForLabel(category);
        return key == null ? category : context.getString(CATEGORY_RES.get(key));
    }
}
