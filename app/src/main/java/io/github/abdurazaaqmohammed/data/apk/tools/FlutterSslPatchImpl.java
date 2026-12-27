package io.github.abdurazaaqmohammed.data.apk.tools;

import io.github.abdurazaaqmohammed.feature.apk.flutter.FlutterSslPatcher;
import io.github.abdurazaaqmohammed.domain.apk.tools.FlutterSslPatch;
import io.github.abdurazaaqmohammed.domain.apk.tools.FlutterSslPatchResult;

import java.io.File;
import java.io.IOException;

/** Flutter SSL pinning patch adapter. */
public final class FlutterSslPatchImpl implements FlutterSslPatch {

    public FlutterSslPatchImpl() {
    }

    public FlutterSslPatchImpl(android.content.Context context) {
    }

    @Override
    public FlutterSslPatchResult patchLibrary(File libFile) throws IOException {
        FlutterSslPatcher.PatchResult r = FlutterSslPatcher.patchLibrary(libFile);
        return new FlutterSslPatchResult(r.success(), r.offset(), r.architecture(), r.message());
    }

    @Override
    public int patchApk(File inputApk, File outputApk) throws Exception {
        return FlutterSslPatcher.patchApk(inputApk, outputApk, null);
    }

    @Override
    public String defaultUnpinnedApkName(String apkName) {
        if (apkName == null) return "_ssl_unpinned.apk";
        String out = apkName.replaceFirst("(?i)\\.apk$", "_ssl_unpinned.apk");
        if (out.equals(apkName)) out = apkName + "_ssl_unpinned.apk";
        return out;
    }
}
