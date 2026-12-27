package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;

/** Privacy threat scanning and bytecode sanitization without UI. */
public interface ApkPrivacyTools {

    ApkPrivacyReport scanPrivacy(File apkFile) throws Exception;

    ApkPrivacyReport sanitizePrivacy(File inputApk, File outputApk, ApkPrivacyPreset preset) throws Exception;
}
