package io.github.abdurazaaqmohammed.domain.tools.registry;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure built-in tool catalog and shared query rules. Fields hold semantic
 * keys that name resources; the domain never references R. Callers resolve
 * keys to localized text and drawables outside the domain.
 */
public final class BuiltinToolCatalog {
    private BuiltinToolCatalog() {
    }

    private static final List<ToolDefinition> DEFINITIONS = List.of(
            new ToolDefinition("screen_ocr", "screen_ocr_title", "screen_ocr_subtitle",
                    "screen_ocr_24px", "cat_text", "tools", false, false),
            new ToolDefinition("extract", "sidebar_extract", "tool_extract_subtitle",
                    "apk_document_24px", "cat_storage", "tools", true, false),
            new ToolDefinition("documents", "docs_tool_title", "docs_tool_subtitle",
                    "folder_24px", "cat_storage", "tools", true, false),
            new ToolDefinition("recycle_bin", "recycle_bin", "tool_recycle_subtitle",
                    "baseline_delete_24", "cat_storage", "tools", true, false),
            new ToolDefinition("reader_library", "library_tool_title", "library_tool_subtitle",
                    "pdf_24px", "cat_text", "tools", false, false),
            new ToolDefinition("storagemanager", "storage_manager", "storage_subtitle",
                    "archive_24px", "cat_storage", null, false, false),
            new ToolDefinition("archive_passwords", "archive_passwords_tool_title",
                    "archive_passwords_tool_subtitle",
                    "lock_24px", "cat_storage", "tools", false, false),
            new ToolDefinition("ftp_server", "ftp_server", "tool_ftp_subtitle",
                    "cloud_upload_24px", "cat_network", "tools", true, false),
            new ToolDefinition("http_server", "http_file_server", "http_file_server_subtitle",
                    "cloud_upload_24px", "cat_network", "tools", false, false),
            new ToolDefinition("lan_transfer", "lan_transfer_title",
                    "lan_transfer_subtitle",
                    "cloud_upload_24px", "cat_network", "tools", false, false),
            new ToolDefinition("network_client", "network_connections", "tool_network_subtitle",
                    "cloud_download_24px", "cat_network", "tools", true, false),
            new ToolDefinition("wifi", "wifi_manager", "wifi_subtitle",
                    "wifi_24px", "cat_network", "plugins", false, false),
            new ToolDefinition("mcp_server", "mcp_server", "mcp_subtitle",
                    "code_24px", "cat_network", "plugins", true, false),
            new ToolDefinition("sqlite_editor", "sqlite_viewer", "tool_sqlite_subtitle",
                    "ic_disk_drive_24px", "cat_storage", "tools", false, false),
            new ToolDefinition("native_re", "native_re_title", "native_re_subtitle",
                    "ic_inspect", "cat_device", "tools", false, false),
            new ToolDefinition("partition_dumper", "tool_partition_dumper", "tool_partition_dumper_subtitle",
                    "ic_disk_drive_24px", "cat_device", "tools", false, false),
            new ToolDefinition("app_ops", "app_ops", "app_ops_subtitle",
                    "ic_shield_24", "cat_device", "tools", false, false),
            new ToolDefinition("set_edit", "set_edit", "set_edit_subtitle",
                    "baseline_settings_24", "cat_device", "tools", false, false),
            new ToolDefinition("process_monitor", "process_monitor_title", "process_monitor_subtitle",
                    "ic_inspect", "cat_device", "tools", false, false),
            new ToolDefinition("command_shell", "command_shell", "command_shell_subtitle",
                    "terminal_24px", "cat_device", "tools", true, false),
            new ToolDefinition("cortex_shell", "cortex_shell_title", "cortex_shell_subtitle",
                    "terminal_24px", "cat_device", "tools", true, false),
            new ToolDefinition("logcat", "sidebar_logcat", "logcat_subtitle",
                    "terminal_24px", "cat_device", "plugins", true, false),
            new ToolDefinition("layout", "sidebar_layout_inspector", "tool_layout_subtitle",
                    "ic_inspect", "cat_device", "plugins", true, false),
            new ToolDefinition("frida_console", "frida_console", "frida_console_subtitle",
                    "terminal_24px", "cat_device", "plugins", false, true),
            new ToolDefinition("jiagu_dumper", "jiagu_dumper_title", "jiagu_dumper_subtitle",
                    "terminal_24px", "cat_device", null, false, true),
            new ToolDefinition("color_picker", "color_picker", "tool_color_subtitle",
                    "colorize_24px", "cat_media", "plugins", true, false),
            new ToolDefinition("file_crypto", "file_crypto_title", "file_crypto_subtitle",
                    "ic_shield_24", "cat_storage", null, false, false),
            new ToolDefinition("web_preview_studio", "web_preview_studio_title", "web_preview_studio_subtitle",
                    "ic_web_browser_code_24", "cat_web_preview", "tools", true, false),
            new ToolDefinition("web_live_reload", "tool_web_live_reload_title", "tool_web_live_reload_subtitle",
                    "ic_rotate_cw_24", "cat_web_preview", "tools", false, false),
            new ToolDefinition("web_responsive_inspector", "tool_web_responsive_title", "tool_web_responsive_subtitle",
                    "ic_web_devices_24", "cat_web_preview", "tools", false, false),
            new ToolDefinition("web_js_console", "tool_web_console_title", "tool_web_console_subtitle",
                    "terminal_24px", "cat_web_preview", "tools", false, false),
            new ToolDefinition("web_project_preview", "tool_web_project_preview_title", "tool_web_project_preview_subtitle",
                    "ic_web_layers_24", "cat_web_preview", "tools", false, false),
            new ToolDefinition("organizer", "organizer_title", "organizer_tool_subtitle",
                    "baseline_sort_24", "cat_storage", "tools", false, false));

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

    /** Category keys in fixed hub display order. Consumers resolve each key. */
    public static String[] categoriesInOrderKeys() {
        return new String[]{"cat_web_preview", "cat_text", "cat_storage",
                "cat_network", "cat_device", "cat_media", "cat_math",
                "cat_time", "cat_rand"};
    }

    /** Maps legacy label text to a category key, or null when unknown. */
    public static String categoryKeyForLabel(String category) {
        return switch (category) {
            case "Web Preview Studio" -> "cat_web_preview";
            case "Text & Security" -> "cat_text";
            case "Storage & Apps" -> "cat_storage";
            case "Wi-Fi & Network" -> "cat_network";
            case "Device & Hardware" -> "cat_device";
            case "Media & Sound" -> "cat_media";
            case "Math & Finance" -> "cat_math";
            case "Time & Productivity", "General" -> "cat_time";
            case "Random" -> "cat_rand";
            default -> null;
        };
    }
}
