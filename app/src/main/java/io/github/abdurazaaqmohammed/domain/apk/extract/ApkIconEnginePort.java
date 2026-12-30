package io.github.abdurazaaqmohammed.domain.apk.extract;

import android.graphics.Bitmap;

import android.graphics.drawable.Drawable;

/** Icon cache and archive icon entries of the extractor icon engines. */
public interface ApkIconEnginePort {
    Bitmap getMemoryIcon(String packageName, int versionCode);

    Bitmap getDiskIcon(String packageName, int versionCode);

    void cacheIcon(String packageName, int versionCode, Bitmap icon);

    Bitmap toBitmap(Drawable drawable);

    Bitmap getApkIconBitmap(String path);
}
