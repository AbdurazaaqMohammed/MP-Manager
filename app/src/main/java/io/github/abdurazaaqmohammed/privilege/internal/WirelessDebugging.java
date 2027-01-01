package io.github.abdurazaaqmohammed.privilege.internal;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.provider.Settings;

/**
 * Turns the Wireless debugging system switch back on. This needs
 * {@code WRITE_SECURE_SETTINGS}, which the user grants through their own ADB
 * connection with the "keep it on" option.
 */
public final class WirelessDebugging {

    private static final String SETTING = "adb_wifi_enabled";

    private WirelessDebugging() {
    }

    public static boolean allowed(Context context) {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Does nothing without the permission or without Wi-Fi. */
    public static void turnOn(Context context) {
        if (!allowed(context) || !onWifi(context)) return;
        try {
            if (Settings.Global.getInt(context.getContentResolver(), SETTING, 0) != 1) {
                Settings.Global.putInt(context.getContentResolver(), SETTING, 1);
            }
        } catch (SecurityException refused) {
            // Some system versions refuse. The dialog then shows the manual steps.
        }
    }

    private static boolean onWifi(Context context) {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        if (manager == null) return false;
        for (Network network : manager.getAllNetworks()) {
            NetworkCapabilities about = manager.getNetworkCapabilities(network);
            if (about != null && about.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
        }
        return false;
    }
}
