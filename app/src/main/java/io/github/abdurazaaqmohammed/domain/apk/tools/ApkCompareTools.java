package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.util.List;

/** APK comparison report and quick-action availability rules. */
public interface ApkCompareTools {

    String ACTION_ZIP = "zip";
    String ACTION_DEX = "dex";
    String ACTION_ARSC = "arsc";

    ApkCompareResult analyzeCompare(File apk1, File apk2);

    String compareReport(File apk1, File apk2);

    boolean canCompareDex(ApkCompareResult result);

    boolean canCompareArsc(ApkCompareResult result);

    List<String> availableCompareActions(ApkCompareResult result);

    List<File> filterBatchApkFiles(List<File> files);
}
