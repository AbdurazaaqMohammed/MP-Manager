package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.pm.PackageInfo;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkExtractedIndexPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkIconEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkIcon;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkInfoEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.extract.AppDetailConfigPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.AppDetailItemInfo;
import io.github.abdurazaaqmohammed.domain.apk.extract.AppDetailItemSpec;
import io.github.abdurazaaqmohammed.domain.apk.extract.AppReinstallerEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ExtractedApkEntry;
import io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkNotDownloadedException;
import io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkUnavailableException;
import io.github.abdurazaaqmohammed.domain.apk.extract.InstallPackageDiscoveryPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.InstallPackageInfo;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.domain.apk.extract.ProviderInjectionPort;
import io.github.abdurazaaqmohammed.re.api.DocumentsProviderInjector;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * Composition-side adapter exposing the APK extract engines through domain ports.
 * Keeps the engine classes out of the data layer.
 */
public final class ApkExtractEnginesAdapter implements ApkIconEnginePort, ApkExtractedIndexPort,
        FrameworkEnginePort, ProviderInjectionPort, InstallPackageDiscoveryPort,
        ApkInfoEnginePort, AppDetailConfigPort, AppReinstallerEnginePort {

    /** Shared process-wide icon cache so separate port lookups share memory hits. */
    private static final ExtractorIconCache ICON_CACHE = new ExtractorIconCache();

    private final Context appContext;

    public ApkExtractEnginesAdapter(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    // ---- Icon cache and archive icons ----

    @Override
    public ApkIcon getMemoryIcon(String packageName, int versionCode) {
        Drawable d = ICON_CACHE.getMemory(packageName, versionCode);
        return d != null ? encode(ExtractorIconCache.toBitmap(d), 0) : null;
    }

    @Override
    public ApkIcon getDiskIcon(String packageName, int versionCode) {
        Drawable d = ICON_CACHE.getDisk(appContext, packageName, versionCode);
        return d != null ? encode(ExtractorIconCache.toBitmap(d), 0) : null;
    }

    @Override
    public void cacheIcon(String packageName, int versionCode, ApkIcon icon) {
        if (icon == null || packageName == null || appContext == null) return;
        Bitmap bm = decode(icon);
        if (bm != null) {
            ICON_CACHE.put(appContext, packageName, versionCode,
                    new BitmapDrawable(appContext.getResources(), bm));
        }
    }

    @Override
    public ApkIcon loadSystemIcon(String packageName) {
        if (packageName == null || appContext == null) return null;
        try {
            PackageInfo pi = FeaturePortsHolder.get().apkPackageSource()
                    .getInstalledPackageInfo(packageName, 0);
            if (pi == null || pi.applicationInfo == null) return null;
            return encode(ExtractorIconCache.toBitmap(FeaturePortsHolder.get().apkPackageSource()
                    .loadApplicationIcon(pi.applicationInfo, null)), pi.versionCode);
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public ApkIcon getApkIcon(String path) {
        Drawable d = ApkIconHelper.getApkIcon(appContext, path);
        return d != null ? encode(ExtractorIconCache.toBitmap(d), 0) : null;
    }

    private static ApkIcon encode(Bitmap bm, int versionCode) {
        if (bm == null) return null;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (!bm.compress(Bitmap.CompressFormat.PNG, 100, out)) return null;
            return new ApkIcon(out.toByteArray(), versionCode);
        } catch (IOException e) {
            return null;
        }
    }

    private static Bitmap decode(ApkIcon icon) {
        if (icon == null || icon.png() == null) return null;
        return BitmapFactory.decodeByteArray(icon.png(), 0, icon.png().length);
    }

    // ---- Extracted APKs index ----

    @Override
    public String normalizeKey(String raw) {
        return ExtractedApksIndex.normalizeKey(raw);
    }

    @Override
    public int compareVersions(String v1, String v2) {
        return ExtractedApksIndex.compareVersions(v1, v2);
    }

    @Override
    public Map<String, List<ExtractedApkEntry>> scanExtractedFolder() {
        Map<String, List<ExtractedApksIndex.Entry>> raw =
                ExtractedApksIndex.scanExtractedFolder(appContext);
        Map<String, List<ExtractedApkEntry>> out = new HashMap<>();
        if (raw != null) {
            for (Map.Entry<String, List<ExtractedApksIndex.Entry>> e : raw.entrySet()) {
                List<ExtractedApkEntry> list = new ArrayList<>();
                if (e.getValue() != null) {
                    for (ExtractedApksIndex.Entry entry : e.getValue()) {
                        if (entry != null) list.add(new ExtractedApkEntry(entry.file, entry.version));
                    }
                }
                out.put(e.getKey(), list);
            }
        }
        return out;
    }

    // ---- Framework extraction and download ----

    @Override
    public int defaultFrameworkApi() {
        return FrameworkVersions.DEFAULT_FRAMEWORK_API;
    }

    @Override
    public int resolveFrameworkIndex(int[] versions, int savedVersion) {
        return FrameworkVersions.resolveFrameworkIndex(versions, savedVersion);
    }

    @Override
    public boolean isFrameworkAvailable(int apiLevel) {
        return FrameworkExtractor.isFrameworkAvailable(appContext, apiLevel);
    }

    @Override
    public File ensureFrameworkExtracted(int apiLevel) throws IOException {
        try {
            return FrameworkExtractor.ensureFrameworkExtracted(appContext, apiLevel);
        } catch (FrameworkExtractor.FrameworkNotDownloadedException e) {
            throw new FrameworkNotDownloadedException(e.getMessage(), e);
        }
    }

    @Override
    public void downloadFrameworks(OperationProgress progress) throws IOException {
        FrameworkExtractor.Progress bridgeProgress = progress == null
                ? null : new FrameworkExtractor.Progress() {
            @Override
            public void update(long done, long total) {
                progress.update(done, total);
            }

            @Override
            public void checkpoint() throws IOException {
                if (progress.isCancelled() || Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException("Framework download cancelled");
                }
                progress.checkpoint();
            }
        };
        try {
            FrameworkExtractor.downloadFrameworks(appContext, bridgeProgress);
        } catch (FrameworkExtractor.UnavailableException e) {
            throw new FrameworkUnavailableException(e.getMessage(), e);
        }
    }

    // ---- Documents-provider injection ----

    @Override
    public String authorityFor(String packageName) {
        return DocumentsProviderInjector.authorityFor(packageName);
    }

    @Override
    public boolean hasProvider(File apkFile, String authority) {
        return DocumentsProviderInjector.hasProvider(apkFile, authority);
    }

    @Override
    public File buildProviderDex(File workDir) throws IOException {
        return DocumentsProviderInjector.buildProviderDex(appContext, workDir);
    }

    @Override
    public File buildProviderDexFrom(File sourceApk, File workDir) throws IOException {
        return DocumentsProviderInjector.buildProviderDex(sourceApk, workDir);
    }

    @Override
    public File patchManifest(File apkFile, String authority, File outFile) throws IOException {
        return DocumentsProviderInjector.patchManifest(apkFile, authority, outFile);
    }

    @Override
    public String nextDexEntryName(File apkFile) throws IOException {
        return DocumentsProviderInjector.nextDexName(apkFile);
    }

    @Override
    public String providerClassName() {
        return DocumentsProviderInjector.PROVIDER_CLASS;
    }

    // ---- Install package discovery ----

    @Override
    public List<InstallPackageInfo> scanInstallPackages() {
        List<InstallPackage> found = InstallPackageScanner.scan();
        List<InstallPackageInfo> out = new ArrayList<>(found != null ? found.size() : 0);
        if (found != null) {
            for (InstallPackage p : found) {
                if (p == null) continue;
                InstallPackageInfo.Format format = p.format != null
                        ? InstallPackageInfo.Format.valueOf(p.format.name()) : null;
                out.add(new InstallPackageInfo(p.file, format));
            }
        }
        return out;
    }

    @Override
    public InstallPackageInfo.Format detectPackageFormat(String fileName) {
        InstallPackage.Format format = InstallPackageScanner.detectFormat(fileName);
        return format != null ? InstallPackageInfo.Format.valueOf(format.name()) : null;
    }

    // ---- Installed package info ----

    @Override
    public String androidVersionName(int sdk) {
        return ApkInfoUtil.getAndroidVersionName(sdk);
    }

    @Override
    public boolean isInstalled(String packageName) {
        return ApkInfoUtil.isInstalled(appContext, packageName);
    }

    // ---- App details screen configuration ----

    @Override
    public List<AppDetailItemSpec> detailItems() {
        List<AppDetailItemSpec> out = new ArrayList<>();
        for (AppDetailsConfig.ConfigItem item : AppDetailsConfig.ALL_ITEMS) {
            AppDetailItemInfo.Category category =
                    item.category == AppDetailsConfig.ItemCategory.DETAIL
                            ? AppDetailItemInfo.Category.DETAIL : AppDetailItemInfo.Category.ACTION;
            out.add(new AppDetailItemSpec(item.id, category, item.isExpandablePath));
        }
        return out;
    }

    @Override
    public Set<String> defaultHiddenKeys() {
        return AppDetailsConfig.DEFAULT_HIDDEN;
    }

    @Override
    public List<String> detailOrder() {
        return AppDetailsConfig.getOrder(appContext);
    }

    @Override
    public void setDetailOrder(List<String> order) {
        AppDetailsConfig.setOrder(appContext, order);
    }

    @Override
    public Set<String> hiddenKeys() {
        return AppDetailsConfig.getHiddenKeys(appContext);
    }

    @Override
    public void setHiddenKeys(Set<String> hidden) {
        AppDetailsConfig.setHiddenKeys(appContext, hidden);
    }

    @Override
    public boolean isHidden(String id) {
        return AppDetailsConfig.isHidden(appContext, id);
    }

    @Override
    public void toggleHidden(String id) {
        AppDetailsConfig.toggleHidden(appContext, id);
    }

    // ---- App data backup and restore ----

    @Override
    public boolean canSaveData() {
        return AppReinstaller.canSaveData(appContext);
    }

    @Override
    public String backupDataOrThrow(String packageName) throws IOException {
        return AppReinstaller.backupDataOrThrow(appContext, packageName);
    }

    @Override
    public String readDataOwner(String packageName) {
        return AppReinstaller.readDataOwner(appContext, packageName);
    }

    @Override
    public void restoreDataOrThrow(String packageName, String archive, String owner)
            throws IOException {
        AppReinstaller.restoreDataOrThrow(appContext, packageName, archive, owner);
    }

    @Override
    public void deleteBackup(String archive) {
        AppReinstaller.deleteBackup(appContext, archive);
    }
}
