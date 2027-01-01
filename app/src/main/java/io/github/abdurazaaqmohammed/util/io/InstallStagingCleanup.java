package io.github.abdurazaaqmohammed.util.io;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.files.InstallStagingRules;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/**
 * Removes leftover install staging.
 * Covers the Shizuku staging directories in the app caches (dropped when a
 * copy or the process died mid-install) and the APK copies pushed to
 * /data/local/tmp by the root and Shizuku transports (dropped when the
 * privilege channel died before the cleanup command ran).
 * Call on app start and from the settings clear-cache tool.
 */
public final class InstallStagingCleanup {

    /** Age after which an app-cache staging directory counts as abandoned. */
    public static final long STALE_STAGE_MS = 60L * 60L * 1000L;

    private InstallStagingCleanup() {
    }

    /** Deletes stale {@code shizuku_install_*} directories in both cache dirs. */
    public static void sweepAppStaging(Context context) {
        sweepAppStaging(context, STALE_STAGE_MS);
    }

    /** Deletes {@code shizuku_install_*} directories older than maxAgeMs. */
    public static void sweepAppStaging(Context context, long maxAgeMs) {
        if (context == null) return;
        long now = System.currentTimeMillis();
        sweepDir(context.getCacheDir(), now, maxAgeMs);
        sweepDir(context.getExternalCacheDir(), now, maxAgeMs);
    }

    private static void sweepDir(File dir, long now, long maxAgeMs) {
        File[] kids = dir == null ? null : dir.listFiles();
        if (kids == null) return;
        for (File kid : kids) {
            try {
                if (!InstallStagingRules.isStaleShizukuStageDir(kid, now, maxAgeMs)) continue;
                FileUtils.deleteTree(kid, null);
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Deletes this app's leftover install copies from /data/local/tmp.
     * Lists the directory through the privilege shell, filters the names with
     * {@link InstallStagingRules#isInstallTmpApkName}, and removes only those.
     * Best effort: silently skips when no privilege channel is granted.
     */
    public static void sweepShellTmp(Context context) {
        try {
            if (context == null) return;
            ShellSession shell = PrivilegeManager.shell();
            if (shell == null || !shell.isGranted() || !shell.isAvailable()) return;
            ShellSession.Result listing = shell.exec("ls -1 /data/local/tmp", 10);
            if (listing.stdout == null || listing.stdout.isEmpty()) return;
            List<String> victims = new ArrayList<>();
            for (String line : listing.stdout.split("\n")) {
                String name = line.trim();
                if (InstallStagingRules.isInstallTmpApkName(name)) victims.add(name);
            }
            if (victims.isEmpty()) return;
            StringBuilder rm = new StringBuilder();
            for (String name : victims) {
                rm.append("rm -f ")
                        .append(ShellQuote.escapeShellArg("/data/local/tmp/" + name))
                        .append(" ; ");
            }
            shell.exec(rm.toString(), 15);
        } catch (Exception ignored) {
        }
    }
}
