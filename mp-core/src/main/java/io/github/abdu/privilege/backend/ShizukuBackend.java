/*
 * Privilege layer — Shizuku backend.
 *
 * Adapts the legacy Shizuku engine (ShizukuShell / ShizukuManager) to the
 * backend SPI. Behavior is identical to the legacy SHIZUKU path of
 * AccessManager.
 */
package io.github.abdu.privilege.backend;

import android.content.Context;

import io.github.abdu.privilege.api.PrivilegeChannelPrefsPort.Channel;
import io.github.abdu.util.misc.CorePortsHolder;
import io.github.abdu.privilege.api.FileOpsSession;
import io.github.abdu.privilege.api.ShellSession;
import io.github.abdu.privilege.internal.LegacyShellSession;
import io.github.abdu.privilege.internal.ShizukuManager;
import io.github.abdu.privilege.internal.ShizukuSessions;
import io.github.abdu.privilege.spi.Capability;
import io.github.abdu.privilege.spi.FileOpsCap;
import io.github.abdu.privilege.spi.PrivilegeBackend;
import io.github.abdu.privilege.spi.ShellCap;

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
            // Through ShizukuManager so the blocking probe populates the
            // same tri-state cache the peeks (and Settings) read.
            return ShizukuManager.isRunning();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean isAuthorized(Context context) {
        try {
            // Channel switch first: an authorized backend the user turned
            // off must never be selected by the registry.
            if (!CorePortsHolder.privilegeChannel().enabled(context, Channel.SHIZUKU)) return false;
            return ShizukuManager.hasPermission();
        } catch (Exception e) {
            return false;
        }
    }

    /** Cached tri-state only: never pings the binder. */
    @Override
    public Boolean peekAvailable(Context context) {
        return ShizukuManager.peekRunningCached();
    }

    /**
     * Cached tri-state only: {@code TRUE} only when running and granted
     * are both definitively cached true; {@code FALSE} when the channel
     * is off or either peek is definitively false; otherwise unknown.
     */
    @Override
    public Boolean peekAuthorized(Context context) {
        try {
            if (!CorePortsHolder.privilegeChannel().enabled(context, Channel.SHIZUKU)) {
                return Boolean.FALSE;
            }
            Boolean running = ShizukuManager.peekRunningCached();
            Boolean granted = ShizukuManager.peekPermissionCached();
            if (Boolean.TRUE.equals(running) && Boolean.TRUE.equals(granted)) return Boolean.TRUE;
            if (Boolean.FALSE.equals(running) || Boolean.FALSE.equals(granted)) return Boolean.FALSE;
            return null;
        } catch (Exception e) {
            return null;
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
