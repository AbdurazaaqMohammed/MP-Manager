package io.github.abdurazaaqmohammed.domain.settings.theme;

/** Read and write access to the shortcut badge preference. Implementations live in data. */
public interface ShortcutPrefsPort {
    /** App icon badge toggle on shortcut icons; true when unset. */
    boolean appBadgeEnabled();

    /** Set the app icon badge toggle on shortcut icons. */
    void setAppBadgeEnabled(boolean enabled);
}