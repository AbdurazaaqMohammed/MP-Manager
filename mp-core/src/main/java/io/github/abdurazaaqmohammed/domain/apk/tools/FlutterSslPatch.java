package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;

/** Flutter SSL pinning bypass patching for standalone libraries and APK archives. */
public interface FlutterSslPatch {

    FlutterSslPatchResult patchLibrary(File libFile) throws IOException;

    /** Patches every libflutter.so inside inputApk into outputApk (default name when null) and returns patched count. */
    int patchApk(File inputApk, File outputApk) throws Exception;

    int patchApk(File inputApk, File outputApk,
                io.github.abdurazaaqmohammed.util.io.TransferControl control,
                io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress progress) throws Exception;

    String defaultUnpinnedApkName(String apkName);
}
