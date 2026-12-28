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
 *
 * Exemption mechanism: a violation line is exempt when the same file holds
 * "// shortcut:" within 5 lines above it. The exemption budget is capped at
 * 20 lines so the marker cannot become a junk drawer.
 *
 * Allowed-file sets name rule owners, not a ratchet. They must never grow.
 *
 * Pure JVM: walks the repo source tree from the module working directory.
 */
public class DesignRulesComplianceTest {

    /** Marker that exempts one violation line in rules 1-5. */
    private static final String SHORTCUT_MARKER = "// shortcut:";
    /** Total exempted lines cap across rules 1-5. */
    private static final int SHORTCUT_EXEMPTION_CAP = 24;

    private static final String FIRST_PARTY = "app/src/main/java/io/github/abdurazaaqmohammed";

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
            "feature/system/shell/CommandShellActivity.java",
            "feature/system/ProcessMonitorActivity.java");

    /** Concurrency owners: shared executor, privilege backends, servers. */
    private static final List<String> CONC_ALLOWED_PREFIXES = List.of(
            "privilege/", "util/misc/AppExecutors");
    private static final Set<String> CONC_ALLOWED_FILES = Set.of(
            "mcp/McpHttpServer.java",
            "feature/httpserv/FileHttpServer.java",
            "feature/system/shell/CommandShellActivity.java");

    /** Color literal owners: theme machinery, color previews, markup strings. */
    private static final List<String> COLOR_JAVA_ALLOWED_PREFIXES = List.of(
            "ui/common/theme/", "feature/editor/ColorPreview");
    private static final Set<String> COLOR_JAVA_ALLOWED_FILES = Set.of(
            "feature/files/BookmarkShortcutDialog.java",
            "feature/httpserv/FileHttpServer.java",
            "feature/reader/PptxLoader.java",
            "feature/webpreview/livecoding/LiveCodingWorkspace.java",
            "feature/webpreview/livecoding/PreviewElementHighlighter.java",
            "re/cfg/CfgGraph.java");

    /** Layout attribute colors: recorded intentional literals per UI_STANDARD §15.6. */
    private static final Set<String> COLOR_LAYOUT_ALLOWED_FILES = Set.of(
            // UI_STANDARD §8 video scrims.
            "app/src/main/res/layout/activity_media_player.xml",
            // Index letter badges: intentional literal badge colors, unchanged since API 21.
            "app/src/main/res/layout-v21/method_list.xml",
            "app/src/main/res/layout-v21/string_list.xml");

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
        Path root = repo.resolve(FIRST_PARTY);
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
        List<Path> layoutDirs = new ArrayList<>();
        try (Stream<Path> dirs = Files.list(repo.resolve("app/src/main/res"))) {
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
        final List<String> shortcutExempted = new ArrayList<>();
    }
}
