package io.github.abdu.feature.api;

import android.content.Context;

import io.github.abdu.domain.apk.extract.ApkExtractPort;
import io.github.abdu.domain.apk.extract.PackageInstallQueryPort;
import io.github.abdu.domain.apk.tools.ApkInfoCacheStore;
import io.github.abdu.domain.apk.tools.ApkOverlayInjector;
import io.github.abdu.domain.apk.tools.ApkPackageSourcePort;
import io.github.abdu.domain.apk.tools.ApkSecurityInspection;
import io.github.abdu.domain.files.FilesDirPort;
import io.github.abdu.domain.network.common.RemoteClientPort;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdu.privilege.api.PrivilegeChannelPrefsPort;
import io.github.abdu.domain.settings.main.UiPrefsPort;
import io.github.abdu.domain.settings.navigation.SidebarPinsPort;

/**
 * The slice of composition-root services the feature families need. Declared
 * in the consumer so feature classes bind to this interface instead of
 * importing the app {@code ServiceLocator} — the dependency direction the
 * three-layer rules require. The composition root implements and binds it
 * through {@link FeaturePortsHolder}.
 */
public interface FeaturePorts {

    /** The application context behind the composition root. */
    Context appContext();

    /** Package query and label port for installed applications. */
    ApkPackageSourcePort apkPackageSource();

    /** Framework resource port for APK extraction. */
    io.github.abdu.domain.apk.extract.FrameworkResourcePort apkExtractFrameworkResources();

    /** DEX workspace repository port. */
    io.github.abdu.domain.editor.dex.DexWorkspaceRepository dexWorkspaceRepository();

    /** APK optimization ABI rules. */
    io.github.abdu.domain.apk.optimize.ApkOptAbiRules apkOptAbiRules();

    /** APK extract operations port. */
    ApkExtractPort apkExtractOperations();

    /** Package install query port for extracted APKs. */
    PackageInstallQueryPort apkExtractPackageInstallQuery();

    /** APK tools info cache store. */
    ApkInfoCacheStore apkToolsInfoCache();

    /** APK tools overlay injector. */
    ApkOverlayInjector apkToolsOverlayInjector();

    /** APK tools security inspection. */
    ApkSecurityInspection apkToolsSecurityInspection();

    /** MCP endpoint extraction tools. */
    io.github.abdu.domain.apk.tools.ApkEndpointTools apkToolsEndpoints();

    /** App settings preference port. */
    AppSettingsPrefsPort appSettingsPrefs();

    /** UI settings preference port. */
    UiPrefsPort uiPrefs();

    /** Privilege channel preference port. */
    PrivilegeChannelPrefsPort privilegeChannelPrefs();

    /** UI key-value store port. */
    UiStorePort uiStore();

    /** Sidebar pins port. */
    SidebarPinsPort sidebarPins();

    /** Files directory port. */
    FilesDirPort filesDirs();

    /** Remote client port for network protocols. */
    RemoteClientPort netRemoteClientPort();
}
