package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.util.List;

/** Deep APK optimization (unused code/resource elimination and repacking) without UI. */
public interface ApkDeepOptimizeTools {

    File optimizeApk(File inputApk, List<String> filesToDelete) throws Exception;

    ApkDeepOptimizeReport optimizeApkWithReport(File inputApk, List<String> filesToDelete) throws Exception;
}
