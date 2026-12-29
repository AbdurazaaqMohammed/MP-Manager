package io.github.abdurazaaqmohammed.domain.settings.main;

/**
 * Domain port for the user's working-mode preference.
 *
 * <p>The port hides the storage class and the platform Context. Callers get
 * the port from {@code ServiceLocator.workingModePrefs()}.</p>
 */
public interface WorkingModePrefsPort {

    /**
     * Sets the working mode to ROOT.
     *
     * <p>This keeps the exact call of the migrated call site:
     * {@code PrivilegeManager.Root.setWorkingMode} with the ROOT mode. That
     * call also invalidates the privilege routing, and this port keeps it.</p>
     */
    void setRootMode();
}