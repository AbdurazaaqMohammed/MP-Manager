package io.github.abdurazaaqmohammed.mcp;

import android.content.Context;
import android.content.Intent;

import androidx.core.content.ContextCompat;

/** Starts the MCP foreground service when the user enabled auto-start. */
public final class McpAutoStart {

    private McpAutoStart() {
    }

    /** Call from a foreground activity entry point. Never throws. */
    public static void startIfEnabled(Context context) {
        if (context == null) return;
        try {
            if (!io.github.abdurazaaqmohammed.app.UiPortsPrefs.mcpPrefs().isAutoStartEnabled(context)) return;
            if (McpServerService.isRunning()) return;
            Context app = context.getApplicationContext();
            ContextCompat.startForegroundService(app, new Intent(app, McpServerService.class));
        } catch (RuntimeException ignored) {
        }
    }
}
