package io.github.abdurazaaqmohammed.arch;

import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.Test;
import io.github.abdu.data.apk.extract.ApkExtractImpl;
import io.github.abdu.data.apk.extract.PackageInstallQueryImpl;
import io.github.abdu.data.settings.main.AppSettingsPrefsAdapter;
import io.github.abdu.domain.files.FileSearch;
import io.github.abdu.domain.loginjection.LogInjector;
import io.github.abdu.domain.privacy.PrivacyBytecodeEngine;
import io.github.abdu.feature.sqlite.SqliteEditor;
import io.github.abdu.feature.system.appops.AppOpsEngine;
import io.github.abdu.i18n.LanguagePacks;
import io.github.abdu.mcp.McpApkTools;
import io.github.abdu.mcp.McpFileTools;
import io.github.abdu.mcp.McpNativeTools;
import io.github.abdu.mcp.McpToolRegistry;
import io.github.abdu.mcp.McpZipTools;
import io.github.abdu.nativelib.ElfParser;
import io.github.abdu.plugins.themes.LocalThemes;
import io.github.abdu.plugins.themes.ThemePacks;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.privilege.api.ShellCommandAuditor;
import io.github.abdu.privilege.internal.AccessManager;
import io.github.abdu.privilege.internal.MpioServeClient;
import io.github.abdu.privilege.internal.NativeRootManager;
import io.github.abdu.privilege.internal.RootManager;
import io.github.abdu.privilege.internal.ShizukuManager;
import io.github.abdu.privilege.internal.ipc.ShizukuFileService;
import io.github.abdu.re.api.ArmFunctionDiscovery;
import io.github.abdu.re.api.CfgGraph;
import io.github.abdu.re.api.ElfStructureReader;
import io.github.abdu.re.api.NativeAnalyzer;
import io.github.abdu.re.api.SignWrapper;
import io.github.abdu.re.apk.ArscCompareEngine;
import io.github.abdu.re.apk.ArscData;
import io.github.abdu.re.apk.JiaguUnpackEngine;
import io.github.abdu.re.apk.ResGuardObfuscator;
import io.github.abdu.re.apk.deepopt.DeepOptimizer;
import io.github.abdu.re.arm64.Arm64Assembler;
import io.github.abdu.re.arm64.decoder.Arm32DisasmDecoder;
import io.github.abdu.re.arm64.decoder.ArmDisasmDecoder;
import io.github.abdu.re.arm64.decoder.ArmDisasmHelper;
import io.github.abdu.re.dart.DartClusterParser;
import io.github.abdu.re.dex.DexCompareEngine;
import io.github.abdu.re.dex.DexTools;
import io.github.abdu.re.diff.HexDiffEngine;
import io.github.abdu.re.jasm.JasmMethodParser;
import io.github.abdu.re.pseudocode.DecompilerEngine;
import io.github.abdu.ui.apk.APKExtractorActivity;
import io.github.abdu.ui.apk.ApkInfoDialogs;
import io.github.abdu.ui.apk.ApkInstallDialogHelper;
import io.github.abdu.ui.apk.ApkManifestEditor;
import io.github.abdu.ui.apk.ApkResultHandler;
import io.github.abdu.ui.apk.ArscEditorActivity;
import io.github.abdu.ui.apk.ArscEditorPlusActivity;
import io.github.abdu.ui.apk.InstallInfoDialog;
import io.github.abdu.ui.apk.frida.FridaModuleDialog;
import io.github.abdu.ui.common.icon.FileIconArt;
import io.github.abdu.ui.common.theme.ThemeEditorDialog;
import io.github.abdu.ui.common.theme.ThemePackEditorColors;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.MinimizedEditors;
import io.github.abdu.ui.database.H2ViewerActivity;
import io.github.abdu.ui.database.KeyValueViewerActivity;
import io.github.abdu.ui.database.RealmViewerActivity;
import io.github.abdu.ui.database.SqliteViewerActivity;
import io.github.abdu.ui.dumper.PartitionDumperDialog;
import io.github.abdu.ui.editor.arsc.ArscTextActivity;
import io.github.abdu.ui.editor.arsc.ArscTranslationActivity;
import io.github.abdu.ui.editor.core.HangingIndentWordwrapLayout;
import io.github.abdu.ui.editor.core.TextActionWindow;
import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdu.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdu.ui.editor.dex.activity.TranslationModeActivity;
import io.github.abdu.ui.editor.dex.fragment.SearchFragment;
import io.github.abdu.ui.editor.dex.fragment.SmaliMethodFieldListFragment;
import io.github.abdu.ui.editor.dex.utils.ClassTree;
import io.github.abdu.ui.editor.dex.utils.DexClassRenamer;
import io.github.abdu.ui.editor.diff.DiffSelectionOverlayView;
import io.github.abdu.ui.editor.diff.DualDiffCanvasView;
import io.github.abdu.ui.editor.hex.HexEditorActivity;
import io.github.abdu.ui.editor.text.PagedTextEditorActivity;
import io.github.abdu.ui.editor.text.TextEditorActivity;
import io.github.abdu.ui.files.BookmarksController;
import io.github.abdu.ui.files.ChecksumDialogs;
import io.github.abdu.ui.files.EntryDialogs;
import io.github.abdu.ui.files.FileOpener;
import io.github.abdu.ui.files.FileSearchController;
import io.github.abdu.ui.files.MainFilesArrayAdapter;
import io.github.abdu.ui.files.RecycleBinActivity;
import io.github.abdu.ui.files.SidebarController;
import io.github.abdu.ui.files.crypto.FileCryptoActivity;
import io.github.abdu.ui.files.settings.MainSettingsActivity;
import io.github.abdu.ui.main.FileIconLoader;
import io.github.abdu.ui.main.FileOperationsHelper;
import io.github.abdu.ui.main.FilePropertiesDialog;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.network.NetworkConnectionsDialog;
import io.github.abdu.ui.network.lan.LanTransferActivity;
import io.github.abdu.ui.organizer.OrganizerActivity;
import io.github.abdu.ui.organizer.RuleEditorActivity;
import io.github.abdu.ui.player.media.MediaPlayerActivity;
import io.github.abdu.ui.signing.SignatureKeyDialog;
import io.github.abdu.ui.system.FridaConsoleActivity;
import io.github.abdu.ui.system.LogcatActivity;
import io.github.abdu.ui.system.SetEditActivity;
import io.github.abdu.ui.system.StorageManagerActivity;
import io.github.abdu.ui.system.ToolsHubActivity;
import io.github.abdu.ui.system.WifiManagerActivity;
import io.github.abdu.ui.system.appops.AppOpsDetailActivity;
import io.github.abdu.ui.system.ocr.ScreenOcrActivity;
import io.github.abdu.ui.system.shell.CommandShellActivity;
import io.github.abdu.ui.viewer.ImageEditActivity;
import io.github.abdu.ui.viewer.PlayerManager;
import io.github.abdu.ui.viewer.SharedEntryActivity;
import io.github.abdu.ui.viewer.SharedPathResolver;
import io.github.abdu.ui.viewer.compare.CompareAxmlActivity;
import io.github.abdu.ui.viewer.compare.CompareDexActivity;
import io.github.abdu.ui.viewer.compare.CompareHexActivity;
import io.github.abdu.ui.viewer.compare.CompareTextActivity;
import io.github.abdu.ui.viewer.elf.CfgView;
import io.github.abdu.ui.viewer.elf.NativeReActivity;
import io.github.abdu.ui.viewer.image.ImageViewerActivity;
import io.github.abdu.ui.webpreview.engine.WebViewEngine;
import io.github.abdu.ui.webpreview.livecoding.LiveCodeEditor;
import io.github.abdu.ui.webpreview.livecoding.LiveCodingWorkspace;
import io.github.abdu.util.archive.ArchiveBrowseUtil;
import io.github.abdu.util.archive.ArchiveStagingSession;
import io.github.abdu.util.archive.ArchiveUtil;
import io.github.abdu.util.archive.IncrementalZipUpdater;
import io.github.abdu.util.archive.SplitArchiveUtil;
import io.github.abdu.util.archive.ZipCompat;
import io.github.abdu.util.image.JpegLosslessTransformer;
import io.github.abdu.util.io.BatchTextReplaceEngine;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.RecycleBin;
import io.github.abdu.util.io.RenameUtil;
import io.github.abdu.util.svg.SvgVectorConverter;
import io.github.abdu.util.text.MarkdownHtmlRenderer;

/**
 * Hard line-count budget enforced by tests (AGENTS.md section 5.6).
 * 1. Every file not in FROZEN_CAPS must have at most 600 lines.
 * 2. Every file in FROZEN_CAPS must stay at or below its frozen line count.
 * 3. When a file drops to 600 lines or below, remove it from FROZEN_CAPS
 *    so it joins the permanent 600-line group. Caps never grow.
 */
public class FileLineCapsRatchetTest {

    private static final int MAX_LINES = 600;

    private static final Map<String, Integer> FROZEN_CAPS = new LinkedHashMap<>();

    static {
        FROZEN_CAPS.put("android/sun/security/ec/NamedCurve.java", 664);
        FROZEN_CAPS.put("android/sun/security/pkcs/PKCS7.java", 723);
        FROZEN_CAPS.put("android/sun/security/pkcs/PKCS9Attribute.java", 838);
        FROZEN_CAPS.put("android/sun/security/pkcs12/PKCS12KeyStore.java", 1501);
        FROZEN_CAPS.put("android/sun/security/provider/JavaKeyStore.java", 750);
        FROZEN_CAPS.put("android/sun/security/provider/X509Factory.java", 680);
        FROZEN_CAPS.put("android/sun/security/util/DerValue.java", 920);
        FROZEN_CAPS.put("android/sun/security/util/ObjectIdentifier.java", 665);
        FROZEN_CAPS.put("android/sun/security/x509/AVA.java", 1264);
        FROZEN_CAPS.put("android/sun/security/x509/AlgorithmId.java", 947);
        FROZEN_CAPS.put("android/sun/security/x509/X500Name.java", 1370);
        FROZEN_CAPS.put("android/sun/security/x509/X509CRLImpl.java", 1283);
        FROZEN_CAPS.put("android/sun/security/x509/X509CertImpl.java", 1844);
        FROZEN_CAPS.put("android/sun/security/x509/X509CertInfo.java", 988);
        FROZEN_CAPS.put("com/apk/axml/aXMLUtils/AXmlResourceParser.java", 865);
        FROZEN_CAPS.put("com/luoye/dpt/builder/AndroidPackage.java", 956);
        FROZEN_CAPS.put("com/luoye/dpt/util/ZipUtils.java", 617);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/app/ServiceLocator.java", 755);
        FROZEN_CAPS.put("io/github/abdu/data/apk/extract/ApkExtractImpl.java", 816);
        FROZEN_CAPS.put("io/github/abdu/data/apk/extract/PackageInstallQueryImpl.java", 858);
        FROZEN_CAPS.put("io/github/abdu/data/settings/main/AppSettingsPrefsAdapter.java", 709);
        FROZEN_CAPS.put("io/github/abdu/domain/files/FileSearch.java", 1276);
        FROZEN_CAPS.put("io/github/abdu/privilege/internal/RootManager.java", 2577);
        FROZEN_CAPS.put("io/github/abdu/ui/apk/ApkResultHandler.java", 820);
        FROZEN_CAPS.put("io/github/abdu/ui/database/SqliteViewerActivity.java", 2729);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/core/UnifiedEditorFragment.java", 4023);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/dex/activity/DexEditorActivity.java", 5440);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/dex/activity/TranslationEntriesUiHelper.java", 791);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/dex/adapter/StringAdapter.java", 712);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/dex/fragment/SearchFragment.java", 3113);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/text/TextEditorActivity.java", 2916);
        FROZEN_CAPS.put("io/github/abdu/ui/files/BookmarksController.java", 1416);
        FROZEN_CAPS.put("io/github/abdu/ui/files/FileOpener.java", 3181);
        FROZEN_CAPS.put("io/github/abdu/ui/files/FileSearchController.java", 3024);
        FROZEN_CAPS.put("io/github/abdu/ui/files/SidebarController.java", 1794);
        FROZEN_CAPS.put("io/github/abdu/feature/sqlite/SqliteEditor.java", 1666);
        FROZEN_CAPS.put("io/github/abdu/feature/system/appops/AppOpsEngine.java", 1026);
        FROZEN_CAPS.put("io/github/abdu/ui/main/FileOperationsHelper.java", 2709);
        FROZEN_CAPS.put("io/github/abdu/ui/main/MainActivity.java", 7172);
        FROZEN_CAPS.put("io/github/abdu/ui/webpreview/engine/WebViewEngine.java", 786);
        FROZEN_CAPS.put("io/github/abdu/i18n/LanguagePacks.java", 698);
        FROZEN_CAPS.put("io/github/abdu/ui/system/ToolsHubActivity.java", 727);
        FROZEN_CAPS.put("io/github/abdu/mcp/McpApkTools.java", 1381);
        FROZEN_CAPS.put("io/github/abdu/mcp/McpFileTools.java", 759);
        FROZEN_CAPS.put("io/github/abdu/mcp/McpNativeTools.java", 755);
        FROZEN_CAPS.put("io/github/abdu/mcp/McpToolRegistry.java", 644);
        FROZEN_CAPS.put("io/github/abdu/mcp/McpZipTools.java", 675);
        FROZEN_CAPS.put("io/github/abdu/nativelib/ElfParser.java", 689);
        FROZEN_CAPS.put("io/github/abdu/plugins/themes/LocalThemes.java", 1516);
        FROZEN_CAPS.put("io/github/abdu/plugins/themes/ThemePacks.java", 1527);
        FROZEN_CAPS.put("io/github/abdu/privilege/api/PrivilegeManager.java", 919);
        FROZEN_CAPS.put("io/github/abdu/privilege/api/ShellCommandAuditor.java", 1399);
        FROZEN_CAPS.put("io/github/abdu/privilege/internal/AccessManager.java", 1312);
        FROZEN_CAPS.put("io/github/abdu/privilege/internal/MpioServeClient.java", 994);
        FROZEN_CAPS.put("io/github/abdu/privilege/internal/NativeRootManager.java", 1102);
        FROZEN_CAPS.put("io/github/abdu/privilege/internal/ShizukuManager.java", 1483);
        FROZEN_CAPS.put("io/github/abdu/privilege/internal/ipc/ShizukuFileService.java", 904);
        FROZEN_CAPS.put("io/github/abdu/re/apk/ArscCompareEngine.java", 1010);
        FROZEN_CAPS.put("io/github/abdu/re/apk/ArscData.java", 1933);
        FROZEN_CAPS.put("io/github/abdu/ui/apk/ArscEditorActivity.java", 1047);
        FROZEN_CAPS.put("io/github/abdu/ui/apk/ArscEditorPlusActivity.java", 2252);
        FROZEN_CAPS.put("io/github/abdu/re/apk/JiaguUnpackEngine.java", 680);
        FROZEN_CAPS.put("io/github/abdu/re/apk/ResGuardObfuscator.java", 720);
        FROZEN_CAPS.put("io/github/abdu/re/api/SignWrapper.java", 790);
        FROZEN_CAPS.put("io/github/abdu/re/apk/deepopt/DeepOptimizer.java", 829);
        FROZEN_CAPS.put("io/github/abdu/ui/apk/frida/FridaModuleDialog.java", 682);
        FROZEN_CAPS.put("io/github/abdu/domain/loginjection/LogInjector.java", 2393);
        FROZEN_CAPS.put("io/github/abdu/domain/privacy/PrivacyBytecodeEngine.java", 1195);
        FROZEN_CAPS.put("io/github/abdu/re/arm64/Arm64Assembler.java", 1859);
        FROZEN_CAPS.put("io/github/abdu/re/api/ArmFunctionDiscovery.java", 824);
        FROZEN_CAPS.put("io/github/abdu/re/arm64/decoder/Arm32DisasmDecoder.java", 832);
        FROZEN_CAPS.put("io/github/abdu/re/arm64/decoder/ArmDisasmDecoder.java", 29794);
        FROZEN_CAPS.put("io/github/abdu/re/arm64/decoder/ArmDisasmHelper.java", 1531);
        FROZEN_CAPS.put("io/github/abdu/re/api/CfgGraph.java", 1009);
        FROZEN_CAPS.put("io/github/abdu/re/dart/DartClusterParser.java", 1073);
        FROZEN_CAPS.put("io/github/abdu/re/dex/DexCompareEngine.java", 1126);
        FROZEN_CAPS.put("io/github/abdu/re/dex/DexTools.java", 1678);
        FROZEN_CAPS.put("io/github/abdu/re/diff/HexDiffEngine.java", 741);
        FROZEN_CAPS.put("io/github/abdu/re/api/NativeAnalyzer.java", 747);
        FROZEN_CAPS.put("io/github/abdu/re/api/ElfStructureReader.java", 1179);
        FROZEN_CAPS.put("io/github/abdu/re/impl/DefaultNativeReFacade.java", 757);
        FROZEN_CAPS.put("io/github/abdu/re/jasm/JasmMethodParser.java", 705);
        FROZEN_CAPS.put("io/github/abdu/re/pseudocode/DecompilerEngine.java", 838);
        FROZEN_CAPS.put("io/github/abdu/ui/apk/APKExtractorActivity.java", 2463);
        FROZEN_CAPS.put("io/github/abdu/ui/apk/ApkInfoDialogs.java", 2546);
        FROZEN_CAPS.put("io/github/abdu/ui/apk/ApkInstallDialogHelper.java", 956);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/elf/CfgView.java", 1173);
        FROZEN_CAPS.put("io/github/abdu/ui/apk/ApkManifestEditor.java", 2001);
        FROZEN_CAPS.put("io/github/abdu/ui/apk/InstallInfoDialog.java", 735);
        FROZEN_CAPS.put("io/github/abdu/ui/common/icon/FileIconArt.java", 1169);
        FROZEN_CAPS.put("io/github/abdu/ui/common/theme/ThemeEditorDialog.java", 1909);
        FROZEN_CAPS.put("io/github/abdu/ui/common/theme/ThemePackEditorColors.java", 634);
        FROZEN_CAPS.put("io/github/abdu/ui/common/theme/ThemeRegistry.java", 1724);
        FROZEN_CAPS.put("io/github/abdu/ui/common/util/MinimizedEditors.java", 768);
        FROZEN_CAPS.put("io/github/abdu/ui/database/H2ViewerActivity.java", 1111);
        FROZEN_CAPS.put("io/github/abdu/ui/database/KeyValueViewerActivity.java", 889);
        FROZEN_CAPS.put("io/github/abdu/ui/database/RealmViewerActivity.java", 1254);
        FROZEN_CAPS.put("io/github/abdu/ui/dumper/PartitionDumperDialog.java", 925);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/arsc/ArscTextActivity.java", 958);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/arsc/ArscTranslationActivity.java", 716);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/core/HangingIndentWordwrapLayout.java", 1139);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/core/TextActionWindow.java", 1245);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/dex/activity/TranslationModeActivity.java", 2750);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/dex/adapter/TreeAdapter.java", 1230);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/dex/fragment/SmaliMethodFieldListFragment.java", 1852);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/dex/utils/ClassTree.java", 2360);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/dex/utils/DexClassRenamer.java", 728);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/diff/DiffSelectionOverlayView.java", 810);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/diff/DualDiffCanvasView.java", 1129);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/hex/HexEditorActivity.java", 2143);
        FROZEN_CAPS.put("io/github/abdu/ui/editor/text/PagedTextEditorActivity.java", 1132);
        FROZEN_CAPS.put("io/github/abdu/ui/files/ChecksumDialogs.java", 832);
        FROZEN_CAPS.put("io/github/abdu/ui/files/EntryDialogs.java", 1662);
        FROZEN_CAPS.put("io/github/abdu/ui/files/RecycleBinActivity.java", 724);
        FROZEN_CAPS.put("io/github/abdu/ui/files/crypto/FileCryptoActivity.java", 1236);
        FROZEN_CAPS.put("io/github/abdu/ui/files/settings/MainSettingsActivity.java", 949);
        FROZEN_CAPS.put("io/github/abdu/ui/main/FileIconLoader.java", 2271);
        FROZEN_CAPS.put("io/github/abdu/ui/files/MainFilesArrayAdapter.java", 2768);
        FROZEN_CAPS.put("io/github/abdu/ui/main/FilePropertiesDialog.java", 1540);
        FROZEN_CAPS.put("io/github/abdu/ui/network/NetworkConnectionsDialog.java", 777);
        FROZEN_CAPS.put("io/github/abdu/ui/network/lan/LanTransferActivity.java", 814);
        FROZEN_CAPS.put("io/github/abdu/ui/organizer/OrganizerActivity.java", 669);
        FROZEN_CAPS.put("io/github/abdu/ui/organizer/RuleEditorActivity.java", 880);
        FROZEN_CAPS.put("io/github/abdu/ui/player/media/MediaPlayerActivity.java", 1728);
        FROZEN_CAPS.put("io/github/abdu/ui/signing/SignatureKeyDialog.java", 1113);
        FROZEN_CAPS.put("io/github/abdu/ui/system/FridaConsoleActivity.java", 672);
        FROZEN_CAPS.put("io/github/abdu/ui/system/LogcatActivity.java", 1355);
        FROZEN_CAPS.put("io/github/abdu/ui/system/SetEditActivity.java", 961);
        FROZEN_CAPS.put("io/github/abdu/ui/system/StorageManagerActivity.java", 1121);
        FROZEN_CAPS.put("io/github/abdu/ui/system/WifiManagerActivity.java", 782);
        FROZEN_CAPS.put("io/github/abdu/ui/system/appops/AppOpsDetailActivity.java", 843);
        FROZEN_CAPS.put("io/github/abdu/ui/system/ocr/ScreenOcrActivity.java", 677);
        FROZEN_CAPS.put("io/github/abdu/ui/system/shell/CommandShellActivity.java", 2539);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/ImageEditActivity.java", 2072);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/PlayerManager.java", 1644);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/SharedEntryActivity.java", 1709);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/SharedPathResolver.java", 1161);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/compare/CompareAxmlActivity.java", 909);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/compare/CompareDexActivity.java", 2537);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/compare/CompareHexActivity.java", 722);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/compare/CompareTextActivity.java", 1564);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/elf/NativeReActivity.java", 1650);
        FROZEN_CAPS.put("io/github/abdu/ui/viewer/image/ImageViewerActivity.java", 1737);
        FROZEN_CAPS.put("io/github/abdu/ui/webpreview/livecoding/LiveCodeEditor.java", 1006);
        FROZEN_CAPS.put("io/github/abdu/ui/webpreview/livecoding/LiveCodingWorkspace.java", 1013);
        FROZEN_CAPS.put("io/github/abdu/util/archive/ArchiveBrowseUtil.java", 1368);
        FROZEN_CAPS.put("io/github/abdu/util/archive/ArchiveStagingSession.java", 886);
        FROZEN_CAPS.put("io/github/abdu/util/archive/ArchiveUtil.java", 767);
        FROZEN_CAPS.put("io/github/abdu/util/archive/IncrementalZipUpdater.java", 829);
        FROZEN_CAPS.put("io/github/abdu/util/archive/SplitArchiveUtil.java", 1080);
        FROZEN_CAPS.put("io/github/abdu/util/archive/ZipCompat.java", 906);
        FROZEN_CAPS.put("io/github/abdu/util/image/JpegLosslessTransformer.java", 958);
        FROZEN_CAPS.put("io/github/abdu/util/io/BatchTextReplaceEngine.java", 1015);
        FROZEN_CAPS.put("io/github/abdu/util/io/FileUtils.java", 888);
        FROZEN_CAPS.put("io/github/abdu/util/io/ProgressManager.java", 1716);
        FROZEN_CAPS.put("io/github/abdu/util/io/RecycleBin.java", 757);
        FROZEN_CAPS.put("io/github/abdu/util/io/RenameUtil.java", 1039);
        FROZEN_CAPS.put("io/github/abdu/util/svg/SvgVectorConverter.java", 1024);
        FROZEN_CAPS.put("io/github/abdu/util/text/MarkdownHtmlRenderer.java", 888);
        FROZEN_CAPS.put("io/github/codehasan/colorpicker/services/ColorPickerService.java", 677);
        FROZEN_CAPS.put("io/github/ratul/topactivity/analysis/UiSelector.java", 1118);
        FROZEN_CAPS.put("io/github/ratul/topactivity/analysis/UiSnapshotExporter.java", 961);
        FROZEN_CAPS.put("io/github/ratul/topactivity/manager/InspectOverlayManager.java", 785);
        FROZEN_CAPS.put("io/github/ratul/topactivity/manager/PopupManager.java", 687);
        FROZEN_CAPS.put("io/github/ratul/topactivity/ui/UiAnalysisFlow.java", 721);
        FROZEN_CAPS.put("io/github/ratul/topactivity/ui/UiAnalysisPanel.java", 1810);
    }

    @Test
    public void nonLegacyFilesMustStayAtOrBelow600Lines() throws IOException {
        StringBuilder bad = new StringBuilder();
        for (Path src : sourceRoots()) {
            try (Stream<Path> walk = Files.walk(src)) {
                for (Path p : (Iterable<Path>) walk.filter(p -> p.toString().endsWith(".java"))::iterator) {
                    String rel = src.relativize(p).toString().replace('\\', '/');
                    if (FROZEN_CAPS.containsKey(rel)) continue;
                    long n = Files.lines(p).count();
                    if (n > MAX_LINES) {
                        bad.append("\n  ").append(rel).append(": ").append(n).append(" > 600");
                    }
                }
            }
        }
        assertTrue("Files above 600 lines are forbidden (shrink or move code out): " + bad,
                bad.length() == 0);
    }

    @Test
    public void legacyFrozenCapsNeverGrowAndGraduateAt600() throws IOException {
        StringBuilder bad = new StringBuilder();
        for (Map.Entry<String, Integer> e : FROZEN_CAPS.entrySet()) {
            Path p = locate(e.getKey());
            if (p == null) {
                bad.append("\n  missing (remove stale entry): ").append(e.getKey());
                continue;
            }
            long n = Files.lines(p).count();
            if (n > e.getValue()) {
                bad.append("\n  grew beyond frozen cap (shrink only): ").append(e.getKey())
                        .append(" = ").append(n).append(" > ").append(e.getValue());
            } else if (n <= MAX_LINES) {
                bad.append("\n  graduated (delete from FROZEN_CAPS): ").append(e.getKey())
                        .append(" now ").append(n).append(" lines");
            }
        }
        assertTrue("Legacy line caps violated: " + bad, bad.length() == 0);
    }

    /** Main source roots of every module that carries sources. */
    private static List<Path> sourceRoots() {
        Path cwd = Path.of("").toAbsolutePath();
        for (Path p = cwd; p != null; p = p.getParent()) {
            if (p.resolve("settings.gradle").toFile().isFile()) { cwd = p; break; }
        }
        List<Path> roots = new ArrayList<>();
        for (String module : new String[] {"app", "mp-core", "mp-data", "mp-ui"}) {
            Path p = cwd.resolve(module + "/src/main/java");
            if (Files.isDirectory(p)) roots.add(p);
        }
        if (roots.isEmpty()) {
            Path b = cwd.resolve("src/main/java");
            if (Files.isDirectory(b)) return List.of(b);
            throw new IllegalStateException("no module source roots found from " + cwd);
        }
        return roots;
    }

    /** Locates a package-relative file in any module source root. */
    private static Path locate(String rel) {
        for (Path root : sourceRoots()) {
            Path p = root.resolve(rel);
            if (Files.exists(p)) return p;
        }
        return null;
    }
}
