package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;
import android.content.Intent;

import com.reandroid.apk.APKLogger;

import com.apk.axml.serializableItems.XMLEntry;

import java.io.File;
import java.io.IOException;
import java.util.List;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;


/**
 * The seam between the host application (file manager shell) and the
 * reverse-engineering domain (`re/`). This is the only symbol host code may
 * import from the domain — see {@code docs/DOMAIN_BOUNDARIES_PLAN.md} and
 * {@code ArchRulesTest}.
 *
 * <p>Intent-returning methods (or {@code null} when the domain does not
 * handle the request) instead of {@code startActivity} calls keep the host in
 * control of result codes and {@code startActivityForResult} flows — the
 * request code ({@link ReContract#REQUEST_CODE_MODIFIED_FILE}) and the
 * archive-update handling stay host-owned, so adopting the gateway is a
 * zero-behavior change.</p>
 *
 * <p>Implementations live inside the domain and are bound in
 * {@link ReGatewayHolder} by the application's composition root.</p>
 */
public interface ReGateway {

    /** Intent opening the native RE tool, or {@code null} when unavailable. */
    @Nullable
    Intent nativeReIntent(Context context, File file, @Nullable File originalFile,
                          @Nullable File archive, @Nullable String entry);

    /** Intent opening the SO editor, or {@code null} when unavailable. */
    @Nullable
    Intent soEditorIntent(Context context, File file, @Nullable File originalFile,
                          @Nullable File archive, @Nullable String entry);

    /**
     * Intent opening the dex translation screen for an extracted
     * {@code resources.arsc}, or {@code null} when unavailable.
     */
    @Nullable
    Intent arscTranslationIntent(Context context, File arscFile, @Nullable File apkFile,
                                 @Nullable String entryPath, @Nullable String sourceFilePath);

    /**
     * Intent opening the ARSC editor family in {@code mode} (one of the
     * {@link ReContract#ARSC_MODE_*} values), or {@code null} when the mode is
     * unknown or the screen unavailable.
     */
    @Nullable
    Intent arscEditorIntent(Context context, String mode, File arscFile, @Nullable File apkFile,
                            @Nullable String entryPath, @Nullable String sourceFilePath);

    /** Intent opening the dex comparison tool, or {@code null} when unavailable. */
    @Nullable
    Intent compareDexIntent(Context context, File file);

    /**
     * Archive an edited staged file was originally extracted from, or
     * {@code null} when the path does not belong to a staging directory.
     */
    @Nullable
    File archiveForStagedFile(String stagedPath);

    /** Bytecode (jasm) editing API used by the bytecode editor screens. */
    JasmTools jasmTools();

    /** Java decompilation API used by the dex editor screens. */
    DexDecompiler dexDecompiler();

    /** ARSC config translation API used by translation screens. */
    ArscTranslationService arscTranslationService();

    /** JSON translation document parser used by translation screens. */
    JsonTranslationService jsonTranslationService();

    /** ARSC write-back API used by translation screens. */
    ArscWriteBackService arscWriteBackService();

    /** ELF patch-apply and safe-save API used by the SO editor screens. */
    ElfSaveService elfSaveService();

    /** ELF structure inspection API used by the SO editor screens. */
    ElfStructureService elfStructureService();

    /** APK string export API used by the translation export screen. */
    TranslationExportService translationExportService();

    /** Low-level DEX sanitization API used by the business engines. */
    DexSanitizeService dexSanitizeService();

    /** Frida gadget engine bundle API used by the download dialogs. */
    FridaGadgetApi fridaGadgetApi();

    /** APK signing and keystore API. */
    ApkSigningApi apkSigningApi();

    /** APK signature verification and protection inspection API. */
    ApkInspectionApi apkInspectionApi();

    /**
     * Pre-extracts every dex from {@code zipFile} into a work directory and
     * returns an awaitable handle, or {@code null} when the domain is
     * unavailable. Used by the ARSC-to-dex editor switch flow.
     */
    @Nullable
    DexPreExtractHandle preExtractAllDex(Context context, File zipFile, boolean force);

    /** Shows the Flutter library analysis dialog for {@code libFile}. */
    void showFlutterToolsDialog(android.app.Activity activity, File libFile, String fileName);

    /**
     * Builds the dex tool-session facade the host drives from its file
     * operations helper, or {@code null} when the domain is unavailable.
     * The host capability slice ({@link ReHost}) is supplied by the caller.
     */
    @Nullable
    DexToolsFacade newDexTools(android.content.Context host, ReHost capabilities,
                               boolean pane1, DexToolsFacade.OpenWith openWith);

    /**
     * Signature tool workflows bound to one host pane. The gateway
     * implementation constructs the seam type, so host code never calls
     * its constructor.
     */
    ApkSignatureToolsBridge newApkSignatureTools(ReHost host, DialogUtil dialogUtil,
                                                 UIHelper uiHelper, boolean pane1);

    /** Assembles a smali directory into a temporary mini DEX file. */
    File assembleMiniDex(File smaliDir, int apiLevel, @Nullable APKLogger logger)
            throws IOException;

    /**
     * Discards the retained domain session of a detached minimized editor
     * entry.
     */
    void discardMinimizedSession(Intent intent);


    /** Awaitable result of {@link #preExtractAllDex}. */
    interface DexPreExtractHandle {
        /** Blocks until extraction finishes (or fails). */
        void await() throws InterruptedException;

        /** Waits up to {@code timeout} for extraction to finish; returns {@code true} if finished. */
        default boolean await(long timeout, java.util.concurrent.TimeUnit unit) throws InterruptedException {
            await();
            return true;
        }

        /** Number of DEX files extracted so far. */
        default int extracted() {
            return 0;
        }

        /** Total DEX files discovered for extraction, or 0 if not yet known. */
        default int total() {
            return 0;
        }

        /** Error message when extraction failed, {@code null} on success. */
        @Nullable
        String error();

        /** Directory holding the extracted dex files. */
        File outputDir();
    }

    /** Domain facade for native ELF / Dart AOT / CFG / decompiler analysis. */
    NativeReFacade nativeRe();

    io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader arscDataLoader();

    io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallAnalysisPort apkExtractInstallAnalysisPort(android.content.Context context);

    io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAbiRules apkOptAbiRules();

    io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDeepOptimizePort apkOptDeepOptimize(android.content.Context context);

    io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProtectionInspectPort apkOptProtectionInspect();

    io.github.abdurazaaqmohammed.domain.apk.tools.ApkDeepOptimizeTools apkToolsDeepOptimize(android.content.Context context);

    io.github.abdurazaaqmohammed.domain.apk.tools.ApkDexPatchTools apkToolsDexPatch();

    io.github.abdurazaaqmohammed.domain.apk.tools.ApkFridaTools apkToolsFrida(android.content.Context context);

    io.github.abdurazaaqmohammed.domain.apk.tools.ApkIl2CppTools apkToolsIl2Cpp(android.content.Context context);

    io.github.abdurazaaqmohammed.domain.apk.tools.ApkLogInjectTools apkToolsLogInject();

    io.github.abdurazaaqmohammed.domain.apk.tools.ApkNativeLibTools apkToolsNativeLib();

    io.github.abdurazaaqmohammed.domain.apk.tools.ApkPrivacyTools apkToolsPrivacy();

    io.github.abdurazaaqmohammed.domain.apk.tools.ApkResGuardTools apkToolsResGuard();

    io.github.abdurazaaqmohammed.domain.apk.tools.ApkSecurityInspection apkToolsSecurityInspection();

    io.github.abdurazaaqmohammed.domain.apk.tools.ApkSigningTools apkToolsSigning(android.content.Context context);

    io.github.abdurazaaqmohammed.domain.compare.arsc.ArscComparePort compareArscDiff();

    io.github.abdurazaaqmohammed.domain.compare.axml.AxmlComparePort compareAxmlDiff();

    io.github.abdurazaaqmohammed.domain.compare.dex.DexComparePort compareDexDiff();

    io.github.abdurazaaqmohammed.domain.compare.dex.DexExportPort compareDexExport();

    io.github.abdurazaaqmohammed.domain.compare.elf.ElfComparePort compareElfDiff();

    io.github.abdurazaaqmohammed.domain.compare.hex.HexComparePort compareHexDiff();

    io.github.abdurazaaqmohammed.domain.compare.text.TextComparePort compareTextDiff(android.content.Context context);

    io.github.abdurazaaqmohammed.domain.compare.zip.ZipComparePort compareZipDiff();

    io.github.abdurazaaqmohammed.domain.mcp.tools.McpApkSignPort mcpToolApkSign(android.content.Context context);

    io.github.abdurazaaqmohammed.domain.mcp.tools.McpApkSignaturePort mcpToolApkSignature();

    io.github.abdurazaaqmohammed.domain.mcp.tools.McpJiaguToolPort mcpToolJiagu(android.content.Context context);

    io.github.abdurazaaqmohammed.domain.viewer.bytecode.BytecodeInspectPort viewerReBytecodePort();

    io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort viewerReDexBrowsePort(android.content.Context context);

    io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort viewerReNativeInspectPort();

    TextTranslationDocument parseXmlTranslation(String rawXml);

    ApkXmlTranslationDoc scanApkXmlTranslation(
            File apkFile,
            io.github.abdurazaaqmohammed.util.io.TransferControl control) throws IOException;

    /** Package names of the installed apps, for the jiagu dumper picker. */
    List<String> jiaguInstalledPackages(Context context);

    /** True when {@code pkg} looks like a safe dump target. */
    boolean jiaguValidPackage(String pkg);

    /** Latest jiagu dump output directory for {@code pkg}, or {@code null}. */
    @Nullable
    File jiaguLatestDump(Context context, String pkg);

    /** True when {@code apk} carries the jiagu stub marker. */
    boolean jiaguIsProtected(File apk);

    /** Dumps the dex files of a running jiagu-protected app; engine-owned flow. */
    File jiaguDump(Context context, String pkg, int waitSec, JiaguLogSink sink) throws Exception;

    /** Rebuilds an installable APK from an original APK plus a dump directory. */
    File jiaguRebuild(Context context, File apk, File dumpDir, JiaguLogSink sink) throws Exception;

    /** Decoded manifest view of {@code apk}, for the jiagu probe. */
    JiaguManifest jiaguDecodeManifest(File apk) throws Exception;

    /** Reads one attribute from a decoded jiagu manifest, or {@code null}. */
    @Nullable
    String jiaguManifestAttr(JiaguManifest manifest, String attr);

    /** Unpacks a jiagu APK over a dump directory; engine-owned flow. */
    JiaguUnpackResult jiaguUnpack(Context context, File apk, List<File> dumpDexes,
                                  APKLogger logger) throws Exception;

    /** Supported gadget ABIs present in {@code apkFile}. */
    List<String> fridaGadgetAbis(File apkFile) throws IOException;

    /** True when {@code apkFile} still ships native gadget libraries. */
    boolean fridaHasNativeLibDir(File apkFile);

    /** Patches {@code apkFile} with the frida gadget over the chosen ABIs. */
    File fridaPatchApk(Context context, File apkFile, List<String> abis,
                       String targetClass, FridaConfig config, APKLogger logger) throws Exception;

    /** Progress sink for the jiagu dump and rebuild flows. */
    interface JiaguLogSink {

        /** Receives one progress or log line. */
        void log(String line);
    }

    /** Manifest entries of a decoded APK manifest (jiagu probe view). */
    final class JiaguManifest {

        /** AXML entries of the manifest, or {@code null} when absent. */
        public final List<XMLEntry> entries;

        /** Wraps the engine decode result. */
        public JiaguManifest(@Nullable List<XMLEntry> entries) {
            this.entries = entries;
        }
    }

    /** Result view of {@link #jiaguUnpack}. */
    final class JiaguUnpackResult {

        /** Rebuilt APK, or {@code null} when the run failed. */
        @Nullable
        public final File apk;

        /** Engine log lines of the run. */
        public final List<String> log;

        /** Wraps the engine unpack result. */
        public JiaguUnpackResult(@Nullable File apk, List<String> log) {
            this.apk = apk;
            this.log = log;
        }
    }

    /** An IL2CPP launch target for the frida gadget dialog. */
    final class Il2CppTarget {

        /** The manifest application class. */
        public static final int TARGET_APPLICATION = 0;
        /** An activity with a MAIN/LAUNCHER intent filter. */
        public static final int TARGET_LAUNCHER = 1;
        /** An activity that looks like the Unity/IL2CPP entry point. */
        public static final int TARGET_UNITY = 2;
        /** Any other activity. */
        public static final int TARGET_ACTIVITY = 3;

        /** The target class name. */
        public final String className;

        /** One of the {@code TARGET_*} values. */
        public final int kind;

        /** Wraps the engine target. */
        public Il2CppTarget(String className, int kind) {
            this.className = className;
            this.kind = kind;
        }

        @Override
        public String toString() {
            return className;
        }
    }

    /** Lists IL2CPP launch targets of the APK for the frida gadget dialog. */
    List<Il2CppTarget> il2CppListTargets(Context context, File apkFile);
}
