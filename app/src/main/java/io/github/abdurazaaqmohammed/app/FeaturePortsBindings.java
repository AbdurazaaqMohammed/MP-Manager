package io.github.abdurazaaqmohammed.app;

import io.github.abdu.feature.api.FeaturePorts;
import io.github.abdu.domain.apk.extract.ApkExtractPort;
import io.github.abdu.domain.apk.extract.FrameworkResourcePort;
import io.github.abdu.domain.apk.extract.PackageInstallQueryPort;
import io.github.abdu.domain.apk.optimize.ApkOptAbiRules;
import io.github.abdu.domain.apk.tools.ApkEndpointTools;
import io.github.abdu.domain.apk.tools.ApkInfoCacheStore;
import io.github.abdu.domain.apk.tools.ApkOverlayInjector;
import io.github.abdu.domain.apk.tools.ApkPackageSourcePort;
import io.github.abdu.domain.apk.tools.ApkSecurityInspection;
import io.github.abdu.domain.editor.dex.DexWorkspaceRepository;
import io.github.abdu.domain.files.FilesDirPort;
import io.github.abdu.domain.network.common.RemoteClientPort;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdu.domain.settings.main.UiPrefsPort;
import io.github.abdu.domain.settings.navigation.SidebarPinsPort;
import io.github.abdu.feature.api.FeaturePortsHolder;
import io.github.abdu.privilege.api.PrivilegeChannelPrefsPort;

/**
 * Composition-root adapter for the feature-side {@link FeaturePorts} port:
 * every method delegates to the existing {@link ServiceLocator} getters, so
 * binding adds no new wiring and no behavior change.
 */
public final class FeaturePortsBindings implements FeaturePorts {

    private FeaturePortsBindings() {
    }

    /** Called only from the composition root. Never from a consumer class. */
    public static void bind() {
        io.github.abdu.feature.api.FeaturePortsHolder.bind(
                new FeaturePortsBindings());
    }

    @Override
    public android.content.Context appContext() {
        return ServiceLocator.get().appContext();
    }

    @Override
    public io.github.abdu.domain.apk.tools.ApkPackageSourcePort apkPackageSource() {
        return ServiceLocator.get().apkPackageSource();
    }

    @Override
    public io.github.abdu.domain.apk.extract.FrameworkResourcePort apkExtractFrameworkResources() {
        return ServiceLocator.get().apkExtractFrameworkResources();
    }

    @Override
    public io.github.abdu.domain.editor.dex.DexWorkspaceRepository dexWorkspaceRepository() {
        return ServiceLocator.get().dexWorkspaceRepository();
    }

    @Override
    public io.github.abdu.domain.apk.optimize.ApkOptAbiRules apkOptAbiRules() {
        return ServiceLocator.get().apkOptAbiRules();
    }

    @Override
    public io.github.abdu.domain.apk.extract.ApkExtractPort apkExtractOperations() {
        return ServiceLocator.get().apkExtractOperations();
    }

    @Override
    public io.github.abdu.domain.apk.extract.PackageInstallQueryPort apkExtractPackageInstallQuery() {
        return ServiceLocator.get().apkExtractPackageInstallQuery();
    }

    @Override
    public io.github.abdu.domain.apk.tools.ApkInfoCacheStore apkToolsInfoCache() {
        return ServiceLocator.get().apkToolsInfoCache();
    }

    @Override
    public io.github.abdu.domain.apk.tools.ApkOverlayInjector apkToolsOverlayInjector() {
        return ServiceLocator.get().apkToolsOverlayInjector();
    }

    @Override
    public io.github.abdu.domain.apk.tools.ApkSecurityInspection apkToolsSecurityInspection() {
        return ServiceLocator.get().apkToolsSecurityInspection();
    }

    @Override
    public io.github.abdu.domain.apk.tools.ApkEndpointTools apkToolsEndpoints() {
        return ServiceLocator.get().apkToolsEndpoints();
    }

    @Override
    public io.github.abdu.domain.settings.main.AppSettingsPrefsPort appSettingsPrefs() {
        return ServiceLocator.get().appSettingsPrefs();
    }

    @Override
    public io.github.abdu.domain.settings.main.UiPrefsPort uiPrefs() {
        return ServiceLocator.get().uiPrefs();
    }

    @Override
    public io.github.abdu.privilege.api.PrivilegeChannelPrefsPort privilegeChannelPrefs() {
        return ServiceLocator.get().privilegeChannelPrefs();
    }

    @Override
    public io.github.abdu.domain.prefs.UiStorePort uiStore() {
        return ServiceLocator.get().uiStore();
    }

    @Override
    public io.github.abdu.domain.settings.navigation.SidebarPinsPort sidebarPins() {
        return ServiceLocator.get().sidebarPins();
    }

    @Override
    public io.github.abdu.domain.files.FilesDirPort filesDirs() {
        return ServiceLocator.get().filesDirs();
    }

    @Override
    public io.github.abdu.domain.network.common.RemoteClientPort netRemoteClientPort() {
        return ServiceLocator.get().netRemoteClientPort();
    }
}
