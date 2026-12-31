package io.github.abdurazaaqmohammed.data.prefs;

import io.github.abdurazaaqmohammed.domain.settings.main.WorkingModePrefsPort;

/**
 * Delegates the working-mode port. The composition root binds the root-mode
 * op, which keeps the exact migrated call
 * {@code PrivilegeManager.Root.setWorkingMode}. A raw {@code WorkingModePrefs.set}
 * write would skip the routing invalidation that the original call performed.
 */
public final class WorkingModePrefsPortImpl implements WorkingModePrefsPort {

    private final Runnable rootModeOp;

    public WorkingModePrefsPortImpl(Runnable rootModeOp) {
        this.rootModeOp = rootModeOp;
    }

    @Override
    public void setRootMode() {
        rootModeOp.run();
    }
}