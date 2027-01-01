package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;

import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;
import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkInfoCacheStore;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkInfoSnapshot;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPackageSourcePort;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkSecurityInspection;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkSignatureDetails;
import io.github.abdurazaaqmohammed.domain.apk.flutter.FlutterDetector;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;
import java.io.IOException;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Background metadata extraction for the APK info dialog.
 *
 * <p>Package/version/SDK/label/icon are published as soon as the package parser
 * finishes. The archive scan (entry count + native/il2cpp/flutter checks) then
 * publishes its own rows from one central-directory read, while signature
 * verification and packer detection run independently on a shared bounded pool.
 * No ZIP I/O ever runs on the UI thread.
 */
public final class ApkInfoLoader {

    public interface Listener {
        /** Package-derived rows; published before any archive I/O. */
        void onBasic(Basic basic);
        /** Entry count, from the single combined archive scan. */
        void onEntries(int entryCount);
        void onSignature(String label, boolean analyzed, String certSha256, boolean clickable);
        void onProtection(boolean protectedApk, String summary);
        void onNative(boolean il2cpp, boolean nativeLibs, boolean flutter);
        void onInvalid();
    }

    /** Cheap first-pass data; parsed values only, no Views/context retained. */
    public static final class Basic {
        public String label = "";
        public String versionName = "";
        public long versionCode;
        public String packageName = "";
        public int targetSdk;
        public int minSdk = -1;
        public Drawable icon;
        public boolean fromCache;
    }

    private final Context context;
    private final File apk;
    private final String path;
    /** Identity captured before any work; all publishes/puts re-check this key. */
    private final String cacheKey;
    private final Listener listener;
    private volatile boolean cancelled;

    public ApkInfoLoader(Context context, File apk, Listener listener) {
        this.context = context.getApplicationContext();
        this.apk = apk;
        this.path = apk.getPath();
        this.cacheKey = ApkInfoCache.keyOf(apk);
        this.listener = listener;
    }

    public void cancel() {
        cancelled = true;
    }

    private boolean live() {
        return !cancelled && cacheKey != null && cacheKey.equals(ApkInfoCache.keyOf(apk));
    }

    public void start() {
        AppExecutors.io().execute(() -> {
            if (!live()) return;
            ApkInfoSnapshot cached = cacheStore().get(apk, cacheKey);
            if (cached != null && cached.complete()) {
                publishCached(cached);
                return;
            }
            runCold();
        });
    }

    private static ApkInfoCacheStore cacheStore() {
        return FeaturePortsHolder.get().apkToolsInfoCache();
    }

    private void publishCached(ApkInfoSnapshot s) {
        long t = SystemClock.elapsedRealtime();
        if (!live()) return;
        Basic basic = new Basic();
        basic.fromCache = true;
        basic.label = s.label();
        basic.versionName = s.versionName();
        basic.versionCode = s.versionCode();
        basic.packageName = s.packageName();
        basic.targetSdk = s.targetSdk();
        basic.minSdk = s.minSdk();
        // Icons are never cached: always reload from the APK on the background
        // thread so a replaced APK never shows a stale generic placeholder.
        basic.icon = loadIcon();
        if (!live()) return;
        listener.onBasic(basic);
        if (!live()) return;
        listener.onEntries(s.entryCount());
        if (!live()) return;
        listener.onSignature(s.signatureLabel(), s.signatureAnalyzed(), s.certSha256(), s.signatureAnalyzed());
        if (!live()) return;
        listener.onProtection(s.protectedApk(), s.protectionSummary());
        if (!live()) return;
        listener.onNative(s.hasIl2Cpp(), s.hasNativeLibs(), s.isFlutter());
        debug("cached publish", t);
    }

    private static ApkInfoSnapshot toSnapshot(ApkInfoCache.Snapshot s) {
        return new ApkInfoSnapshot(
                s.packageName, s.label, s.versionName, s.versionCode, s.targetSdk, s.minSdk,
                s.entryCount, s.signatureLabel, s.certSha256, s.signatureAnalyzed,
                s.protectedApk, s.protectionSummary, s.protectionAnalyzed,
                s.hasIl2Cpp, s.hasNativeLibs, s.isFlutter, s.nativeAnalyzed,
                s.complete, s.storedAt);
    }

    /** Warm path: reuse disk-cached APK icon before falling back to a package parse. */
    private Drawable loadIcon() {
        Drawable cached = ApkIconHelper.getApkIcon(context, path);
        if (cached != null) return cached;
        try {
            PackageInfo pi = FeaturePortsHolder.get().apkPackageSource()
                    .getArchivePackageInfo(path, 0);
            if (pi == null || pi.applicationInfo == null) return null;
            return loadIcon(pi.applicationInfo, path);
        } catch (Exception e) {
            Log.d(ApkInfoCache.PERF_TAG, "icon parse failed: " + e.getMessage());
            return null;
        }
    }

    /** Cold path reuses the already parsed ApplicationInfo — no second parse. */
    private Drawable loadIcon(ApplicationInfo ai, String sourceDir) {
        try {
            return FeaturePortsHolder.get().apkPackageSource().loadApplicationIcon(ai, sourceDir);
        } catch (Exception e) {
            Log.d(ApkInfoCache.PERF_TAG, "icon load failed: " + e.getMessage());
            return null;
        }
    }

    private void runCold() {
        long started = SystemClock.elapsedRealtime();
        Basic basic = new Basic();
        long t = SystemClock.elapsedRealtime();
        ApkPackageSourcePort source = FeaturePortsHolder.get().apkPackageSource();
        PackageInfo packageInfo;
        try {
            // Flags 0 is sufficient for label/icon/version/package/SDK rows.
            packageInfo = source.getArchivePackageInfo(path, 0);
            if (packageInfo == null || packageInfo.applicationInfo == null) {
                if (live()) listener.onInvalid();
                return;
            }
            debug("package parse", t);
        } catch (Exception e) {
            Log.w(ApkInfoCache.PERF_TAG, "package parse failed", e);
            if (live()) listener.onInvalid();
            return;
        }
        ApplicationInfo appInfo = packageInfo.applicationInfo;
        if (TextUtils.isEmpty(appInfo.sourceDir)) appInfo.sourceDir = path;
        if (TextUtils.isEmpty(appInfo.publicSourceDir)) appInfo.publicSourceDir = path;
        basic.packageName = packageInfo.packageName == null ? "" : packageInfo.packageName;
        basic.versionName = packageInfo.versionName == null ? "" : packageInfo.versionName;
        basic.versionCode = ApkInfoUtil.getVersionCode(packageInfo);
        basic.targetSdk = appInfo.targetSdkVersion;
        basic.minSdk = ApkInfoUtil.getMinSdk(packageInfo);

        t = SystemClock.elapsedRealtime();
        try {
            basic.label = String.valueOf(source.loadApplicationLabel(appInfo));
        } catch (Exception e) {
            Log.d(ApkInfoCache.PERF_TAG, "label load failed: " + e.getMessage());
            basic.label = basic.packageName;
        }
        debug("label", t);
        t = SystemClock.elapsedRealtime();
        basic.icon = loadIcon(appInfo, path);
        debug("icon", t);
        if (!live()) return;
        // Publish all cheap fields immediately; entry counting must not delay them.
        listener.onBasic(basic);
        debug("cold total (basic)", started);

        ApkInfoCache.Snapshot snapshot = new ApkInfoCache.Snapshot();
        snapshot.packageName = basic.packageName;
        snapshot.label = basic.label;
        snapshot.versionName = basic.versionName;
        snapshot.versionCode = basic.versionCode;
        snapshot.targetSdk = basic.targetSdk;
        snapshot.minSdk = basic.minSdk;
        // No partial snapshot reuse: get() only returns complete snapshots,
        // which are published in full by publishCached() above.

        AtomicInteger remaining = new AtomicInteger(3);
        Runnable commit = () -> {
            if (remaining.decrementAndGet() == 0 && live()) {
                // Only cache when every extractor actually succeeded, so a
                // failed extractor is retried on the next open.
                snapshot.complete = snapshot.signatureAnalyzed
                        && snapshot.protectionAnalyzed && snapshot.nativeAnalyzed;
                cacheStore().put(apk, cacheKey, toSnapshot(snapshot));
            }
        };
        // Full verification is intentionally kept: the row's meaning is a
        // verified-scheme list, which a structural-only summary cannot claim.
        submit(() -> {
            long t0 = SystemClock.elapsedRealtime();
            try {
                ApkSignatureDetails details = FeaturePortsHolder.get().apkToolsSecurityInspection().analyzeSignature(apk);
                if (live()) {
                    boolean ok = details != null && !isNullSignatureFallback(details);
                    String label = details == null ? "Unknown" : details.statusLabel();
                    String fp = ok ? details.certSha256() : "";
                    snapshot.signatureLabel = label;
                    snapshot.certSha256 = fp;
                    snapshot.signatureAnalyzed = ok;
                    listener.onSignature(label, ok, fp, ok);
                }
                debug("signature", t0);
            } catch (Exception e) {
                Log.w(ApkInfoCache.PERF_TAG, "signature extraction failed", e);
                if (live()) listener.onSignature("Unknown", false, "", false);
            } finally {
                commit.run();
            }
        });
        // Packer/protection scan.
        submit(() -> {
            long t0 = SystemClock.elapsedRealtime();
            try {
                ApkSecurityInspection security = FeaturePortsHolder.get().apkToolsSecurityInspection();
                boolean p = security.isProtected(apk);
                String summary = p ? security.protectionSummary(apk) : null;
                if (live()) {
                    snapshot.protectedApk = p;
                    snapshot.protectionSummary = summary;
                    snapshot.protectionAnalyzed = true;
                    listener.onProtection(p, summary);
                }
                debug("protection", t0);
            } catch (Exception e) {
                Log.w(ApkInfoCache.PERF_TAG, "protection extraction failed", e);
                // Do not mark as successfully analyzed; do not cache a false negative.
                if (live()) listener.onProtection(false, null);
            } finally {
                commit.run();
            }
        });
        // One archive parse for entry count + all native/flutter checks.
        submit(() -> {
            long t0 = SystemClock.elapsedRealtime();
            ArchiveFacts facts = null;
            try {
                try {
                    facts = scanArchive(apk);
                    debug("archive scan", t0);
                } catch (Exception e) {
                    Log.w(ApkInfoCache.PERF_TAG, "archive scan failed", e);
                }
                if (!live()) return;
                int count = facts == null ? 0 : facts.entryCount;
                boolean il2cpp = facts != null && facts.il2cpp;
                boolean libs = facts != null && facts.nativeLibs;
                boolean flutter = facts != null && facts.flutter;
                // Always publish, even on failure, so no row is left "Loading…".
                listener.onEntries(count);
                if (!live()) return;
                listener.onNative(il2cpp, libs, flutter);
                if (facts != null) {
                    snapshot.entryCount = count;
                    snapshot.hasIl2Cpp = il2cpp;
                    snapshot.hasNativeLibs = libs;
                    snapshot.isFlutter = flutter;
                    snapshot.nativeAnalyzed = true;
                }
            } finally {
                commit.run();
            }
        });
    }

    private static boolean isNullSignatureFallback(ApkSignatureDetails d) {
        return "Unknown".equals(d.statusLabel()) && !d.hasSigningMaterial()
                && d.schemes().isEmpty() && d.errors().isEmpty() && d.certSha256().isEmpty();
    }

    private void submit(Runnable task) {
        AppExecutors.io().execute(() -> {
            if (live()) task.run();
        });
    }

    private static void debug(String what, long startRealtime) {
        if (CorePortsHolder.debugLogging()) {
            Log.d(ApkInfoCache.PERF_TAG, what + " " + (SystemClock.elapsedRealtime() - startRealtime) + "ms");
        }
    }

    /** Results of a single central-directory pass, using existing detector rules. */
    static final class ArchiveFacts {
        int entryCount;
        boolean il2cpp;
        boolean nativeLibs;
        boolean flutter;
    }

    /**
     * Reads the central directory once and derives every archive-based row.
     *
     * <p>The common APK path uses {@link java.util.zip.ZipFile}, which reads
     * headers only and avoids zip4j's heavier per-header model. Archives that
     * java.util.zip cannot read (split parts) or whose names decode with
     * replacement characters fall back to {@link ZipCompat#listHeaders(File)},
     * preserving the charset/split behaviour of FlutterDetector.
     */
    static ArchiveFacts scanArchive(File apk) throws IOException {
        ArchiveFacts facts = new ArchiveFacts();
        boolean badNames = false;
        boolean flutterPossible = apk.length() >= 1024;
        try (ZipFile zf = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String name = e.getName();
                facts.entryCount++;
                if (name == null) {
                    badNames = true;
                    continue;
                }
                if (name.indexOf('\uFFFD') >= 0) badNames = true;
                boolean directory = e.isDirectory();
                if (!directory && name.startsWith("lib/") && name.endsWith(".so")) {
                    facts.nativeLibs = true;
                    if (name.endsWith("/libil2cpp.so")) facts.il2cpp = true;
                }
                if (flutterPossible
                        && (name.contains(FlutterDetector.LIB_FLUTTER)
                        || name.contains(FlutterDetector.LIB_APP)
                        || name.startsWith(FlutterDetector.FLUTTER_ASSETS_DIR))) {
                    facts.flutter = true;
                }
            }
        } catch (IOException | RuntimeException e) {
            return scanArchiveCompat(apk);
        }
        if (badNames) return scanArchiveCompat(apk);
        return facts;
    }

    /** Fallback for split/legacy-charset archives: one ZipCompat header pass. */
    private static ArchiveFacts scanArchiveCompat(File apk) throws IOException {
        ArchiveFacts facts = new ArchiveFacts();
        List<net.lingala.zip4j.model.FileHeader> headers = ZipCompat.listHeaders(apk);
        facts.entryCount = headers.size();
        for (net.lingala.zip4j.model.FileHeader h : headers) {
            String name = h.getFileName();
            if (name == null) continue;
            boolean directory = h.isDirectory();
            if (!directory && name.startsWith("lib/") && name.endsWith(".so")) {
                facts.nativeLibs = true;
                if (name.endsWith("/libil2cpp.so")) facts.il2cpp = true;
            }
            if (apk.length() >= 1024
                    && (name.contains(FlutterDetector.LIB_FLUTTER)
                    || name.contains(FlutterDetector.LIB_APP)
                    || name.startsWith(FlutterDetector.FLUTTER_ASSETS_DIR))) {
                facts.flutter = true;
            }
        }
        return facts;
    }
}
