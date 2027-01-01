package io.github.abdurazaaqmohammed.mcp;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.mcp.api.McpFeedbackPort;
import io.github.abdurazaaqmohammed.mcp.api.McpNotificationPort;

/**
 * Foreground service hosting the MCP HTTP server (mirrors the FTP server
 * service): survives backgrounding, shows the connect URL, and offers a stop
 * action. Holds the server + tool registry statically so the settings activity
 * can observe status.
 */
public class McpServerService extends Service {

    public static final String EXTRA_RESTART = "restart";

    private static final int NOTIFICATION_ID = 2;

    private McpFeedbackPort feedback;
    private McpNotificationPort<Service> notifications;

    private static volatile McpHttpServer server;
    private static volatile McpToolContext toolContext;
    private static volatile McpProtocol protocol;

    @Override
    public void onCreate() {
        super.onCreate();
        feedback = new io.github.abdurazaaqmohammed.ui.mcp.McpFeedbackPortAdapter(this);
        notifications = new io.github.abdurazaaqmohammed.ui.mcp.McpNotificationPortAdapter(this);
    }

    public static boolean isRunning() {
        McpHttpServer s = server;
        return s != null && s.isRunning();
    }

    public static long getRequestCount() {
        McpHttpServer s = server;
        return s == null ? 0 : s.getRequestCount();
    }

    public static String currentUrl(Context context) {
        int port = io.github.abdurazaaqmohammed.app.UiPortsPrefs.mcpPrefs().getPort(context);
        String ip = McpHttpServer.lanAddress();
        return (ip == null ? "127.0.0.1" : ip) + ":" + port + "/mcp";
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Must be the very first thing: Android kills the service with
        // ForegroundServiceDidNotStartInTimeException if startForeground() is
        // not called promptly after startForegroundService().
        notifications.createChannel();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                notifications.startForeground(this, NOTIFICATION_ID,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                notifications.startForeground(this, NOTIFICATION_ID);
            }
        } catch (Exception e) {
            // Fall back to the pre-Q signature if the type check rejects it.
            notifications.startForeground(this, NOTIFICATION_ID);
        }
        if (intent != null && intent.getBooleanExtra(EXTRA_RESTART, false)) {
            stopServer();
        }
        if (!isRunning()) {
            startServer();
        }
        notifications.update(this, NOTIFICATION_ID);
        return START_STICKY;
    }

    private synchronized void startServer() {
        if (isRunning()) return;
        // Fully release the previous socket if a restart was requested; otherwise
        // the new bind would fail with "address in use" and immediately bounce.
        McpHttpServer previous = server;
        server = null;
        if (previous != null) previous.stop();
        File home = io.github.abdurazaaqmohammed.app.UiPortsPrefs.mcpPrefs().getHome(this);
        if (!home.isDirectory() && !home.mkdirs() && !home.isDirectory()) {
            feedback.showError(getString(R.string.mcp_home_create_failed, home.getPath()));
        }
        McpPathPolicy policy = new McpPathPolicy(home, io.github.abdurazaaqmohammed.app.UiPortsPrefs.mcpPrefs().getRulesJson(this));
        toolContext = new McpToolContext(this, policy);
        String version;
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                version = String.valueOf(info.getLongVersionCode());
            } else version = info.versionCode+"";
        } catch (PackageManager.NameNotFoundException e) {
            version = "?";
        }
        protocol = new McpProtocol(new McpToolRegistry(toolContext), version, home.getPath());
        String token = io.github.abdurazaaqmohammed.app.UiPortsPrefs.mcpPrefs().authEnabled(this) ? io.github.abdurazaaqmohammed.app.UiPortsPrefs.mcpPrefs().getToken(this) : null;
        McpHttpServer httpServer = new McpHttpServer(io.github.abdurazaaqmohammed.app.UiPortsPrefs.mcpPrefs().getPort(this), token, protocol);
        try {
            httpServer.start();
        } catch (Exception e) {
            feedback.showError(getString(R.string.mcp_start_failed, String.valueOf(e.getMessage())));
            stopSelf();
            return;
        }
        server = httpServer;
    }

    private synchronized void stopServer() {
        McpHttpServer s = server;
        server = null;
        if (s != null) s.stop();
        McpToolContext tc = toolContext;
        toolContext = null;
        if (tc != null) tc.apkSessions.closeAll();
    }

    @Override
    public void onDestroy() {
        stopServer();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
