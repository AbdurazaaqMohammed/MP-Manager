package io.github.abdurazaaqmohammed.ui.system;
import io.github.abdurazaaqmohammed.feature.system.ToolsHubActivity;
import io.github.abdurazaaqmohammed.feature.system.ToolRegistry;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.mcp.McpServerActivity;
import io.github.abdurazaaqmohammed.ui.network.http.HttpFileServerActivity;
import io.github.abdurazaaqmohammed.ui.network.lan.LanTransferActivity;
import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;
import io.github.abdurazaaqmohammed.ui.dumper.PartitionDumperDialog;
import io.github.abdurazaaqmohammed.feature.files.BookmarkShortcuts;
import io.github.abdurazaaqmohammed.ui.system.ProcessMonitorActivity;
import io.github.abdurazaaqmohammed.ui.system.SetEditActivity;
import io.github.abdurazaaqmohammed.ui.system.WifiManagerActivity;
import io.github.abdurazaaqmohammed.ui.system.appops.AppOpsActivity;
import io.github.abdurazaaqmohammed.ui.system.linux.CortexShellActivity;
import io.github.abdurazaaqmohammed.ui.system.ocr.ScreenOcrActivity;
import io.github.abdurazaaqmohammed.ui.system.shell.CommandShellActivity;
import io.github.abdurazaaqmohammed.re.api.ReToolActionsHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.misc.EditorTasks;
import io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibraryActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.JavaScriptConsoleActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.LiveReloadActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.ProjectPreviewActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.ResponsiveInspectorActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.WebPreviewStudioActivity;
import io.github.abdurazaaqmohammed.ui.system.LogcatActivity;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;
import io.github.abdurazaaqmohammed.ui.system.FridaConsoleActivity;
import io.github.abdurazaaqmohammed.ui.system.DocumentsBrowserActivity;

/** One launch path for built-in tools, regardless of where the user opens them. */
public final class ToolLauncher {
    public static final String EXTRA_MAIN_TOOL = "mp_main_tool";
    public static final String EXTRA_HUB_TOOL = "mp_hub_tool";

    private ToolLauncher() {}

    // Anchored at the host bottom bar when the host has one (MainActivity);
    // hosts without one fall through to MpFeedback's unanchored path.
    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(Activity activity, @StringRes int messageRes) {
        feedback(activity, activity.getString(messageRes));
    }

    public static boolean open(Activity activity, String toolId) {
        String id = ToolRegistry.canonicalId(toolId);
        if ("tools".equals(id)) {
            activity.startActivity(new Intent(activity, ToolsHubActivity.class));
            return true;
        }
        if (ToolRegistry.findById(activity, id) == null) return false;
        if (!ToolRegistry.isAvailable(activity, id)) {
            feedback(activity, R.string.tool_requires_root);
            return true;
        }
        if (activity instanceof AppCompatActivity host) {
            if ("partition_dumper".equals(id)) {
                PartitionDumperDialog.show(host);
                return true;
            }
            if ("jiagu_dumper".equals(id)) {
                ReToolActionsHolder.actions().showJiaguDumpDialog(host);
                return true;
            }
        }
        if (activity instanceof MainActivity main && main.openBuiltInSidebarTool(id)) return true;
        Intent intent = intentFor(activity, id);
        if (intent != null) {
            if ("extract".equals(id)) {
                activity.startActivityForResult(intent, 11);
            } else {
                activity.startActivity(intent);
            }
        }
        return true;
    }

    /** Explicit, allowlisted destinations; also used by the exported shortcut entry point. */
    public static Intent intentFor(Context context, String toolId) {
        String id = ToolRegistry.canonicalId(toolId);
        Class<?> destination = switch (id) {
            case "screen_ocr" -> ScreenOcrActivity.class;
            case "extract" -> APKExtractorActivity.class;
            case "documents" -> DocumentsBrowserActivity.class;
            case "storagemanager" -> StorageManagerActivity.class;
            case "wifi" -> WifiManagerActivity.class;
            case "mcp_server" -> McpServerActivity.class;
            case "http_server" -> HttpFileServerActivity.class;
            case "lan_transfer" -> LanTransferActivity.class;
            case "logcat" -> LogcatActivity.class;
            case "frida_console" -> FridaConsoleActivity.class;
            case "command_shell" -> CommandShellActivity.class;
            case "cortex_shell" -> CortexShellActivity.class;
            case "app_ops" -> AppOpsActivity.class;
            case "process_monitor" -> ProcessMonitorActivity.class;
            case "set_edit" -> SetEditActivity.class;
            case "web_preview_studio" -> WebPreviewStudioActivity.class;
            case "web_live_reload" -> LiveReloadActivity.class;
            case "web_responsive_inspector" -> ResponsiveInspectorActivity.class;
            case "web_js_console" -> JavaScriptConsoleActivity.class;
            case "web_project_preview" -> ProjectPreviewActivity.class;
            case "file_crypto" -> io.github.abdurazaaqmohammed.ui.files.crypto.FileCryptoActivity.class;
            case "organizer" -> io.github.abdurazaaqmohammed.ui.organizer.OrganizerActivity.class;
            case "tools", "partition_dumper", "jiagu_dumper" -> ToolsHubActivity.class;
            case "recycle_bin", "ftp_server", "network_client", "archive_passwords", "layout",
                    "color_picker" -> MainActivity.class;
            // No standalone DB browser activity exists: open the file browser at
            // /data/data, where tapping a database opens the editor automatically.
            case "sqlite_editor" -> MainActivity.class;
            case "native_re" -> io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReActivity.class;
            case "reader_library" -> io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibraryActivity.class;
            default -> null;
        };
        if (destination == null) return null;
        Intent intent = new Intent(context, destination);
        if (destination == MainActivity.class) {
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            if ("sqlite_editor".equals(id)) {
                intent.setAction(BookmarkShortcuts.ACTION_OPEN)
                        .putExtra(BookmarkShortcuts.EXTRA_PATH, "/data/data")
                        .putExtra(BookmarkShortcuts.EXTRA_DIRECTORY, true)
                        .putExtra("locatePath", "/data/data");
            } else {
                intent.putExtra(EXTRA_MAIN_TOOL, id);
            }
        } else if (destination == ToolsHubActivity.class && !"tools".equals(id)) {
            intent.putExtra(EXTRA_HUB_TOOL, id);
        } else if ((destination == LogcatActivity.class || destination == FridaConsoleActivity.class)
                && (!(context instanceof BaseActivity) || EditorTasks.showEditorTasksInRecents(context))) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        return intent;
    }
}
