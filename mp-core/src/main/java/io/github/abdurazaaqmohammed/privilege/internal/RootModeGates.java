package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeChannelPrefsPort.Channel;
import io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort;
import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession.ShellResult;
import io.github.abdurazaaqmohammed.privilege.internal.PrivilegedInstaller;
import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.privilege.internal.ShellBatchControl;
import io.github.abdurazaaqmohammed.privilege.internal.ShellProcess;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.SharedStorageCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.os.ParcelFileDescriptor;
import androidx.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.LruCache;
import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.tools.shell.RootPathRules;
import io.github.abdurazaaqmohammed.domain.tools.shell.RootShellRules;

/** W-13 pass 2 (R02-R04): working-mode, prefs gates and root probe extracted from RootManager. Collaborator holds back-ref {@code rm}. Bodies byte-identical. */
final class RootModeGates {
    private final RootManager rm;

    RootModeGates(RootManager manager) {
        this.rm = manager;
    }

    public WorkingModePrefsPort.WorkingMode getWorkingMode() {
        return CorePortsHolder.workingMode().get(rm.context);
    }

    public void setWorkingMode(WorkingModePrefsPort.WorkingMode mode) {
        CorePortsHolder.workingMode().set(rm.context, mode);
        if (mode != WorkingModePrefsPort.WorkingMode.ROOT) {
            NativeRootManager.resetServe();
            rm.rootAvailable = null;
        }
        PrivilegeManager.invalidateRouting();
        notifyDocumentRootsChanged();
    }

    public boolean autoEnableRootIfAvailable() {
        try {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(rm.context);
            if (!prefs.getBoolean("startup_request_root", false)) return false;
            boolean modeTouched = prefs.contains("working_mode");
            boolean opsTouched = prefs.contains("root_file_ops");
            if (modeTouched && opsTouched) return false;
            if (!isRootAvailable()) return false;
            boolean changed = false;
            if (!modeTouched) {
                setWorkingMode(WorkingModePrefsPort.WorkingMode.ROOT);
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

    public boolean isRootMode() {
        // Channel switches are authoritative; the derived mode is a legacy mirror.
        return CorePortsHolder.privilegeChannel().enabled(rm.context, Channel.ROOT);
    }

    /** True when configured for root and root access has been verified on this device. */
    public boolean isRootUsable() {
        return isRootMode() && isRootAvailable();
    }

    public boolean isShizukuMode() {
        return CorePortsHolder.privilegeChannel().enabled(rm.context, Channel.SHIZUKU);
    }

    public String suBinary() {
        try {
            String custom = PreferenceManager.getDefaultSharedPreferences(rm.context)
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
    public boolean isRootAvailable() {
        return Boolean.TRUE.equals(probeRootAvailable());
    }

    /**
     * Blocking tri-state probe for IO-thread callers (Settings probes):
     * {@code TRUE}/{@code FALSE} only for a definitive result from a
     * completed probe, {@code null} when the probe failed transiently
     * (exception, 5s timeout, interrupt). Only definitive results are
     * cached; a transient failure leaves the cache unknown so the next
     * probe retries instead of replaying a poisoned {@code false}.
     */
    public Boolean probeRootAvailable() {
        Boolean cached = rm.rootAvailable;
        if (cached != null) return cached;
        Boolean probed;
        synchronized (rm.rootProbeLock) {
            cached = rm.rootAvailable;
            if (cached != null) return cached;
            probed = checkRoot();
            if (probed == null) return null;
            rm.rootAvailable = probed;
        }
        notifyDocumentRootsChanged();
        return probed;
    }

    /**
     * Last definitive root status, or null if no probe has completed
     * definitively yet. Never executes su.
     */
    public Boolean peekRootAvailable() {
        return rm.rootAvailable;
    }

    /** Availability already confirmed by the app; never starts su. */
    public boolean isRootAvailableCached() {
        return Boolean.TRUE.equals(rm.rootAvailable);
    }

    private void notifyDocumentRootsChanged() {
        rm.context.getContentResolver().notifyChange(
                android.provider.DocumentsContract.buildRootsUri(
                        rm.context.getPackageName() + ".documents"), null);
    }

    public void refreshRootCache() {
        rm.rootAvailable = null;
        rm.queryShell.reset();
        NativeRootManager.resetServe();
        PrivilegeManager.invalidateRouting();
        notifyDocumentRootsChanged();
    }

    public boolean isSilentInstallEnabled() {
        return PreferenceManager.getDefaultSharedPreferences(rm.context)
                .getBoolean("silent_install", false) && isRootMode();
    }

    public boolean isRootFileOpsEnabled() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(rm.context);
        // Unset means on (matching AccessManager): picking Root mode in
        // Settings enables root file ops by default; an explicit user "off"
        // is respected. Users who never pick Root stay gated by isRootMode().
        boolean enabled = prefs.getBoolean("root_file_ops", !prefs.contains("root_file_ops"));
        return enabled && isRootMode();
    }

    public boolean isRootExtractorEnabled() {
        return PreferenceManager.getDefaultSharedPreferences(rm.context)
                .getBoolean("root_extractor", false) && isRootMode();
    }

    /**
     * One su probe. Definitive {@code TRUE}/{@code FALSE} only when the
     * probe completed (process exited and its output was read); {@code null}
     * on throw, 5s timeout or interrupt so callers never cache a transient
     * failure as "no root".
     */
    private Boolean checkRoot() {
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{rm.suBinary(), "-c", "id"});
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
