package io.github.abdurazaaqmohammed.arch;

import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.Test;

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
        FROZEN_CAPS.put("com/apk/axml/aXMLDecoder.java", 714);
        FROZEN_CAPS.put("com/apk/axml/aXMLUtils/AXmlResourceParser.java", 865);
        FROZEN_CAPS.put("com/luoye/dpt/builder/AndroidPackage.java", 956);
        FROZEN_CAPS.put("com/luoye/dpt/util/ZipUtils.java", 617);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/app/ServiceLocator.java", 761);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/data/apk/extract/ApkExtractImpl.java", 816);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/data/apk/extract/PackageInstallQueryImpl.java", 902);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/data/settings/main/AppSettingsPrefsAdapter.java", 692);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/domain/editor/dex/SmaliIndentFormatter.java", 634);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/domain/editor/text/PagedTextFile.java", 628);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/domain/files/FileSearch.java", 1276);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/apk/ApkInstallAnalysis.java", 651);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/apk/ApkOverlayTools.java", 3346);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/apk/ApkPermissionAnalyzer.java", 713);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/apk/ApkResultHandler.java", 848);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/apk/AppDetailsDialog.java", 657);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/apk/MergeUtil.java", 726);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/apk/OverlayInjectorUtil.java", 2946);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/boot/BootImageEngine.java", 606);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/crypto/FileCryptoEngine.java", 1224);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/database/DatabaseFiles.java", 727);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/database/DatabaseRuntimeLibs.java", 693);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/database/h2/H2Editor.java", 655);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/editor/CustomSyntaxManager.java", 1037);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/files/AxmlBulkReplaceEngine.java", 779);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/files/BookmarksController.java", 1432);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/files/FileOpener.java", 3637);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/files/RightMenuController.java", 654);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/files/SettingsController.java", 4189);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/files/SidebarController.java", 1929);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/files/network/s3/S3RemoteClient.java", 622);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/httpserv/FileHttpServer.java", 995);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/reader/ReaderMetadata.java", 638);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/reader/TextBookEngine.java", 1771);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/sqlite/SqliteEditor.java", 1666);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/system/LogcatService.java", 628);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/system/SystemImageEngine.java", 622);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/system/ToolsHubActivity.java", 743);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/system/appops/AppOpsEngine.java", 1026);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/webpreview/detector/WebProjectDetector.java", 690);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/webpreview/engine/WebViewEngine.java", 785);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/feature/webpreview/livecoding/CodePreviewMapper.java", 782);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/i18n/LanguagePacks.java", 708);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/mcp/McpApkTools.java", 1381);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/mcp/McpFileTools.java", 759);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/mcp/McpNativeTools.java", 755);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/mcp/McpToolRegistry.java", 644);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/mcp/McpZipTools.java", 675);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/nativelib/ElfParser.java", 689);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/plugins/themes/LocalThemes.java", 1516);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/plugins/themes/ThemePacks.java", 1527);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/api/DeadManProtectionManager.java", 636);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/api/PrivilegeManager.java", 919);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/api/ShellCommandAuditor.java", 1401);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/internal/AccessManager.java", 1312);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/internal/MpioServeClient.java", 1002);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/internal/NativeRootManager.java", 1102);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/internal/PrivilegedInstaller.java", 614);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/internal/RootManager.java", 2602);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/internal/ShizukuManager.java", 1483);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/internal/ShizukuShell.java", 606);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/privilege/internal/ipc/ShizukuFileService.java", 904);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/NativeReLibraries.java", 772);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/ArscCompareEngine.java", 1023);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/ArscData.java", 1933);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/ArscEditorActivity.java", 1062);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/ArscEditorPlusActivity.java", 2292);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/JiaguUnpackEngine.java", 680);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/ResGuardObfuscator.java", 720);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/SignWrapper.java", 791);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/deepopt/DeepOptimizer.java", 829);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/frida/FridaGadgetPatcher.java", 798);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/frida/FridaModuleDialog.java", 739);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/loginjection/LogInjectionDialog.java", 670);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/loginjection/LogInjector.java", 2428);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/privacy/PrivacyAuditDialog.java", 692);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/apk/privacy/PrivacyBytecodeEngine.java", 1196);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/arm64/Arm64Assembler.java", 1942);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/arm64/ArmFunctionDiscovery.java", 846);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/arm64/decoder/Arm32DisasmDecoder.java", 832);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/arm64/decoder/ArmDisasmDecoder.java", 29794);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/arm64/decoder/ArmDisasmHelper.java", 1531);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/cfg/CfgGraph.java", 1062);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/dart/DartClusterParser.java", 1073);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/dex/DexCompareEngine.java", 1126);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/dex/DexTools.java", 1700);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/diff/HexDiffEngine.java", 741);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/disasm/NativeAnalyzer.java", 747);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/elf/ElfStructureReader.java", 1255);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/impl/DefaultNativeReFacade.java", 757);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/impl/apktools/extract/ApkInstallAnalysisBridge.java", 699);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/jasm/JasmMethodParser.java", 724);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/pseudocode/DecompilerEngine.java", 868);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/translation/ArscTranslationEngine.java", 647);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/ui/CfgView.java", 1173);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/ui/FunctionDetailActivity.java", 3445);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/re/ui/SOEditorActivity.java", 5663);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/apk/APKExtractorActivity.java", 2203);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/apk/ApkInfoDialogs.java", 1947);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/apk/ApkInstallDialogHelper.java", 969);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/apk/ApkManifestEditor.java", 1985);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/apk/InstallInfoDialog.java", 735);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/common/icon/FileIconArt.java", 1169);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/common/theme/ThemeEditorDialog.java", 1919);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/common/theme/ThemePackEditorColors.java", 634);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/common/theme/ThemeRegistry.java", 1692);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/common/util/MinimizedEditors.java", 779);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/database/H2ViewerActivity.java", 1119);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/database/KeyValueViewerActivity.java", 897);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/database/RealmViewerActivity.java", 1262);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/database/SqliteViewerActivity.java", 2565);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/dumper/PartitionDumperDialog.java", 933);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/arsc/ArscTextActivity.java", 968);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/arsc/ArscTranslationActivity.java", 727);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/core/FilePickerDialog.java", 694);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/core/HangingIndentWordwrapLayout.java", 1207);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/core/TextActionWindow.java", 1245);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorFragment.java", 3837);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexEditorActivity.java", 5308);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/dex/activity/TranslationModeActivity.java", 2743);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/dex/adapter/StringAdapter.java", 639);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/dex/adapter/TreeAdapter.java", 1241);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/dex/fragment/SearchFragment.java", 2888);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/dex/fragment/SmaliMethodFieldListFragment.java", 1780);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/dex/utils/ClassTree.java", 2360);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/dex/utils/DexClassRenamer.java", 763);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/diff/DiffSelectionOverlayView.java", 810);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/diff/DualDiffCanvasView.java", 1046);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/hex/HexEditorActivity.java", 2162);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/text/PagedTextEditorActivity.java", 1132);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java", 2721);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/files/ChecksumDialogs.java", 833);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/files/EntryDialogs.java", 1676);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/files/FileSearchController.java", 2888);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/files/RecycleBinActivity.java", 802);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/files/SplitDialog.java", 607);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/files/crypto/FileCryptoActivity.java", 1246);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/files/settings/MainSettingsActivity.java", 949);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/main/FileIconLoader.java", 2277);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java", 2503);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/main/FilePropertiesDialog.java", 1549);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/main/MainActivity.java", 6600);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/main/MainArchiveDialogsHelper.java", 682);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java", 2590);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/main/RightMenuAdapter.java", 662);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/main/SidebarAdapter.java", 1064);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/network/NetworkConnectionsDialog.java", 777);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/network/lan/LanTransferActivity.java", 820);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/organizer/OrganizerActivity.java", 669);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/organizer/RuleEditorActivity.java", 880);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/player/media/MediaPlayerActivity.java", 1728);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/signing/SignatureKeyDialog.java", 1113);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/system/FridaConsoleActivity.java", 682);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/system/LogcatActivity.java", 1411);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/system/SetEditActivity.java", 961);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/system/StorageManagerActivity.java", 1126);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/system/WifiManagerActivity.java", 792);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/system/appops/AppOpsDetailActivity.java", 855);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/system/ocr/ScreenOcrActivity.java", 687);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/system/shell/CommandShellActivity.java", 2378);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/ApkDrawableRenderer.java", 651);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/ImageEditActivity.java", 1978);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/PlayerManager.java", 1644);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/SharedEntryActivity.java", 1709);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/SharedPathResolver.java", 1161);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/XmlDrawable.java", 646);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/compare/CompareAxmlActivity.java", 853);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/compare/CompareDexActivity.java", 2488);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/compare/CompareHexActivity.java", 722);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/compare/CompareTextActivity.java", 1177);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/compare/CompareZipDialog.java", 616);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/elf/NativeReActivity.java", 1650);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/image/ImageViewerActivity.java", 1741);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/image/NinePatchEditorDialog.java", 623);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/rive/RiveViewerActivity.java", 653);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/web/JavaScriptConsoleActivity.java", 620);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/viewer/web/WebPreviewStudioActivity.java", 714);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/webpreview/livecoding/LiveCodeEditor.java", 1029);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/ui/webpreview/livecoding/LiveCodingWorkspace.java", 1023);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/archive/ArchiveBrowseUtil.java", 1370);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/archive/ArchiveStagingSession.java", 919);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/archive/ArchiveUtil.java", 769);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/archive/IncrementalZipUpdater.java", 829);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/archive/SplitArchiveUtil.java", 1080);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/archive/ZipCompat.java", 906);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/image/JpegLosslessTransformer.java", 958);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/io/BatchTextReplaceEngine.java", 1015);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/io/FileUtils.java", 882);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/io/ProgressManager.java", 1729);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/io/RecycleBin.java", 758);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/io/RenameUtil.java", 1039);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/svg/SvgVectorConverter.java", 1024);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/text/MarkdownHtmlRenderer.java", 945);
        FROZEN_CAPS.put("io/github/abdurazaaqmohammed/util/text/TextDiffEngine.java", 629);
        FROZEN_CAPS.put("io/github/codehasan/colorpicker/services/ColorPickerService.java", 677);
        FROZEN_CAPS.put("io/github/ratul/topactivity/analysis/UiSelector.java", 1221);
        FROZEN_CAPS.put("io/github/ratul/topactivity/analysis/UiSnapshotExporter.java", 961);
        FROZEN_CAPS.put("io/github/ratul/topactivity/manager/InspectOverlayManager.java", 785);
        FROZEN_CAPS.put("io/github/ratul/topactivity/manager/PopupManager.java", 687);
        FROZEN_CAPS.put("io/github/ratul/topactivity/ui/UiAnalysisFlow.java", 721);
        FROZEN_CAPS.put("io/github/ratul/topactivity/ui/UiAnalysisPanel.java", 1810);
    }

    @Test
    public void nonLegacyFilesMustStayAtOrBelow600Lines() throws IOException {
        Path src = sourceRoot();
        StringBuilder bad = new StringBuilder();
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
        assertTrue("Files above 600 lines are forbidden (shrink or move code out): " + bad,
                bad.length() == 0);
    }

    @Test
    public void legacyFrozenCapsNeverGrowAndGraduateAt600() throws IOException {
        Path src = sourceRoot();
        StringBuilder bad = new StringBuilder();
        for (Map.Entry<String, Integer> e : FROZEN_CAPS.entrySet()) {
            Path p = src.resolve(e.getKey());
            if (!Files.exists(p)) {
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

    private static Path sourceRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        Path a = cwd.resolve("app/src/main/java");
        if (Files.isDirectory(a)) return a;
        Path b = cwd.resolve("src/main/java");
        if (Files.isDirectory(b)) return b;
        throw new IllegalStateException("app/src/main/java not found from " + cwd);
    }
}
