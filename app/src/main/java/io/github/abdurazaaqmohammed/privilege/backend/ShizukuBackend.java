/*
 * Privilege layer — Shizuku backend.
 *
 * Adapts the legacy Shizuku engine (ShizukuShell / ShizukuManager) to the
 * backend SPI. Behavior is identical to the legacy SHIZUKU path of
 * AccessManager.
 */
package io.github.abdurazaaqmohammed.privilege.backend;

import android.content.Context;

import io.github.abdurazaaqmohammed.data.prefs.PrivilegeChannelPrefs;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.privilege.internal.LegacyShellSession;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuSessions;
import io.github.abdurazaaqmohammed.privilege.spi.Capability;
import io.github.abdurazaaqmohammed.privilege.spi.FileOpsCap;
import io.github.abdurazaaqmohammed.privilege.spi.PrivilegeBackend;
import io.github.abdurazaaqmohammed.privilege.spi.ShellCap;

public final class ShizukuBackend implements PrivilegeBackend, ShellCap, FileOpsCap {

    private static final ShizukuBackend INSTANCE = new ShizukuBackend();

    public static ShizukuBackend get() {
        return INSTANCE;
    }

    private ShizukuBackend() {
    }

    @Override
    public String id() {
        return "shizuku";
    }

    @Override
    public String label() {
        return "Shizuku";
    }

    @Override
    public int priorityFor(Class<? extends Capability> capability) {
        // Channel routing priority: ROOT (30) > DHIZUKU (20) > SHIZUKU (10).
        return 10;
    }

    @Override
    public boolean isAvailable(Context context) {
        try {
            return LegacyShellSession.INSTANCE.isAvailable();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean isAuthorized(Context context) {
        try {
            // Channel switch first: an authorized backend the user turned
            // off must never be selected by the registry.
            if (!PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.SHIZUKU)) return false;
            return LegacyShellSession.INSTANCE.isGranted();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public ShellSession openShell() {
        return LegacyShellSession.INSTANCE;
    }

    @Override
    public FileOpsSession openFileOps(Context context) {
        return ShizukuSessions.fileOps(context);
    }
}
