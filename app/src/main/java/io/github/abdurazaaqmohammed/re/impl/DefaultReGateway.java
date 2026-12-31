package io.github.abdurazaaqmohammed.re.impl;

import android.content.Context;
import android.content.Intent;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.re.api.ApkSigningApi;
import io.github.abdurazaaqmohammed.re.api.ApkInspectionApi;
import io.github.abdurazaaqmohammed.re.api.ArscTranslationService;
import io.github.abdurazaaqmohammed.re.api.ArscWriteBackService;
import io.github.abdurazaaqmohammed.re.api.DexSanitizeService;
import io.github.abdurazaaqmohammed.re.api.TranslationExportService;
import io.github.abdurazaaqmohammed.re.api.DexDecompiler;
import io.github.abdurazaaqmohammed.re.api.DexToolsFacade;
import io.github.abdurazaaqmohammed.re.api.ElfSaveService;
import io.github.abdurazaaqmohammed.re.api.ElfStructureService;
import io.github.abdurazaaqmohammed.re.api.FridaGadgetApi;
import io.github.abdurazaaqmohammed.re.api.JasmTools;
import io.github.abdurazaaqmohammed.re.api.JsonTranslationService;
import io.github.abdurazaaqmohammed.re.api.ReContract;
import io.github.abdurazaaqmohammed.re.api.NativeReFacade;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTextActivity;
import io.github.abdurazaaqmohammed.re.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.re.apk.Il2CppDumperUtil;
import io.github.abdurazaaqmohammed.re.apk.JiaguDumpEngine;
import io.github.abdurazaaqmohammed.re.apk.JiaguUnpackEngine;
import io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetPatcher;
import io.github.abdurazaaqmohammed.re.api.FridaConfig;
import io.github.abdurazaaqmohammed.re.dex.DexTools;
import io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTranslationActivity;

/**
 * Default in-module gateway: the domain and the host ship in the same APK, so
 * the implementation forwards to the domain classes directly. When a future
 * extraction (Gradle module, split APK, pack) moves {@code re/} behind a real
 * boundary, only this class changes — the host call-sites and the interface do
 * not.
 */
final class DefaultReGateway implements ReGateway {

    private volatile JasmTools jasmTools;
    private volatile DexDecompiler dexDecompiler;
    private volatile ArscTranslationService arscTranslationService;
    private volatile JsonTranslationService jsonTranslationService;
    private volatile ArscWriteBackService arscWriteBackService;
    private volatile DexSanitizeService dexSanitizeService;
    private volatile TranslationExportService translationExportService;
    private volatile ApkSigningApi apkSigningApi;
    private volatile ApkInspectionApi apkInspectionApi;
    private volatile FridaGadgetApi fridaGadgetApi;
    private volatile ElfSaveService elfSaveService;
    private volatile ElfStructureService elfStructureService;

    @Override
    public ApkSigningApi apkSigningApi() {
        if (apkSigningApi == null) apkSigningApi = new ApkSigningApiImpl();
        return apkSigningApi;
    }

    @Override
    public ApkInspectionApi apkInspectionApi() {
        if (apkInspectionApi == null) apkInspectionApi = new ApkInspectionApiImpl();
        return apkInspectionApi;
    }

    @Override
    public ArscTranslationService arscTranslationService() {
        if (arscTranslationService == null) arscTranslationService = new ArscTranslationServiceImpl();
        return arscTranslationService;
    }

    @Override
    public JsonTranslationService jsonTranslationService() {
        if (jsonTranslationService == null) jsonTranslationService = new JsonTranslationServiceImpl();
        return jsonTranslationService;
    }

    @Override
    public ArscWriteBackService arscWriteBackService() {
        if (arscWriteBackService == null) arscWriteBackService = new ArscWriteBackServiceImpl();
        return arscWriteBackService;
    }

    public TranslationExportService translationExportService() {
        if (translationExportService == null) {
            translationExportService = new TranslationExportServiceImpl();
        }
        return translationExportService;
    }

    public DexSanitizeService dexSanitizeService() {
        if (dexSanitizeService == null) dexSanitizeService = new DexSanitizeServiceImpl();
        return dexSanitizeService;
    }

    @Override
    public FridaGadgetApi fridaGadgetApi() {
        if (fridaGadgetApi == null) fridaGadgetApi = new FridaGadgetApiImpl();
        return fridaGadgetApi;
    }

    @Override
    public ElfSaveService elfSaveService() {
        if (elfSaveService == null) elfSaveService = new ElfSaveServiceImpl();
        return elfSaveService;
    }

    @Override
    public ElfStructureService elfStructureService() {
        if (elfStructureService == null) elfStructureService = new ElfStructureServiceImpl();
        return elfStructureService;
    }

    @Override
    public DexDecompiler dexDecompiler() {
        DexDecompiler d = dexDecompiler;
        if (d == null) {
            synchronized (this) {
                d = dexDecompiler;
                if (d == null) {
                    d = new io.github.abdurazaaqmohammed.re.dex.DexDecompilerImpl();
                    dexDecompiler = d;
                }
            }
        }
        return d;
    }

    @Override
    public JasmTools jasmTools() {
        JasmTools tools = jasmTools;
        if (tools == null) {
            synchronized (this) {
                tools = jasmTools;
                if (tools == null) {
                    tools = new io.github.abdurazaaqmohammed.re.jasm.JasmToolsImpl();
                    jasmTools = tools;
                }
            }
        }
        return tools;
    }

    @Override
    @Nullable
    public Intent nativeReIntent(Context context, File file, @Nullable File originalFile,
                                 @Nullable File archive, @Nullable String entry) {
        if (file == null) return null;
        File orig = originalFile != null ? originalFile : file;
        File stagedArchive = archive != null ? archive
                : DexTools.archiveForStagedFile(orig.getPath());
        io.github.abdurazaaqmohammed.re.api.ReHost host =
                io.github.abdurazaaqmohammed.re.api.ReHostHolder.host();
        if (host != null) return host.nativeReIntentForFile(file, orig, stagedArchive, entry);
        return null;
    }

    @Override
    @Nullable
    public Intent soEditorIntent(Context context, File file, @Nullable File originalFile,
                                 @Nullable File archive, @Nullable String entry) {
        if (file == null) return null;
        File orig = originalFile != null ? originalFile : file;
        File stagedArchive = archive != null ? archive
                : DexTools.archiveForStagedFile(orig.getPath());
        io.github.abdurazaaqmohammed.re.api.ReHost host =
                io.github.abdurazaaqmohammed.re.api.ReHostHolder.host();
        if (host == null) return null;
        return host.soEditorIntentForFile(file, orig, stagedArchive, entry, -1L);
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
        io.github.abdurazaaqmohammed.re.api.ReHost host =
                io.github.abdurazaaqmohammed.re.api.ReHostHolder.host();
        if (host == null) return null;
        return host.arscEditorIntentForFile(context, mode, arscFile, apkFile, entryPath, sourceFilePath);
    }

    @Override
    @Nullable
    public Intent compareDexIntent(Context context, File file) {
        if (file == null) return null;
        io.github.abdurazaaqmohammed.re.api.ReHost host =
                io.github.abdurazaaqmohammed.re.api.ReHostHolder.host();
        if (host != null) return host.dexCompareIntentForFile(file);
        return null;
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
        io.github.abdurazaaqmohammed.re.api.ReHost host =
                io.github.abdurazaaqmohammed.re.api.ReHostHolder.host();
        if (host != null) host.showFlutterToolsDialog(activity, libFile, fileName);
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
        }, new DexDialogApiImpl(capabilities, pane1));
        return new DexToolsFacadeImpl(dex);
    }

    @Override
    public io.github.abdurazaaqmohammed.re.api.ApkSignatureToolsBridge newApkSignatureTools(ReHost host, io.github.abdurazaaqmohammed.ui.common.util.DialogUtil dialogUtil, io.github.abdurazaaqmohammed.ui.common.util.UIHelper uiHelper, boolean pane1) {
        return new io.github.abdurazaaqmohammed.re.api.ApkSignatureToolsBridge(host, dialogUtil, uiHelper, pane1);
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

    @Override
    public void discardMinimizedSession(Intent intent) {
        try {
            ArscTextActivity.discardSession(intent);
        } catch (RuntimeException ignored) {
        }
    }

    private final NativeReFacade nativeReFacade = new DefaultNativeReFacade();

    @Override
    public NativeReFacade nativeRe() {
        return nativeReFacade;
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader arscDataLoader() {
        return new io.github.abdurazaaqmohammed.re.apk.ArscData.ArscDataLoaderImpl();
    }


    @Override
    public io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallAnalysisPort apkExtractInstallAnalysisPort(android.content.Context context) {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.extract.ApkInstallAnalysisBridge(context);
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAbiRules apkOptAbiRules() {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.optimize.ApkOptAbiBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDeepOptimizePort apkOptDeepOptimize(android.content.Context context) {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.optimize.ApkOptDeepOptimizeBridge(context);
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProtectionInspectPort apkOptProtectionInspect() {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.optimize.ApkOptProtectionInspectBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkDeepOptimizeTools apkToolsDeepOptimize(android.content.Context context) {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.misc.ApkDeepOptimizeToolsBridge(context);
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkDexPatchTools apkToolsDexPatch() {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.misc.ApkDexPatchToolsBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkFridaTools apkToolsFrida(android.content.Context context) {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.misc.ApkFridaToolsBridge(context);
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkIl2CppTools apkToolsIl2Cpp(android.content.Context context) {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.misc.ApkIl2CppToolsBridge(context);
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkLogInjectTools apkToolsLogInject() {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.misc.ApkLogInjectToolsBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkNativeLibTools apkToolsNativeLib() {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.misc.ApkNativeLibToolsBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkPrivacyTools apkToolsPrivacy() {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.misc.ApkPrivacyToolsBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkResGuardTools apkToolsResGuard() {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.misc.ApkResGuardToolsBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkSecurityInspection apkToolsSecurityInspection() {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.misc.ApkSecurityInspectionBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkSigningTools apkToolsSigning(android.content.Context context) {
        return new io.github.abdurazaaqmohammed.re.impl.apktools.misc.ApkSigningToolsBridge(context);
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.compare.arsc.ArscComparePort compareArscDiff() {
        return new io.github.abdurazaaqmohammed.re.impl.compare.ArscCompareBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.compare.axml.AxmlComparePort compareAxmlDiff() {
        return new io.github.abdurazaaqmohammed.re.impl.compare.AxmlCompareBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.compare.dex.DexComparePort compareDexDiff() {
        return new io.github.abdurazaaqmohammed.re.impl.compare.DexCompareBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.compare.dex.DexExportPort compareDexExport() {
        return new io.github.abdurazaaqmohammed.re.impl.compare.DexExportBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.compare.elf.ElfComparePort compareElfDiff() {
        return new io.github.abdurazaaqmohammed.re.impl.compare.ElfCompareBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.compare.hex.HexComparePort compareHexDiff() {
        return new io.github.abdurazaaqmohammed.re.impl.compare.HexCompareBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.compare.text.TextComparePort compareTextDiff(android.content.Context context) {
        return new io.github.abdurazaaqmohammed.re.impl.compare.TextCompareBridge(context);
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.compare.zip.ZipComparePort compareZipDiff() {
        return new io.github.abdurazaaqmohammed.re.impl.compare.ZipCompareBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.mcp.tools.McpApkSignPort mcpToolApkSign(android.content.Context context) {
        return new io.github.abdurazaaqmohammed.re.impl.mcp.McpApkSignBridge(context);
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.mcp.tools.McpApkSignaturePort mcpToolApkSignature() {
        return new io.github.abdurazaaqmohammed.re.impl.mcp.McpApkSignatureBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.mcp.tools.McpJiaguToolPort mcpToolJiagu(android.content.Context context) {
        return new io.github.abdurazaaqmohammed.re.impl.mcp.McpJiaguToolBridge(context);
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.viewer.bytecode.BytecodeInspectPort viewerReBytecodePort() {
        return new io.github.abdurazaaqmohammed.re.impl.viewers.BytecodeInspectBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort viewerReDexBrowsePort(android.content.Context context) {
        return new io.github.abdurazaaqmohammed.re.impl.viewers.DexBrowseBridge(context);
    }

    @Override
    public io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort viewerReNativeInspectPort() {
        return new io.github.abdurazaaqmohammed.re.impl.viewers.NativeInspectBridge();
    }

    @Override
    public io.github.abdurazaaqmohammed.re.api.TextTranslationDocument parseXmlTranslation(String rawXml) {
        return io.github.abdurazaaqmohammed.re.translation.XmlTranslationEngine.parse(rawXml);
    }

    @Override
    public io.github.abdurazaaqmohammed.re.api.ApkXmlTranslationDoc scanApkXmlTranslation(
            File apkFile,
            io.github.abdurazaaqmohammed.util.io.TransferControl control) throws IOException {
        return io.github.abdurazaaqmohammed.re.translation.ApkAxmlTranslationEngine.scan(apkFile, control);
    }

    @Override
    public List<String> jiaguInstalledPackages(Context context) {
        return JiaguDumpEngine.installedPackages(context);
    }

    @Override
    public boolean jiaguValidPackage(String pkg) {
        return JiaguDumpEngine.isValidPackage(pkg);
    }

    @Override
    public File jiaguLatestDump(Context context, String pkg) {
        return JiaguDumpEngine.latestDump(context, pkg);
    }

    @Override
    public boolean jiaguIsProtected(File apk) {
        return JiaguUnpackEngine.isJiagu(apk);
    }

    @Override
    public File jiaguDump(Context context, String pkg, int waitSec,
                          io.github.abdurazaaqmohammed.re.api.ReGateway.JiaguLogSink sink) throws Exception {
        return JiaguDumpEngine.dump(context, pkg, waitSec, sink::log);
    }

    @Override
    public File jiaguRebuild(Context context, File apk, File dumpDir,
                             io.github.abdurazaaqmohammed.re.api.ReGateway.JiaguLogSink sink) throws Exception {
        return JiaguDumpEngine.rebuild(context, apk, dumpDir, sink::log);
    }

    @Override
    public io.github.abdurazaaqmohammed.re.api.ReGateway.JiaguManifest jiaguDecodeManifest(File apk) throws Exception {
        return new io.github.abdurazaaqmohammed.re.api.ReGateway.JiaguManifest(
                JiaguUnpackEngine.decodeManifest(apk).entries);
    }

    @Override
    public String jiaguManifestAttr(io.github.abdurazaaqmohammed.re.api.ReGateway.JiaguManifest manifest,
                                    String attr) {
        return JiaguUnpackEngine.manifestAttr(manifest.entries, attr);
    }

    @Override
    public io.github.abdurazaaqmohammed.re.api.ReGateway.JiaguUnpackResult jiaguUnpack(
            Context context, File apk, List<File> dumpDexes, APKLogger logger) throws Exception {
        JiaguUnpackEngine.Result result = JiaguUnpackEngine.unpack(context, apk, dumpDexes, logger);
        return new io.github.abdurazaaqmohammed.re.api.ReGateway.JiaguUnpackResult(result.apk, result.log);
    }

    @Override
    public List<io.github.abdurazaaqmohammed.re.api.ReGateway.Il2CppTarget> il2CppListTargets(
            Context context, File apkFile) {
        List<io.github.abdurazaaqmohammed.re.api.ReGateway.Il2CppTarget> targets = new ArrayList<>();
        for (Il2CppDumperUtil.Target t : Il2CppDumperUtil.listTargets(context, apkFile)) {
            targets.add(new io.github.abdurazaaqmohammed.re.api.ReGateway.Il2CppTarget(
                    t.className, t.kind));
        }
        return targets;
    }

    @Override
    public List<String> fridaGadgetAbis(File apkFile) throws IOException {
        return FridaGadgetPatcher.gadgetAbis(apkFile);
    }

    @Override
    public boolean fridaHasNativeLibDir(File apkFile) {
        return FridaGadgetPatcher.hasNativeLibDir(apkFile);
    }

    @Override
    public File fridaPatchApk(Context context, File apkFile, List<String> abis,
                              String targetClass, FridaConfig config, APKLogger logger) throws Exception {
        return FridaGadgetPatcher.patchApk(context, apkFile, abis, targetClass, config, logger);
    }

}
