package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;

/** Bounded store for APK-derived information snapshots. */
public interface ApkInfoCacheStore {

    String keyOf(File apk);

    ApkInfoSnapshot get(File apk, String key);

    void put(File apk, String key, ApkInfoSnapshot snapshot);
}
