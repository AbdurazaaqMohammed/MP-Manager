package io.github.abdu.ui.system;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import androidx.annotation.StringRes;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsTools;
import io.github.abdu.domain.tools.registry.ToolCatalogPort;
import io.github.abdu.ui.system.ToolLauncher;
import io.github.abdu.ui.system.ToolShortcuts;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.plugins.api.PluginRegistry;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdu.plugins.packs.PackCatalog;
import io.github.abdu.plugins.packs.PackDescriptor;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;

/** Launcher-accessible trampoline. Internal tool activities remain unexported. */
public final class ToolShortcutActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String id = getIntent().getStringExtra(ToolShortcuts.EXTRA_TOOL_ID);
        ToolCatalogPort catalog = UiPortsTools.toolCatalog();
        if (catalog.findById(id) != null && !catalog.isAvailable(id)) {
            feedback(R.string.tool_requires_root);
            finish();
            return;
        }
        Intent target = ToolLauncher.intentFor(this, id);
        if ("extract".equals(catalog.canonicalId(id))) {
            // Keep Extract APK's "open in file manager" result callback alive.
            target = new Intent(this, MainActivity.class)
                    .putExtra(ToolLauncher.EXTRA_MAIN_TOOL, "extract")
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        }
        if (target == null && id != null) {
            PackDescriptor pack = PackCatalog.packForTool(PackCatalog.load(this), id);
            if (pack != null) {
                target = new Intent(this, ToolRunnerActivity.class)
                        .putExtra("tool_id", id).putExtra("tool_title", pack.tool(id).title);
            }
        }
        if (target == null && id != null) {
            // Host-registered custom plugin tool: route through the shared runner.
            ToolPlugin custom = PluginRegistry.findCustom(id);
            if (custom != null) {
                target = new Intent(this, ToolRunnerActivity.class)
                        .putExtra("tool_id", id).putExtra("tool_title", custom.title(this));
            }
        }
        try {
            if (target != null) startActivity(target);
        } catch (Exception ignored) {
            // A removed pack or unavailable destination must not crash the launcher.
        } finally {
            finish();
        }
    }

    // This trampoline has no content view or bottom bar, so feedback is
    // unanchored (Toast presentation, which survives the immediate finish).
    private void feedback(@StringRes int messageRes) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, getString(messageRes), null);
    }
}
