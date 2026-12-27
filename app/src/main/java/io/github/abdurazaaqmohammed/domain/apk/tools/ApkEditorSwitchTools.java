package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.util.List;

/** Companion editor switch target resolution and selection labels. */
public interface ApkEditorSwitchTools {

    ApkEditorSwitchTarget resolveArscFromDex(List<String> dexPaths, String zipFilePath, String apkPath);

    ApkEditorSwitchTarget resolveDexFromArsc(String apkPathExtra, String zipPathExtra, File arscFile, File apkFile);

    List<String> dexSelectionLabels(ApkEditorSwitchTarget target);
}
