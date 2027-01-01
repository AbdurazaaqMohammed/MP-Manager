package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Flutter runtime detection, version metadata parsing, and asset extraction. */
public interface FlutterInspect {

    boolean isFlutterLib(String fileName);

    boolean isFlutterApk(File apkFile);

    List<String> flutterAbis(File apkFile);

    FlutterVersionInfo parseFromApk(File apkFile);

    FlutterVersionInfo parseFromLibrary(File libFile);

    /** Extracts bundled flutter_assets entries; uses a default sibling directory when outputDir is null. */
    File extractAssets(File apkFile, File outputDir) throws IOException;

    String defaultAssetsDirName(String apkName);

    String formatFullInfo(FlutterVersionInfo info);

    String truncate(String value, int max);
}
