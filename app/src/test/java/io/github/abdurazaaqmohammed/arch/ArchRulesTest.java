package io.github.abdurazaaqmohammed.arch;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Import-boundary gate for the domain rules recorded in
 * {@code docs/DOMAIN_BOUNDARIES_PLAN.md}. Plain source scan — no Android, no
 * new dependencies — so it runs in the existing PR CI as a plain unit test.
 *
 * <p>Rule 1 (outside → re/): code outside the reverse-engineering domain may
 * reference only {@code re.api.*}. Every other {@code re.*} reference counts —
 * imports and inline or string (reflection) fully qualified names alike. The
 * in-module gateway implementation lives under {@code re/impl}, which counts
 * as inside.</p>
 *
 * <p>Rule 2 (re/ → outside): the domain may not reference the host shell
 * ({@code ui.main}, {@code feature.files}, {@code ui.viewer},
 * {@code feature.system}) or {@code feature.apk}. Shared layers
 * ({@code ui.common}, {@code ui.editor}, {@code util}, {@code data},
 * {@code domain}, {@code privilege}, {@code plugins}) stay legal; screens due
 * to relocate into the domain in later batches are allow-listed until their
 * move lands.</p>
 *
 * <p>The allow-lists below are exact-pair ratchets
 * ({@code source/file/Path.java -> fully.qualified.Target}): a live violation
 * must match exactly one entry, and an entry that no longer matches any live
 * violation fails the test. Prune every stale entry in the same PR that
 * resolves the edge. Each entry names its resolving batch per
 * docs/ARCH_ROLLOUT_PLAN.md}. Seed the lists only from a fresh scan of
 * the current tree — never from the stale counts in the plan documents.
 *
 * <p>Central-UI ratchets (UI-centralization W1, seeded 2026-12-26): the
 * {@code featureNoMainUi}, {@code featureNoUiMainImports} and
 * {@code uiCommonIndependent} tests below freeze the current
 * {@code feature/} + {@code mcp/} + {@code re/} main-UI surface, the
 * {@code ui.main} imports of those trees, and the upward leaks of
 * {@code ui/common}. Entries go stale as the cleanup lanes land; the
 * integrator prunes them.</p>
 */
public class ArchRulesTest {

    /** Root of the main source tree, resolved relative to the checkout. */
    private static final Path SRC = findSrcRoot();

    /**
     * Rule 1 exceptions — outside files that still reference re-internal
     * classes. Each entry must disappear in the batch named in its comment.
     */
    private static final List<String> RULE1_ALLOWED = List.of(
            // ---- permanent composition root (never resolves; sole impl-aware
            // call site, standard DI wiring) ----
            "io/github/ratul/topactivity/App.java -> io.github.abdurazaaqmohammed.re.impl.DefaultReGateway",
            // ---- W1 upward edges (util/ + data/ consume re/ downward is
            // illegal; flips to re.api.ReGateway) ----
            "io/github/abdurazaaqmohammed/data/prefs/MinimizedEditors.java -> io.github.abdurazaaqmohammed.re.apk.ArscTextActivity",
            "io/github/abdurazaaqmohammed/util/io/RenameUtil.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/util/misc/ToastInjectorUtil.java -> io.github.abdurazaaqmohammed.re.apk.FastDexPatch",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.apk.ArscEditorActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.apk.ArscEditorPlusActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.apk.ArscTextActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.arm64.Arm64DisassemblerActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.compare.CompareAxmlActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.compare.CompareDexActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.compare.CompareHexActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.compare.CompareTextActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.translation.ArscTranslationActivity",
            // ---- W2 ReHost inversion (MainActivity direct uses) ----
            "io/github/abdurazaaqmohammed/ui/main/MainActivity.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            // ---- W3 apkkit api reroute (feature.apk / feature.system /
            // ui.editor / ui.main consumers flip to the apkkit api) ----
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java -> io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector",
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo",
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2ApkSpecs.java -> io.github.abdurazaaqmohammed.re.apk.deepopt.AbiFilter",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2OptimizeDialog.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2Optimizer.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2Optimizer.java -> io.github.abdurazaaqmohammed.re.apk.deepopt.AbiFilter",
            "io/github/abdurazaaqmohammed/feature/apk/ApkBatchTools.java -> io.github.abdurazaaqmohammed.re.compare.CompareArscDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkBatchTools.java -> io.github.abdurazaaqmohammed.re.compare.CompareDexOptionsDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkBatchTools.java -> io.github.abdurazaaqmohammed.re.compare.CompareZipDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkEditorSwitcher.java -> io.github.abdurazaaqmohammed.re.apk.ArscEditorPlusActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.ApkDeepOptimizer",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignatureTools",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.FastDexPatch",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.Il2CppDumperUtil",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.JiaguUnpackDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.NativeLibPatcher",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.ResGuardObfuscator",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.SignatureInfoDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.loginjection.LogInjectionDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.privacy.PrivacyAuditDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.dex.DexTools",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.dex.JadxDecompileHelper",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoLoader.java -> io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoLoader.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInstallAnalysis.java -> io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInstallAnalysis.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInstallAnalysis.java -> io.github.abdurazaaqmohammed.re.apk.SecurityScanReport",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizeDialog.java -> io.github.abdurazaaqmohammed.re.apk.ApkDeepOptimizer",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizeDialog.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizer.java -> io.github.abdurazaaqmohammed.re.apk.deepopt.RepackUtil",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOverlayTools.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/ApkResultHandler.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignaturePreserver",
            "io/github/abdurazaaqmohammed/feature/apk/ApkResultHandler.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/AppDetailsDialog.java -> io.github.abdurazaaqmohammed.re.apk.SignatureInfoDialog",
            "io/github/abdurazaaqmohammed/feature/apk/InstallInfoDialog.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo",
            "io/github/abdurazaaqmohammed/feature/apk/InstallInfoDialog.java -> io.github.abdurazaaqmohammed.re.apk.SecurityScanReport",
            "io/github/abdurazaaqmohammed/feature/apk/MergeUtil.java -> io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector",
            "io/github/abdurazaaqmohammed/feature/apk/MergeUtil.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/OverlayInjectorUtil.java -> io.github.abdurazaaqmohammed.re.apk.FastDexPatch",
            "io/github/abdurazaaqmohammed/feature/apk/flutter/FlutterToolsDialog.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/system/FridaConsoleActivity.java -> io.github.abdurazaaqmohammed.re.apk.frida.FridaConfig",
            "io/github/abdurazaaqmohammed/feature/system/FridaConsoleActivity.java -> io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetPatcher",
            "io/github/abdurazaaqmohammed/feature/system/FridaConsoleActivity.java -> io.github.abdurazaaqmohammed.re.apk.frida.FridaModuleDialog",
            "io/github/abdurazaaqmohammed/feature/system/ToolLauncher.java -> io.github.abdurazaaqmohammed.re.apk.JiaguDumpDialog",
            "io/github/abdurazaaqmohammed/feature/system/ToolLauncher.java -> io.github.abdurazaaqmohammed.re.ui.NativeReActivity",
            "io/github/abdurazaaqmohammed/ui/editor/ArscResourceLanguage.java -> io.github.abdurazaaqmohammed.re.apk.ArscResourceText",
            "io/github/abdurazaaqmohammed/ui/editor/TextEditorActivity.java -> io.github.abdurazaaqmohammed.re.apk.ManifestPermissionCommenter",
            "io/github/abdurazaaqmohammed/ui/editor/UnifiedEditorFragment.java -> io.github.abdurazaaqmohammed.re.apk.ArscTextActivity",
            "io/github/abdurazaaqmohammed/ui/editor/UnifiedEditorFragment.java -> io.github.abdurazaaqmohammed.re.dex.DexControlFlowCleaner",
            "io/github/abdurazaaqmohammed/ui/main/ApkManifestEditor.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/ui/main/ApkToolsHandler.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignatureTools",
            "io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareArscDialog",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareAxmlActivity",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareDexOptionsDialog",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareHexActivity",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareTextActivity",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareZipDialog",
            "io/github/abdurazaaqmohammed/ui/main/SignatureKeyDialog.java -> io.github.abdurazaaqmohammed.re.apk.KeystoreInspector",
            "io/github/abdurazaaqmohammed/ui/main/SignatureKeyDialog.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            // ---- W5 gateway flip (files / viewer / mcp / modder flip to
            // re.api.ReGateway) ----
            "io/github/abdurazaaqmohammed/feature/files/EntryDialogs.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/files/FileOpener.java -> io.github.abdurazaaqmohammed.re.bytecode.ClassFileViewerActivity",
            "io/github/abdurazaaqmohammed/mcp/McpApkTools.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo",
            "io/github/abdurazaaqmohammed/mcp/McpApkTools.java -> io.github.abdurazaaqmohammed.re.apk.JiaguDumpEngine",
            "io/github/abdurazaaqmohammed/mcp/McpApkTools.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/ui/viewer/SharedEntryActivity.java -> io.github.abdurazaaqmohammed.re.compare.CompareDexActivity",
            "modder/hub/dexeditor/activity/DexEditorActivity.java -> io.github.abdurazaaqmohammed.re.dex.DexResourceIdResolver",
            "modder/hub/dexeditor/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.apk.ArscData",
            "modder/hub/dexeditor/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.ArscTranslationActivity",
            "modder/hub/dexeditor/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine",
            "modder/hub/dexeditor/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.DictionaryUiHelper",
            "modder/hub/dexeditor/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.JsonTranslationEngine",
            "modder/hub/dexeditor/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.TranslationBottomBarShortcuts",
            "modder/hub/dexeditor/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.TranslationNoiseFilter",
            "modder/hub/dexeditor/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.TranslationPlaceholderChecker",
            "modder/hub/dexeditor/smali/Smali2Java.java -> io.github.abdurazaaqmohammed.re.dex.JadxLoader",
            "modder/hub/dexeditor/utils/DexBatchExporter.java -> io.github.abdurazaaqmohammed.re.dex.JadxDecompileHelper");

    /**
     * Rule 2 exceptions — domain files still referencing the host shell or
     * {@code feature.apk}. Each entry must disappear in the batch named in its
     * comment.
     */
    private static final List<String> RULE2_ALLOWED = List.of(
            // ---- W2 D1 native move (ElfParser/InstructionDecoder leave
            // feature.apk.nativelib for the shared nativelib/):
            // RESOLVED, ratchet entries pruned 2026-12-26 ----
            // ---- W2 ReHost inversion (MainActivity direct uses): RESOLVED,
            // ratchet entries pruned 2026-12-26 ----
            // ---- W2 D6 (FileIconSpec, MyDrawerLayout, UIHelper move to
            // ui/common): RESOLVED, ratchet entries pruned 2026-12-26 ----
            // ---- W2/D6 (renderer import) ----
            "io/github/abdurazaaqmohammed/re/dex/DexTools.java -> io.github.abdurazaaqmohammed.ui.viewer.ApkDrawableRenderer",
            // ---- W3 D3 (SignatureKeyDialog) ----
            "io/github/abdurazaaqmohammed/re/apk/ApkSignatureTools.java -> io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog",
            // ---- W3 riders (move into the domain or reroute) ----
            "io/github/abdurazaaqmohammed/re/apk/ArscEditorPlusActivity.java -> io.github.abdurazaaqmohammed.feature.apk.ApkEditorSwitcher",
            "io/github/abdurazaaqmohammed/re/apk/Il2CppDumperUtil.java -> io.github.abdurazaaqmohammed.feature.apk.DocumentsProviderInjector",
            "io/github/abdurazaaqmohammed/re/apk/ManifestPermissionCommenter.java -> io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalyzer",
            "io/github/abdurazaaqmohammed/re/apk/SecurityScanReport.java -> io.github.abdurazaaqmohammed.feature.apk.ApkInstallAnalysis",
            "io/github/abdurazaaqmohammed/re/impl/DefaultReGateway.java -> io.github.abdurazaaqmohammed.feature.apk.flutter.FlutterToolsDialog",
            // ---- W5 re-to-files flip (flip to re.api or a port) ----
            "io/github/abdurazaaqmohammed/re/dex/DexCompareEngine.java -> io.github.abdurazaaqmohammed.feature.files.BackupOpenPolicy",
            "io/github/abdurazaaqmohammed/re/dex/DexTools.java -> io.github.abdurazaaqmohammed.feature.files.FileOpener");

    /**
     * Rule 2 bans, in {@code startsWith} form. The trailing dot keeps
     * {@code ui.common} legal (it is not a prefix of {@code ui.main}) and
     * makes {@code feature.apk} cover {@code feature.apk.flutter}.
     */
    private static final List<String> RULE2_BANNED = List.of(
            "io.github.abdurazaaqmohammed.ui.main.",
            "io.github.abdurazaaqmohammed.feature.files.",
            "io.github.abdurazaaqmohammed.ui.viewer.",
            "io.github.abdurazaaqmohammed.feature.system.",
            "io.github.abdurazaaqmohammed.feature.apk.");

    /**
     * Rule A exceptions — {@code feature/}, {@code mcp/} and {@code re/}
     * files that still declare or import a main-UI type. Each entry names
     * its resolving batch ("UI-centralization W1"). Seeded from a fresh
     * scan of the tree at a60e679ea.
     */
    private static final List<String> RULE_A_ALLOWED = List.of(
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2DecompileDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2DecompileDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2OptimizeDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkEditorSwitcher.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkEditorSwitcher.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInstallDialogHelper.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInstallDialogHelper.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkMoreMenuCustomizer.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkMoreMenuCustomizer.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizeDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizeDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOverlayTools.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkProtectDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkResultHandler.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/AppDetailsDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/AppReinstaller.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/DptShellPack.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/DptShellPack.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/InstallInfoDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/InstallInfoDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/InstallUtil.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/flutter/FlutterToolsDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/flutter/FlutterToolsDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/boot/BootInspectManager.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/crypto/FileCryptoActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/crypto/FileCryptoActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/database/h2/H2ViewerActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/database/h2/H2ViewerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/database/kv/KeyValueViewerActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/database/kv/KeyValueViewerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/database/realm/RealmViewerActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/database/realm/RealmViewerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/dumper/PartitionDumperDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/dumper/PartitionDumperDialog.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/feature/dumper/PartitionSafetyGuard.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/dumper/PartitionSafetyGuard.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/AxmlBulkReplaceDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/BatchPermissionsDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/BatchPermissionsDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/BatchTextReplaceDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/BookmarkShortcutDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/BookmarkShortcutDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/BookmarksController.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/BottomBarButtonPickerDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/BottomBarButtonPickerDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/BottomBarShortcutPickerDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/BottomBarShortcutPickerDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/EntryDialogs.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/EntryDialogs.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/FileEncryptionDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/FileOpener.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/FileSearchController.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/FileToolsDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/FtpController.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/MainSettingsActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/files/MultiSelectController.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/OpenWithOrder.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/OpenWithOrder.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/OperationTasksDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/OperationTasksDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/RecycleBinActivity.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/RecycleBinActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/RecycleBinActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/files/RecycleBinDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/RecycleBinDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/RightMenuController.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/RightMenuCustomizer.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/RightMenuCustomizer.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/feature/files/SidebarController.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/SplitDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/files/SplitDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkConnectionsDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/network/SftpServerActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/files/network/SftpServerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/ftp/ProfileHelper.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/hardening/HardeningDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/hardening/HardeningDialog.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/feature/httpserv/HttpFileServerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/lan/LanTransferActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/lan/QuickTransferDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/organizer/OrganizerActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/organizer/OrganizerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/organizer/OrganizerBatchDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/organizer/OrganizerBatchDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/organizer/OrganizerRunDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/organizer/OrganizerRunDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/organizer/RuleEditorActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/payload/PayloadDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/rive/RiveThumbnailRenderer.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/sqlite/SqliteQueryActivity.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/sqlite/SqliteQueryActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/sqlite/SqliteSchemaActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/sqlite/SqliteViewerActivity.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/sqlite/SqliteViewerActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/sqlite/SqliteViewerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/CacheCleaner.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/system/DeadManProtectedRulesDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/system/DeadManProtectedRulesDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/system/DocumentsBrowserActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/FridaConsoleActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/system/FridaConsoleActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/LogcatActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/system/LogcatActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/ProcessMonitorActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/SetEditActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/system/SetEditActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/StorageManagerActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/system/StorageManagerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/SystemImageMountManager.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/system/ToolLauncher.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/system/ToolLauncher.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/feature/system/ToolRunnerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/ToolShortcutActivity.java -> Activity",
            "io/github/abdurazaaqmohammed/feature/system/ToolShortcutActivity.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/system/ToolShortcuts.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/system/ToolsHubActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/system/ToolsHubActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/WifiManagerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/appops/AppOpsActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/appops/AppOpsDetailActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/ocr/ScreenOcrActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/ocr/ScreenOcrService.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/system/shell/CommandShellActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/system/shell/CommandShellActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/system/shell/ShellSafetyGateDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/system/shell/ShellSafetyGateDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/webpreview/integration/WebPreviewActionHandler.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/webpreview/integration/WebPreviewActionHandler.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/webpreview/integration/WebPreviewNavigationHandler.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/webpreview/integration/WebPreviewOpeningDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/webpreview/integration/WebPreviewOpeningDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/webpreview/livecoding/LiveCodeEditor.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/webpreview/livecoding/LiveCodingWorkspace.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/webpreview/livecoding/ProjectFileExplorer.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/webpreview/livecoding/ProjectFileExplorer.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/JavaScriptConsoleActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/JavaScriptConsoleActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/LiveReloadActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/ProjectPreviewActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/ResponsiveInspectorActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/WebPreviewStudioActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/WebPreviewStudioActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/WebPreviewUiHelper.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/WebPreviewUiHelper.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/mcp/McpServerActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/mcp/McpServerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/NativeReLibraries.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/NativeReLibraries.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/api/ReGateway.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/re/apk/ArscConfigUi.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/apk/ArscConfigUi.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/apk/ArscEditorActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/apk/ArscEditorActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/apk/ArscEditorPlusActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/apk/ArscEditorPlusActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/apk/ArscQuerier.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/apk/ArscTextActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/apk/JiaguDumpDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/apk/JiaguDumpDialog.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/re/apk/JiaguUnpackDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/apk/SignWrapper.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/re/apk/SignatureInfoDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/apk/SignatureInfoDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/apk/SignatureInfoDialog.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/re/apk/frida/FridaGadgetPatcher.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/apk/frida/FridaGadgetPatcher.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/apk/frida/FridaModuleDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/apk/frida/FridaModuleDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/apk/loginjection/LogInjectionDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/apk/privacy/PrivacyAuditDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/arm64/Arm64DisassemblerActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/arm64/Arm64DisassemblerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/bytecode/BytecodeViewerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/bytecode/ClassAccessEditActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/bytecode/ClassAccessEditActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/bytecode/ClassAnnotationEditActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/bytecode/ClassAnnotationEditActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/bytecode/ClassFileViewerActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/bytecode/ClassMethodEditActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/compare/CompareAxmlActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/compare/CompareDexActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/compare/CompareDexActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/compare/CompareHexActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/compare/CompareTextActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/compare/CompareTextActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/compare/CompareZipDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/compare/CompareZipDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/dex/DexBrowserActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/dex/DexBrowserActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/dex/DexTools.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/dex/JadxDecompileHelper.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/dex/JadxDecompileHelper.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/re/impl/DefaultReGateway.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/re/translation/ArscTranslationActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/translation/ArscTranslationActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/translation/DictionaryUiHelper.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/translation/DictionaryUiHelper.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/translation/TranslationExportDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/translation/TranslationExportDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/translation/TranslationExportDialog.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/re/ui/CfgDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/ui/CfgDialog.java -> android.app.Dialog",
            "io/github/abdurazaaqmohammed/re/ui/CfgDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/ui/ElfCompareActivity.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/ui/ElfCompareActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/ui/ElfCompareActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/ui/FunctionDetailActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/ui/FunctionDetailActivity.java -> com.google.android.material.bottomsheet.BottomSheetDialog",
            "io/github/abdurazaaqmohammed/re/ui/FunctionDetailActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/ui/FunctionDetailDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/ui/FunctionDetailDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/ui/NativeReActivity.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/ui/NativeReActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/ui/NativeReActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
            "io/github/abdurazaaqmohammed/re/ui/NativeReRowAdapter.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/re/ui/SOEditorActivity.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/re/ui/SOEditorActivity.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity"
    );

    /**
     * Rule B exceptions — {@code feature/}, {@code mcp/} and {@code re/}
     * files that still reference {@code ui.main.*}. Every entry is a
     * pre-existing edge at seed time (2026-12-26); add no new entry.
     * Seeded from a fresh scan of the tree at a60e679ea.
     */
    private static final List<String> RULE_B_ALLOWED = List.of(
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java -> io.github.abdurazaaqmohammed.ui.main.AppRecyclerViewAdapter",
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java -> io.github.abdurazaaqmohammed.ui.main.ExtractOptionAdapter",
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java -> io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2DecompileDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2OptimizeDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkBatchTools.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.ui.main.ApkManifestEditor",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.ui.main.FileIconLoader",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizeDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOverlayTools.java -> io.github.abdurazaaqmohammed.ui.main.ColorWheelView",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOverlayTools.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkProtectDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkResultHandler.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkResultHandler.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/apk/AppDetailsDialog.java -> io.github.abdurazaaqmohammed.ui.main.AppRecyclerViewAdapter",
            "io/github/abdurazaaqmohammed/feature/apk/MergeUtil.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/boot/BootInspectManager.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/dumper/PartitionDumperDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/AxmlBulkReplaceDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/AxmlBulkReplaceDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/BatchTextReplaceDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/BatchTextReplaceDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/BookmarkShortcutDialog.java -> io.github.abdurazaaqmohammed.ui.main.ColorWheelView",
            "io/github/abdurazaaqmohammed/feature/files/BookmarkShortcutDialog.java -> io.github.abdurazaaqmohammed.ui.main.FileIconLoader",
            "io/github/abdurazaaqmohammed/feature/files/BookmarkShortcutDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/BookmarkShortcuts.java -> io.github.abdurazaaqmohammed.ui.main.FileIconArt",
            "io/github/abdurazaaqmohammed/feature/files/BookmarkShortcuts.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/BookmarksController.java -> io.github.abdurazaaqmohammed.ui.main.BookmarksAdapter",
            "io/github/abdurazaaqmohammed/feature/files/BookmarksController.java -> io.github.abdurazaaqmohammed.ui.main.HistoryAdapter",
            "io/github/abdurazaaqmohammed/feature/files/BookmarksController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/BottomBarButtonCatalog.java -> io.github.abdurazaaqmohammed.ui.main.FileMenuOrder",
            "io/github/abdurazaaqmohammed/feature/files/BottomBarFileActionExecutor.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/BottomBarFileActionExecutor.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/BottomBarShortcutCatalog.java -> io.github.abdurazaaqmohammed.ui.main.SidebarAdapter",
            "io/github/abdurazaaqmohammed/feature/files/BottomBarShortcutExecutor.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/EntryDialogs.java -> io.github.abdurazaaqmohammed.ui.main.CopyConflictDialog",
            "io/github/abdurazaaqmohammed/feature/files/EntryDialogs.java -> io.github.abdurazaaqmohammed.ui.main.FileOperationsHelper",
            "io/github/abdurazaaqmohammed/feature/files/EntryDialogs.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/FileEncryptionDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/FileOpener.java -> io.github.abdurazaaqmohammed.ui.main.ApkToolsHandler",
            "io/github/abdurazaaqmohammed/feature/files/FileOpener.java -> io.github.abdurazaaqmohammed.ui.main.FileOperationsHelper",
            "io/github/abdurazaaqmohammed/feature/files/FileOpener.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/FileOpener.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/FileSearchController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/FileSearchController.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/FileToolsDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/FtpController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/MainSettingsActivity.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/MultiSelectController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/MultiSelectController.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/PaneHighlightController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/PaneHighlightController.java -> io.github.abdurazaaqmohammed.ui.main.PaneHighlightView",
            "io/github/abdurazaaqmohammed/feature/files/RightMenuController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/RightMenuController.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/RightMenuController.java -> io.github.abdurazaaqmohammed.ui.main.RightMenuAdapter",
            "io/github/abdurazaaqmohammed/feature/files/SamePanePasteController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/SamePanePasteController.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.FileIconArt",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.FileMenuCustomizer",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.FileMenuOrder",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.LauncherIconDialog",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.PaneHighlightView",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog",
            "io/github/abdurazaaqmohammed/feature/files/SidebarController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/SidebarController.java -> io.github.abdurazaaqmohammed.ui.main.SidebarAdapter",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> io.github.abdurazaaqmohammed.ui.main.SortDirectionToggle",
            "io/github/abdurazaaqmohammed/feature/files/SplitDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkConnectionsDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkController.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkController.java -> io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkFileMenu.java -> io.github.abdurazaaqmohammed.ui.main.FileMenuDialog",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkFileMenu.java -> io.github.abdurazaaqmohammed.ui.main.FileMenuOrder",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkFileMenu.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/ftp/FtpForegroundService.java -> io.github.abdurazaaqmohammed.ui.main.CopyReceiver",
            "io/github/abdurazaaqmohammed/feature/ftp/FtpForegroundService.java -> io.github.abdurazaaqmohammed.ui.main.StopReceiver",
            "io/github/abdurazaaqmohammed/feature/ftp/ProfileHelper.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/ftp/ProfileHelper.java -> io.github.abdurazaaqmohammed.ui.main.ProfileAdapter",
            "io/github/abdurazaaqmohammed/feature/hardening/HardeningDialog.java -> io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog",
            "io/github/abdurazaaqmohammed/feature/lan/QuickTransferDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/media/BatchImageTools.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/payload/PayloadDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/DocumentsBrowserActivity.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/SystemImageMountManager.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/ToolLauncher.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/ToolShortcutActivity.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/ToolShortcuts.java -> io.github.abdurazaaqmohammed.ui.main.LauncherIcons",
            "io/github/abdurazaaqmohammed/feature/system/ToolsHubActivity.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/ToolsHubActivity.java -> io.github.abdurazaaqmohammed.ui.main.SidebarAdapter",
            "io/github/abdurazaaqmohammed/re/apk/ApkSignatureTools.java -> io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog"
    );

    private static final List<String> RULE_C_ALLOWED = List.of(
            "io/github/abdurazaaqmohammed/ui/common/theme/ThemeEditorDialog.java -> io.github.abdurazaaqmohammed.feature.files.SettingsController",
            "io/github/abdurazaaqmohammed/ui/common/theme/ThemeEditorDialog.java -> io.github.abdurazaaqmohammed.ui.main.ColorWheelView",
            "io/github/abdurazaaqmohammed/ui/common/theme/ThemeEditorDialog.java -> io.github.abdurazaaqmohammed.ui.main.FileIconArt",
            "io/github/abdurazaaqmohammed/ui/common/theme/ThemeEditorDialog.java -> io.github.abdurazaaqmohammed.ui.main.LauncherIcons",
            "io/github/abdurazaaqmohammed/ui/common/theme/ThemeRegistry.java -> io.github.abdurazaaqmohammed.ui.main.LauncherIcons",
            "io/github/abdurazaaqmohammed/ui/common/util/DeadManWarningDialog.java -> io.github.abdurazaaqmohammed.feature.system.DeadManProtectedRulesDialog",
            "io/github/abdurazaaqmohammed/ui/common/util/FileIconSpec.java -> io.github.abdurazaaqmohammed.feature.apk.ApkIconHelper",
            "io/github/abdurazaaqmohammed/ui/common/util/FileIconSpec.java -> io.github.abdurazaaqmohammed.ui.main.FileIconArt",
            "io/github/abdurazaaqmohammed/ui/common/util/FileIconSpec.java -> io.github.abdurazaaqmohammed.ui.main.FileIconModernArt",
            "io/github/abdurazaaqmohammed/ui/common/util/ThemeDialogs.java -> io.github.abdurazaaqmohammed.ui.main.ColorWheelView",
            "io/github/abdurazaaqmohammed/ui/common/util/UIHelper.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/ui/common/util/UIHelper.java -> io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog"
    );


    /**
     * Simple names banned as an {@code extends} target by rule A
     * ({@code Activity} / {@code AppCompatActivity} subclasses,
     * {@code Fragment}, {@code Dialog} and their subclasses).
     */
    private static final Set<String> UI_ROOT_SIMPLE = Set.of(
            "Activity", "AppCompatActivity", "Fragment", "Dialog", "AlertDialog",
            "DialogFragment", "BottomSheetDialog", "BottomSheetDialogFragment");

    /** Import lines of the main-UI framework types banned by rule A. */
    private static final Pattern UI_IMPORT = Pattern.compile(
            "^\\s*import\\s+(android\\.app\\.(?:Activity|Fragment|Dialog|AlertDialog|DialogFragment)"
                    + "|androidx\\.appcompat\\.app\\.(?:AppCompatActivity|AlertDialog)"
                    + "|androidx\\.fragment\\.app\\.(?:Fragment|DialogFragment)"
                    + "|com\\.google\\.android\\.material\\.bottomsheet"
                    + "\\.BottomSheetDialog(?:Fragment)?)\\s*;");

    /** Extends clause of a class, interface or enum declaration (rule A). */
    private static final Pattern EXTENDS_CLAUSE = Pattern.compile(
            "\\b(?:class|interface|enum)\\s+\\w+[^;{]*?\\bextends\\s+([\\w.$]+)");


    /** Banned reference prefixes for rule C ({@code ui/common} leaks). */
    private static final List<String> RULE_C_BANNED = List.of(
            "io.github.abdurazaaqmohammed.feature.",
            "io.github.abdurazaaqmohammed.re.",
            "io.github.abdurazaaqmohammed.mcp.",
            "io.github.abdurazaaqmohammed.ui.main.");

    /**
     * Matches an inline fully qualified {@code io.github.abdurazaaqmohammed.*}
     * reference on a word boundary. Matches imports and inline or string
     * (reflection) references alike, several per line.
     */
    private static final Pattern FQN = Pattern.compile(
            "(?<![\\w.])io\\.github\\.abdurazaaqmohammed(\\.[A-Za-z_][A-Za-z0-9_]*)+");

    /** Declared class FQN of every source file, used to trim suffixes. */
    private static final List<String> DECLARED = listDeclared();

    /** First extends clause per declared type, used for the closure below. */
    private static final Pattern DECLARED_EXTENDS_CLAUSE = Pattern.compile(
            "\\b(?:class|interface|enum)\\s+(\\w+)(?:\\s*<[^>{}]*>)?[^;{]*?"
                    + "\\bextends\\s+([\\w.$]+)");

    /**
     * Declared superclass (simple name, or {@code null}) of every type in
     * the tree. Built in sorted path order so simple-name resolution matches
     * the seeding scanner exactly.
     */
    private static final Map<String, String> DECLARED_EXTENDS = mapDeclaredExtends();

    /**
     * Every declared type that transitively extends a rule-A root. Members
     * are banned as an {@code extends} target anywhere in feature/mcp/re.
     */
    private static final Set<String> UI_OWNER_FQNS = uiOwnerFqns();

    @Test
    public void outsideCodeMayImportOnlyReApi() throws IOException {
        List<String> violations = new ArrayList<>();
        List<String> stale = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scan(false, (rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(RULE1_ALLOWED, rel, target)) violations.add(pair(rel, target));
        });
        for (String entry : RULE1_ALLOWED) if (!live.contains(entry)) stale.add(entry);
        report("Files outside the re/ domain reference re internals"
                        + " (only re.api.* is allowed):\n  " + String.join("\n  ", violations)
                        + "\nEither route through io.github.abdurazaaqmohammed.re.api"
                        + " (see DOMAIN_BOUNDARIES_PLAN.md) or shrink, never grow, RULE1_ALLOWED.",
                violations,
                "Stale RULE1_ALLOWED entries (match no live violation; prune them):",
                stale);
    }

    @Test
    public void reDomainMayNotImportHostShell() throws IOException {
        List<String> violations = new ArrayList<>();
        List<String> stale = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scan(true, (rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(RULE2_ALLOWED, rel, target)) violations.add(pair(rel, target));
        });
        for (String entry : RULE2_ALLOWED) if (!live.contains(entry)) stale.add(entry);
        report("Files inside the re/ domain reference the host shell"
                        + " (ui.main / feature.files / ui.viewer / feature.system"
                        + " / feature.apk):\n  " + String.join("\n  ", violations)
                        + "\nRoute through io.github.abdurazaaqmohammed.re.api.ReHost"
                        + " or shrink, never grow, RULE2_ALLOWED.",
                violations,
                "Stale RULE2_ALLOWED entries (match no live violation; prune them):",
                stale);
    }

    /**
     * Rule A: {@code feature/}, {@code mcp/} and {@code re/} must not own
     * main UI. A file violates when a declared type extends an Activity /
     * Fragment / Dialog family type (directly or through a project
     * superclass chain) or when it imports one of the framework types.
     * Legacy screen homes are allow-listed until their move to {@code ui/}
     * lands; every entry is an exact file-to-type pair.
     */
    @Test
    public void featureDomainsDeclareNoMainUi() throws IOException {
        List<String> violations = new ArrayList<>();
        List<String> stale = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scanRuleA((rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(RULE_A_ALLOWED, rel, target)) violations.add(pair(rel, target));
        });
        for (String entry : RULE_A_ALLOWED) if (!live.contains(entry)) stale.add(entry);
        report("Files under feature/, mcp/ and re/ declare or import main UI types"
                        + " (Activity / Fragment / Dialog and subclasses):\n  "
                        + String.join("\n  ", violations)
                        + "\nMove the screen under ui/ or compose it from ui/common."
                        + " See docs/UI_STANDARD.md and docs/DOMAIN_BOUNDARIES_PLAN.md.",
                violations,
                "Stale RULE_A_ALLOWED entries (match no live violation; prune them):",
                stale);
    }

    /**
     * Rule B: {@code feature/}, {@code mcp/} and {@code re/} must not
     * reference {@code ui.main.*}. The central UI rule places screens under
     * {@code ui/}; capability flows the other way through the public APIs
     * in {@code docs/PUBLIC_APIS.md}.
     */
    @Test
    public void featureDomainsDoNotImportUiMain() throws IOException {
        List<String> violations = new ArrayList<>();
        List<String> stale = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scanRuleB((rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(RULE_B_ALLOWED, rel, target)) violations.add(pair(rel, target));
        });
        for (String entry : RULE_B_ALLOWED) if (!live.contains(entry)) stale.add(entry);
        report("Files under feature/, mcp/ and re/ reference ui.main.*:\n  "
                        + String.join("\n  ", violations)
                        + "\nRoute through the host callbacks or a ui/common contract."
                        + " See docs/PUBLIC_APIS.md.",
                violations,
                "Stale RULE_B_ALLOWED entries (match no live violation; prune them):",
                stale);
    }

    /**
     * Rule C: {@code ui/common} must stay independent. It must not
     * reference {@code feature.*}, {@code re.*}, {@code mcp.*} or
     * {@code ui.main.*}; the common components are the shared layer every
     * domain composes. Existing leaks are the common-boundary cleanup
     * entries seeded on 2026-12-26.
     */
    @Test
    public void uiCommonStaysIndependent() throws IOException {
        List<String> violations = new ArrayList<>();
        List<String> stale = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scanRuleC((rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(RULE_C_ALLOWED, rel, target)) violations.add(pair(rel, target));
        });
        for (String entry : RULE_C_ALLOWED) if (!live.contains(entry)) stale.add(entry);
        report("Files under ui/common reference feature/re/mcp/ui.main:\n  "
                        + String.join("\n  ", violations)
                        + "\nBreak the edge or move the component; ui/common is the"
                        + " shared layer. See docs/PUBLIC_APIS.md.",
                violations,
                "Stale RULE_C_ALLOWED entries (match no live violation; prune them):",
                stale);
    }

    private static void scanRuleA(EdgeVisitor visitor) throws IOException {
        Map<String, String> simpleToFqn = new HashMap<>();
        for (String fqn : DECLARED) {
            simpleToFqn.put(fqn.substring(fqn.lastIndexOf('.') + 1), fqn);
        }
        walk(SRC, path -> {
            String rel = relPath(path);
            if (!insideFeatureLike(rel)) return;
            String raw = read(path);
            Set<String> targets = new TreeSet<>();
            Matcher m = EXTENDS_CLAUSE.matcher(maskComments(raw));
            while (m.find()) {
                String simple = m.group(1);
                simple = simple.substring(simple.lastIndexOf('.') + 1);
                String resolved = simpleToFqn.getOrDefault(simple, simple);
                if (UI_ROOT_SIMPLE.contains(simple) || UI_OWNER_FQNS.contains(resolved)) {
                    targets.add(resolved.equals(simple) ? simple : resolved);
                }
            }
            for (String line : raw.split("\n", -1)) {
                Matcher im = UI_IMPORT.matcher(line);
                if (im.find()) targets.add(im.group(1));
            }
            for (String target : targets) visitor.accept(rel, target);
        });
    }

    private static void scanRuleB(EdgeVisitor visitor) throws IOException {
        walk(SRC, path -> {
            String rel = relPath(path);
            if (!insideFeatureLike(rel)) return;
            Matcher m = FQN.matcher(maskComments(read(path)));
            Set<String> seen = new TreeSet<>();
            while (m.find()) seen.add(canonicalize(m.group()));
            for (String target : seen) {
                if (target.startsWith("io.github.abdurazaaqmohammed.ui.main.")) {
                    visitor.accept(rel, target);
                }
            }
        });
    }

    private static void scanRuleC(EdgeVisitor visitor) throws IOException {
        walk(SRC, path -> {
            String rel = relPath(path);
            if (!rel.startsWith("io/github/abdurazaaqmohammed/ui/common/")) return;
            Matcher m = FQN.matcher(maskComments(read(path)));
            Set<String> seen = new TreeSet<>();
            while (m.find()) seen.add(canonicalize(m.group()));
            for (String target : seen) {
                for (String banned : RULE_C_BANNED) {
                    if (target.startsWith(banned)) {
                        visitor.accept(rel, target);
                        break;
                    }
                }
            }
        });
    }

    private static boolean insideFeatureLike(String rel) {
        return rel.startsWith("io/github/abdurazaaqmohammed/feature/")
                || rel.startsWith("io/github/abdurazaaqmohammed/mcp/")
                || rel.startsWith("io/github/abdurazaaqmohammed/re/");
    }

    private static Map<String, String> mapDeclaredExtends() {
        try {
            List<Path> paths = new ArrayList<>();
            walk(SRC, paths::add);
            paths.sort(Comparator.comparing(ArchRulesTest::relPath));
            Map<String, String> map = new LinkedHashMap<>();
            for (Path path : paths) {
                String rel = relPath(path);
                if (rel.endsWith("/package-info.java")) continue;
                String fqn = rel.replace('/', '.').replaceAll("\\.java$", "");
                Matcher m = DECLARED_EXTENDS_CLAUSE.matcher(maskComments(read(path)));
                map.put(fqn, m.find() ? m.group(2) : null);
            }
            return map;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static Set<String> uiOwnerFqns() {
        Map<String, String> simpleToFqn = new HashMap<>();
        for (String fqn : DECLARED) {
            simpleToFqn.put(fqn.substring(fqn.lastIndexOf('.') + 1), fqn);
        }
        Set<String> owners = new HashSet<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Map.Entry<String, String> e : DECLARED_EXTENDS.entrySet()) {
                if (owners.contains(e.getKey()) || e.getValue() == null) continue;
                String simple = e.getValue();
                simple = simple.substring(simple.lastIndexOf('.') + 1);
                String resolved = simpleToFqn.getOrDefault(simple, simple);
                if (UI_ROOT_SIMPLE.contains(simple) || owners.contains(resolved)) {
                    owners.add(e.getKey());
                    changed = true;
                }
            }
        }
        return Set.copyOf(owners);
    }

    // ------------------------------------------------------------------

    private interface EdgeVisitor {
        void accept(String rel, String target);
    }

    private static void scan(boolean insideDomain, EdgeVisitor visitor) throws IOException {
        walk(SRC, path -> {
            String rel = relPath(path);
            if (insideReDomain(rel) != insideDomain) return;
            Matcher m = FQN.matcher(maskComments(read(path)));
            Set<String> seen = new TreeSet<>();
            while (m.find()) seen.add(canonicalize(m.group()));
            for (String target : seen) {
                if (insideDomain) {
                    for (String banned : RULE2_BANNED) {
                        if (target.startsWith(banned)) {
                            visitor.accept(rel, target);
                            break;
                        }
                    }
                } else if (target.startsWith("io.github.abdurazaaqmohammed.re.")
                        && !target.startsWith("io.github.abdurazaaqmohammed.re.api.")) {
                    visitor.accept(rel, target);
                }
            }
        });
    }

    private static void report(String violationHeader, List<String> violations,
            String staleHeader, List<String> stale) {
        StringBuilder message = new StringBuilder();
        if (!violations.isEmpty()) {
            message.append(violationHeader).append('\n');
        }
        if (!stale.isEmpty()) {
            message.append('\n').append(staleHeader).append("\n  ")
                    .append(String.join("\n  ", stale));
        }
        assertTrue(message.toString(), violations.isEmpty() && stale.isEmpty());
    }

    /**
     * Masks line, block, and Javadoc comments. Keeps string, char, and text
     * block content verbatim: reflection class names are real edges.
     */
    private static String maskComments(String src) {
        StringBuilder out = new StringBuilder(src.length());
        int i = 0;
        int n = src.length();
        int state = 0; // 0 code, 1 line comment, 2 block comment, 3 string, 4 char, 5 text block
        while (i < n) {
            char c = src.charAt(i);
            char next = i + 1 < n ? src.charAt(i + 1) : '\0';
            switch (state) {
                case 0 -> {
                    if (c == '/' && next == '/') { state = 1; out.append("  "); i += 2; }
                    else if (c == '/' && next == '*') { state = 2; out.append("  "); i += 2; }
                    else if (c == '"') {
                        if (i + 2 < n && src.charAt(i + 1) == '"' && src.charAt(i + 2) == '"') {
                            state = 5; out.append("\"\"\""); i += 3;
                        } else { state = 3; out.append(c); i++; }
                    }
                    else if (c == '\'') { state = 4; out.append(c); i++; }
                    else { out.append(c); i++; }
                }
                case 1 -> { if (c == '\n') { state = 0; out.append(c); } else out.append(' '); i++; }
                case 2 -> {
                    if (c == '*' && next == '/') { state = 0; out.append("  "); i += 2; }
                    else { out.append(c == '\n' ? '\n' : ' '); i++; }
                }
                case 3 -> {
                    if (c == '\\') { out.append(c).append(next); i += 2; }
                    else if (c == '"') { state = 0; out.append(c); i++; }
                    else { out.append(c); i++; }
                }
                case 4 -> {
                    if (c == '\\') { out.append(c).append(next); i += 2; }
                    else if (c == '\'') { state = 0; out.append(c); i++; }
                    else { out.append(c); i++; }
                }
                case 5 -> {
                    if (c == '\\') { out.append(c).append(next); i += 2; }
                    else if (c == '"' && i + 2 < n && src.charAt(i + 1) == '"'
                            && src.charAt(i + 2) == '"') {
                        // Java rule: a delimiter preceded by an odd escape does not close.
                        int bs = 0;
                        int j = out.length() - 1;
                        while (j >= 0 && out.charAt(j) == '\\') { bs++; j--; }
                        if (bs % 2 == 0) { state = 0; out.append("\"\"\""); i += 3; }
                        else { out.append(c); i++; }
                    } else { out.append(c); i++; }
                }
            }
        }
        return out.toString();
    }

    /**
     * Trims a matched FQN to the longest declared prefix, so a member access
     * like {@code some.re.Class.CONST} resolves to the class (or package)
     * that the tree actually declares.
     */
    private static String canonicalize(String match) {
        if (DECLARED.contains(match)) return match;
        String[] segments = match.split("\\.");
        for (int end = segments.length - 1; end >= 1; end--) {
            String candidate = String.join(".", Arrays.copyOfRange(segments, 0, end));
            if (DECLARED.contains(candidate)) return candidate;
        }
        return match;
    }

    private static List<String> listDeclared() {
        try {
            List<String> declared = new ArrayList<>();
            walk(SRC, path -> declared.add(
                    relPath(path).replace('/', '.').replaceAll("\\.java$", "")));
            return List.copyOf(declared);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static String pair(String rel, String target) {
        return rel + " -> " + target;
    }

    private static boolean allowed(List<String> allowList, String rel, String target) {
        return allowList.contains(pair(rel, target));
    }

    private static boolean insideReDomain(String rel) {
        if (rel.startsWith("io/github/abdurazaaqmohammed/re/")) return true; // api + impl + engines
        return rel.matches("io/github/abdurazaaqmohammed/feature/(arm64|jasm|translation)/.*");
    }

    /**
     * UI ratchet placeholder for the freeze period: once the maintainer's
     * UI-consistency waves close, re/ screens must rebuild on the shared
     * components and raw {@code new MaterialAlertDialogBuilder(} /
     * {@code new AlertDialog.Builder(} / {@code new EditText(} inside domain
     * code start failing here. Sketched, not enforced — see
     * DOMAIN_BOUNDARIES_PLAN.md "Enforcement".
     */
    @org.junit.Ignore("UI freeze: enable when the owning waves close")
    @Test
    public void reScreensUseSharedUiComponentsOnly() {
        throw new UnsupportedOperationException("enable after the UI freeze lifts");
    }

    /**
     * Guards against missing framework APK crashes (e.g. ENOENT for android_XX.apk)
     * by requiring every {@code ApkModule.loadApkFile(...)} call site in production
     * code to disable default framework loading on the returned module.
     */
    @Test
    public void apkModuleLoadsDisableDefaultFramework() throws IOException {
        Pattern assignedLoad = Pattern.compile(
                "\\b(\\w+)\\s*=\\s*(?:com\\.reandroid\\.apk\\.)?ApkModule\\.loadApkFile\\(");
        Pattern anyLoad = Pattern.compile("(?:com\\.reandroid\\.apk\\.)?ApkModule\\.loadApkFile\\(");
        List<String> violations = new ArrayList<>();
        walk(SRC, path -> {
            String src = read(path);
            if (!src.contains("ApkModule.loadApkFile(")) return;
            String rel = relPath(path);
            Matcher assigned = assignedLoad.matcher(src);
            int assignedCount = 0;
            while (assigned.find()) {
                assignedCount++;
                String var = assigned.group(1);
                String tail = src.substring(assigned.end(), Math.min(src.length(), assigned.end() + 450));
                Pattern disable = Pattern.compile("\\b" + Pattern.quote(var)
                        + "\\.setLoadDefaultFramework\\(\\s*false\\s*\\)");
                if (!disable.matcher(tail).find()) {
                    violations.add(rel + " -> " + var + " loaded via ApkModule.loadApkFile without setLoadDefaultFramework(false)");
                }
            }
            Matcher all = anyLoad.matcher(src);
            int totalCount = 0;
            while (all.find()) {
                totalCount++;
            }
            if (totalCount > assignedCount) {
                violations.add(rel + " -> direct ApkModule.loadApkFile call without assigning module to disable default framework");
            }
        });
        assertTrue("ApkModule.loadApkFile violations:\n" + String.join("\n", violations),
                violations.isEmpty());
    }

    private static String relPath(Path path) {
        return SRC.relativize(path).toString().replace('\\', '/');
    }

    private static String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private interface Visitor {
        void accept(Path path) throws IOException;
    }

    private static void walk(Path root, Visitor visitor) throws IOException {
        if (!Files.isDirectory(root)) return;
        try (Stream<Path> stream = Files.walk(root)) {
            for (Path p : stream.filter(Files::isRegularFile)
                    .filter(n -> n.toString().endsWith(".java")).toList()) {
                visitor.accept(p);
            }
        }
    }

    /** Locates app/src/main/java whether the test runs from the module or repo root. */
    private static Path findSrcRoot() {
        for (Path candidate : List.of(
                Paths.get("src/main/java"),
                Paths.get("app/src/main/java"))) {
            if (Files.isDirectory(candidate)) return candidate;
        }
        throw new IllegalStateException("app/src/main/java not found from working dir");
    }
}
