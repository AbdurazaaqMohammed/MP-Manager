package io.github.abdurazaaqmohammed.domain.tools.registry;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure built-in tool catalog and shared query rules. Resource ids are used for
 * text so the domain never needs a Context. Localized labels and root probes
 * are applied by callers (UI or data adapters).
 */
public final class BuiltinToolCatalog {
    private BuiltinToolCatalog() {
    }

    private static final List<ToolDefinition> DEFINITIONS = List.of(
            new ToolDefinition("screen_ocr", R.string.screen_ocr_title, R.string.screen_ocr_subtitle,
                    R.drawable.screen_ocr_24px, R.string.cat_text, "tools", false, false),
            new ToolDefinition("extract", R.string.sidebar_extract, R.string.tool_extract_subtitle,
                    R.drawable.apk_document_24px, R.string.cat_storage, "tools", true, false),
            new ToolDefinition("documents", R.string.docs_tool_title, R.string.docs_tool_subtitle,
                    R.drawable.folder_24px, R.string.cat_storage, "tools", true, false),
            new ToolDefinition("recycle_bin", R.string.recycle_bin, R.string.tool_recycle_subtitle,
                    R.drawable.baseline_delete_24, R.string.cat_storage, "tools", true, false),
            new ToolDefinition("reader_library", R.string.library_tool_title, R.string.library_tool_subtitle,
                    R.drawable.pdf_24px, R.string.cat_text, "tools", false, false),
            new ToolDefinition("storagemanager", R.string.storage_manager, R.string.storage_subtitle,
                    R.drawable.archive_24px, R.string.cat_storage, null, false, false),
            new ToolDefinition("archive_passwords", R.string.archive_passwords_tool_title,
                    R.string.archive_passwords_tool_subtitle,
                    R.drawable.lock_24px, R.string.cat_storage, "tools", false, false),
            new ToolDefinition("ftp_server", R.string.ftp_server, R.string.tool_ftp_subtitle,
                    R.drawable.cloud_upload_24px, R.string.cat_network, "tools", true, false),
            new ToolDefinition("http_server", R.string.http_file_server, R.string.http_file_server_subtitle,
                    R.drawable.cloud_upload_24px, R.string.cat_network, "tools", false, false),
            new ToolDefinition("lan_transfer", R.string.lan_transfer_title,
                    R.string.lan_transfer_subtitle,
                    R.drawable.cloud_upload_24px, R.string.cat_network, "tools", false, false),
            new ToolDefinition("network_client", R.string.network_connections, R.string.tool_network_subtitle,
                    R.drawable.cloud_download_24px, R.string.cat_network, "tools", true, false),
            new ToolDefinition("wifi", R.string.wifi_manager, R.string.wifi_subtitle,
                    R.drawable.wifi_24px, R.string.cat_network, "plugins", false, false),
            new ToolDefinition("mcp_server", R.string.mcp_server, R.string.mcp_subtitle,
                    R.drawable.code_24px, R.string.cat_network, "plugins", true, false),
            new ToolDefinition("sqlite_editor", R.string.sqlite_viewer, R.string.tool_sqlite_subtitle,
                    R.drawable.ic_disk_drive_24px, R.string.cat_storage, "tools", false, false),
            new ToolDefinition("native_re", R.string.native_re_title, R.string.native_re_subtitle,
                    R.drawable.ic_inspect, R.string.cat_device, "tools", false, false),
            new ToolDefinition("partition_dumper", R.string.tool_partition_dumper, R.string.tool_partition_dumper_subtitle,
                    R.drawable.ic_disk_drive_24px, R.string.cat_device, "tools", false, false),
            new ToolDefinition("app_ops", R.string.app_ops, R.string.app_ops_subtitle,
                    R.drawable.ic_shield_24, R.string.cat_device, "tools", false, false),
            new ToolDefinition("set_edit", R.string.set_edit, R.string.set_edit_subtitle,
                    R.drawable.baseline_settings_24, R.string.cat_device, "tools", false, false),
            new ToolDefinition("process_monitor", R.string.process_monitor_title, R.string.process_monitor_subtitle,
                    R.drawable.ic_inspect, R.string.cat_device, "tools", false, false),
            new ToolDefinition("command_shell", R.string.command_shell, R.string.command_shell_subtitle,
                    R.drawable.terminal_24px, R.string.cat_device, "tools", true, false),
            new ToolDefinition("cortex_shell", R.string.cortex_shell_title, R.string.cortex_shell_subtitle,
                    R.drawable.terminal_24px, R.string.cat_device, "tools", true, false),
            new ToolDefinition("logcat", R.string.sidebar_logcat, R.string.logcat_subtitle,
                    R.drawable.terminal_24px, R.string.cat_device, "plugins", true, false),
            new ToolDefinition("layout", R.string.sidebar_layout_inspector, R.string.tool_layout_subtitle,
                    R.drawable.ic_inspect, R.string.cat_device, "plugins", true, false),
            new ToolDefinition("frida_console", R.string.frida_console, R.string.frida_console_subtitle,
                    R.drawable.terminal_24px, R.string.cat_device, "plugins", false, true),
            new ToolDefinition("jiagu_dumper", R.string.jiagu_dumper_title, R.string.jiagu_dumper_subtitle,
                    R.drawable.terminal_24px, R.string.cat_device, null, false, true),
            new ToolDefinition("color_picker", R.string.color_picker, R.string.tool_color_subtitle,
                    R.drawable.colorize_24px, R.string.cat_media, "plugins", true, false),
            new ToolDefinition("file_crypto", R.string.file_crypto_title, R.string.file_crypto_subtitle,
                    R.drawable.ic_shield_24, R.string.cat_storage, null, false, false),
            new ToolDefinition("web_preview_studio", R.string.web_preview_studio_title, R.string.web_preview_studio_subtitle,
                    R.drawable.ic_web_browser_code_24, R.string.cat_web_preview, "tools", true, false),
            new ToolDefinition("web_live_reload", R.string.tool_web_live_reload_title, R.string.tool_web_live_reload_subtitle,
                    R.drawable.ic_rotate_cw_24, R.string.cat_web_preview, "tools", false, false),
            new ToolDefinition("web_responsive_inspector", R.string.tool_web_responsive_title, R.string.tool_web_responsive_subtitle,
                    R.drawable.ic_web_devices_24, R.string.cat_web_preview, "tools", false, false),
            new ToolDefinition("web_js_console", R.string.tool_web_console_title, R.string.tool_web_console_subtitle,
                    R.drawable.terminal_24px, R.string.cat_web_preview, "tools", false, false),
            new ToolDefinition("web_project_preview", R.string.tool_web_project_preview_title, R.string.tool_web_project_preview_subtitle,
                    R.drawable.ic_web_layers_24, R.string.cat_web_preview, "tools", false, false),
            new ToolDefinition("organizer", R.string.organizer_title, R.string.organizer_tool_subtitle,
                    R.drawable.baseline_sort_24, R.string.cat_storage, "tools", false, false));

    public static List<ToolDefinition> all() {
        return DEFINITIONS;
    }

    public static ToolDefinition find(String id) {
        String canonical = canonicalId(id);
        for (ToolDefinition definition : DEFINITIONS) {
            if (definition.id().equals(canonical)) return definition;
        }
        return null;
    }

    public static String canonicalId(String id) {
        if (id == null) return "";
        return switch (id) {
            case "wifimanager" -> "wifi";
            case "mcpserver" -> "mcp_server";
            case "frida" -> "frida_console";
            case "partitiondumper" -> "partition_dumper";
            case "commandshell" -> "command_shell";
            case "setedit" -> "set_edit";
            case "jiagudumper" -> "jiagu_dumper";
            case "ftp_client", "webdav_client", "smb_client" -> "network_client";
            default -> id;
        };
    }

    /** Default (shipped) sidebar IDs for a section; hub-only tools are added explicitly. */
    public static List<String> sidebarIds(String section) {
        List<String> ids = new ArrayList<>();
        if ("tools".equals(section)) ids.add("tools");
        for (ToolDefinition definition : DEFINITIONS) {
            if (section.equals(definition.sidebarSection()) && definition.defaultSidebar()) {
                ids.add(definition.id());
            }
        }
        return ids;
    }

    public static boolean isDefaultSidebarTool(String id) {
        ToolDefinition d = find(id);
        return d != null && d.defaultSidebar();
    }

    public static boolean isInSidebarSection(String id, String section) {
        String canonical = canonicalId(id);
        if ("tools".equals(canonical)) return "tools".equals(section);
        ToolDefinition d = find(canonical);
        return d != null && section.equals(d.sidebarSection());
    }

    public static String sidebarSectionOf(String id) {
        ToolDefinition d = find(id);
        return d != null ? d.sidebarSection() : null;
    }

    public static int[] categoriesInOrderRes() {
        return new int[]{R.string.cat_web_preview, R.string.cat_text, R.string.cat_storage,
                R.string.cat_network, R.string.cat_device, R.string.cat_media, R.string.cat_math,
                R.string.cat_time, R.string.cat_rand};
    }

    /** Maps legacy label text to a category string resource, or 0 when unknown. */
    public static int categoryResourceForLabel(String category) {
        return switch (category) {
            case "Web Preview Studio" -> R.string.cat_web_preview;
            case "Text & Security" -> R.string.cat_text;
            case "Storage & Apps" -> R.string.cat_storage;
            case "Wi-Fi & Network" -> R.string.cat_network;
            case "Device & Hardware" -> R.string.cat_device;
            case "Media & Sound" -> R.string.cat_media;
            case "Math & Finance" -> R.string.cat_math;
            case "Time & Productivity", "General" -> R.string.cat_time;
            case "Random" -> R.string.cat_rand;
            default -> 0;
        };
    }
}
