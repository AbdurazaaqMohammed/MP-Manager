package io.github.abdurazaaqmohammed.util.misc;

import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.main.PrivilegeChannelPrefsPort;

/**
 * Static binding point for core-side preference ports, mirroring the
 * {@code re.api} holders. The composition root installs the ports at init so
 * util classes can read preferences without importing the app package.
 */
public final class CorePortsHolder {
    private static volatile AppSettingsPrefsPort settings;
    private static volatile PrivilegeChannelPrefsPort privilegeChannel;

    private CorePortsHolder() {}

    /** Binds both ports in one call for the composition root. */
    public static void bind(AppSettingsPrefsPort settingsPort, PrivilegeChannelPrefsPort channelPort) {
        bindSettings(settingsPort);
        bindPrivilegeChannel(channelPort);
    }

    /** Binds the settings port. Call again to replace it. */
    public static void bindSettings(AppSettingsPrefsPort port) { settings = port; }

    /** Binds the privilege-channel port. Call again to replace it. */
    public static void bindPrivilegeChannel(PrivilegeChannelPrefsPort port) { privilegeChannel = port; }

    /** Clears both ports. Only tests should call this. */
    public static void unbind() {
        settings = null;
        privilegeChannel = null;
    }

    /** The bound settings port. Throws when the composition root has not run. */
    public static AppSettingsPrefsPort settings() {
        AppSettingsPrefsPort port = settings;
        if (port == null) throw new IllegalStateException("ServiceLocator.init() not called");
        return port;
    }

    /** The bound privilege-channel port. Throws when the composition root has not run. */
    public static PrivilegeChannelPrefsPort privilegeChannel() {
        PrivilegeChannelPrefsPort port = privilegeChannel;
        if (port == null) throw new IllegalStateException("ServiceLocator.init() not called");
        return port;
    }
}
