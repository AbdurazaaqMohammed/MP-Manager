package io.github.abdurazaaqmohammed.domain.apk.extract;

/** Installed-package info entries of the package info engine. */
public interface ApkInfoEnginePort {
    String androidVersionName(int sdk);

    boolean isInstalled(String packageName);
}
