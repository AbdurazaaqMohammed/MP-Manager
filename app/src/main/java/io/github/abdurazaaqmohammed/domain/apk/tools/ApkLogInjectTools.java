package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;

/** Method logging options normalization, candidate scanning, and APK log injection. */
public interface ApkLogInjectTools {

    ApkLogInjectOptions defaultLogOptions();

    String normalizeOutputMode(String mode);

    String normalizeLogPath(String pathTemplate);

    String previewLogPath(String template, String pkg);

    String previewFallbackPath(String pkg);

    String copyableLogPath(String resolvedPath);

    ApkLogInjectScan scanLogInjection(File apk, ApkLogInjectOptions options) throws IOException;

    ApkLogInjectResult injectLogs(File inputApk, File workDir, ApkLogInjectOptions options) throws Exception;
}
