package io.github.abdurazaaqmohammed.data.apk.tools;

import io.github.abdurazaaqmohammed.domain.apk.flutter.FlutterSslPatcher;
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
        return new FlutterSslPatchResult(r.outcome(), r.offset(), r.architecture(), r.machine(), r.matchCount());
    }

    @Override
    public int patchApk(File inputApk, File outputApk) throws Exception {
        return patchApk(inputApk, outputApk, null, null);
    }

    @Override
    public int patchApk(File inputApk, File outputApk,
                        io.github.abdurazaaqmohammed.util.io.TransferControl control,
                        io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress progress) throws Exception {
        io.github.abdurazaaqmohammed.domain.apk.flutter.FlutterSslPatcher.Bridge bridge =
                new io.github.abdurazaaqmohammed.domain.apk.flutter.FlutterSslPatcher.Bridge() {
                    @Override public void checkpoint() {
                        if (control != null) control.checkpoint();
                    }

                    @Override public void setText(String text) {
                        if (progress != null) progress.onMessage(text);
                    }

                    @Override public void setProgress(int done, int total) {
                        if (progress != null) progress.update(done, total);
                    }
                };
        return FlutterSslPatcher.patchApk(inputApk, outputApk, bridge);
    }

    @Override
    public String defaultUnpinnedApkName(String apkName) {
        if (apkName == null) return "_ssl_unpinned.apk";
        String out = apkName.replaceFirst("(?i)\\.apk$", "_ssl_unpinned.apk");
        if (out.equals(apkName)) out = apkName + "_ssl_unpinned.apk";
        return out;
    }
}
