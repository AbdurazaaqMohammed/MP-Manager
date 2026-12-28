package io.github.abdurazaaqmohammed.feature.apk.tools;

import io.github.abdurazaaqmohammed.feature.apk.ApkInfoCache;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkInfoCacheStore;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkInfoSnapshot;

import java.io.File;

/** Bounded cache adapter mapping snapshots to and from domain values. */
public final class ApkInfoCacheStoreImpl implements ApkInfoCacheStore {

    public ApkInfoCacheStoreImpl() {
    }

    public ApkInfoCacheStoreImpl(android.content.Context context) {
    }

    @Override
    public String keyOf(File apk) {
        return ApkInfoCache.keyOf(apk);
    }

    @Override
    public ApkInfoSnapshot get(File apk, String key) {
        if (apk == null || key == null) return null;
        ApkInfoCache.Snapshot s = ApkInfoCache.get(apk, key);
        if (s == null) return null;
        return new ApkInfoSnapshot(
                s.packageName, s.label, s.versionName, s.versionCode, s.targetSdk, s.minSdk,
                s.entryCount, s.signatureLabel, s.certSha256, s.signatureAnalyzed,
                s.protectedApk, s.protectionSummary, s.protectionAnalyzed,
                s.hasIl2Cpp, s.hasNativeLibs, s.isFlutter, s.nativeAnalyzed,
                s.complete, s.storedAt);
    }

    @Override
    public void put(File apk, String key, ApkInfoSnapshot snapshot) {
        if (apk == null || key == null || snapshot == null) return;
        ApkInfoCache.Snapshot s = new ApkInfoCache.Snapshot();
        s.packageName = snapshot.packageName();
        s.label = snapshot.label();
        s.versionName = snapshot.versionName();
        s.versionCode = snapshot.versionCode();
        s.targetSdk = snapshot.targetSdk();
        s.minSdk = snapshot.minSdk();
        s.entryCount = snapshot.entryCount();
        s.signatureLabel = snapshot.signatureLabel();
        s.certSha256 = snapshot.certSha256();
        s.signatureAnalyzed = snapshot.signatureAnalyzed();
        s.protectedApk = snapshot.protectedApk();
        s.protectionSummary = snapshot.protectionSummary();
        s.protectionAnalyzed = snapshot.protectionAnalyzed();
        s.hasIl2Cpp = snapshot.hasIl2Cpp();
        s.hasNativeLibs = snapshot.hasNativeLibs();
        s.isFlutter = snapshot.isFlutter();
        s.nativeAnalyzed = snapshot.nativeAnalyzed();
        s.complete = snapshot.complete();
        s.storedAt = snapshot.storedAt();
        ApkInfoCache.put(apk, key, s);
    }
}
