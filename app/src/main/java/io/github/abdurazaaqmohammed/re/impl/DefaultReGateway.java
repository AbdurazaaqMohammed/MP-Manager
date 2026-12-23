package io.github.abdurazaaqmohammed.re.impl;

import android.content.Context;
import android.content.Intent;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import io.github.abdurazaaqmohammed.feature.apk.flutter.FlutterToolsDialog;
import io.github.abdurazaaqmohammed.re.api.DexToolsFacade;
import io.github.abdurazaaqmohammed.re.api.ReContract;
import io.github.abdurazaaqmohammed.re.api.NativeReFacade;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.re.apk.ArscEditorActivity;
import io.github.abdurazaaqmohammed.re.apk.ArscEditorPlusActivity;
import io.github.abdurazaaqmohammed.re.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.re.arm64.Arm64DisassemblerActivity;
import io.github.abdurazaaqmohammed.re.compare.CompareDexActivity;
import io.github.abdurazaaqmohammed.re.dex.DexTools;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationActivity;
import io.github.abdurazaaqmohammed.re.ui.NativeReActivity;
import io.github.abdurazaaqmohammed.re.ui.SOEditorActivity;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;

/**
 * Default in-module gateway: the domain and the host ship in the same APK, so
 * the implementation forwards to the domain classes directly. When a future
 * extraction (Gradle module, split APK, pack) moves {@code re/} behind a real
 * boundary, only this class changes — the host call-sites and the interface do
 * not.
 */
public final class DefaultReGateway implements ReGateway {

    @Override
    @Nullable
    public Intent nativeReIntent(Context context, File file, @Nullable File originalFile,
                                 @Nullable File archive, @Nullable String entry) {
        if (file == null) return null;
        File orig = originalFile != null ? originalFile : file;
        File stagedArchive = archive != null ? archive
                : DexTools.archiveForStagedFile(orig.getPath());
        return NativeReActivity.intent(context, file, orig, stagedArchive, entry);
    }

    @Override
    @Nullable
    public Intent arm64DisassemblerIntent(Context context, File file, @Nullable File originalFile,
                                          @Nullable File archive, @Nullable String entry) {
        if (file == null) return null;
        File orig = originalFile != null ? originalFile : file;
        File stagedArchive = archive != null ? archive
                : DexTools.archiveForStagedFile(orig.getPath());
        Intent intent = new Intent(context, Arm64DisassemblerActivity.class)
                .putExtra(Arm64DisassemblerActivity.EXTRA_SO_PATH, file.getAbsolutePath())
                .putExtra(Arm64DisassemblerActivity.EXTRA_ORIGINAL_PATH, orig.getAbsolutePath());
        if (stagedArchive != null) {
            intent.putExtra("zipFilePath", stagedArchive.getAbsolutePath());
        }
        if (entry != null) intent.putExtra("zipEntryPath", entry);
        return intent;
    }

    @Override
    @Nullable
    public Intent soEditorIntent(Context context, File file, @Nullable File originalFile,
                                 @Nullable File archive, @Nullable String entry) {
        if (file == null) return null;
        File orig = originalFile != null ? originalFile : file;
        File stagedArchive = archive != null ? archive
                : DexTools.archiveForStagedFile(orig.getPath());
        Intent intent = new Intent(context, SOEditorActivity.class)
                .putExtra(SOEditorActivity.EXTRA_SO_PATH, file.getAbsolutePath())
                .putExtra(SOEditorActivity.EXTRA_ORIGINAL_PATH, orig.getAbsolutePath());
        if (stagedArchive != null) {
            intent.putExtra(SOEditorActivity.EXTRA_ZIP_PATH, stagedArchive.getAbsolutePath());
        }
        if (entry != null) intent.putExtra(SOEditorActivity.EXTRA_ZIP_ENTRY, entry);
        return intent;
    }

    @Override
    @Nullable
    public Intent arscTranslationIntent(Context context, File arscFile, @Nullable File apkFile,
                                        @Nullable String entryPath, @Nullable String sourceFilePath) {
        if (arscFile == null) return null;
        Intent intent = new Intent(context, ArscTranslationActivity.class)
                .putExtra("path", arscFile.getAbsolutePath())
                .putExtra("apkPath", apkFile == null ? null : apkFile.getAbsolutePath())
                .putExtra("zipEntryPath", entryPath);
        if (apkFile == null && sourceFilePath != null) {
            intent.putExtra("sourceFilePath", sourceFilePath);
        }
        return intent;
    }

    @Override
    @Nullable
    public Intent arscEditorIntent(Context context, String mode, File arscFile, @Nullable File apkFile,
                                   @Nullable String entryPath, @Nullable String sourceFilePath) {
        if (arscFile == null || mode == null) return null;
        boolean editor = ReContract.ARSC_MODE_EDITOR.equals(mode);
        boolean plus = ReContract.ARSC_MODE_PLUS.equals(mode);
        if (!editor && !plus) return null; // unknown mode: refuse rather than guess
        Intent intent = new Intent(context, editor ? ArscEditorActivity.class : ArscEditorPlusActivity.class)
                .putExtra("path", arscFile.getAbsolutePath())
                .putExtra("apkPath", apkFile == null ? null : apkFile.getAbsolutePath())
                .putExtra("zipEntryPath", entryPath)
                .putExtra("arscMode", mode);
        if (apkFile == null && sourceFilePath != null) {
            intent.putExtra("sourceFilePath", sourceFilePath);
        }
        return intent;
    }

    @Override
    @Nullable
    public Intent compareDexIntent(Context context, File file) {
        if (file == null) return null;
        return CompareDexActivity.intentForDiffFile(context, file);
    }

    @Override
    @Nullable
    public File archiveForStagedFile(String stagedPath) {
        return DexTools.archiveForStagedFile(stagedPath);
    }

    @Override
    @Nullable
    public DexPreExtractHandle preExtractAllDex(Context context, File zipFile, boolean force) {
        DexTools.DexPreExtract pre = DexTools.preExtractAllDex(context, zipFile, force);
        if (pre == null) return null;
        return new DexPreExtractHandle() {
            @Override
            public void await() throws InterruptedException {
                pre.done.await();
            }

            @Override
            public boolean await(long timeout, java.util.concurrent.TimeUnit unit) throws InterruptedException {
                return pre.done.await(timeout, unit);
            }

            @Override
            public int extracted() {
                return pre.extracted;
            }

            @Override
            public int total() {
                return pre.total;
            }

            @Override
            @Nullable
            public String error() {
                return pre.error;
            }

            @Override
            public File outputDir() {
                return pre.outputDir;
            }
        };
    }

    @Override
    public void showFlutterToolsDialog(android.app.Activity activity, File libFile, String fileName) {
        FlutterToolsDialog.showForLibrary(activity, libFile, fileName);
    }

    @Override
    @Nullable
    public DexToolsFacade newDexTools(Context host, ReHost capabilities,
                                      boolean pane1, DexToolsFacade.OpenWith openWith) {
        if (!(host instanceof android.app.Activity activity)) return null;
        DexTools dex = new DexTools(capabilities,
                new io.github.abdurazaaqmohammed.ui.common.util.DialogUtil(activity), pane1,
                new DexTools.OpenWith() {
            @Override
            public void open(File file, String fileName) {
                openWith.open(file, fileName);
            }

            @Override
            public void open(File file, String fileName, File zipFile, String zipEntryPath) {
                openWith.open(file, fileName, zipFile, zipEntryPath);
            }

            @Override
            public void openWithDefaults(File file, String name, File archive, String entry,
                                         Runnable fallback) {
                openWith.openWithDefaults(file, name, archive, entry, fallback);
            }
        });
        return new DexToolsFacadeImpl(dex);
    }

    /** Adapter exposing the domain session through the api facade. */
    private static final class DexToolsFacadeImpl implements DexToolsFacade {
        private final DexTools dex;

        DexToolsFacadeImpl(DexTools dex) {
            this.dex = dex;
        }

        @Override
        public void showDexOptionsDialog(File dexFile, @Nullable File zipFile,
                                         @Nullable String entryPath, @Nullable String displayName) {
            dex.showDexOptionsDialog(dexFile, zipFile, entryPath, displayName);
        }

        @Override
        public void handleZipEntryClick(io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo zipEntry) {
            dex.handleZipEntryClick(zipEntry);
        }

        @Override
        public void openDexPlusInZip(File zipFile, @Nullable String preselected) {
            dex.openDexPlusInZip(zipFile, preselected);
        }

        @Override
        public void openDexPlusFiles(java.util.List<String> paths, @Nullable Integer openTab,
                                     @Nullable File zipFile, @Nullable String entryPath) {
            dex.openDexPlusFiles(new ArrayList<>(paths), openTab, zipFile, entryPath);
        }

        @Override
        public void openDexPlusFiles(java.util.List<String> paths, @Nullable Integer openTab,
                                     @Nullable File zipFile, @Nullable String entryPath, boolean javaMode) {
            dex.openDexPlusFiles(new ArrayList<>(paths), openTab, zipFile, entryPath, javaMode);
        }
    }

    @Override
    public File assembleMiniDex(File smaliDir, int apiLevel, @Nullable APKLogger logger)
            throws IOException {
        return FastDexPatch.assembleMiniDex(null, smaliDir, apiLevel, logger);
    }

    private final NativeReFacade nativeReFacade = new DefaultNativeReFacade();

    @Override
    public NativeReFacade nativeRe() {
        return nativeReFacade;
    }

    @Override
    public void requireSigningAuth(AppCompatActivity activity, SigningCallback callback) {
        SignWrapper.requireAuth(activity, wrapper -> callback.onAuthenticated(new SigningSession() {
            @Override
            public void signApkPreAligned(File inputApk, File output) throws Exception {
                wrapper.signApkPreAligned(inputApk, output);
            }

            @Override
            public void signApkPreAligned(File inputApk, File output, ProgressManager pm,
                                          int startPct, int endPct) throws Exception {
                wrapper.signApkPreAligned(inputApk, output, pm, startPct, endPct);
            }
        }));
    }
}
