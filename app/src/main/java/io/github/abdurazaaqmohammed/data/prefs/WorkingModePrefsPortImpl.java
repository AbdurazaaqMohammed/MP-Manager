package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.settings.main.WorkingModePrefsPort;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

/**
 * Delegates the working-mode port. The migrated call site set ROOT through
 * {@code PrivilegeManager.Root.setWorkingMode}, so this adapter keeps that
 * exact call. A raw {@code WorkingModePrefs.set} write would skip the routing
 * invalidation that the original call performed.
 */
public final class WorkingModePrefsPortImpl implements WorkingModePrefsPort {

    private final Context context;

    public WorkingModePrefsPortImpl(Context context) {
        this.context = context;
    }

    @Override
    public void setRootMode() {
        PrivilegeManager.Root.setWorkingMode(context, WorkingModePrefs.WorkingMode.ROOT);
    }
}