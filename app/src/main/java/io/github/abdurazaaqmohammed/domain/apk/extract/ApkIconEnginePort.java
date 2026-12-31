package io.github.abdurazaaqmohammed.domain.apk.extract;

/** Icon cache and archive icon entries of the extractor icon engines. */
public interface ApkIconEnginePort {
    ApkIcon getMemoryIcon(String packageName, int versionCode);

    ApkIcon getDiskIcon(String packageName, int versionCode);

    void cacheIcon(String packageName, int versionCode, ApkIcon icon);

    ApkIcon loadSystemIcon(String packageName);

    ApkIcon getApkIcon(String path);
}