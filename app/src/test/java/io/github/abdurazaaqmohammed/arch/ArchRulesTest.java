package io.github.abdurazaaqmohammed.arch;

import static org.junit.Assert.assertEquals;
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
import io.github.abdurazaaqmohammed.ui.viewer.web.JavaScriptConsoleActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.LiveReloadActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.ProjectPreviewActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.ResponsiveInspectorActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.WebPreviewStudioActivity;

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
 *
 * <p>Gates D1 to D4 (docs/THREE_LAYER_ARCHITECTURE.md and the
 * frozen contracts section 6): the editor business packages stay
 * independent, the editor storage adapters stay UI-free, the migrated UI
 * packages stay data-free, and enrolled feature/re packages keep out of
 * {@code ui.editor.dex}. Each scope list grows as its slices migrate.
 * Each gate carries no allow-list. Each gate proves its firing behavior
 * against temp-dir fixtures; violating sources exist only inside those
 * fixtures, never in the committed source trees.</p>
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
            "io/github/abdurazaaqmohammed/util/io/RenameUtil.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/util/misc/ToastInjectorUtil.java -> io.github.abdurazaaqmohammed.re.apk.FastDexPatch",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.apk.ArscEditorActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.apk.ArscEditorPlusActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.apk.ArscTextActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.compare.CompareAxmlActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.compare.CompareDexActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.compare.CompareHexActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.compare.CompareTextActivity",
            "io/github/abdurazaaqmohammed/util/misc/EditorTasks.java -> io.github.abdurazaaqmohammed.re.translation.ArscTranslationActivity",
            // ---- W2 ReHost inversion (MainActivity direct uses) ----
            "io/github/abdurazaaqmohammed/ui/main/MainActivity.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            // ---- W3 apkkit api reroute (feature.apk / feature.system /
            // ui.editor / ui.main consumers flip to the apkkit api) ----
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2Optimizer.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2Optimizer.java -> io.github.abdurazaaqmohammed.re.apk.deepopt.AbiFilter",
            "io/github/abdurazaaqmohammed/feature/apk/ApkBatchTools.java -> io.github.abdurazaaqmohammed.re.compare.CompareArscDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkBatchTools.java -> io.github.abdurazaaqmohammed.re.compare.CompareDexOptionsDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkBatchTools.java -> io.github.abdurazaaqmohammed.re.compare.CompareZipDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkEditorSwitcher.java -> io.github.abdurazaaqmohammed.re.apk.ArscEditorPlusActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignatureTools",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.JiaguUnpackDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.NativeLibPatcher",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.SignatureInfoDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.loginjection.LogInjectionDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.apk.privacy.PrivacyAuditDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.re.dex.JadxDecompileHelper",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInstallAnalysis.java -> io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInstallAnalysis.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInstallAnalysis.java -> io.github.abdurazaaqmohammed.re.apk.SecurityScanReport",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizer.java -> io.github.abdurazaaqmohammed.re.apk.deepopt.RepackUtil",
            "io/github/abdurazaaqmohammed/feature/apk/ApkResultHandler.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/AppDetailsDialog.java -> io.github.abdurazaaqmohammed.re.apk.SignatureInfoDialog",
            "io/github/abdurazaaqmohammed/feature/apk/InstallInfoDialog.java -> io.github.abdurazaaqmohammed.re.apk.SecurityScanReport",
            "io/github/abdurazaaqmohammed/feature/apk/MergeUtil.java -> io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector",
            "io/github/abdurazaaqmohammed/feature/apk/MergeUtil.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/apk/OverlayInjectorUtil.java -> io.github.abdurazaaqmohammed.re.apk.FastDexPatch",
            "io/github/abdurazaaqmohammed/feature/system/FridaConsoleActivity.java -> io.github.abdurazaaqmohammed.re.apk.frida.FridaConfig",
            "io/github/abdurazaaqmohammed/feature/system/FridaConsoleActivity.java -> io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetPatcher",
            "io/github/abdurazaaqmohammed/feature/system/FridaConsoleActivity.java -> io.github.abdurazaaqmohammed.re.apk.frida.FridaModuleDialog",
            "io/github/abdurazaaqmohammed/feature/system/ToolLauncher.java -> io.github.abdurazaaqmohammed.re.apk.JiaguDumpDialog",
            "io/github/abdurazaaqmohammed/feature/system/ToolLauncher.java -> io.github.abdurazaaqmohammed.re.ui.NativeReActivity",
            "io/github/abdurazaaqmohammed/ui/editor/core/ArscResourceLanguage.java -> io.github.abdurazaaqmohammed.re.apk.ArscResourceText",
            "io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java -> io.github.abdurazaaqmohammed.re.apk.ManifestPermissionCommenter",
            "io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorFragment.java -> io.github.abdurazaaqmohammed.re.apk.ArscTextActivity",
            "io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorFragment.java -> io.github.abdurazaaqmohammed.re.dex.DexControlFlowCleaner",
            "io/github/abdurazaaqmohammed/ui/apk/ApkManifestEditor.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/ui/apk/ApkToolsHandler.java -> io.github.abdurazaaqmohammed.re.apk.ApkSignatureTools",
            "io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareArscDialog",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareAxmlActivity",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareDexOptionsDialog",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareHexActivity",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareTextActivity",
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java -> io.github.abdurazaaqmohammed.re.compare.CompareZipDialog",
            "io/github/abdurazaaqmohammed/ui/signing/SignatureKeyDialog.java -> io.github.abdurazaaqmohammed.re.apk.KeystoreInspector",
            "io/github/abdurazaaqmohammed/ui/signing/SignatureKeyDialog.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            // ---- W5 gateway flip (files / viewer / mcp / modder flip to
            // re.api.ReGateway) ----
            "io/github/abdurazaaqmohammed/feature/files/EntryDialogs.java -> io.github.abdurazaaqmohammed.re.apk.SignWrapper",
            "io/github/abdurazaaqmohammed/feature/files/FileOpener.java -> io.github.abdurazaaqmohammed.re.bytecode.ClassFileViewerActivity",
            "io/github/abdurazaaqmohammed/ui/viewer/SharedEntryActivity.java -> io.github.abdurazaaqmohammed.re.compare.CompareDexActivity",
            "io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexEditorActivity.java -> io.github.abdurazaaqmohammed.re.dex.DexResourceIdResolver",
            "io/github/abdurazaaqmohammed/ui/editor/dex/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine",
            "io/github/abdurazaaqmohammed/ui/editor/dex/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.DictionaryUiHelper",
            "io/github/abdurazaaqmohammed/ui/editor/dex/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.JsonTranslationEngine",
            "io/github/abdurazaaqmohammed/ui/editor/dex/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.TranslationBottomBarShortcuts",
            "io/github/abdurazaaqmohammed/ui/editor/dex/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.TranslationNoiseFilter",
            "io/github/abdurazaaqmohammed/ui/editor/dex/activity/TranslationModeActivity.java -> io.github.abdurazaaqmohammed.re.translation.TranslationPlaceholderChecker",
            "io/github/abdurazaaqmohammed/ui/editor/dex/smali/Smali2Java.java -> io.github.abdurazaaqmohammed.re.dex.JadxLoader",
            "io/github/abdurazaaqmohammed/ui/editor/dex/utils/DexBatchExporter.java -> io.github.abdurazaaqmohammed.re.dex.JadxDecompileHelper");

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
            // ---- W3 riders (move into the domain or reroute) ----
            "io/github/abdurazaaqmohammed/re/apk/ArscEditorPlusActivity.java -> io.github.abdurazaaqmohammed.feature.apk.ApkEditorSwitcher",
            "io/github/abdurazaaqmohammed/re/apk/Il2CppDumperUtil.java -> io.github.abdurazaaqmohammed.feature.apk.DocumentsProviderInjector",
            "io/github/abdurazaaqmohammed/re/apk/ManifestPermissionCommenter.java -> io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalyzer",
            "io/github/abdurazaaqmohammed/re/apk/SecurityScanReport.java -> io.github.abdurazaaqmohammed.feature.apk.ApkInstallAnalysis",
            "io/github/abdurazaaqmohammed/re/impl/DefaultReGateway.java -> io.github.abdurazaaqmohammed.feature.apk.flutter.FlutterToolsDialog",
            // ---- W5 re-to-files flip (flip to re.api or a port) ----
            "io/github/abdurazaaqmohammed/re/dex/DexCompareEngine.java -> io.github.abdurazaaqmohammed.feature.files.BackupOpenPolicy",
            "io/github/abdurazaaqmohammed/re/dex/DexTools.java -> io.github.abdurazaaqmohammed.feature.files.FileOpener",
            // ---- surfaced 2026-12-26 by ui/viewer/image move (E2);
            // resolved by the DexTools renderer port slice ----
            "io/github/abdurazaaqmohammed/re/dex/DexTools.java -> io.github.abdurazaaqmohammed.ui.viewer.image.DrawablePreviewDialog");

    /**
     * Rule 2 bans, in {@code startsWith} form. The trailing dot keeps
     * {@code ui.common} legal (it is not a prefix of {@code ui.main}) and
     * makes {@code feature.apk} cover {@code feature.apk.flutter}.
     */
    private static final List<String> RULE2_BANNED = List.of(
            "io.github.abdurazaaqmohammed.ui.main.",
            "io.github.abdurazaaqmohammed.feature.files.",
            "io.github.abdurazaaqmohammed.ui.viewer.",
            "io.github.abdurazaaqmohammed.ui.reader.",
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
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizeDialog.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizeDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/apk/ApkProtectDialog.java -> androidx.appcompat.app.AlertDialog",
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
            "io/github/abdurazaaqmohammed/feature/ftp/ProfileHelper.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/hardening/HardeningDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/hardening/HardeningDialog.java -> androidx.appcompat.app.AppCompatActivity",
            "io/github/abdurazaaqmohammed/feature/payload/PayloadDialog.java -> androidx.appcompat.app.AlertDialog",
            "io/github/abdurazaaqmohammed/feature/rive/RiveThumbnailRenderer.java -> android.app.Activity",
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
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/WebPreviewUiHelper.java -> android.app.Activity",
            "io/github/abdurazaaqmohammed/feature/webpreview/ui/WebPreviewUiHelper.java -> androidx.appcompat.app.AlertDialog",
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
            // ---- surfaced 2026-12-26 by ui.common callback wiring (Lane B);
            // resolved when LauncherIcons moves out of ui.main ----
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.LauncherIcons",
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2DecompileDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2OptimizeDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkBatchTools.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.ui.main.FileIconLoader",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizeDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOverlayTools.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkProtectDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkResultHandler.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/apk/ApkResultHandler.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/apk/MergeUtil.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/boot/BootInspectManager.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/dumper/PartitionDumperDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/AxmlBulkReplaceDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/AxmlBulkReplaceDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/BatchTextReplaceDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/BatchTextReplaceDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/BookmarkShortcutDialog.java -> io.github.abdurazaaqmohammed.ui.main.FileIconLoader",
            "io/github/abdurazaaqmohammed/feature/files/BookmarkShortcutDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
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
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.FileMenuCustomizer",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.FileMenuOrder",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.LauncherIconDialog",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/SettingsController.java -> io.github.abdurazaaqmohammed.ui.main.PaneHighlightView",
            "io/github/abdurazaaqmohammed/feature/files/SidebarController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/SidebarController.java -> io.github.abdurazaaqmohammed.ui.main.SidebarAdapter",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/SortFilterController.java -> io.github.abdurazaaqmohammed.ui.main.SortDirectionToggle",
            "io/github/abdurazaaqmohammed/feature/files/SplitDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkController.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkController.java -> io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkController.java -> io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkFileMenu.java -> io.github.abdurazaaqmohammed.ui.main.FileMenuDialog",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkFileMenu.java -> io.github.abdurazaaqmohammed.ui.main.FileMenuOrder",
            "io/github/abdurazaaqmohammed/feature/files/network/NetworkFileMenu.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/ftp/FtpForegroundService.java -> io.github.abdurazaaqmohammed.ui.main.CopyReceiver",
            "io/github/abdurazaaqmohammed/feature/ftp/FtpForegroundService.java -> io.github.abdurazaaqmohammed.ui.main.StopReceiver",
            "io/github/abdurazaaqmohammed/feature/ftp/ProfileHelper.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/media/BatchImageTools.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/payload/PayloadDialog.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/DocumentsBrowserActivity.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/SystemImageMountManager.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/ToolLauncher.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/ToolShortcutActivity.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/ToolShortcuts.java -> io.github.abdurazaaqmohammed.ui.main.LauncherIcons",
            "io/github/abdurazaaqmohammed/feature/system/ToolsHubActivity.java -> io.github.abdurazaaqmohammed.ui.main.MainActivity",
            "io/github/abdurazaaqmohammed/feature/system/ToolsHubActivity.java -> io.github.abdurazaaqmohammed.ui.main.SidebarAdapter"
    );

    private static final List<String> RULE_C_ALLOWED = List.of(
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

    // ------------------------------------------------------------------
    // Three-layer gates D1 to D4. Standard: docs/THREE_LAYER_ARCHITECTURE.md
    // section 18. Design: frozen-contracts.md section 6. Each rule has an
    // empty violation list and no allow-list. Scope lists grow as slices
    // migrate.

    /** Source path prefix of the editor business packages (D1 scope). */
    private static final String DOMAIN_EDITOR_PATH =
            "io/github/abdurazaaqmohammed/domain/editor/";

    /** Source path prefix of the editor storage adapters (D2 scope). */
    private static final String DATA_EDITOR_PATH =
            "io/github/abdurazaaqmohammed/data/editor/";

    /**
     * Android and androidx UI type references. D1 and D2 ban every match.
     * The families mirror {@link #UI_IMPORT}.
     */
    private static final Pattern ANDROID_UI_TYPE = Pattern.compile(
            "(?<![\\w.])(?:android\\.app|android\\.view|androidx\\.appcompat"
                    + "|androidx\\.fragment\\.app|com\\.google\\.android\\.material)"
                    + "\\.[A-Za-z_][A-Za-z0-9_]*(?:\\.[A-Za-z_][A-Za-z0-9_]*)*"
                    + "|(?<![\\w.])android\\.content\\.Context"
                    + "(?:\\.[A-Za-z_][A-Za-z0-9_]*)?");

    /**
     * D3 scope: migrated ui packages, dot form. All six editor UI
     * packages are enrolled and forbidden from referencing data.**.
     */
    private static final List<String> D3_IN_SCOPE_UI_PACKAGES = List.of("ui.editor.dex", "ui.editor.core", "ui.editor.symbols", "ui.editor.diff", "ui.editor.text", "ui.editor.hex", "ui.common", "ui.database", "ui.organizer", "ui.reader", "ui.player", "ui.viewer.image", "ui.viewer.rive", "ui.viewer.web");

    /**
     * D4 scope: feature and re packages, dot form. Both full trees are
     * enrolled and forbidden from referencing ui.editor.dex.**.
     */
    private static final List<String> D4_IN_SCOPE_SCREENS = List.of("re", "feature");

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
                        + " (see docs/DOMAIN_BOUNDARIES_PLAN.md) or shrink, never grow, RULE1_ALLOWED.",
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

    /**
     * Gate D1: the editor business packages stay independent. A file under
     * {@code domain/editor/**} violates when it references {@code ui.**},
     * {@code data.editor.**} or an Android UI type. No allow-list.
     */
    @Test
    public void domainEditorStaysIndependent() throws IOException {
        List<String> violations = scanDomainIndependence(SRC.resolve(DOMAIN_EDITOR_PATH));
        assertTrue("domain/editor must not reference UI or data.editor:\n  "
                + String.join("\n  ", violations), violations.isEmpty());
    }

    /**
     * Gate D2: the editor storage adapters stay UI-free. A file under
     * {@code data/editor/**} violates when it references {@code ui.**} or
     * an Android UI type. No allow-list.
     */
    @Test
    public void dataEditorStaysUiFree() throws IOException {
        List<String> violations = scanDataUiFree(SRC.resolve(DATA_EDITOR_PATH));
        assertTrue("data/editor must not reference UI:\n  "
                + String.join("\n  ", violations), violations.isEmpty());
    }

    /**
     * Gate D3: migrated ui packages stay data-free. Only the packages in
     * {@link #D3_IN_SCOPE_UI_PACKAGES} are checked; the list starts empty
     * and grows as slices migrate. No allow-list.
     */
    @Test
    public void enrolledUiPackagesStayDataFree() throws IOException {
        List<String> violations = new ArrayList<>();
        for (String pkg : D3_IN_SCOPE_UI_PACKAGES) {
            violations.addAll(scanUiDataFree(packageRoot(pkg)));
        }
        assertTrue("Enrolled ui packages must not reference data.*:\n  "
                + String.join("\n  ", violations), violations.isEmpty());
    }

    /**
     * Gate D4: enrolled feature/re packages keep out of
     * {@code ui.editor.dex}. The scope list starts empty because live
     * shared-layer edges exist today. No allow-list.
     */
    @Test
    public void enrolledScreensOwnTheirUiEditorDexEdges() throws IOException {
        List<String> violations = new ArrayList<>();
        for (String pkg : D4_IN_SCOPE_SCREENS) {
            violations.addAll(scanScreenOwnership(packageRoot(pkg)));
        }
        assertTrue("Enrolled screens must not reference ui.editor.dex:\n  "
                + String.join("\n  ", violations), violations.isEmpty());
    }

    /** Source root of one dot-form package under the main source tree. */
    private static Path packageRoot(String pkg) {
        return SRC.resolve("io/github/abdurazaaqmohammed/"
                + pkg.replace('.', '/') + "/");
    }

    /**
     * Walks one root (real tree package or fixture dir) and reports every
     * masked FQN and Android UI type reference as {@code rel -> target}.
     * The relative path is relative to the scanned root.
     */
    private static void scanDir(Path root, EdgeVisitor visitor) throws IOException {
        walk(root, path -> {
            String rel = root.relativize(path).toString().replace('\\', '/');
            String masked = maskComments(read(path));
            Set<String> seen = new TreeSet<>();
            Matcher fqn = FQN.matcher(masked);
            while (fqn.find()) seen.add(fqn.group());
            Matcher android = ANDROID_UI_TYPE.matcher(masked);
            while (android.find()) seen.add(android.group());
            for (String target : seen) visitor.accept(rel, target);
        });
    }

    /** D1 predicate over an arbitrary root; shared by the gate and fixture. */
    private static List<String> scanDomainIndependence(Path root) throws IOException {
        List<String> violations = new ArrayList<>();
        scanDir(root, (rel, target) -> {
            if (target.startsWith("io.github.abdurazaaqmohammed.ui.")
                    || target.startsWith("io.github.abdurazaaqmohammed.data.editor.")
                    || ANDROID_UI_TYPE.matcher(target).matches()) {
                violations.add(pair(rel, target));
            }
        });
        return violations;
    }

    /** D2 predicate over an arbitrary root; shared by the gate and fixture. */
    private static List<String> scanDataUiFree(Path root) throws IOException {
        List<String> violations = new ArrayList<>();
        scanDir(root, (rel, target) -> {
            if (target.startsWith("io.github.abdurazaaqmohammed.ui.")
                    || ANDROID_UI_TYPE.matcher(target).matches()) {
                violations.add(pair(rel, target));
            }
        });
        return violations;
    }

    /** D3 predicate over an arbitrary root; shared by the gate and fixture. */
    private static List<String> scanUiDataFree(Path root) throws IOException {
        List<String> violations = new ArrayList<>();
        scanDir(root, (rel, target) -> {
            if (target.startsWith("io.github.abdurazaaqmohammed.data.")) {
                violations.add(pair(rel, target));
            }
        });
        return violations;
    }

    /** D4 predicate over an arbitrary root; shared by the gate and fixture. */
    private static List<String> scanScreenOwnership(Path root) throws IOException {
        List<String> violations = new ArrayList<>();
        scanDir(root, (rel, target) -> {
            if (target.startsWith("io.github.abdurazaaqmohammed.ui.editor.dex.")) {
                violations.add(pair(rel, target));
            }
        });
        return violations;
    }

    // ------------------------------------------------------------------
    // Fixture proofs (frozen-contracts.md section 6). Each gate must fire
    // on a violating temp-dir source and stay silent on a clean one.
    // Violating sources exist only inside these fixtures, never in the
    // committed source trees. Fixture tests point the shared scanners at
    // fixture roots; they never mutate the in-scope lists.

    /** Fired and not-fired proof for gate D1. */
    @Test
    public void domainIndependenceFixtureFires() throws IOException {
        Path root = Files.createTempDirectory("archgate-d1");
        try {
            writeFixture(root, "Clean.java",
                    "package io.github.abdurazaaqmohammed.domain.editor;",
                    "import java.util.List;",
                    "class Clean {",
                    "    List<DocumentId> ids;",
                    "}");
            assertTrue(scanDomainIndependence(root).isEmpty());

            writeFixture(root, "Dirty.java",
                    "package io.github.abdurazaaqmohammed.domain.editor;",
                    "import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;",
                    "import android.app.Activity;",
                    "class Dirty {",
                    "    Activity activity;",
                    "    String store ="
                            + " \"io.github.abdurazaaqmohammed.data.editor.dex.Workspace\";",
                    "}");
            List<String> violations = scanDomainIndependence(root);
            assertEquals(3, violations.size());
            assertTrue(violations.contains(
                    "Dirty.java -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity"));
            assertTrue(violations.contains("Dirty.java -> android.app.Activity"));
            assertTrue(violations.contains(
                    "Dirty.java -> io.github.abdurazaaqmohammed.data.editor.dex.Workspace"));
        } finally {
            deleteRecursively(root);
        }
    }

    /** Fired and not-fired proof for gate D2. */
    @Test
    public void dataUiFixtureFires() throws IOException {
        Path root = Files.createTempDirectory("archgate-d2");
        try {
            writeFixture(root, "Clean.java",
                    "package io.github.abdurazaaqmohammed.data.editor.dex;",
                    "import java.io.File;",
                    "class Clean { File f; }");
            assertTrue(scanDataUiFree(root).isEmpty());

            writeFixture(root, "Dirty.java",
                    "package io.github.abdurazaaqmohammed.data.editor.dex;",
                    "import androidx.appcompat.app.AlertDialog;",
                    "import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;",
                    "class Dirty {",
                    "    AlertDialog dialog;",
                    "    String fragmentName ="
                            + " \"io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment\";",
                    "}");
            List<String> violations = scanDataUiFree(root);
            assertEquals(2, violations.size());
            assertTrue(violations.contains("Dirty.java -> androidx.appcompat.app.AlertDialog"));
            assertTrue(violations.contains(
                    "Dirty.java -> io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment"));
        } finally {
            deleteRecursively(root);
        }
    }

    /**
     * Fired and not-fired proof for gate D3. The temp dir stands in for an
     * enrolled ui package; the in-scope list stays untouched.
     */
    @Test
    public void uiDataFixtureFires() throws IOException {
        Path root = Files.createTempDirectory("archgate-d3");
        try {
            writeFixture(root, "Clean.java",
                    "package io.github.abdurazaaqmohammed.ui.editor.text;",
                    "import io.github.abdurazaaqmohammed.domain.editor.EditorSession;",
                    "class Clean { EditorSession session; }");
            assertTrue(scanUiDataFree(root).isEmpty());

            writeFixture(root, "Dirty.java",
                    "package io.github.abdurazaaqmohammed.ui.editor.text;",
                    "import io.github.abdurazaaqmohammed.data.DexWorkspaceStore;",
                    "class Dirty { DexWorkspaceStore store; }");
            List<String> violations = scanUiDataFree(root);
            assertEquals(1, violations.size());
            assertEquals(
                    "Dirty.java -> io.github.abdurazaaqmohammed.data.DexWorkspaceStore",
                    violations.get(0));
        } finally {
            deleteRecursively(root);
        }
    }

    /**
     * Fired and not-fired proof for gate D4. The temp dir stands in for an
     * enrolled feature/re package; the in-scope list stays untouched.
     */
    @Test
    public void screenOwnershipFixtureFires() throws IOException {
        Path root = Files.createTempDirectory("archgate-d4");
        try {
            writeFixture(root, "Clean.java",
                    "package io.github.abdurazaaqmohammed.feature.apk;",
                    "import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;",
                    "class Clean { MpFeedback feedback; }");
            assertTrue(scanScreenOwnership(root).isEmpty());

            writeFixture(root, "Dirty.java",
                    "package io.github.abdurazaaqmohammed.feature.apk;",
                    "import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexBatchExporter;",
                    "class Dirty { DexBatchExporter exporter; }");
            List<String> violations = scanScreenOwnership(root);
            assertEquals(1, violations.size());
            assertEquals(
                    "Dirty.java -> io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexBatchExporter",
                    violations.get(0));
        } finally {
            deleteRecursively(root);
        }
    }

    /** Kotlin sources are scanned: a .kt fixture fires gate D2. */
    @Test
    public void kotlinSourcesAreScanned() throws IOException {
        Path root = Files.createTempDirectory("archgate-kt");
        try {
            writeFixture(root, "Clean.kt",
                    "package io.github.abdurazaaqmohammed.data.editor.dex",
                    "import java.io.File",
                    "class Clean(val file: File)");
            assertTrue(scanDataUiFree(root).isEmpty());

            writeFixture(root, "Dirty.kt",
                    "package io.github.abdurazaaqmohammed.data.editor.dex",
                    "import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
                    "class Dirty : BaseActivity()");
            List<String> violations = scanDataUiFree(root);
            assertEquals(1, violations.size());
            assertEquals(
                    "Dirty.kt -> io.github.abdurazaaqmohammed.ui.common.base.BaseActivity",
                    violations.get(0));
        } finally {
            deleteRecursively(root);
        }
    }

    private static void writeFixture(Path root, String name, String... lines)
            throws IOException {
        Files.writeString(root.resolve(name), String.join("\n", lines) + "\n",
                StandardCharsets.UTF_8);
    }

    private static void deleteRecursively(Path root) throws IOException {
        try (Stream<Path> stream = Files.walk(root)) {
            stream.sorted(Comparator.comparing(
                    (Path p) -> p.getNameCount()).reversed())
                    .forEach(p -> p.toFile().delete());
        }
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
                String fqn = rel.replace('/', '.').replaceAll("\\.(java|kt)$", "");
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
                    relPath(path).replace('/', '.').replaceAll("\\.(java|kt)$", "")));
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
                    .filter(n -> {
                        String s = n.toString();
                        return s.endsWith(".java") || s.endsWith(".kt");
                    }).toList()) {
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

    /**
     * Strict interface-only boundary for editor screens: no UI new of Impl
     * classes, no static rule calls, no concrete engine type declarations,
     * and no direct data.* imports. Composition lives in ServiceLocator
     * (and EditorSession/DexTreePort interfaces via session factories).
     */
    private static final List<String> EDITOR_DIP_SCOPE_DIRS =
            List.of("ui/editor", "ui/database", "ui/organizer", "ui/reader", "ui/player");

    private static final List<String> EDITOR_DIP_SCOPE_FILES = List.of(
            "ui/apk/ApkManifestEditor.java",
            "ui/viewer/ImageEditActivity.java",
            "ui/viewer/image/NinePatchEditorDialog.java",
            "ui/common/theme/ThemeEditorDialog.java",
            "re/apk/ArscTextActivity.java", "re/apk/ArscEditorActivity.java",
            "re/apk/ArscEditorPlusActivity.java", "re/apk/ArscQuerier.java",
            "re/apk/ArscConfigUi.java",
            "re/bytecode/ClassMethodEditActivity.java",
            "re/bytecode/ClassAnnotationEditActivity.java",
            "re/bytecode/ClassAccessEditActivity.java",
            "re/jasm/ClassAnnotationEditor.java", "re/jasm/ClassAccessEditor.java",
            "re/ui/SOEditorActivity.java",
            "re/translation/ArscTranslationActivity.java",
                "re/apk/ArscTreeAdapter.java");

    private static final Pattern DOMAIN_UI_REF = Pattern.compile(
            "\\bio\\.github\\.abdurazaaqmohammed\\.ui\\."
                    + "|(?<![\\w.])(?:android\\.app|android\\.view|android\\.widget"
                    + "|androidx\\.appcompat|androidx\\.fragment\\.app"
                    + "|com\\.google\\.android\\.material)\\.[A-Za-z_]");

    private static final Pattern DOMAIN_DATA_REF = Pattern.compile(
            "\\bio\\.github\\.abdurazaaqmohammed\\.data\\.");

    private static final Pattern DOMAIN_CONTEXT_REF = Pattern.compile(
            "(?<![\\w.])android\\.content\\.Context\\b");

    private static final Pattern DATA_ANDROID_VIEW_REF = Pattern.compile(
            "(?<![\\w.])android\\.view\\.[A-Za-z_]");

    // Ratchet: reflection and feature FQCN strings in domain/data.
    // Resolving batch: data-feature decoupling (B3). Only shrink.
    private static final Pattern UIKIT_FORBIDDEN_REF = Pattern.compile(
            "\\bio\\.github\\.abdurazaaqmohammed\\.(feature|re|data)\\.");

    private static final Pattern APP_REFLECTION_RX = Pattern.compile(
            "Class\\.forName|\"io\\.github\\.abdurazaaqmohammed\\.feature\\.");

    // Ratchet: feature/ and re/ references to non-common ui packages.
    // Resolving batch: UI-centralization W1. Only shrink.
    private static final Pattern FEATURE_RE_UI_RX = Pattern.compile(
            "abdurazaaqmohammed\\.ui\\.(main|viewer|editor|reader|network"
                    + "|database|apk|files|signing|organizer|mcp|player)");

    // Ratchet: ui references to data.prefs.
    // Resolving batch: UI-centralization W1. Only shrink.
    private static final Pattern UI_DATA_PREFS_RX = Pattern.compile(
            "abdurazaaqmohammed\\.data\\.prefs\\.");

    // Ratchet: data references to feature packages.
    // Resolving batch: data-feature decoupling (B3). Only shrink.
    private static final Pattern DATA_FEATURE_RX = Pattern.compile(
            "abdurazaaqmohammed\\.feature\\.");

    private static final Pattern STATIC_RULE_CALL = Pattern.compile(
            "\\b[A-Z][A-Za-z0-9_]*Rules\\s*\\.\\s*(?!defaultInstance\\b)[A-Za-z_]\\w*\\s*\\(");

    private static final Pattern FQCN_NEW_IMPL = Pattern.compile(
            "\\bnew\\s+(?:[A-Za-z_$]\\w*\\.)*[A-Z]\\w*Impl\\s*\\(");

    private static final Pattern IMPL_WORD = Pattern.compile("\\b[A-Z]\\w*Impl\\b");

    private static final Pattern IMPL_TYPE_DECL = Pattern.compile(
            "\\b(?:class|interface)\\s+[A-Z]\\w*Impl\\b");

    private static final Pattern CONCRETE_ENGINE_WORD = Pattern.compile(
            "\\b(ClassTree|ArscData|HexUndoHistory|PagedTextFile"
                    + "|EditorSessionImpl|EditorDocumentImpl)\\b");

    private static final Pattern DATA_LAYER_UI_PKG = Pattern.compile(
            "\\bio\\.github\\.abdurazaaqmohammed\\.ui\\.");

    /** Only pre-existing engine implementation classes living under ui/. Never add entries. */
    private static final List<String> KNOWN_UI_ENGINE_IMPL_FILES = List.of(
            "ui/editor/dex/utils/ClassTree.java",
            "ui/editor/hex/HexUndoHistory.java");

    private static final Pattern COMPOSITION_METHOD = Pattern.compile(
            "\\bpublic\\s+(?:static\\s+)?([A-Za-z0-9_.<>\\[\\]]+)\\s+[a-zA-Z_]\\w*\\s*\\(");

    @Test
    public void editorSurfacesUseOnlyInterfaces() throws IOException {
        List<Path> files = new ArrayList<>();
        for (String dir : EDITOR_DIP_SCOPE_DIRS) {
            Path rootDir = SRC.resolve("io/github/abdurazaaqmohammed/" + dir);
            String rootPrefix = rootDir.toString().replace('\\', '/');
            walk(rootDir, path -> {
                String normalized = path.toString().replace('\\', '/');
                String relUnderPkg = normalized.substring(rootPrefix.length() + 1);
                if (!dir.equals("ui/editor") || !isKnownUiEngineImpl(relUnderPkg)) {
                    files.add(path);
                }
            });
        }
        for (String rel : EDITOR_DIP_SCOPE_FILES) {
            Path p = SRC.resolve("io/github/abdurazaaqmohammed/" + rel);
            if (Files.exists(p)) files.add(p);
        }

        Pattern ruleStatic = Pattern.compile(
                "\\b(AccessFlagRules|AnnotationValueRules|ManifestRules|CellValueRules"
                        + "|OrganizerRuleValidator|OrganizerConditionMatcher|NinePatchRules"
                        + "|ThemeColors|SoHexCodec|SoNumericRules|ArscQuery|ArscData)\\s*\\.\\s*(?!defaultInstance\\b)[A-Za-z_]\\w*\\s*\\(");
        Pattern dataRef = Pattern.compile("io\\.github\\.abdurazaaqmohammed\\.data\\.");

        List<String> implRefs = new ArrayList<>();
        List<String> staticCalls = new ArrayList<>();
        List<String> concreteTypes = new ArrayList<>();
        List<String> dataRefs = new ArrayList<>();

        for (Path p : files) {
            String rel = relPath(p);
            for (String line : maskComments(read(p)).split("\n")) {
                if (FQCN_NEW_IMPL.matcher(line).find() || IMPL_WORD.matcher(line).find()) {
                    implRefs.add(rel);
                }
                if (ruleStatic.matcher(line).find()) staticCalls.add(rel);
                if (CONCRETE_ENGINE_WORD.matcher(line).find()) concreteTypes.add(rel);
                if (dataRef.matcher(line).find()) dataRefs.add(rel);
            }
        }
        assertTrue("Editor UI consumers must not reference *Impl classes in any form (FQCN, cast, string):\n  "
                + String.join("\n  ", implRefs), implRefs.isEmpty());
        assertTrue("Editor UI must not call static rule/engine methods directly:\n  "
                + String.join("\n  ", staticCalls), staticCalls.isEmpty());
        assertTrue("Editor UI consumers must not mention concrete engine classes in any form:\n  "
                + String.join("\n  ", concreteTypes), concreteTypes.isEmpty());
        assertTrue("Editor UI must not reference data.* in any form:\n  "
                + String.join("\n  ", dataRefs), dataRefs.isEmpty());
    }

    private static boolean isKnownUiEngineImpl(String relUnderUiEditor) {
        for (String known : KNOWN_UI_ENGINE_IMPL_FILES) {
            String suffix = known.substring("ui/editor/".length());
            if (relUnderUiEditor.equals(suffix)) return true;
        }
        return false;
    }


    /**
     * Three-layer gate G1 (docs/THREE_LAYER_ARCHITECTURE.md): the whole domain
     * tree stays free of app UI classes and Android UI widget/activity types.
     * No allow-list; applies to every current and future domain package.
     */
    @Test
    public void domainMayNotDependOnUiOrAndroidViews() throws IOException {
        List<String> hits = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/domain"), DOMAIN_UI_REF);
        assertTrue("domain/ must not reference app UI or Android UI types:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /** Gate G4: no domain package may reference the data layer. No allow-list. */
    @Test
    public void domainMayNotDependOnDataLayer() throws IOException {
        List<String> hits = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/domain"), DOMAIN_DATA_REF);
        assertTrue("domain/ must not reference data.*:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /** Gate G5: platform Context never crosses into the business layer. */
    @Test
    public void domainMayNotUseAndroidContext() throws IOException {
        List<String> hits = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/domain"), DOMAIN_CONTEXT_REF);
        assertTrue("domain/ must not reference android.content.Context:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /** Gate G6: the entire data layer stays free of UI packages and Android views. */
    @Test
    public void dataLayerMayNotDependOnUiOrAndroidViews() throws IOException {
        List<String> hits = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/data"), DATA_LAYER_UI_PKG);
        hits.addAll(scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/data"), DATA_ANDROID_VIEW_REF));
        assertTrue("data/ must not reference ui.* or android.view.*:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /** ui/common is the base kit: it must never depend on engines or storage. */
    @Test
    public void uiCommonStaysEngineAndDataFree() throws IOException {
        List<String> hits = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/ui/common"), UIKIT_FORBIDDEN_REF);
        assertTrue("ui/common must not reference feature.*, re.* or data.*:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /**
     * Three-layer gate G2: UI classes never call *Rules classes statically.
     * Rules are interfaces exposed through ServiceLocator (or an interface-typed
     * field in non-Android helpers). Lowercase instance calls do not match.
     */
    @Test
    public void uiMayNotCallStaticRuleHelpers() throws IOException {
        List<String> hits = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/ui"), STATIC_RULE_CALL);
        assertTrue("ui/ must not call *Rules static methods directly:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /**
     * Three-layer gate G3: the composition root returns interfaces to callers,
     * never concrete *Impl types. Internal 'new XxxImpl()' bodies are fine.
     */
    @Test
    public void compositionRootExposesInterfacesOnly() throws IOException {
        Path sl = SRC.resolve("io/github/abdurazaaqmohammed/app/ServiceLocator.java");
        List<String> hits = scanCompositionRootImplReturns(sl);
        assertTrue("ServiceLocator public methods must return interface types:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /**
     * Ratchet guard: legacy Rule 1 and Rule A allow-lists may only shrink,
     * never grow. D3 and strict-interface scope lists may only grow and must
     * retain every originally enrolled entry. Zero new exemptions for new code.
     */
    @Test
    public void threeLayerRatchetsNeverShrinkOrGrow() {
        assertTrue("RULE1_ALLOWED must not exceed frozen cap 69 (current "
                        + RULE1_ALLOWED.size() + ")",
                RULE1_ALLOWED.size() <= 69);
        assertTrue("RULE2_ALLOWED must not exceed frozen cap 9 (current "
                        + RULE2_ALLOWED.size() + ")",
                RULE2_ALLOWED.size() <= 9);
        assertTrue("RULE_A_ALLOWED must not exceed frozen cap 186 (current "
                        + RULE_A_ALLOWED.size() + ")",
                RULE_A_ALLOWED.size() <= 186);
        List<String> mandatoryD3 = List.of(
                "ui.editor.dex", "ui.editor.core", "ui.editor.symbols",
                "ui.editor.diff", "ui.editor.text", "ui.editor.hex",
                "ui.common", "ui.database", "ui.organizer", "ui.reader", "ui.player", "ui.viewer.image", "ui.viewer.rive", "ui.viewer.web");
        assertTrue("D3 enrolled packages must never be removed",
                D3_IN_SCOPE_UI_PACKAGES.containsAll(mandatoryD3));
        assertTrue("Strict-interface scope directories must never shrink",
                EDITOR_DIP_SCOPE_DIRS.containsAll(List.of(
                        "ui/editor", "ui/database", "ui/organizer", "ui/reader", "ui/player")));
        List<String> mandatoryFiles = List.of(
                "ui/apk/ApkManifestEditor.java",
                "ui/viewer/ImageEditActivity.java",
                "ui/viewer/image/NinePatchEditorDialog.java",
                "ui/common/theme/ThemeEditorDialog.java",
                "re/apk/ArscTextActivity.java", "re/apk/ArscEditorActivity.java",
                "re/apk/ArscEditorPlusActivity.java", "re/apk/ArscQuerier.java",
                "re/apk/ArscConfigUi.java",
                "re/bytecode/ClassMethodEditActivity.java",
                "re/bytecode/ClassAnnotationEditActivity.java",
                "re/bytecode/ClassAccessEditActivity.java",
                "re/jasm/ClassAnnotationEditor.java", "re/jasm/ClassAccessEditor.java",
                "re/ui/SOEditorActivity.java",
                "re/translation/ArscTranslationActivity.java",
                "re/apk/ArscTreeAdapter.java");
        assertTrue("Strict-interface scope files must never be removed",
                EDITOR_DIP_SCOPE_FILES.containsAll(mandatoryFiles));
        assertEquals("Pre-existing UI engine impl skip-list must never grow",
                new HashSet<>(List.of(
                        "ui/editor/dex/utils/ClassTree.java",
                        "ui/editor/hex/HexUndoHistory.java")),
                new HashSet<>(KNOWN_UI_ENGINE_IMPL_FILES));
    }

    /**
     * Ratchet A2-G4: reflection calls and feature FQCN strings in domain/ and
     * data/ may only shrink. Baseline: 2 files at seed time. Resolving batch:
     * data-feature decoupling (B3).
     */
    @Test
    public void reflectionAndFeatureFqcnRatchet() throws IOException {
        List<String> hits = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/domain"), APP_REFLECTION_RX);
        hits.addAll(scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/data"), APP_REFLECTION_RX));
        int files = countDistinctFiles(hits);
        assertTrue("Reflection/feature-FQCN files in domain+data must stay <= 2 (current "
                + files + "):\n  " + String.join("\n  ", hits), files <= 2);
    }

    /**
     * Ratchet A2-G5a: feature/ and re/ may not reference non-common ui
     * packages. Resolving batch: UI-centralization W1. Cap may only shrink.
     */
    @Test
    public void featureReUiRatchet() throws IOException {
        List<String> hits = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/feature"), FEATURE_RE_UI_RX);
        hits.addAll(scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/re"), FEATURE_RE_UI_RX));
        int files = countDistinctFiles(hits);
        assertTrue("feature/+re/ files referencing non-common ui.* must stay <= 73 (current "
                + files + "):\n  " + String.join("\n  ", hits), files <= 73);
    }

    /**
     * Ratchet A2-G5b: ui/ may not reference data.prefs.
     * Resolving batch: UI-centralization W1. Cap may only shrink.
     */
    @Test
    public void uiDataPrefsRatchet() throws IOException {
        List<String> hits = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/ui"), UI_DATA_PREFS_RX);
        int files = countDistinctFiles(hits);
        assertTrue("ui/ files referencing data.prefs must stay <= 12 (current "
                + files + "):\n  " + String.join("\n  ", hits), files <= 12);
    }

    /**
     * Ratchet A2-G5c: data/ may not reference feature packages.
     * Resolving batch: data-feature decoupling (B3). Cap may only shrink.
     */
    @Test
    public void dataFeatureRatchet() throws IOException {
        List<String> hits = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/data"), DATA_FEATURE_RX);
        int files = countDistinctFiles(hits);
        assertTrue("data/ files referencing feature.* must stay <= 54 (current "
                + files + "):\n  " + String.join("\n  ", hits), files <= 54);
    }

    /** Distinct source files behind scanLinePattern hits ("rel -> line" entries). */
    private static int countDistinctFiles(List<String> hits) {
        Set<String> files = new HashSet<>();
        for (String hit : hits) {
            int sep = hit.indexOf(" -> ");
            files.add(sep < 0 ? hit : hit.substring(0, sep));
        }
        return files.size();
    }

    /** Fixture proofs for G1, G2 and G3 against temp-dir sources. */
    @Test
    public void globalThreeLayerGatesFixtureFires() throws IOException {
        Path root = Files.createTempDirectory("archgate-3layer");
        try {
            writeFixture(root, "Clean.java",
                    "package io.github.abdurazaaqmohammed.domain.editor;",
                    "class Clean {",
                    "    // AccessFlagRules.staticCall() in comment must be masked",
                    "    int check(AccessFlagRules rules) {",
                    "        return rules.isPublic(1) ? 1 : 0;",
                    "    }",
                    "}");
            assertTrue(scanLinePattern(root, DOMAIN_UI_REF).isEmpty());
            assertTrue(scanLinePattern(root, STATIC_RULE_CALL).isEmpty());

            writeFixture(root, "DirtyUi.java",
                    "import io.github.abdurazaaqmohammed.ui.main.MainActivity;",
                    "class DirtyUi {",
                    "    android.view.View view;",
                    "    int run() { return AccessFlagRules.isPublic(1); }",
                    "}");
            List<String> domainHits = scanLinePattern(root, DOMAIN_UI_REF);
            assertEquals(2, domainHits.size());
            assertTrue(domainHits.stream().allMatch(h -> h.startsWith("DirtyUi.java")));
            List<String> staticHits = scanLinePattern(root, STATIC_RULE_CALL);
            assertEquals(1, staticHits.size());

            // G3 scanner: constructors and interface returns pass, *Impl returns fail.
            writeFixture(root, "SampleLocator.java",
                    "public class SampleLocator {",
                    "    public SampleLocator() {}",
                    "    public Clean themeColors() { return new Clean(); }",
                    "    public DirtyImpl editorSessionFactory() { return new DirtyImpl(); }",
                    "}");
            List<String> slHits = scanCompositionRootImplReturns(
                    root.resolve("SampleLocator.java"));
            assertEquals(1, slHits.size());
            assertTrue(slHits.get(0).contains("DirtyImpl"));
        } finally {
            deleteRecursively(root);
        }
    }

    /**
     * Fixture proofs for the domain-data, domain-Context and data-UI/view
     * hard gates against temp-dir sources.
     */
    @Test
    public void hardLayerGateFixturesFire() throws IOException {
        Path root = Files.createTempDirectory("archgate-hardlayers");
        try {
            writeFixture(root, "CleanDomain.java",
                    "package io.github.abdurazaaqmohammed.domain.editor;",
                    "class CleanDomain {",
                    "    // data.prefs and android.content.Context in comments stay masked",
                    "    int value() { return 1; }",
                    "}");
            assertTrue(scanLinePattern(root, DOMAIN_DATA_REF).isEmpty());
            assertTrue(scanLinePattern(root, DOMAIN_CONTEXT_REF).isEmpty());
            assertTrue(scanLinePattern(root, DATA_ANDROID_VIEW_REF).isEmpty());
            assertTrue(scanLinePattern(root, DATA_LAYER_UI_PKG).isEmpty());

            writeFixture(root, "DirtyLayer.java",
                    "import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;",
                    "import io.github.abdurazaaqmohammed.ui.main.MainActivity;",
                    "class DirtyLayer {",
                    "    android.content.Context context;",
                    "    android.view.View view;",
                    "}");
            assertEquals(1, scanLinePattern(root, DOMAIN_DATA_REF).size());
            assertEquals(1, scanLinePattern(root, DOMAIN_CONTEXT_REF).size());
            assertEquals(1, scanLinePattern(root, DATA_ANDROID_VIEW_REF).size());
            assertEquals(1, scanLinePattern(root, DATA_LAYER_UI_PKG).size());
        } finally {
            deleteRecursively(root);
        }
    }

    /** Line-based masked scanner shared by G1, G2 and their fixture. */
    private static List<String> scanLinePattern(Path root, Pattern pattern)
            throws IOException {
        List<String> hits = new ArrayList<>();
        walk(root, path -> {
            String rel = root.relativize(path).toString().replace('\\', '/');
            for (String line : maskComments(read(path)).split("\n")) {
                if (pattern.matcher(line).find()) hits.add(rel + " -> " + line.trim());
            }
        });
        return hits;
    }

    /** Checks public method return types on one composition-root source file. */
    private static List<String> scanCompositionRootImplReturns(Path file)
            throws IOException {
        List<String> hits = new ArrayList<>();
        String masked = maskComments(read(file));
        Matcher m = COMPOSITION_METHOD.matcher(masked);
        while (m.find()) {
            String type = m.group(1);
            String simple = type.substring(type.lastIndexOf('.') + 1);
            if (simple.endsWith("Impl")) hits.add(type + " in " + file.getFileName());
        }
        return hits;
    }


    /**
     * Zero-bypass global UI gate: no class under ui/ may instantiate *Impl
     * (simple or fully-qualified new) and no *Impl class may be declared inside
     * ui/ to hide its implementation from the consumer scanner. No allow-list.
     */
    @Test
    public void uiMayNotContainOrInstantiateImpls() throws IOException {
        Path uiRoot = SRC.resolve("io/github/abdurazaaqmohammed/ui");
        List<String> created = scanLinePattern(uiRoot, FQCN_NEW_IMPL);
        List<String> declared = scanLinePattern(uiRoot, IMPL_TYPE_DECL);
        assertTrue("ui/ must not instantiate *Impl (FQCN included):\n  "
                + String.join("\n  ", created), created.isEmpty());
        assertTrue("ui/ must not declare *Impl classes; put implementations in data/ or domain impl homes:\n  "
                + String.join("\n  ", declared), declared.isEmpty());
    }

    /**
     * Independent vertical folder gates for readers, viewers and players
     * (mirrors editor layout; see docs/THREE_LAYER_ARCHITECTURE.md section 2.2).
     * Applies automatically to every new subfolder with zero allow-lists:
     * - data/{reader,viewer,player}/** must not reference ui.*
     * - ui/reader/ and ui/player/ sources must live in a <family>/ subfolder
     *   (no loose files in the category root) and must not reference data.*
     * - ui/viewer/<family>/ subfolders (e.g. image/) must not reference data.*
     * domain/{reader,viewer,player}/** is already covered globally by gate G1.
     * Legacy flat files directly in ui/viewer/ root are outside subfolder scope.
     */
    @Test
    public void readerViewerPlayerFoldersUseThreeLayers() throws IOException {
        for (String cat : List.of("reader", "viewer", "player")) {
            List<String> dataUi = scanLinePattern(
                    SRC.resolve("io/github/abdurazaaqmohammed/data/" + cat), DATA_LAYER_UI_PKG);
            assertTrue("data/" + cat + " must not reference ui.*:\n  "
                    + String.join("\n  ", dataUi), dataUi.isEmpty());
        }
        for (String cat : List.of("reader", "player")) {
            Path uiCat = SRC.resolve("io/github/abdurazaaqmohammed/ui/" + cat);
            List<String> hits = scanFamilyUiRoot(uiCat);
            assertTrue("ui/" + cat + " must use independent <family>/ folders and stay data/Impl-free:\n  "
                    + String.join("\n  ", hits), hits.isEmpty());
        }
        Path viewerRoot = SRC.resolve("io/github/abdurazaaqmohammed/ui/viewer");
        List<String> viewerHits = new ArrayList<>();
        if (Files.isDirectory(viewerRoot)) {
            try (Stream<Path> dirs = Files.list(viewerRoot)) {
                for (Path sub : dirs.filter(Files::isDirectory).toList()) {
                    for (String d : scanUiDataFree(sub)) viewerHits.add(d);
                    for (String n : scanLinePattern(sub, FQCN_NEW_IMPL)) viewerHits.add(n);
                }
            }
        }
        assertTrue("ui/viewer/<family>/ subfolders must stay data/Impl-free:\n  "
                + String.join("\n  ", viewerHits), viewerHits.isEmpty());
    }

    /** Fixture proof for UI Impl ban, domain defaultInstance, and vertical family folders. */
    @Test
    public void zeroBypassAndVerticalFolderFixturesFire() throws IOException {
        Path root = Files.createTempDirectory("archgate-vertical");
        try {
            Path cleanUi = root.resolve("clean-ui");
            Files.createDirectories(cleanUi);
            writeFixture(cleanUi, "PdfScreen.java",
                    "package io.github.abdurazaaqmohammed.ui.reader.pdf;",
                    "class PdfScreen { Object f = AccessFlagRules.defaultInstance(); }");
            assertTrue(scanLinePattern(cleanUi, FQCN_NEW_IMPL).isEmpty());
            assertTrue(scanLinePattern(cleanUi, IMPL_TYPE_DECL).isEmpty());
            assertTrue(scanLinePattern(cleanUi, STATIC_RULE_CALL).isEmpty());

            writeFixture(cleanUi, "DirtyImpl.java",
                    "class DirtyImpl {",
                    "    Object a = new io.github.abdurazaaqmohammed.domain.editor.theme.ThemeColorsImpl();",
                    "}");
            assertEquals(1, scanLinePattern(cleanUi, FQCN_NEW_IMPL).size());
            assertEquals(1, scanLinePattern(cleanUi, IMPL_TYPE_DECL).size());

            Path cleanReader = root.resolve("clean-reader");
            Path pdfDir = cleanReader.resolve("pdf");
            Files.createDirectories(pdfDir);
            writeFixture(pdfDir, "PdfReaderActivity.java",
                    "package io.github.abdurazaaqmohammed.ui.reader.pdf;",
                    "import io.github.abdurazaaqmohammed.domain.editor.EditorSession;",
                    "class PdfReaderActivity { EditorSession s; }");
            assertTrue(scanFamilyUiRoot(cleanReader).isEmpty());

            Path dirtyReader = root.resolve("dirty-reader");
            Files.createDirectories(dirtyReader.resolve("pdf"));
            writeFixture(dirtyReader, "LooseActivity.java",
                    "class LooseActivity {}");
            writeFixture(dirtyReader.resolve("pdf"), "BadActivity.java",
                    "import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;",
                    "class BadActivity {}");
            List<String> dirtyHits = scanFamilyUiRoot(dirtyReader);
            assertEquals(2, dirtyHits.size());
        } finally {
            deleteRecursively(root);
        }
    }

    /** Checks a ui/<category>/ root: no loose files outside <family>/ and no data.* references. */
    private static List<String> scanFamilyUiRoot(Path uiCategoryRoot) throws IOException {
        List<String> hits = new ArrayList<>();
        if (!Files.isDirectory(uiCategoryRoot)) return hits;
        try (Stream<Path> entries = Files.list(uiCategoryRoot)) {
            for (Path p : entries.filter(Files::isRegularFile).toList()) {
                String name = p.getFileName().toString();
                if (name.endsWith(".java") || name.endsWith(".kt")) {
                    hits.add("Loose UI file outside <family>/: " + name);
                }
            }
        }
        for (String d : scanUiDataFree(uiCategoryRoot)) hits.add(d);
        for (String n : scanLinePattern(uiCategoryRoot, FQCN_NEW_IMPL)) hits.add(n);
        return hits;
    }


    private static final Pattern READER_FORBIDDEN_COUPLE = Pattern.compile(
            "io\\.github\\.abdurazaaqmohammed\\.feature\\."
                    + "|io\\.github\\.abdurazaaqmohammed\\.data\\."
                    + "|\\b(SharedPreferences|PreferenceManager|PdfRenderer"
                    + "|ReaderStore|ReaderLibraryStore|ReaderLibraryScanner|ReaderSettings"
                    + "|PdfPageEngine|EpubEngine|OfficeDocEngine|TextBookEngine|ImagePageEngine"
                    + "|DjvuEngine|MupdfPack|DjvuPack|ReaderPackDownloader|SpeechPlayback"
                    + "|ReadAloudCoordinator|FileInputStream|FileOutputStream)\\b");

    /**
     * Strict reader vertical gate: ui/reader/** consumers reference only domain
     * interfaces (never feature.* implementations, data.*, SharedPreferences,
     * framework PdfRenderer, or concrete reader engine/store classes), and all
     * reader vertical source files stay small (<=800 lines; shell Activity <=400).
     * Zero allow-list. See docs/THREE_LAYER_ARCHITECTURE.md.
     */
    @Test
    public void readerPackagesUseOnlyInterfacesAndStaySmall() throws IOException {
        List<String> coupling = scanLinePattern(
                SRC.resolve("io/github/abdurazaaqmohammed/ui/reader"), READER_FORBIDDEN_COUPLE);
        assertTrue("ui/reader must use domain interfaces only (no feature/data/prefs/concrete engine):\n  "
                + String.join("\n  ", coupling), coupling.isEmpty());

        List<String> tooLong = new ArrayList<>();
        walk(SRC.resolve("io/github/abdurazaaqmohammed/ui/reader"), path -> {
            int lines = read(path).split("\n").length;
            int limit = path.getFileName().toString().endsWith("Activity.java") ? 400 : 800;
            if (lines > limit) tooLong.add(relPath(path) + " has " + lines + " lines (limit " + limit + ")");
        });
        walk(SRC.resolve("io/github/abdurazaaqmohammed/domain/reader"), path -> {
            int lines = read(path).split("\n").length;
            if (lines > 800) tooLong.add(relPath(path) + " has " + lines + " lines (limit 800)");
        });
        assertTrue("Reader vertical files must stay small (no god classes):\n  "
                + String.join("\n  ", tooLong), tooLong.isEmpty());
    }

    /** Fixture proof that the reader coupling regex and line-cap predicate fire. */
    @Test
    public void readerVerticalGateFixtureFires() throws IOException {
        Path root = Files.createTempDirectory("archgate-reader");
        try {
            Path clean = root.resolve("clean");
            Files.createDirectories(clean);
            writeFixture(clean, "CleanBook.java",
                    "package io.github.abdurazaaqmohammed.ui.reader.book;",
                    "import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;",
                    "class CleanBook { ReaderEngine engine; }");
            assertTrue(scanLinePattern(clean, READER_FORBIDDEN_COUPLE).isEmpty());

            writeFixture(clean, "DirtyBook.java",
                    "import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;",
                    "class DirtyBook {",
                    "    Object prefs = SharedPreferences.class;",
                    "    Object e = PdfPageEngine.class;",
                    "    Object fs = FileInputStream.class;",
                    "}");
            List<String> dirty = scanLinePattern(clean, READER_FORBIDDEN_COUPLE);
            assertEquals("Four distinct forbidden lines must be caught", 4, dirty.size());
        } finally {
            deleteRecursively(root);
        }
    }

}
