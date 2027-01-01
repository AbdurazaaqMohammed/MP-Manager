package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.internal.RootManager;

import io.github.abdurazaaqmohammed.privilege.internal.ShizukuManager;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Handler;
import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.privilege.StartupPrivilegeTexts;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuShell;
import io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort;
import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import rikka.shizuku.Shizuku;

import java.util.function.Supplier;

/**
 * Startup privilege handling (root / Shizuku working mode).
 *
 * <p>Everything here is opt-in: the {@code startup_request_root} /
 * {@code startup_request_shell} toggles default to off, so a fresh install
 * never prompts for privileges and the working mode is left exactly as the
 * user last chose.</p>
 */
public final class StartupPrivileges {

    private StartupPrivileges() {
    }

    /** Startup texts; the composition root binds them via {@link #setTexts}. */
    private static volatile Supplier<StartupPrivilegeTexts> texts =
            () -> { throw new IllegalStateException("StartupPrivilegeTexts not bound"); };

    /** Binds the startup texts at the composition root. */
    public static void setTexts(Supplier<StartupPrivilegeTexts> supplier) { texts = supplier; }

    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(Activity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    /** Warms the Shizuku shell binder when the startup-shell toggle allows it. */
    public static void warmShell(Activity activity) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        if (prefs.getBoolean("startup_request_shell", false)) {
            ShizukuShell.warmUp(activity);
        }
    }

    /**
     * Applies the startup toggles and kicks the root namespace probe.
     *
     * @param refreshSidebar re-renders the sidebar once a mode change took effect
     */
    public static void apply(Activity activity, Handler handler, Runnable refreshSidebar) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        boolean reqRoot = prefs.getBoolean("startup_request_root", false);
        boolean reqShell = prefs.getBoolean("startup_request_shell", false);
        if (!reqRoot && !reqShell) return; // silent start: no privilege prompts
        RootManager rm = RootManager.getInstance(activity);

        boolean gotRoot = false;
        if (reqRoot) {
            if (rm.autoEnableRootIfAvailable()) {
                gotRoot = true;
                handler.post(() -> {
                    try {
                        feedback(activity, texts.get().rootDetectedEnabled());
                        refreshSidebar.run();
                    } catch (Exception ignored) {
                    }
                });
            } else if (rm.isRootMode()) {
                gotRoot = true;
            }
        }

        if (!gotRoot) {
            if (reqShell) {
                if (ShizukuManager.hasPermission() || Shizuku.pingBinder()) {
                    rm.setWorkingMode(WorkingModePrefsPort.WorkingMode.SHIZUKU);
                    handler.post(refreshSidebar);
                }
            } else {
                // Startup root did not take effect: refresh only the legacy
                // working_mode mirror from the (unchanged) channel switches.
                // setWorkingMode(NON_ROOT) here would clear the root and
                // Shizuku channel preferences at every startup — and lose
                // the user's intent just because one startup probe failed.
                CorePortsHolder.workingMode().refreshMirror(activity);
            }
        }
        try {
            rm.kickNsProbe();
        } catch (Exception ignored) {
        }
    }
}
