package io.github.abdurazaaqmohammed.util.misc;

import io.github.abdurazaaqmohammed.feature.apk.ApkExternalActionsPort;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeChannelPrefsPort;
import io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort;

/**
 * Static binding point for core-side preference ports, mirroring the
 * {@code re.api} holders. The composition root installs the ports at init so
 * util classes can read preferences without importing the app package.
 */
public final class CorePortsHolder {
    private static volatile AppSettingsPrefsPort settings;
    private static volatile PrivilegeChannelPrefsPort privilegeChannel;
    private static volatile WorkingModePrefsPort workingMode;
    private static volatile ApkExternalActionsPort apkExternalActions;
    private static volatile int versionCode;
    private static volatile String applicationId;
    private static volatile boolean debugLogging;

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

    /** Binds the working-mode port. Call again to replace it. */
    public static void bindWorkingMode(WorkingModePrefsPort port) { workingMode = port; }

    /** Binds the apk external-actions port. Call again to replace it. */
    public static void bindApkExternalActions(ApkExternalActionsPort port) { apkExternalActions = port; }

    /** Binds app build constants. The composition root calls this once. */
    public static void bindConfig(int appVersionCode, String appPackage, boolean debug) {
        versionCode = appVersionCode;
        applicationId = appPackage;
        debugLogging = debug;
    }

    /** Clears all bound ports and config. Only tests should call this. */
    public static void unbind() {
        settings = null;
        privilegeChannel = null;
        workingMode = null;
        apkExternalActions = null;
        versionCode = 0;
        applicationId = null;
        debugLogging = false;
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

    /** The bound working-mode port. Throws when the composition root has not run. */
    public static WorkingModePrefsPort workingMode() {
        WorkingModePrefsPort port = workingMode;
        if (port == null) throw new IllegalStateException("ServiceLocator.init() not called");
        return port;
    }

    /** The bound apk external-actions port. Throws when the composition root has not run. */
    public static ApkExternalActionsPort apkExternalActions() {
        ApkExternalActionsPort port = apkExternalActions;
        if (port == null) throw new IllegalStateException("not bound");
        return port;
    }

    /** The app version code. Zero before the composition root runs. */
    public static int versionCode() { return versionCode; }

    /** The application id. Empty before the composition root runs. */
    public static String applicationId() { return applicationId; }

    /** True for debug builds. False before the composition root runs. */
    public static boolean debugLogging() { return debugLogging; }
}
