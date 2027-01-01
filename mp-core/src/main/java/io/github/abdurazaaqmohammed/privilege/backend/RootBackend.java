/*
 * Privilege layer — root backend.
 *
 * Adapts the legacy RootManager engine to the backend SPI. Behavior is
 * identical to the legacy ROOT path of AccessManager; when M5 retires the
 * legacy classes these delegations become the implementation.
 */
package io.github.abdurazaaqmohammed.privilege.backend;

import android.content.Context;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeChannelPrefsPort.Channel;
import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.privilege.internal.RootSessions;
import io.github.abdurazaaqmohammed.privilege.internal.RootManager;
import io.github.abdurazaaqmohammed.privilege.spi.Capability;
import io.github.abdurazaaqmohammed.privilege.spi.FileOpsCap;
import io.github.abdurazaaqmohammed.privilege.spi.PrivilegeBackend;
import io.github.abdurazaaqmohammed.privilege.spi.ShellCap;

public final class RootBackend implements PrivilegeBackend, ShellCap, FileOpsCap {

    private static final RootBackend INSTANCE = new RootBackend();

    public static RootBackend get() {
        return INSTANCE;
    }

    private RootBackend() {
    }

    @Override
    public String id() {
        return "root";
    }

    @Override
    public String label() {
        return "Root (su)";
    }

    @Override
    public int priorityFor(Class<? extends Capability> capability) {
        // Channel routing priority: ROOT > DHIZUKU > SHIZUKU. The user's
        // explicit choice: root serves every capability it has first.
        return 30;
    }

    @Override
    public boolean isAvailable(Context context) {
        try {
            RootManager rm = RootManager.getInstance(context);
            // Availability queries must not exec su: only probe in Root mode
            // (picked explicitly in Settings), which itself prompts on pick.
            return rm.isRootMode() && rm.isRootAvailable();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean isAuthorized(Context context) {
        try {
            // Channel switch first: an authorized backend the user turned
            // off must never be selected by the registry.
            if (!CorePortsHolder.privilegeChannel().enabled(context, Channel.ROOT)) return false;
            RootManager rm = RootManager.getInstance(context);
            return rm.isRootMode() && rm.isRootAvailable();
        } catch (Exception e) {
            return false;
        }
    }

    /** Cached tri-state only: never execs su. Null while no probe completed definitively. */
    @Override
    public Boolean peekAvailable(Context context) {
        try {
            RootManager rm = RootManager.getInstance(context);
            if (!rm.isRootMode()) return Boolean.FALSE;
            return rm.peekRootAvailable();
        } catch (Exception e) {
            return null;
        }
    }

    /** Cached tri-state only: channel switch first, then the root peek. */
    @Override
    public Boolean peekAuthorized(Context context) {
        try {
            if (!CorePortsHolder.privilegeChannel().enabled(context, Channel.ROOT)) {
                return Boolean.FALSE;
            }
            return peekAvailable(context);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public ShellSession openShell() {
        return RootSessions.shell();
    }

    @Override
    public FileOpsSession openFileOps(Context context) {
        return RootSessions.fileOps(context);
    }
}
