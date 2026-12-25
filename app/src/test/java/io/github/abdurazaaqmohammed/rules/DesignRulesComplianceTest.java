package io.github.abdurazaaqmohammed.rules;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Design-rule compliance gate. Enforces AGENTS.md section 3 and section 5
 * mechanically so the rules cannot rot back:
 *
 * 1. noRawToast: Toast.makeText only in the MpFeedback helper or an
 *    allowlisted non-Activity fallback. Route the rest through MpFeedback.
 * 2. noRawDialogs: dialog builders only in BaseDialog, PopupMenus, or the
 *    allowlisted DialogUtil subclass. Build every dialog through
 *    BaseDialog.builder.
 * 3. noDirectSu: the "su" literal only under privilege/ or in the
 *    allowlisted terminal and documentation sites.
 * 4. noAdHocConcurrency: threads, executors, handlers only in AppExecutors,
 *    privilege/, the two server acceptor files, or an allowlisted file.
 * 5. noHardcodedColorsNoRtlAttrs: no left/right gravity or margin and
 *    padding attributes in layouts; no hardcoded color literals in Java.
 *
 * Exemption mechanism for rules 1-4: a violation line is exempt when the
 * same file holds "// shortcut:" within 5 lines above it. The exemption
 * budget is capped so the marker cannot become a junk drawer.
 *
 * File allowlists are ratchets: they list sites the audit found before this
 * gate existed. Their sizes must never grow; remove entries as fixes land.
 *
 * Pure JVM: walks the repo source tree from the module working directory.
 */
public class DesignRulesComplianceTest {

    /** Marker that exempts one violation line in rules 1-4. */
    private static final String SHORTCUT_MARKER = "// shortcut:";
    /** Total exempted lines cap across rules 1-4. */
    private static final int SHORTCUT_EXEMPTION_CAP = 40;

    private static final String FIRST_PARTY = "app/src/main/java/io/github/abdurazaaqmohammed";

    /** Vendored trees that must never enter the scan. */
    private static final List<String> VENDORED = List.of(
            "com/luoye", "com/apk", "mt/", "modder/", "rikka",
            "android/sun", "il2cppdumper");

    /** Toast.makeText sites: the helper plus non-Activity fallbacks. */
    private static final Set<String> TOAST_ALLOWED_FILES = Set.of(
            "ui/common/components/MpFeedback.java",
            "data/prefs/MinimizedEditors.java",
            "re/ui/FunctionDetailDialog.java",
            "re/ui/NativeReRowAdapter.java",
            "ui/editor/FilePickerDialog.java",
            "util/io/CopyUtil.java");
    private static final int TOAST_ALLOWED_CAP = 6;

    /** Dialog construction sites: the two sanctioned owners plus DialogUtil. */
    private static final Set<String> DIALOG_ALLOWED_FILES = Set.of(
            "ui/common/base/BaseDialog.java",
            "ui/common/util/PopupMenus.java",
            "ui/common/util/DialogUtil.java");
    private static final int DIALOG_ALLOWED_CAP = 3;

    /** su sites outside privilege/: two terminals plus one doc mention. */
    private static final Set<String> SU_ALLOWED_FILES = Set.of(
            "feature/system/shell/CommandShellActivity.java",
            "feature/system/ProcessMonitorActivity.java",
            "util/misc/LogcatReader.java");

    /** Concurrency owners: shared executor, privilege backends, servers. */
    private static final List<String> CONC_ALLOWED_PREFIXES = List.of(
            "privilege/", "util/misc/AppExecutors");
    private static final Set<String> CONC_ALLOWED_FILES = Set.of(
            "mcp/McpHttpServer.java",
            "feature/httpserv/FileHttpServer.java",
            // Ratchet entries: pre-gate ad-hoc concurrency sites.
            // Remove each entry when its file moves to AppExecutors.
            "data/DexWorkspaceStore.java",
            "feature/apk/ApkEditorSwitcher.java",
            "feature/apk/ApkInfoLoader.java",
            "feature/apk/ApkOptimizeDialog.java",
            "feature/apk/InstallPackageAdapter.java",
            "feature/dumper/PartitionDumperDialog.java",
            "feature/files/BookmarkShortcutDialog.java",
            "feature/files/FtpController.java",
            "feature/files/OperationTasksDialog.java",
            "feature/files/network/NetworkController.java",
            "feature/files/network/NetworkDiscovery.java",
            "feature/files/network/SftpServerService.java",
            "feature/httpserv/HttpFileServerService.java",
            "feature/lan/LanTransferActivity.java",
            "feature/lan/LanTransferServer.java",
            "feature/rive/RiveThumbnailRenderer.java",
            "feature/system/CacheCleaner.java",
            "feature/system/LogcatActivity.java",
            "feature/system/LogcatService.java",
            "feature/system/PrivateDnsTileService.java",
            "feature/system/ProcessMonitorActivity.java",
            "feature/system/StorageManagerActivity.java",
            "feature/system/WifiManagerActivity.java",
            "feature/system/appops/AppOpsActivity.java",
            "feature/system/appops/AppOpsDetailActivity.java",
            "feature/system/ocr/OcrModelDownloads.java",
            "feature/system/ocr/OcrSession.java",
            "feature/system/ocr/ScreenOcrActivity.java",
            "feature/system/ocr/ScreenOcrService.java",
            "feature/system/shell/CommandShellActivity.java",
            "feature/webpreview/detector/WebProjectDetector.java",
            "feature/webpreview/engine/WebViewEngine.java",
            "feature/webpreview/integration/WebPreviewActionHandler.java",
            "feature/webpreview/livecoding/LiveCodingWorkspace.java",
            "feature/webpreview/livecoding/LivePreviewSyncEngine.java",
            "feature/webpreview/livecoding/PreviewElementHighlighter.java",
            "feature/webpreview/livecoding/ProjectFileExplorer.java",
            "feature/webpreview/tools/ErudaDevToolsController.java",
            "feature/webpreview/tools/ProjectFileMonitor.java",
            "feature/webpreview/ui/JavaScriptConsoleActivity.java",
            "feature/webpreview/ui/ProjectPreviewActivity.java",
            "feature/webpreview/ui/ResponsiveInspectorActivity.java",
            "feature/webpreview/ui/WebPreviewStudioActivity.java",
            "mcp/McpServerActivity.java",
            "plugins/ipc/PluginEvents.java",
            "plugins/ipc/PluginThemeRequests.java",
            "plugins/packs/PackDownloadHelper.java",
            "plugins/packs/PackManager.java",
            "plugins/packs/PackPrompts.java",
            "plugins/themes/ThemePacks.java",
            "provider/StorageDocumentsProvider.java",
            "re/apk/ArscCompareEngine.java",
            "re/apk/ArscQuerier.java",
            "re/apk/ArscTextActivity.java",
            "re/apk/FastDexPatch.java",
            "re/apk/JiaguDumpEngine.java",
            "re/apk/loginjection/LogInjector.java",
            "re/compare/CompareDexActivity.java",
            "re/dex/DexCompareEngine.java",
            "re/dex/DexTools.java",
            "re/ui/SOEditorActivity.java",
            "ui/common/theme/ThemeRegistry.java",
            "ui/common/util/SafetyConfirmation.java",
            "ui/editor/FilePickerDialog.java",
            "ui/editor/HexEditorActivity.java",
            "ui/editor/PickerIconLoader.java",
            "ui/editor/TextEditorActivity.java",
            "ui/editor/UnifiedEditorFragment.java",
            "ui/main/SignatureKeyDialog.java",
            "ui/viewer/ImageViewerActivity.java",
            "ui/viewer/MediaPlayerActivity.java",
            "ui/viewer/PdfViewerActivity.java",
            "ui/viewer/PlayerManager.java",
            "ui/viewer/UnifiedReaderActivity.java",
            "util/archive/ZipProgressPump.java",
            "util/io/DestSizePoller.java",
            "util/misc/LogcatReader.java",
            "util/misc/SettingsAutoBackupManager.java",
            "util/misc/UpdateUtil.java");
    private static final int CONC_ALLOWED_CAP = 81;

    /** Hardcoded color sites: pixel buffers, scrims, and preview surfaces. */
    private static final Set<String> COLOR_JAVA_ALLOWED_FILES = Set.of(
            "ui/viewer/MediaPlayerActivity.java",
            "ui/viewer/PdfViewerActivity.java",
            "ui/common/views/DraggableTabLayout.java",
            "ui/common/util/UiButtons.java",
            "feature/system/WifiManagerActivity.java",
            "feature/system/ocr/ScreenOcrService.java",
            "feature/system/DeadManProtectedRulesDialog.java",
            "feature/webpreview/livecoding/ProjectFileExplorer.java");
    private static final int COLOR_JAVA_ALLOWED_CAP = 8;

    private static final Pattern TOAST_RX = Pattern.compile("Toast\\.makeText");
    private static final Pattern DIALOG_RX = Pattern.compile(
            "new AlertDialog\\.Builder\\(|new MaterialAlertDialogBuilder\\("
                    + "|new BottomSheetDialog\\(|new PopupMenu\\(");
    private static final Pattern SU_RX = Pattern.compile("\"su\"|su -c|su -C");
    private static final Pattern CONC_RX = Pattern.compile(
            "new Thread\\(|Executors\\.new|new Handler\\(");
    private static final Pattern COLOR_JAVA_RX = Pattern.compile(
            "Color\\.parseColor\\(\"|setTextColor\\(0x|setBackgroundColor\\(0x"
                    + "|Color\\.argb\\(\\s*[0-9]");
    private static final Pattern RTL_RX = Pattern.compile(
            "gravity=\"[^\"]*\\b(left|right)\\b"
                    + "|padding(Left|Right)=\""
                    + "|layout_margin(Left|Right)=\"");

    /** One scan result shared by all tests. */
    private static Scan scan;

    private static Path repoRoot() {
        Path dir = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (p.resolve("app/src/main/res/values/strings.xml").toFile().exists()) return p;
        }
        throw new IllegalStateException("repo root with app/src/main/res not found from " + dir);
    }

    private static String read(Path p) throws IOException {
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    private static boolean vendored(String rel) {
        for (String v : VENDORED) {
            if (rel.contains(v)) return true;
        }
        return false;
    }

    /** True when a shortcut marker sits within 5 lines above the hit. */
    private static boolean shortcutExempted(String[] lines, int lineIndex) {
        for (int i = Math.max(0, lineIndex - 5); i < lineIndex; i++) {
            if (lines[i].contains(SHORTCUT_MARKER)) return true;
        }
        return false;
    }

    private static synchronized Scan scan() throws IOException {
        if (scan == null) scan = doScan();
        return scan;
    }

    private static Scan doScan() throws IOException {
        Path repo = repoRoot();
        Scan s = new Scan();
        Path root = repo.resolve(FIRST_PARTY);
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path p : walk.filter(p -> p.toString().endsWith(".java")
                    || p.toString().endsWith(".kt")).toArray(Path[]::new)) {
                String rel = root.relativize(p).toString().replace('\\', '/');
                if (vendored(rel)) continue;
                s.sourceFiles++;
                String txt = read(p);
                String[] lines = txt.split("\n", -1);
                for (int i = 0; i < lines.length; i++) {
                    String line = lines[i];
                    int lineNo = i + 1;
                    boolean exempt = shortcutExempted(lines, i);
                    if (!exempt) {
                        collect(s.toast, TOAST_RX, line, rel, lineNo);
                        collect(s.dialogs, DIALOG_RX, line, rel, lineNo);
                        collect(s.su, SU_RX, line, rel, lineNo);
                        collect(s.conc, CONC_RX, line, rel, lineNo);
                    } else if (TOAST_RX.matcher(line).find()
                            || DIALOG_RX.matcher(line).find()
                            || SU_RX.matcher(line).find()
                            || CONC_RX.matcher(line).find()) {
                        s.shortcutExempted.add(ruleName(line) + " " + rel + ":" + lineNo
                                + ": " + line.trim());
                    }
                    // Rules 1-4 honor the marker; rule 5 never does.
                    collect(s.colorJava, COLOR_JAVA_RX, line, rel, lineNo);
                }
            }
        }
        Path layouts = repo.resolve("app/src/main/res/layout");
        try (Stream<Path> walk = Files.list(layouts)) {
            for (Path p : walk.filter(p -> p.toString().endsWith(".xml"))
                    .toArray(Path[]::new)) {
                s.layoutFiles++;
                String rel = repo.relativize(p).toString().replace('\\', '/');
                String[] lines = read(p).split("\n", -1);
                for (int i = 0; i < lines.length; i++) {
                    collect(s.rtl, RTL_RX, lines[i], rel, i + 1);
                }
            }
        }
        return s;
    }

    private static String ruleName(String line) {
        if (TOAST_RX.matcher(line).find()) return "[toast]";
        if (DIALOG_RX.matcher(line).find()) return "[dialogs]";
        if (SU_RX.matcher(line).find()) return "[su]";
        return "[conc]";
    }

    private static void collect(List<String> out, Pattern rx, String line,
            String rel, int lineNo) {
        if (rx.matcher(line).find()) {
            out.add(rel + ":" + lineNo + ": " + line.trim());
        }
    }

    private static List<String> withoutFiles(List<String> hits, Set<String> allowed) {
        List<String> out = new ArrayList<>();
        for (String h : hits) {
            String rel = h.substring(0, h.indexOf(':'));
            if (!allowed.contains(rel)) out.add(h);
        }
        return out;
    }

    private static List<String> withoutPrefixOrFiles(List<String> hits,
            List<String> prefixes, Set<String> allowed) {
        List<String> out = new ArrayList<>();
        for (String h : hits) {
            String rel = h.substring(0, h.indexOf(':'));
            boolean ok = allowed.contains(rel);
            for (String pre : prefixes) {
                if (rel.startsWith(pre) || rel.contains("/" + pre)) ok = true;
            }
            if (!ok) out.add(h);
        }
        return out;
    }

    private static void assertNoViolations(String rule, List<String> violations) {
        List<String> sorted = new ArrayList<>(violations);
        Collections.sort(sorted);
        assertTrue(rule + ": " + sorted.size() + " violation(s). Fix the site, move it to"
                + " the sanctioned helper, or add a // shortcut: marker:\n"
                + String.join("\n", sorted), sorted.isEmpty());
    }

    @Test
    public void noRawToast() throws IOException {
        Scan s = scan();
        assertTrue("scanner saw no first-party sources", s.sourceFiles > 500);
        assertFalse("scanner found no Toast.makeText hits", s.toast.isEmpty());
        assertTrue("TOAST_ALLOWED_FILES must not grow", TOAST_ALLOWED_FILES.size() <= TOAST_ALLOWED_CAP);
        assertNoViolations("noRawToast", withoutFiles(s.toast, TOAST_ALLOWED_FILES));
    }

    @Test
    public void noRawDialogs() throws IOException {
        Scan s = scan();
        assertFalse("scanner found no dialog construction hits", s.dialogs.isEmpty());
        assertTrue("DIALOG_ALLOWED_FILES must not grow",
                DIALOG_ALLOWED_FILES.size() <= DIALOG_ALLOWED_CAP);
        assertNoViolations("noRawDialogs", withoutFiles(s.dialogs, DIALOG_ALLOWED_FILES));
    }

    @Test
    public void noDirectSu() throws IOException {
        Scan s = scan();
        assertFalse("scanner found no su literal hits", s.su.isEmpty());
        assertNoViolations("noDirectSu", withoutPrefixOrFiles(
                s.su, List.of("privilege/"), SU_ALLOWED_FILES));
    }

    @Test
    public void noAdHocConcurrency() throws IOException {
        Scan s = scan();
        assertFalse("scanner found no concurrency hits", s.conc.isEmpty());
        assertTrue("CONC_ALLOWED_FILES must not grow",
                CONC_ALLOWED_FILES.size() <= CONC_ALLOWED_CAP);
        assertNoViolations("noAdHocConcurrency",
                withoutPrefixOrFiles(s.conc, CONC_ALLOWED_PREFIXES, CONC_ALLOWED_FILES));
    }

    @Test
    public void noHardcodedColorsNoRtlAttrs() throws IOException {
        Scan s = scan();
        assertTrue("scanner saw no layout files", s.layoutFiles > 100);
        assertFalse("scanner found no hardcoded color hits", s.colorJava.isEmpty());
        assertTrue("COLOR_JAVA_ALLOWED_FILES must not grow",
                COLOR_JAVA_ALLOWED_FILES.size() <= COLOR_JAVA_ALLOWED_CAP);
        assertNoViolations("noRtlAttrs (use start/end attributes)", s.rtl);
        assertNoViolations("noHardcodedColors (source colors from ThemeRegistry)",
                withoutFiles(s.colorJava, COLOR_JAVA_ALLOWED_FILES));
    }

    @Test
    public void shortcutExemptionBudget() throws IOException {
        Scan s = scan();
        List<String> sorted = new ArrayList<>(s.shortcutExempted);
        Collections.sort(sorted);
        assertTrue("shortcut-exempted violations: " + sorted.size() + " > cap "
                + SHORTCUT_EXEMPTION_CAP + ". Remove markers or fix the sites:\n"
                + String.join("\n", sorted),
                sorted.size() <= SHORTCUT_EXEMPTION_CAP);
    }

    /** Scan output shared by every test. */
    private static final class Scan {
        int sourceFiles;
        int layoutFiles;
        final List<String> toast = new ArrayList<>();
        final List<String> dialogs = new ArrayList<>();
        final List<String> su = new ArrayList<>();
        final List<String> conc = new ArrayList<>();
        final List<String> colorJava = new ArrayList<>();
        final List<String> rtl = new ArrayList<>();
        final List<String> shortcutExempted = new ArrayList<>();
    }
}
