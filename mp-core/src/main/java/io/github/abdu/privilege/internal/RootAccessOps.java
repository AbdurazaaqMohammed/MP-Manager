package io.github.abdu.privilege.internal;

import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;

import io.github.abdu.privilege.api.PrivilegeChannelPrefsPort;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.privilege.api.WorkingModePrefsPort;
import io.github.abdu.util.misc.CorePortsHolder;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

// RootManager working mode and root availability probing. Bodies move verbatim from RootManager.
public final class RootAccessOps {

    private RootAccessOps() {
    }

    public static WorkingModePrefsPort.WorkingMode getWorkingMode(RootManager host) {
        return CorePortsHolder.workingMode().get(host.context);
    }

    public static void setWorkingMode(RootManager host, WorkingModePrefsPort.WorkingMode mode) {
        CorePortsHolder.workingMode().set(host.context, mode);
        if (mode != WorkingModePrefsPort.WorkingMode.ROOT) {
            NativeRootManager.resetServe();
            host.rootAvailable = null;
        }
        PrivilegeManager.invalidateRouting();
        notifyDocumentRootsChanged(host);
    }

    public static boolean autoEnableRootIfAvailable(RootManager host) {
        try {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(host.context);
            if (!prefs.getBoolean("startup_request_root", false)) return false;
            boolean modeTouched = prefs.contains("working_mode");
            boolean opsTouched = prefs.contains("root_file_ops");
            if (modeTouched && opsTouched) return false;
            if (!isRootAvailable(host)) return false;
            boolean changed = false;
            if (!modeTouched) {
                setWorkingMode(host, WorkingModePrefsPort.WorkingMode.ROOT);
                changed = true;
            }
            if (!opsTouched) {
                prefs.edit().putBoolean("root_file_ops", true).apply();
                changed = true;
            }
            return changed;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isRootMode(RootManager host) {
        // Channel switches are authoritative; the derived working mode is
        // only a legacy mirror.
        return CorePortsHolder.privilegeChannel().enabled(host.context, PrivilegeChannelPrefsPort.Channel.ROOT);
    }

    /** True when configured for root and root access has been verified on this device. */
    public static boolean isRootUsable(RootManager host) {
        return isRootMode(host) && isRootAvailable(host);
    }

    public static boolean isShizukuMode(RootManager host) {
        return CorePortsHolder.privilegeChannel().enabled(host.context, PrivilegeChannelPrefsPort.Channel.SHIZUKU);
    }

    public static String suBinary(RootManager host) {
        try {
            String custom = PreferenceManager.getDefaultSharedPreferences(host.context)
                    .getString("su_command", "");
            if (custom != null) {
                custom = custom.trim();
                if (!custom.isEmpty() && custom.matches("^[A-Za-z0-9_./-]+$")) return custom;
            }
        } catch (Exception ignored) {
        }
        return "su";
    }

    /**
     * Blocking boolean probe kept for existing callers: {@code false} on a
     * transient failure (throw / timeout / interrupt) for this call only.
     * A transient failure never poisons the cache — see
     * {@link #probeRootAvailable()}.
     */
    public static boolean isRootAvailable(RootManager host) {
        return Boolean.TRUE.equals(probeRootAvailable(host));
    }

    /**
     * Blocking tri-state probe for IO-thread callers (Settings probes):
     * {@code TRUE}/{@code FALSE} only for a definitive result from a
     * completed probe, {@code null} when the probe failed transiently
     * (exception, 5s timeout, interrupt). Only definitive results are
     * cached; a transient failure leaves the cache unknown so the next
     * probe retries instead of replaying a poisoned {@code false}.
     */
    public static Boolean probeRootAvailable(RootManager host) {
        Boolean cached = host.rootAvailable;
        if (cached != null) return cached;
        Boolean probed;
        synchronized (host.rootProbeLock) {
            cached = host.rootAvailable;
            if (cached != null) return cached;
            probed = checkRoot(host);
            if (probed == null) return null;
            host.rootAvailable = probed;
        }
        notifyDocumentRootsChanged(host);
        return probed;
    }

    /**
     * Last definitive root status, or null if no probe has completed
     * definitively yet. Never executes su.
     */
    public static Boolean peekRootAvailable(RootManager host) {
        return host.rootAvailable;
    }

    /** Availability already confirmed by the app; never starts su. */
    public static boolean isRootAvailableCached(RootManager host) {
        return Boolean.TRUE.equals(host.rootAvailable);
    }

    static void notifyDocumentRootsChanged(RootManager host) {
        host.context.getContentResolver().notifyChange(
                android.provider.DocumentsContract.buildRootsUri(
                        host.context.getPackageName() + ".documents"), null);
    }

    public static void refreshRootCache(RootManager host) {
        host.rootAvailable = null;
        host.queryShell.reset();
        NativeRootManager.resetServe();
        PrivilegeManager.invalidateRouting();
        notifyDocumentRootsChanged(host);
    }

    public static boolean isSilentInstallEnabled(RootManager host) {
        return PreferenceManager.getDefaultSharedPreferences(host.context)
                .getBoolean("silent_install", false) && isRootMode(host);
    }

    public static boolean isRootFileOpsEnabled(RootManager host) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(host.context);
        // Unset means on (matching AccessManager): picking Root mode in
        // Settings enables root file ops by default; an explicit user "off"
        // is respected. Users who never pick Root stay gated by isRootMode().
        boolean enabled = prefs.getBoolean("root_file_ops", !prefs.contains("root_file_ops"));
        return enabled && isRootMode(host);
    }

    public static boolean isRootExtractorEnabled(RootManager host) {
        return PreferenceManager.getDefaultSharedPreferences(host.context)
                .getBoolean("root_extractor", false) && isRootMode(host);
    }

    /**
     * One su probe. Definitive {@code TRUE}/{@code FALSE} only when the
     * probe completed (process exited and its output was read); {@code null}
     * on throw, 5s timeout or interrupt so callers never cache a transient
     * failure as "no root".
     */
    static Boolean checkRoot(RootManager host) {
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{suBinary(host), "-c", "id"});
            // Process.waitFor(timeout, unit) is unavailable below Android 8.
            // Wait before reading stdout so a pending su prompt cannot block
            // the sidebar indefinitely either. The id response is very small.
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (true) {
                try {
                    if (process.exitValue() != 0) return Boolean.FALSE;
                    break;
                } catch (IllegalThreadStateException running) {
                    if (System.nanoTime() >= deadline) return null;
                    Thread.sleep(25);
                }
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line = reader.readLine();
                return line != null && line.contains("uid=0") ? Boolean.TRUE : Boolean.FALSE;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        } finally {
            if (process != null) process.destroy();
        }
    }
}
