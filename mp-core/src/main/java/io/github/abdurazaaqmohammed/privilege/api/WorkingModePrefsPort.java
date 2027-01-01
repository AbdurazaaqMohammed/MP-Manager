package io.github.abdurazaaqmohammed.privilege.api;

import android.app.Activity;
import android.content.Context;

/**
 * Domain port for the user's working-mode preference.
 *
 * <p>The port hides the storage class and the platform Context. Callers get
 * the port from {@code ServiceLocator.workingModePrefs()}.</p>
 */
public interface WorkingModePrefsPort {

    /** One working mode. The keys keep the storage-class literal values. */
    enum WorkingMode {
        NON_ROOT("non_root", "Non-root"),
        ROOT("root", "Root"),
        SHIZUKU("shizuku", "Shizuku");

        public final String key;
        public final String label;

        WorkingMode(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }

    /** The user's current working mode. */
    WorkingMode get(Context context);

    /** Writes the working mode. */
    void set(Context context, WorkingMode mode);

    /** Re-derives the legacy working-mode mirror. */
    void refreshMirror(Activity activity);

    /**
     * Sets the working mode to ROOT.
     *
     * <p>This keeps the exact call of the migrated call site:
     * {@code PrivilegeManager.Root.setWorkingMode} with the ROOT mode. That
     * call also invalidates the privilege routing, and this port keeps it.</p>
     */
    void setRootMode();
}