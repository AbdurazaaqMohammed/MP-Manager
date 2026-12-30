package io.github.abdurazaaqmohammed.ui.system;

import io.github.abdurazaaqmohammed.app.ServiceLocator;

/**
 * Shared preference toggle for preserving symlinks during image inspection and packing.
 */
public final class ImageInspectorPrefs {

    public static final String PREF_PRESERVE_SYMLINKS = "img_preserve_symlinks";

    private ImageInspectorPrefs() {
    }

    public static boolean isPreserveSymlinks() {
        try {
            return ServiceLocator.get().appSettingsPrefs()
                    .getBoolean(PREF_PRESERVE_SYMLINKS, true);
        } catch (Exception ignored) {
            return true;
        }
    }

    public static void setPreserveSymlinks(boolean preserve) {
        try {
            ServiceLocator.get().appSettingsPrefs()
                    .putBoolean(PREF_PRESERVE_SYMLINKS, preserve);
        } catch (Exception ignored) {
        }
    }
}
