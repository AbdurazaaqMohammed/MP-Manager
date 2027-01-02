package io.github.abdurazaaqmohammed.rules;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import io.github.abdu.feature.httpserv.FileHttpServer;
import io.github.abdu.mcp.McpHttpServer;
import io.github.abdu.ui.apk.ApkOverlayTools;
import io.github.abdu.ui.apk.ArscEditorPlusActivity;
import io.github.abdu.ui.apk.ArscQuerier;
import io.github.abdu.ui.apk.ArscTreeAdapter;
import io.github.abdu.ui.apk.MergeUtil;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.icon.FileIconArt;
import io.github.abdu.ui.common.icon.FileIconModernArt;
import io.github.abdu.ui.common.theme.ColorSchemeDialog;
import io.github.abdu.ui.common.theme.ThemeEditorDialog;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.PopupMenus;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.files.FileOpener;
import io.github.abdu.ui.files.RecycleBinEntryAdapter;
import io.github.abdu.ui.files.SettingsController;
import io.github.abdu.ui.files.SidebarController;
import io.github.abdu.ui.files.UnifiedSettingsFastScroller;
import io.github.abdu.ui.system.shell.CommandShellActivity;
import io.github.abdu.ui.viewer.elf.CfgDialog;
import io.github.abdu.ui.viewer.elf.CfgView;
import io.github.abdu.ui.viewer.elf.FunctionDetailActivity;
import io.github.abdu.ui.viewer.elf.SOEditorActivity;
import io.github.abdu.util.misc.AppExecutors;
import static io.github.abdurazaaqmohammed.testkit.JvmTestSupport.*;

/**
 * Design-rule compliance gate. Enforces AGENTS.md section 3 and section 5
 * mechanically so the rules cannot rot back:
 *
 * 1. noRawToast: Toast.makeText only in the MpFeedback helper. Route the
 *    rest through MpFeedback.
 * 2. noRawDialogs: raw dialog construction only in BaseDialog and
 *    PopupMenus. Build every dialog through BaseDialog.builder.
 * 3. noDirectSu: the "su" literal only under privilege/ or in the two
 *    terminal emulator files, and only in code positions: comment and
 *    Javadoc text is stripped before matching.
 * 4. noAdHocConcurrency: threads, executors, and handlers only in
 *    AppExecutors, privilege/, and the two server acceptor files.
 * 5. noHardcodedColorsNoRtlAttrs: no hardcoded color literals in Java
 *    outside the theme/preview and markup-embedding owners; no hardcoded
 *    android color attributes in layouts; no left/right attributes.
 * 6. rawButtonRatchet: buttons come from UiButtons. Shrink-only ratchet
 *    frozen at the current hand-rolled count. Target 0.
 * 7. rawFieldRowRatchet: field rows come from MpFields. Shrink-only
 *    ratchet frozen at the current count. Target 0.
 * 8. boldOverrideRatchet: text fonts come from AppFont.applyTo. Manual
 *    Typeface.BOLD overrides are shrink-only. Data text and canvas art
 *    are exempt owners.
 *
 * Exemption mechanism: a violation line is exempt when the same file holds
 * "// shortcut:" within 5 lines above it. The exemption budget is capped at
 * 24 lines so the marker cannot become a junk drawer.
 *
 * Allowed-file sets name rule owners, not a ratchet. They must never grow.
 * Ratchet constants shrink only. Lower one in the same commit that removes
 * sites. Never raise one.
 *
 * Pure JVM: walks the repo source tree from the module working directory.
 */
public class DesignRulesComplianceTest {

    /** Marker that exempts one violation line in rules 1-5. */
    private static final String SHORTCUT_MARKER = "// shortcut:";
    /** Total exempted lines cap across rules 1-5. */
    private static final int SHORTCUT_EXEMPTION_CAP = 24;

    private static final List<String> FIRST_PARTY = List.of(
            "app/src/main/java/io/github/abdurazaaqmohammed",
            "mp-data/src/main/java/io/github/abdu",
            "mp-core/src/main/java/io/github/abdu",
            "mp-ui/src/main/java/io/github/abdu");

    /** Vendored trees that must never enter the scan. */
    private static final List<String> VENDORED = List.of(
            "com/luoye", "com/apk", "mt/", "modder/", "rikka",
            "android/sun", "il2cppdumper");

    /** Toast.makeText owner: the feedback helper. */
    private static final Set<String> TOAST_ALLOWED_FILES = Set.of(
            "ui/common/components/MpFeedback.java");

    /** Raw dialog construction owners. */
    private static final Set<String> DIALOG_ALLOWED_FILES = Set.of(
            "ui/common/base/BaseDialog.java",
            "ui/common/util/PopupMenus.java");

    /** su literal owners outside privilege/: the two terminal emulators. */
    private static final Set<String> SU_ALLOWED_FILES = Set.of(
            "ui/system/shell/CommandShellActivity.java");

    /** Concurrency owners: shared executor, privilege backends, servers. */
    private static final List<String> CONC_ALLOWED_PREFIXES = List.of(
            "privilege/", "util/misc/AppExecutors");
    private static final Set<String> CONC_ALLOWED_FILES = Set.of(
            "mcp/McpHttpServer.java",
            "feature/httpserv/FileHttpServer.java",
            "ui/system/shell/CommandShellActivity.java");

    /** Color literal owners: theme machinery, color previews, markup strings. */
    private static final List<String> COLOR_JAVA_ALLOWED_PREFIXES = List.of(
            "ui/common/theme/", "feature/editor/ColorPreview");
    private static final Set<String> COLOR_JAVA_ALLOWED_FILES = Set.of();

    /** Layout attribute colors: recorded intentional literals under the `// shortcut:` budget. */
    private static final Set<String> COLOR_LAYOUT_ALLOWED_FILES = Set.of(
            // UI_STANDARD §8 video scrims.
            "mp-ui/src/main/res/layout/activity_media_player.xml",
            // Index letter badges: intentional literal badge colors, unchanged since API 21.
            "mp-ui/src/main/res/layout-v21/method_list.xml",
            "mp-ui/src/main/res/layout-v21/string_list.xml");

    /**
     * Composition ratchets (rules 6-8): shrink-only counts of hand-rolled
     * widget construction outside the sanctioned compositions. Lower a
     * constant in the same commit that removes sites. Target 0.
     */
    private static final int RAW_BUTTON_RATCHET = 0;
    private static final int RAW_FIELD_ROW_RATCHET = 8;
    private static final int BOLD_OVERRIDE_RATCHET = 9;
    private static final int RAW_POPUP_MENU_RATCHET = 0;

    /** Raw PopupMenu owner: the shared menu helper. */
    private static final Set<String> POPUP_MENU_OWNERS = Set.of(
            "ui/common/util/PopupMenus.java");

    /** Modules whose main sources carry // shortcut: markers. */
    private static final List<String> MAIN_SOURCE_MODULES = List.of(
            "app", "mp-ui", "mp-core", "mp-data");

    /** Theme preview machinery may build preview buttons directly. */
    private static final Set<String> BUTTON_OWNERS = Set.of(
            "ui/common/theme/ColorSchemeDialog.java",
            "ui/common/theme/ThemeEditorDialog.java");

    /** No file builds field rows outside MpFields today. */
    private static final Set<String> FIELD_ROW_OWNERS = Set.of();

    /** Font owners: AppFont internals, canvas art, theme font previews. */
    private static final Set<String> BOLD_OWNERS = Set.of(
            "ui/common/util/AppFont.java",
            "ui/common/icon/FileIconArt.java",
            "ui/common/icon/FileIconModernArt.java",
            "ui/common/util/PdfIconDrawable.java",
            "ui/common/theme/ColorSchemeDialog.java",
            "ui/common/theme/ThemeEditorDialog.java");

    /**
     * Legacy screens re-homed into ui/ verbatim (docs/UI_STANDARD.md, section 10).
     * Their bold sites are frozen inventory for the pending theme migration
     * pass. The set never grows. A file leaves only when its bold site
     * count reaches zero.
     */
    private static final Set<String> BOLD_REHOMED_LEGACY_FILES = Set.of(
            "ui/apk/ApkOverlayTools.java",
            "ui/apk/ArscEditorPlusActivity.java",
            "ui/apk/ArscQuerier.java",
            "ui/apk/ArscTreeAdapter.java",
            "ui/apk/MergeUtil.java",
            "ui/files/FileOpener.java",
            "ui/files/RecycleBinEntryAdapter.java",
            "ui/files/SettingsController.java",
            "ui/files/SidebarController.java",
            "ui/files/UnifiedSettingsFastScroller.java",
            "ui/viewer/elf/CfgDialog.java",
            "ui/viewer/elf/CfgView.java",
            "ui/viewer/elf/FunctionDetailActivity.java",
            "ui/viewer/elf/SOEditorActivity.java");

    private static final Pattern TOAST_RX = Pattern.compile("Toast\\.makeText");
    private static final Pattern DIALOG_RX = Pattern.compile(
            "new AlertDialog\\.Builder\\(|new MaterialAlertDialogBuilder\\("
                    + "|new BottomSheetDialog\\(|new PopupMenu\\(");
    private static final Pattern SU_RX = Pattern.compile("\"su\"|su -c|su -C");
    private static final Pattern CONC_RX = Pattern.compile(
            "new Thread\\(|extends Thread|Executors\\.new|new Handler\\(");
    private static final Pattern COLOR_JAVA_RX = Pattern.compile(
            "Color\\.parseColor\\(\"|setTextColor\\(0x|setBackgroundColor\\(0x"
                    + "|Color\\.argb\\(\\s*[0-9]");
    private static final Pattern COLOR_LAYOUT_RX = Pattern.compile(
            "android:(textColor|background|tint|strokeColor|rippleColor"
                    + "|cardBackgroundColor|progressTint|thumbTint)=\"#");
    private static final Pattern RTL_RX = Pattern.compile(
            "gravity=\"[^\"]*\\b(left|right)\\b"
                    + "|padding(Left|Right)=\""
                    + "|layout_margin(Left|Right)=\"");
    private static final Pattern BUTTON_RX = Pattern.compile(
            "new Button\\(|new MaterialButton\\(");
    private static final Pattern FIELD_ROW_RX = Pattern.compile(
            "new TextInputLayout\\(|new TextInputEditText\\(");
    private static final Pattern BOLD_OVERRIDE_RX = Pattern.compile(
            "Typeface\\.(DEFAULT_BOLD|BOLD|BOLD_ITALIC)");
    private static final Pattern POPUP_MENU_RX = Pattern.compile(
            "\\bnew\\s+PopupMenu\\s*\\(");
    private static final Pattern UNTIL_DATE_RX = Pattern.compile(
            "until=\\d{4}-\\d{2}-\\d{2}");

    /** One scan result shared by all tests. */
    private static Scan scan;

    private static Path repoRoot() {
        Path dir = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (p.resolve("settings.gradle").toFile().isFile()) return p;
        }
        throw new IllegalStateException("repo root with settings.gradle not found from " + dir);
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

    /**
     * Blanks {@code //...} and {@code /*...* /} comments while preserving
     * line structure, so the "su" literal check sees code and string
     * literals only. Comment markers inside string literals are not
     * distinguished; that trade-off is documented in rule 3.
     */
    private static String[] stripComments(String txt) {
        String[] lines = txt.split("\n", -1);
        String[] out = new String[lines.length];
        boolean inBlock = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            StringBuilder sb = new StringBuilder(line.length());
            int j = 0;
            int n = line.length();
            while (j < n) {
                if (inBlock) {
                    int end = line.indexOf("*/", j);
                    if (end < 0) {
                        j = n;
                    } else {
                        inBlock = false;
                        j = end + 2;
                    }
                } else {
                    char c = line.charAt(j);
                    char next = j + 1 < n ? line.charAt(j + 1) : '\0';
                    if (c == '/' && next == '/') {
                        break;
                    } else if (c == '/' && next == '*') {
                        inBlock = true;
                        j += 2;
                    } else {
                        sb.append(c);
                        j++;
                    }
                }
            }
            out[i] = sb.toString();
        }
        return out;
    }

    private static synchronized Scan scan() throws IOException {
        if (scan == null) scan = doScan();
        return scan;
    }

    private static Scan doScan() throws IOException {
        Path repo = repoRoot();
        Scan s = new Scan();
        for (String firstParty : FIRST_PARTY) {
            Path root = repo.resolve(firstParty);
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path p : walk.filter(p -> p.toString().endsWith(".java")
                        || p.toString().endsWith(".kt")).toArray(Path[]::new)) {
                    String rel = root.relativize(p).toString().replace('\\', '/');
                    if (vendored(rel)) continue;
                    s.sourceFiles++;
                    String txt = read(p);
                    String[] lines = txt.split("\n", -1);
                    // The "su" rule matches code positions only.
                    String[] codeLines = stripComments(txt);
                    for (int i = 0; i < lines.length; i++) {
                        String line = lines[i];
                        int lineNo = i + 1;
                        boolean exempt = shortcutExempted(lines, i);
                        if (!exempt) {
                            collect(s.toast, TOAST_RX, line, rel, lineNo);
                            collect(s.dialogs, DIALOG_RX, line, rel, lineNo);
                            collect(s.su, SU_RX, codeLines[i], rel, lineNo);
                            collect(s.conc, CONC_RX, line, rel, lineNo);
                            collect(s.colorJava, COLOR_JAVA_RX, line, rel, lineNo);
                            collect(s.popupMenus, POPUP_MENU_RX, codeLines[i], rel, lineNo);
                            if (rel.startsWith("ui/")) {
                                collect(s.buttons, BUTTON_RX, line, rel, lineNo);
                                collect(s.fieldRows, FIELD_ROW_RX, line, rel, lineNo);
                                collect(s.boldOverrides, BOLD_OVERRIDE_RX, line, rel, lineNo);
                            }
                        } else {
                            // Count only lines that would violate without the
                            // marker; markers inside allowed owner files are free.
                            String rule = firstMarkerDependentRule(line, rel);
                            if (rule != null) {
                                s.shortcutExempted.add(rule + " " + rel + ":" + lineNo
                                        + ": " + line.trim());
                            }
                        }
                    }
                }
            }
        }
        List<Path> layoutDirs = new ArrayList<>();
        try (Stream<Path> dirs = Files.list(repo.resolve("mp-ui/src/main/res"))) {
            dirs.filter(Files::isDirectory)
                    .filter(d -> d.getFileName().toString().startsWith("layout"))
                    .forEach(layoutDirs::add);
        }
        for (Path layouts : layoutDirs) {
            try (Stream<Path> walk = Files.list(layouts)) {
                for (Path p : walk.filter(p -> p.toString().endsWith(".xml"))
                        .toArray(Path[]::new)) {
                    s.layoutFiles++;
                    String rel = repo.relativize(p).toString().replace('\\', '/');
                    String[] lines = read(p).split("\n", -1);
                    for (int i = 0; i < lines.length; i++) {
                        collect(s.rtl, RTL_RX, lines[i], rel, i + 1);
                        collect(s.colorLayout, COLOR_LAYOUT_RX, lines[i], rel, i + 1);
                    }
                }
            }
        }
        return s;
    }

    private static boolean suAllowed(String rel) {
        if (SU_ALLOWED_FILES.contains(rel)) return true;
        return rel.startsWith("privilege/") || rel.contains("/privilege/");
    }

    private static boolean concAllowed(String rel) {
        if (CONC_ALLOWED_FILES.contains(rel)) return true;
        for (String pre : CONC_ALLOWED_PREFIXES) {
            if (rel.startsWith(pre) || rel.contains("/" + pre)) return true;
        }
        return false;
    }

    private static boolean colorJavaAllowed(String rel) {
        if (COLOR_JAVA_ALLOWED_FILES.contains(rel)) return true;
        for (String pre : COLOR_JAVA_ALLOWED_PREFIXES) {
            if (rel.startsWith(pre) || rel.contains("/" + pre)) return true;
        }
        return false;
    }

    /**
     * Name of the first rule this line would violate without a marker,
     * or null when no rule matches or the file is an allowed owner.
     */
    private static String firstMarkerDependentRule(String line, String rel) {
        if (TOAST_RX.matcher(line).find() && !TOAST_ALLOWED_FILES.contains(rel)) {
            return "[toast]";
        }
        if (DIALOG_RX.matcher(line).find() && !DIALOG_ALLOWED_FILES.contains(rel)) {
            return "[dialogs]";
        }
        if (SU_RX.matcher(line).find() && !suAllowed(rel)) return "[su]";
        if (CONC_RX.matcher(line).find() && !concAllowed(rel)) return "[conc]";
        if (COLOR_JAVA_RX.matcher(line).find() && !colorJavaAllowed(rel)) {
            return "[colors]";
        }
        if (rel.startsWith("ui/")) {
            if (BUTTON_RX.matcher(line).find() && !BUTTON_OWNERS.contains(rel)) {
                return "[buttons]";
            }
            if (FIELD_ROW_RX.matcher(line).find() && !FIELD_ROW_OWNERS.contains(rel)) {
                return "[fields]";
            }
            if (BOLD_OVERRIDE_RX.matcher(line).find() && !BOLD_OWNERS.contains(rel)) {
                return "[bold]";
            }
        }
        return null;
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
        assertNoViolations("noRawToast", withoutFiles(s.toast, TOAST_ALLOWED_FILES));
    }

    @Test
    public void noRawDialogs() throws IOException {
        Scan s = scan();
        assertFalse("scanner found no dialog construction hits", s.dialogs.isEmpty());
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
        assertNoViolations("noAdHocConcurrency",
                withoutPrefixOrFiles(s.conc, CONC_ALLOWED_PREFIXES, CONC_ALLOWED_FILES));
    }

    @Test
    public void noHardcodedColorsNoRtlAttrs() throws IOException {
        Scan s = scan();
        assertTrue("scanner saw no layout files", s.layoutFiles > 100);
        assertNoViolations("noRtlAttrs (use start/end attributes)", s.rtl);
        assertNoViolations("noHardcodedColors (source colors from ThemeRegistry)",
                withoutPrefixOrFiles(s.colorJava, COLOR_JAVA_ALLOWED_PREFIXES,
                        COLOR_JAVA_ALLOWED_FILES));
        assertNoViolations("noHardcodedLayoutColors (source colors from theme attributes)",
                withoutFiles(s.colorLayout, COLOR_LAYOUT_ALLOWED_FILES));
    }

    /** Shrink-only count of hand-rolled button builds (rule 6). */
    @Test
    public void rawButtonRatchet() throws IOException {
        Scan s = scan();
        // Scanner sanity retired: the raw button ratchet burned to zero.
        assertRatchet("rawButtonRatchet (build buttons with UiButtons)",
                RAW_BUTTON_RATCHET, withoutFiles(s.buttons, BUTTON_OWNERS));
    }

    /** Shrink-only count of hand-rolled field rows (rule 7). */
    @Test
    public void rawFieldRowRatchet() throws IOException {
        Scan s = scan();
        // Scanner sanity. Relax this check when the ratchet burns to zero.
        assertFalse("scanner found no field-row hits", s.fieldRows.isEmpty());
        assertRatchet("rawFieldRowRatchet (build field rows with MpFields)",
                RAW_FIELD_ROW_RATCHET, withoutFiles(s.fieldRows, FIELD_ROW_OWNERS));
    }

    /** Shrink-only count of manual bold typeface overrides (rule 8). */
    @Test
    public void boldOverrideRatchet() throws IOException {
        Scan s = scan();
        // Scanner sanity. Relax this check when the ratchet burns to zero.
        assertFalse("scanner found no bold-override hits", s.boldOverrides.isEmpty());
        assertRatchet("boldOverrideRatchet (apply fonts with AppFont.applyTo)",
                BOLD_OVERRIDE_RATCHET, withoutFiles(withoutFiles(s.boldOverrides,
                        BOLD_OWNERS), BOLD_REHOMED_LEGACY_FILES));
        assertTrue("BOLD_REHOMED_LEGACY_FILES is frozen inventory. Never grow.",
                BOLD_REHOMED_LEGACY_FILES.size() == 14);
    }

    private static void assertRatchet(String rule, int frozen, List<String> hits) {
        assertTrue(rule + ": " + hits.size() + " sites > frozen cap " + frozen
                + ". Ratchets shrink only. Consolidate the sites into the"
                + " sanctioned composition, then lower the constant:\n"
                + String.join("\n", hits), hits.size() <= frozen);
    }

    /** Shrink-only count of raw PopupMenu construction (AGENTS.md section 3). */
    @Test
    public void noRawPopupMenu() throws IOException {
        Scan s = scan();
        assertRatchet("noRawPopupMenu (show menus with PopupMenus.show)",
                RAW_POPUP_MENU_RATCHET, withoutFiles(s.popupMenus, POPUP_MENU_OWNERS));
    }

    /**
     * Every // shortcut: marker states its upgrade date within the 5-line
     * exemption window below the marker (AGENTS.md section 7).
     */
    @Test
    public void shortcutCommentsCarryUpgradeDate() throws IOException {
        Path repo = repoRoot();
        List<String> missing = new ArrayList<>();
        int markers = 0;
        for (String module : MAIN_SOURCE_MODULES) {
            try (Stream<Path> walk = Files.walk(repo.resolve(module + "/src/main"))) {
                for (Path p : walk.filter(f -> f.toString().endsWith(".java")
                        || f.toString().endsWith(".kt")
                        || f.toString().endsWith(".xml")).toArray(Path[]::new)) {
                    String[] lines = read(p).split("\n", -1);
                    for (int i = 0; i < lines.length; i++) {
                        if (!lines[i].contains(SHORTCUT_MARKER)) continue;
                        markers++;
                        boolean dated = false;
                        int end = Math.min(lines.length, i + 6);
                        for (int j = i; j < end; j++) {
                            dated |= UNTIL_DATE_RX.matcher(lines[j]).find();
                        }
                        if (!dated) {
                            missing.add(repo.relativize(p).toString().replace('\\', '/')
                                    + ":" + (i + 1) + ": " + lines[i].trim());
                        }
                    }
                }
            }
        }
        assertTrue("scanner found no shortcut markers", markers > 0);
        assertTrue("shortcut markers without until=YYYY-MM-DD in the 5 lines"
                + " below: " + missing.size()
                + ". State the limit and the upgrade date in each marker:\n"
                + String.join("\n", missing), missing.isEmpty());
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
        final List<String> colorLayout = new ArrayList<>();
        final List<String> rtl = new ArrayList<>();
        final List<String> buttons = new ArrayList<>();
        final List<String> fieldRows = new ArrayList<>();
        final List<String> boldOverrides = new ArrayList<>();
        final List<String> shortcutExempted = new ArrayList<>();
        final List<String> popupMenus = new ArrayList<>();
    }
}
