package io.github.abdurazaaqmohammed.data.network.common;

import android.content.Context;
import android.net.wifi.WifiManager;

import java.io.File;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

/** Shared address and default-folder helpers for network adapters. */
public final class NetworkHostSupport {

    public NetworkHostSupport() {
    }

    /** Site-local IPv4 on an up non-loopback interface, Wi-Fi IPv4 fallback, then 127.0.0.1. */
    @SuppressWarnings("deprecation")
    public String localIpv4Address(Context context) {
        Context app = appContext(context);
        try {
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp() || network.isLoopback()) continue;
                for (InetAddress candidate : Collections.list(network.getInetAddresses())) {
                    if (candidate instanceof Inet4Address && candidate.isSiteLocalAddress()
                            && !candidate.isLoopbackAddress()) {
                        return candidate.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (app != null) {
            WifiManager wifi = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            if (wifi != null) {
                int ip = wifi.getConnectionInfo().getIpAddress();
                if (ip != 0) {
                    return (ip & 0xff) + "." + ((ip >> 8) & 0xff) + "."
                            + ((ip >> 16) & 0xff) + "." + ((ip >> 24) & 0xff);
                }
            }
        }
        return "127.0.0.1";
    }

    /** External app-specific files directory when available, otherwise internal files directory. */
    public String sharedRootPath(Context context) {
        Context app = appContext(context);
        File external = app.getExternalFilesDir(null);
        File root = external != null ? external : app.getFilesDir();
        return root.getAbsolutePath();
    }

    /** App-private subfolder under the shared root; creates it when missing. */
    public String defaultSubfolderPath(Context context, String folderName) {
        Context app = appContext(context);
        File external = app.getExternalFilesDir(null);
        File root = external == null
                ? new File(app.getFilesDir(), folderName)
                : new File(external, folderName);
        if (!root.isDirectory()) root.mkdirs();
        return root.getAbsolutePath();
    }

    public static Context appContext(Context context) {
        if (context == null) throw new IllegalArgumentException("context is required");
        Context app = context.getApplicationContext();
        return app != null ? app : context;
    }
}
