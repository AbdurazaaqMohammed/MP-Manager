package io.github.abdurazaaqmohammed.privilege.api;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.provider.DocumentsContract;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.data.prefs.PrivilegeChannelPrefs;
import io.github.abdurazaaqmohammed.data.prefs.WorkingModePrefs;
import io.github.abdurazaaqmohammed.privilege.adb.AdbLink;
import io.github.abdurazaaqmohammed.privilege.adb.AdbShellProcess;
import io.github.abdurazaaqmohammed.privilege.adb.LibAdbClient;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuListingCache;
import io.github.abdurazaaqmohammed.privilege.internal.WirelessDebugging;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * The built-in ADB connection (Wireless debugging, Android 11+). It needs no
 * other app. While connected, the shell file engine runs through it.
 */
public final class AdbAccess {

    private static volatile AdbLink link;
    private static Application application;
    private static SharedPreferences state;
    private static volatile String readError;

    private AdbAccess() {
    }

    public static boolean supported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
    }

    /** Call once from the application. Does nothing below Android 11. */
    public static synchronized void init(Application app) {
        if (link != null || !supported()) return;
        SharedPreferences prefs = app.getSharedPreferences("adb_access", Context.MODE_PRIVATE);
        AdbLink created = new AdbLink(new LibAdbClient(app), new AdbLink.Store() {
            @Override
            public boolean paired() {
                return prefs.getBoolean("paired", false);
            }

            @Override
            public boolean wanted() {
                return prefs.getBoolean("wanted", false);
            }

            @Override
            public void save(boolean paired, boolean wanted) {
                prefs.edit().putBoolean("paired", paired).putBoolean("wanted", wanted).apply();
            }
        }, true);
        created.addListener(state -> {
            if (state == AdbLink.State.CONNECTING) return;
            ShizukuListingCache.clearAll();
            PrivilegeManager.invalidateRouting();
            app.getContentResolver().notifyChange(DocumentsContract.buildRootsUri(
                    app.getPackageName() + ".documents"), null);
        });
        link = created;
        application = app;
        state = prefs;
        app.registerActivityLifecycleCallbacks(new Foreground());
        ConnectivityManager network = app.getSystemService(ConnectivityManager.class);
        if (network != null) {
            network.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network available) {
                    reconnectAsync();
                }
            });
        }
    }

    public static boolean connected() {
        AdbLink current = link;
        return current != null && current.connected();
    }

    public static AdbLink.State state() {
        AdbLink current = link;
        return current == null ? AdbLink.State.UNSUPPORTED : current.state();
    }

    public static AdbLink.Failure failure() {
        AdbLink current = link;
        return current == null ? AdbLink.Failure.NONE : current.failure();
    }

    public static void addListener(AdbLink.Listener listener) {
        if (link != null) link.addListener(listener);
    }

    public static void removeListener(AdbLink.Listener listener) {
        if (link != null) link.removeListener(listener);
    }

    /** Blocking. {@code port} 0 means: find the pairing port through discovery. */
    public static boolean pair(int port, String code) {
        boolean paired = link != null && link.pair(port, code);
        if (paired) useAsShellEngine(application);
        return paired;
    }

    /** A pairing is the user's choice of this engine, so switch its features on. */
    private static void useAsShellEngine(Context context) {
        PrivilegeChannelPrefs.setEnabled(context, PrivilegeChannelPrefs.Channel.SHIZUKU, true);
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean("shizuku_file_ops", true).apply();
        WorkingModePrefs.refreshMirror(context);
        PrivilegeManager.invalidateRouting();
    }

    /** Blocking. */
    public static boolean retry() {
        if (link != null && keepsWirelessOn()) WirelessDebugging.turnOn(application);
        readError = null;
        return link != null && (link.connected() ? link.reset() : link.retry());
    }

    public static void disconnect() {
        if (link != null) link.disconnect();
    }

    public static void forget() {
        if (state != null) state.edit().remove("keep_wireless").apply();
        if (link != null) link.forget();
    }

    public static void reconnectAsync() {
        AdbLink current = link;
        if (current == null) return;
        AppExecutors.io().execute(() -> {
            if (keepsWirelessOn() && state.getBoolean("paired", false)
                    && state.getBoolean("wanted", false)) {
                WirelessDebugging.turnOn(application);
            }
            current.reconnectIfWanted();
        });
    }

    /** Why the last folder read failed while connected, or null. */
    public static String readError() {
        return connected() ? readError : null;
    }

    public static void setReadError(String error) {
        readError = error;
    }

    /** Blocking. Replaces a connection that stopped answering. */
    public static boolean reset() {
        return link != null && link.reset();
    }

    /** True while MP Manager turns Wireless debugging back on by itself. */
    public static boolean keepsWirelessOn() {
        return state != null && state.getBoolean("keep_wireless", false);
    }

    /**
     * Blocking. Turning this on grants the app {@code WRITE_SECURE_SETTINGS}
     * through the current connection. Returns false if the system refuses.
     */
    public static boolean setKeepWirelessOn(boolean keep) {
        if (application == null) return false;
        if (keep && !WirelessDebugging.allowed(application)) {
            try {
                AdbShellProcess grant = start("pm grant " + application.getPackageName()
                        + " android.permission.WRITE_SECURE_SETTINGS");
                grant.waitForTimeout(20, TimeUnit.SECONDS);
                grant.destroy();
            } catch (IOException e) {
                return false;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
            if (!WirelessDebugging.allowed(application)) return false;
        }
        state.edit().putBoolean("keep_wireless", keep).apply();
        return true;
    }

    /** Starts {@code command} in the ADB shell (uid 2000, not root). */
    public static AdbShellProcess start(String command) throws IOException {
        AdbLink current = link;
        if (current == null) throw new IOException("ADB is not available");
        // Reconnection needs discovery callbacks on the main thread, so never wait there.
        if (!current.connected() && Looper.myLooper() == Looper.getMainLooper()) {
            throw new IOException("ADB is not connected");
        }
        return new AdbShellProcess(current.open(AdbShellProcess.SERVICE + command),
                current::checkAlive);
    }

    private static final class Foreground implements Application.ActivityLifecycleCallbacks {
        private int started;

        @Override
        public void onActivityStarted(Activity activity) {
            if (started++ == 0) reconnectAsync();
        }

        @Override
        public void onActivityStopped(Activity activity) {
            if (started > 0) started--;
        }

        @Override
        public void onActivityCreated(Activity activity, Bundle state) {
        }

        @Override
        public void onActivityResumed(Activity activity) {
        }

        @Override
        public void onActivityPaused(Activity activity) {
        }

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle state) {
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
        }
    }
}
