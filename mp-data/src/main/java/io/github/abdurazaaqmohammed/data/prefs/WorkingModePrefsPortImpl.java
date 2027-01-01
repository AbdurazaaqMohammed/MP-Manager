package io.github.abdurazaaqmohammed.data.prefs;

import android.app.Activity;
import android.content.Context;

import io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort;
import io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort.WorkingMode;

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
    public WorkingMode get(Context context) {
        return toDomain(WorkingModePrefs.get(context));
    }

    @Override
    public void set(Context context, WorkingMode mode) {
        WorkingModePrefs.set(context, toConcrete(mode));
    }

    @Override
    public void refreshMirror(Activity activity) {
        WorkingModePrefs.refreshMirror(activity);
    }

    @Override
    public void setRootMode() {
        rootModeOp.run();
    }

    /** Maps a domain mode to the concrete mode; the constants match 1:1. */
    private static WorkingModePrefs.WorkingMode toConcrete(WorkingMode mode) {
        switch (mode) {
            case NON_ROOT:
                return WorkingModePrefs.WorkingMode.NON_ROOT;
            case ROOT:
                return WorkingModePrefs.WorkingMode.ROOT;
            case SHIZUKU:
                return WorkingModePrefs.WorkingMode.SHIZUKU;
            default:
                throw new IllegalArgumentException("Unknown working mode: " + mode);
        }
    }

    /** Maps a concrete mode to the domain mode; the constants match 1:1. */
    private static WorkingMode toDomain(WorkingModePrefs.WorkingMode value) {
        switch (value) {
            case NON_ROOT:
                return WorkingMode.NON_ROOT;
            case ROOT:
                return WorkingMode.ROOT;
            case SHIZUKU:
                return WorkingMode.SHIZUKU;
            default:
                throw new IllegalArgumentException("Unknown working mode: " + value);
        }
    }
}