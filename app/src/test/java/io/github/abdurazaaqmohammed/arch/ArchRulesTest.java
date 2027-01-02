package io.github.abdurazaaqmohammed.arch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
import io.github.abdu.ui.viewer.web.JavaScriptConsoleActivity;
import io.github.abdu.ui.viewer.web.LiveReloadActivity;
import io.github.abdu.ui.viewer.web.ProjectPreviewActivity;
import io.github.abdu.ui.viewer.web.ResponsiveInspectorActivity;
import io.github.abdu.ui.viewer.web.WebPreviewStudioActivity;
import io.github.abdu.domain.editor.DocumentId;
import io.github.abdu.domain.editor.EditorDocumentImpl;
import io.github.abdu.domain.editor.EditorSessionImpl;
import io.github.abdu.domain.editor.arsc.ArscQuery;
import io.github.abdu.domain.editor.bytecode.AccessFlagRules;
import io.github.abdu.domain.editor.bytecode.AnnotationValueRules;
import io.github.abdu.domain.editor.database.CellValueRules;
import io.github.abdu.domain.editor.image.NinePatchRules;
import io.github.abdu.domain.editor.manifest.ManifestRules;
import io.github.abdu.domain.editor.organizer.OrganizerConditionMatcher;
import io.github.abdu.domain.editor.organizer.OrganizerRuleValidator;
import io.github.abdu.domain.editor.so.SoHexCodec;
import io.github.abdu.domain.editor.so.SoNumericRules;
import io.github.abdu.domain.editor.text.PagedTextFile;
import io.github.abdu.domain.editor.theme.ThemeColors;
import io.github.abdu.domain.editor.theme.ThemeColorsImpl;
import io.github.abdu.feature.reader.DjvuEngine;
import io.github.abdu.feature.reader.DjvuPack;
import io.github.abdu.feature.reader.EpubEngine;
import io.github.abdu.feature.reader.ImagePageEngine;
import io.github.abdu.feature.reader.MupdfPack;
import io.github.abdu.feature.reader.OfficeDocEngine;
import io.github.abdu.feature.reader.PdfPageEngine;
import io.github.abdu.feature.reader.ReadAloudCoordinator;
import io.github.abdu.feature.reader.ReaderLibraryScanner;
import io.github.abdu.feature.reader.ReaderLibraryStore;
import io.github.abdu.feature.reader.ReaderPackDownloader;
import io.github.abdu.feature.reader.ReaderSettings;
import io.github.abdu.feature.reader.SpeechPlayback;
import io.github.abdu.feature.reader.TextBookEngine;
import io.github.abdu.re.api.ReHost;
import io.github.abdu.re.apk.ArscData;
import io.github.abdu.re.jasm.ClassAccessEditor;
import io.github.abdu.re.jasm.ClassAnnotationEditor;
import io.github.abdu.ui.apk.ApkManifestEditor;
import io.github.abdu.ui.apk.ArscEditorActivity;
import io.github.abdu.ui.apk.ArscEditorPlusActivity;
import io.github.abdu.ui.apk.ArscQuerier;
import io.github.abdu.ui.apk.ArscTreeAdapter;
import io.github.abdu.ui.common.theme.ThemeEditorDialog;
import io.github.abdu.ui.editor.arsc.ArscTextActivity;
import io.github.abdu.ui.editor.arsc.ArscTranslationActivity;
import io.github.abdu.ui.editor.bytecode.ClassAccessEditActivity;
import io.github.abdu.ui.editor.bytecode.ClassAnnotationEditActivity;
import io.github.abdu.ui.editor.bytecode.ClassMethodEditActivity;
import io.github.abdu.ui.editor.dex.utils.ClassTree;
import io.github.abdu.ui.editor.hex.HexUndoHistory;
import io.github.abdu.ui.viewer.ImageEditActivity;
import io.github.abdu.ui.viewer.elf.SOEditorActivity;
import io.github.abdu.ui.viewer.image.NinePatchEditorDialog;

/**
 * Import-boundary gate for the domain rules. This test is the rule source.
 * Plain source scan — no Android, no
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
 * <p>The allow-lists are exact-pair ratchets
 * ({@code source/file/Path.java -> fully.qualified.Target}). Each rule keeps
 * its entries in {@code app/src/test/resources/arch/<RULE>.txt}. A live
 * violation must match exactly one store entry. An entry with no live
 * violation prunes itself: the test rewrites the store file, fails once, and
 * the integrator commits the shrunken file. Seed an entry only from a fresh
 * scan of the current tree — never from the stale counts in the plan
 * documents.
 *
 * <p>Central-UI ratchets (UI-centralization W1, seeded 2026-12-26): the
 * {@code featureNoMainUi}, {@code featureNoUiMainImports} and
 * {@code uiCommonIndependent} tests below freeze the current
 * {@code feature/} + {@code mcp/} + {@code re/} main-UI surface, the
 * {@code ui.main} imports of those trees, and the upward leaks of
 * {@code ui/common}. Entries go stale as the cleanup lanes land; the
 * store prunes them and fails once.</p>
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

    /** Module source roots the gates scan. */
    private static final List<Path> SRC_ROOTS = sourceRoots();

    /** Package-private view of the app module source root for sibling test helpers. */
    static Path srcRoot() {
        return SRC_ROOTS.get(0);
    }

    /**
     * Rule 2 bans, in {@code startsWith} form. The trailing dot keeps
     * {@code ui.common} legal (it is not a prefix of {@code ui.main}) and
     * makes {@code feature.apk} cover {@code feature.apk.flutter}.
     */
    private static final List<String> RULE2_BANNED = List.of(
            "io.github.abdu.ui.main.",
            "io.github.abdu.feature.files.",
            "io.github.abdu.ui.viewer.",
            "io.github.abdu.ui.reader.",
            "io.github.abdu.feature.system.",
            "io.github.abdu.feature.apk.");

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
            "io.github.abdu.feature.",
            "io.github.abdu.re.",
            "io.github.abdu.mcp.",
            "io.github.abdu.ui.main.");

    // ------------------------------------------------------------------
    // Three-layer gates D1 to D4. Standard: docs/THREE_LAYER_ARCHITECTURE.md
    // section 18. Design: frozen-contracts.md section 6. Each rule has an
    // empty violation list and no allow-list. Scope lists grow as slices
    // migrate.

    /** Source path prefix of the editor business packages (D1 scope). */
    private static final String DOMAIN_EDITOR_PATH =
            "io/github/abdu/domain/editor/";

    /** Source path prefix of the editor storage adapters (D2 scope). */
    private static final String DATA_EDITOR_PATH =
            "io/github/abdu/data/editor/";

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
    private static final List<String> D3_IN_SCOPE_UI_PACKAGES = List.of("ui.editor.dex", "ui.editor.core", "ui.editor.symbols", "ui.editor.diff", "ui.editor.text", "ui.editor.hex", "ui.common", "ui.database", "ui.organizer", "ui.reader", "ui.player", "ui.viewer.image", "ui.viewer.rive", "ui.viewer.web", "ui.system", "ui.dex", "ui.files", "ui.main", "ui.apk", "ui.media", "ui.webpreview", "ui.network");

    /**
     * D4 scope: feature and re packages, dot form. Both full trees are
     * enrolled and forbidden from referencing ui.editor.dex.**.
     */
    private static final List<String> D4_IN_SCOPE_SCREENS = List.of("re", "feature");

    /**
     * Matches an inline fully qualified {@code io.github.abdurazaaqmohammed.*}
     * or {@code io.github.abdu.*} reference on a word boundary. Matches
     * imports and inline or string
     * (reflection) references alike, several per line.
     */
    private static final Pattern FQN = Pattern.compile(
            "(?<![\\w.])io\\.github\\.(?:abdurazaaqmohammed|abdu)(\\.[A-Za-z_][A-Za-z0-9_]*)+");

    /** Matches a single {@code import} statement line. */
    private static final Pattern IMPORT_LINE =
            Pattern.compile("\\s*import\\s+(?:static\\s+)?([A-Za-z_][\\w.]*);");

    /** Framework UI packages a business class must not import. */
    private static final List<String> RULE4_BANNED = List.of(
            "android.view.", "android.widget.", "android.app.",
            "androidx.appcompat.", "androidx.recyclerview.", "androidx.fragment.",
            "com.google.android.material.");

    /** Higher-layer packages a data class must not import. */
    private static final List<String> RULE6_UPSTREAM = List.of(
            "io.github.abdu.ui.",
            "io.github.abdu.feature.",
            "io.github.abdu.re.",
            "io.github.abdu.mcp.");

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
        List<String> allowList = ViolationStore.load("RULE1");
        List<String> violations = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scan(false, (rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(allowList, rel, target)) violations.add(pair(rel, target));
        });
        report("Files outside the re/ domain reference re internals"
                        + " (only re.api.* is allowed):\n  " + String.join("\n  ", violations)
                        + "\nEither route through io.github.abdu.re.api"
                        + " (this test is the rule source) or shrink, never grow, RULE1 store.",
                violations,
                "RULE1 store prune:",
                pruneStale("RULE1", allowList, live));
    }

    @Test
    public void reDomainMayNotImportHostShell() throws IOException {
        List<String> allowList = ViolationStore.load("RULE2");
        List<String> violations = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scan(true, (rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(allowList, rel, target)) violations.add(pair(rel, target));
        });
        report("Files inside the re/ domain reference the host shell"
                        + " (ui.main / feature.files / ui.viewer / feature.system"
                        + " / feature.apk):\n  " + String.join("\n  ", violations)
                        + "\nRoute through io.github.abdu.re.api.ReHost"
                        + " or shrink, never grow, RULE2 store.",
                violations,
                "RULE2 store prune:",
                pruneStale("RULE2", allowList, live));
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
        List<String> allowList = ViolationStore.load("RULE_A");
        List<String> violations = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scanRuleA((rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(allowList, rel, target)) violations.add(pair(rel, target));
        });
        report("Files under feature/, mcp/ and re/ declare or import main UI types"
                        + " (Activity / Fragment / Dialog and subclasses):\n  "
                        + String.join("\n  ", violations)
                        + "\nMove the screen under ui/ or compose it from ui/common."
                        + " See docs/UI_STANDARD.md §17.",
                violations,
                "RULE_A store prune:",
                pruneStale("RULE_A", allowList, live));
    }

    /**
     * Rule B: {@code feature/}, {@code mcp/} and {@code re/} must not
     * reference {@code ui.main.*}. The central UI rule places screens under
     * {@code ui/}; capability flows the other way through the public APIs
     * in {@code docs/PUBLIC_APIS.md}.
     */
    @Test
    public void featureDomainsDoNotImportUiMain() throws IOException {
        List<String> allowList = ViolationStore.load("RULE_B");
        List<String> violations = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scanRuleB((rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(allowList, rel, target)) violations.add(pair(rel, target));
        });
        report("Files under feature/, mcp/ and re/ reference ui.main.*:\n  "
                        + String.join("\n  ", violations)
                        + "\nRoute through the host callbacks or a ui/common contract."
                        + " See docs/PUBLIC_APIS.md.",
                violations,
                "RULE_B store prune:",
                pruneStale("RULE_B", allowList, live));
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
        List<String> allowList = ViolationStore.load("RULE_C");
        List<String> violations = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scanRuleC((rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(allowList, rel, target)) violations.add(pair(rel, target));
        });
        report("Files under ui/common reference feature/re/mcp/ui.main:\n  "
                        + String.join("\n  ", violations)
                        + "\nBreak the edge or move the component; ui/common is the"
                        + " shared layer. See docs/PUBLIC_APIS.md.",
                violations,
                "RULE_C store prune:",
                pruneStale("RULE_C", allowList, live));
    }

    /**
     * Rule 3: {@code feature/} and {@code mcp/} must not import any
     * {@code ui.*} class. The business layer renders nothing; screens live
     * under {@code ui/} and call business APIs. Legacy edges are exact-pair
     * allow-listed and the store shrinks only.
     */
    @Test
    public void businessMustNotImportUiClasses() throws IOException {
        List<String> allowList = ViolationStore.load("RULE3");
        List<String> violations = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scanRule3((rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(allowList, rel, target)) violations.add(pair(rel, target));
        });
        report("Files under feature/ and mcp/ import io.github.abdu.ui.*:\n  "
                        + String.join("\n  ", violations)
                        + "\nMove the screen under ui/ or route through a business API.",
                violations,
                "RULE3 store prune:",
                pruneStale("RULE3", allowList, live));
    }

    /**
     * Rule 4: {@code feature/} and {@code mcp/} must not import framework
     * UI packages (views, widgets, activities, dialogs, appcompat,
     * recycler, fragment, material). Business logic takes plain values and
     * callbacks. Legacy edges are exact-pair allow-listed and shrink only.
     */
    @Test
    public void businessMustNotImportFrameworkUi() throws IOException {
        List<String> allowList = ViolationStore.load("RULE4");
        List<String> violations = new ArrayList<>();
        Set<String> live = new HashSet<>();
        scanRule4((rel, target) -> {
            live.add(pair(rel, target));
            if (!allowed(allowList, rel, target)) violations.add(pair(rel, target));
        });
        report("Files under feature/ and mcp/ import framework UI packages:\n  "
                        + String.join("\n  ", violations)
                        + "\nMove the screen under ui/ or take values and callbacks instead.",
                violations,
                "RULE4 store prune:",
                pruneStale("RULE4", allowList, live));
    }

    /**
     * Rule 5: {@code ui/} must not import {@code data.*}. Screens read and
     * write state through business APIs and ports; the composition root
     * owns the data wiring. Hard gate with zero exceptions.
     */
    @Test
    public void uiMustNotImportData() throws IOException {
        List<String> violations = new ArrayList<>();
        scanRule5((rel, target) -> violations.add(pair(rel, target)));
        report("Files under ui/ import io.github.abdu.data.*:\n  "
                        + String.join("\n  ", violations)
                        + "\nRoute the read or write through a business API or a port.",
                violations, "RULE5 has no store", List.of());
    }

    /**
     * Rule 6: {@code data/} must not import {@code ui.*}, {@code feature.*},
     * {@code re.*}, or {@code mcp.*}. Data sits below every layer and
     * exposes storage ports upward. Hard gate with zero exceptions.
     */
    @Test
    public void dataMustNotImportUpstreamLayers() throws IOException {
        List<String> violations = new ArrayList<>();
        scanRule6((rel, target) -> violations.add(pair(rel, target)));
        report("Files under data/ import a higher layer:\n  "
                        + String.join("\n  ", violations)
                        + "\nDefine a port in the upper layer or in domain and implement it here.",
                violations, "RULE6 has no store", List.of());
    }

    /**
     * Prunes stale entries through the store. Returns an empty list when
     * every entry still matches a live violation. Fails once after a
     * rewrite so the integrator commits the shrunken store file. Refuses
     * the prune when the live scan returns no violations.
     */
    private static List<String> pruneStale(String rule, List<String> allowList,
            Set<String> live) throws IOException {
        List<String> stale = new ArrayList<>();
        for (String entry : allowList) {
            if (!live.contains(entry)) {
                stale.add(entry);
            }
        }
        if (stale.isEmpty()) {
            return stale;
        }
        if (live.isEmpty()) {
            throw new AssertionError("Live scan for " + rule
                    + " returned no violations; refuse the store shrink."
                    + " Stale entries:\n  " + String.join("\n  ", stale));
        }
        List<String> pruned = ViolationStore.shrink(rule, live);
        throw new AssertionError("Auto-pruned " + pruned.size() + " stale "
                + rule + " store entries. Commit"
                + " app/src/test/resources/arch/" + rule + ".txt and rerun:\n  "
                + String.join("\n  ", pruned));
    }

    private static void scanRuleA(EdgeVisitor visitor) throws IOException {
        Map<String, String> simpleToFqn = new HashMap<>();
        for (String fqn : DECLARED) {
            simpleToFqn.put(fqn.substring(fqn.lastIndexOf('.') + 1), fqn);
        }
        walkAll(path -> {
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
        walkAll(path -> {
            String rel = relPath(path);
            if (!insideFeatureLike(rel)) return;
            Matcher m = FQN.matcher(maskComments(read(path)));
            Set<String> seen = new TreeSet<>();
            while (m.find()) seen.add(canonicalize(m.group()));
            for (String target : seen) {
                if (target.startsWith("io.github.abdu.ui.main.")) {
                    visitor.accept(rel, target);
                }
            }
        });
    }

    private static void scanRuleC(EdgeVisitor visitor) throws IOException {
        walkAll(path -> {
            String rel = relPath(path);
            if (!rel.startsWith("io/github/abdu/ui/common/")) return;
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
        return rel.startsWith("io/github/abdu/feature/")
                || rel.startsWith("io/github/abdu/mcp/")
                || rel.startsWith("io/github/abdu/re/");
    }

    /**
     * Gate D1: the editor business packages stay independent. A file under
     * {@code domain/editor/**} violates when it references {@code ui.**},
     * {@code data.editor.**} or an Android UI type. No allow-list.
     */
    @Test
    public void domainEditorStaysIndependent() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path dir : packageDirs(DOMAIN_EDITOR_PATH)) {
            violations.addAll(scanDomainIndependence(dir));
        }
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
        List<String> violations = new ArrayList<>();
        for (Path dir : packageDirs(DATA_EDITOR_PATH)) {
            violations.addAll(scanDataUiFree(dir));
        }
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
            for (Path dir : packageRoots(pkg)) {
                violations.addAll(scanUiDataFree(dir));
            }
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
            for (Path dir : packageRoots(pkg)) {
                violations.addAll(scanScreenOwnership(dir));
            }
        }
        assertTrue("Enrolled screens must not reference ui.editor.dex:\n  "
                + String.join("\n  ", violations), violations.isEmpty());
    }

    /** Source roots of one dot-form package across every module root. */
    private static List<Path> packageRoots(String pkg) {
        return packageDirs(pkg.replace('.', '/') + "/");
    }

    /**
     * Resolves one package-relative directory in every module root that
     * carries it. Package names are frozen; module homes moved in MODSPLIT-12.
     */
    private static List<Path> packageDirs(String pkgRel) {
        List<Path> dirs = new ArrayList<>();
        for (Path root : SRC_ROOTS) {
            Path dir = root.resolve("io/github/abdu/" + pkgRel);
            if (Files.isDirectory(dir)) dirs.add(dir);
        }
        return dirs;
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
            if (target.startsWith("io.github.abdu.ui.")
                    || target.startsWith("io.github.abdu.data.editor.")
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
            if (target.startsWith("io.github.abdu.ui.")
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
            if (target.startsWith("io.github.abdu.data.")) {
                violations.add(pair(rel, target));
            }
        });
        return violations;
    }

    /** D4 predicate over an arbitrary root; shared by the gate and fixture. */
    private static List<String> scanScreenOwnership(Path root) throws IOException {
        List<String> violations = new ArrayList<>();
        scanDir(root, (rel, target) -> {
            if (target.startsWith("io.github.abdu.ui.editor.dex.")) {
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
                    "package io.github.abdu.domain.editor;",
                    "import java.util.List;",
                    "class Clean {",
                    "    List<DocumentId> ids;",
                    "}");
            assertTrue(scanDomainIndependence(root).isEmpty());

            writeFixture(root, "Dirty.java",
                    "package io.github.abdu.domain.editor;",
                    "import io.github.abdu.ui.common.base.BaseActivity;",
                    "import android.app.Activity;",
                    "class Dirty {",
                    "    Activity activity;",
                    "    String store ="
                            + " \"io.github.abdu.data.editor.dex.Workspace\";",
                    "}");
            List<String> violations = scanDomainIndependence(root);
            assertEquals(3, violations.size());
            assertTrue(violations.contains(
                    "Dirty.java -> io.github.abdu.ui.common.base.BaseActivity"));
            assertTrue(violations.contains("Dirty.java -> android.app.Activity"));
            assertTrue(violations.contains(
                    "Dirty.java -> io.github.abdu.data.editor.dex.Workspace"));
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
                    "package io.github.abdu.data.editor.dex;",
                    "import java.io.File;",
                    "class Clean { File f; }");
            assertTrue(scanDataUiFree(root).isEmpty());

            writeFixture(root, "Dirty.java",
                    "package io.github.abdu.data.editor.dex;",
                    "import androidx.appcompat.app.AlertDialog;",
                    "import io.github.abdu.ui.editor.core.UnifiedEditorFragment;",
                    "class Dirty {",
                    "    AlertDialog dialog;",
                    "    String fragmentName ="
                            + " \"io.github.abdu.ui.editor.core.UnifiedEditorFragment\";",
                    "}");
            List<String> violations = scanDataUiFree(root);
            assertEquals(2, violations.size());
            assertTrue(violations.contains("Dirty.java -> androidx.appcompat.app.AlertDialog"));
            assertTrue(violations.contains(
                    "Dirty.java -> io.github.abdu.ui.editor.core.UnifiedEditorFragment"));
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
                    "package io.github.abdu.ui.editor.text;",
                    "import io.github.abdu.domain.editor.EditorSession;",
                    "class Clean { EditorSession session; }");
            assertTrue(scanUiDataFree(root).isEmpty());

            writeFixture(root, "Dirty.java",
                    "package io.github.abdu.ui.editor.text;",
                    "import io.github.abdu.data.DexWorkspaceStore;",
                    "class Dirty { DexWorkspaceStore store; }");
            List<String> violations = scanUiDataFree(root);
            assertEquals(1, violations.size());
            assertEquals(
                    "Dirty.java -> io.github.abdu.data.DexWorkspaceStore",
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
                    "package io.github.abdu.feature.apk;",
                    "import io.github.abdu.ui.common.components.MpFeedback;",
                    "class Clean { MpFeedback feedback; }");
            assertTrue(scanScreenOwnership(root).isEmpty());

            writeFixture(root, "Dirty.java",
                    "package io.github.abdu.feature.apk;",
                    "import io.github.abdu.ui.editor.dex.utils.DexBatchExporter;",
                    "class Dirty { DexBatchExporter exporter; }");
            List<String> violations = scanScreenOwnership(root);
            assertEquals(1, violations.size());
            assertEquals(
                    "Dirty.java -> io.github.abdu.ui.editor.dex.utils.DexBatchExporter",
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
                    "package io.github.abdu.data.editor.dex",
                    "import java.io.File",
                    "class Clean(val file: File)");
            assertTrue(scanDataUiFree(root).isEmpty());

            writeFixture(root, "Dirty.kt",
                    "package io.github.abdu.data.editor.dex",
                    "import io.github.abdu.ui.common.base.BaseActivity",
                    "class Dirty : BaseActivity()");
            List<String> violations = scanDataUiFree(root);
            assertEquals(1, violations.size());
            assertEquals(
                    "Dirty.kt -> io.github.abdu.ui.common.base.BaseActivity",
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
            walkAll(paths::add);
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
        walkAll(path -> {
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
                } else if (target.startsWith("io.github.abdu.re.")
                        && !target.startsWith("io.github.abdu.re.api.")) {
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
            walkAll(path -> declared.add(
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

    private static void scanRule3(EdgeVisitor visitor) throws IOException {
        walkAll(path -> {
            String rel = relPath(path);
            if (!insideBusinessLayer(rel)) return;
            for (String line : read(path).split("\\n", -1)) {
                Matcher im = IMPORT_LINE.matcher(line);
                if (im.matches()
                        && im.group(1).startsWith("io.github.abdu.ui.")) {
                    visitor.accept(rel, im.group(1));
                }
            }
        });
    }

    private static void scanRule4(EdgeVisitor visitor) throws IOException {
        walkAll(path -> {
            String rel = relPath(path);
            if (!insideBusinessLayer(rel)) return;
            for (String line : read(path).split("\\n", -1)) {
                Matcher im = IMPORT_LINE.matcher(line);
                if (!im.matches()) continue;
                for (String banned : RULE4_BANNED) {
                    if (im.group(1).startsWith(banned)) {
                        visitor.accept(rel, im.group(1));
                        break;
                    }
                }
            }
        });
    }

    private static void scanRule5(EdgeVisitor visitor) throws IOException {
        walkAll(path -> {
            String rel = relPath(path);
            if (!rel.startsWith("io/github/abdu/ui/")) return;
            for (String line : read(path).split("\\n", -1)) {
                Matcher im = IMPORT_LINE.matcher(line);
                if (im.matches()
                        && im.group(1).startsWith("io.github.abdu.data.")) {
                    visitor.accept(rel, im.group(1));
                }
            }
        });
    }

    private static void scanRule6(EdgeVisitor visitor) throws IOException {
        walkAll(path -> {
            String rel = relPath(path);
            if (!rel.startsWith("io/github/abdu/data/")) return;
            for (String line : read(path).split("\\n", -1)) {
                Matcher im = IMPORT_LINE.matcher(line);
                if (!im.matches()) continue;
                for (String upstream : RULE6_UPSTREAM) {
                    if (im.group(1).startsWith(upstream)) {
                        visitor.accept(rel, im.group(1));
                        break;
                    }
                }
            }
        });
    }

    private static boolean insideBusinessLayer(String rel) {
        return rel.startsWith("io/github/abdu/feature/")
                || rel.startsWith("io/github/abdu/mcp/");
    }

    private static boolean insideReDomain(String rel) {
        if (rel.startsWith("io/github/abdu/re/")) return true; // api + impl + engines
        return rel.matches("io/github/abdu/feature/(arm64|jasm|translation)/.*");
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
        walkAll(path -> {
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
        for (Path root : SRC_ROOTS) {
            if (path.startsWith(root)) {
                return root.relativize(path).toString().replace('\\', '/');
            }
        }
        throw new IllegalStateException("path outside module source roots: " + path);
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

    /** Walks every module source root. */
    private static void walkAll(Visitor visitor) throws IOException {
        for (Path root : SRC_ROOTS) {
            walk(root, visitor);
        }
    }

    /** Main source roots of every module that carries sources. */
    /** Repository root: the nearest parent that holds {@code settings.gradle}. */
    private static Path repoRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        for (Path p = cwd; p != null; p = p.getParent()) {
            if (p.resolve("settings.gradle").toFile().isFile()) return p;
        }
        throw new IllegalStateException("repo root with settings.gradle not found from " + cwd);
    }

    private static List<Path> sourceRoots() {
        Path cwd = repoRoot();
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
            "ui/editor/arsc/ArscTextActivity.java", "ui/apk/ArscEditorActivity.java",
            "ui/apk/ArscEditorPlusActivity.java", "ui/apk/ArscQuerier.java",
            "ui/apk/ArscConfigUi.java",
            "re/bytecode/ClassMethodEditActivity.java",
            "re/bytecode/ClassAnnotationEditActivity.java",
            "re/bytecode/ClassAccessEditActivity.java",
            "re/jasm/ClassAnnotationEditor.java", "re/jasm/ClassAccessEditor.java",
            "ui/viewer/elf/SOEditorActivity.java",
            "re/translation/ArscTranslationActivity.java",
                "ui/apk/ArscTreeAdapter.java");

    private static final Pattern DOMAIN_UI_REF = Pattern.compile(
            "\\bio\\.github\\.abdu\\.ui\\."
                    + "|(?<![\\w.])(?:android\\.app|android\\.view|android\\.widget"
                    + "|androidx\\.appcompat|androidx\\.fragment\\.app"
                    + "|com\\.google\\.android\\.material)\\.[A-Za-z_]");

    private static final Pattern DOMAIN_DATA_REF = Pattern.compile(
            "\\bio\\.github\\.abdu\\.data\\.");

    private static final Pattern DOMAIN_CONTEXT_REF = Pattern.compile(
            "(?<![\\w.])android\\.content\\.Context\\b");

    private static final Pattern DATA_ANDROID_VIEW_REF = Pattern.compile(
            "(?<![\\w.])android\\.view\\.[A-Za-z_]");

    // Ratchet: reflection and feature FQCN strings in domain/data.
    // Resolving batch: data-feature decoupling (B3). Only shrink.
    private static final Pattern UIKIT_FORBIDDEN_REF = Pattern.compile(
            "\\bio\\.github\\.abdu\\.(feature|re|data)\\.");

    private static final Pattern APP_REFLECTION_RX = Pattern.compile(
            "Class\\.forName|\"io\\.github\\.abdu\\.feature\\.");

    // Ratchet: feature/ and re/ references to non-common ui packages.
    // Resolving batch: UI-centralization W1. Only shrink.
    private static final Pattern FEATURE_RE_UI_RX = Pattern.compile(
            "abdu\\.ui\\.(main|viewer|editor|reader|network"
                    + "|database|apk|files|signing|organizer|mcp|player)");

    // Ratchet: ui references to data.prefs.
    // Resolving batch: UI-centralization W1. Only shrink.
    private static final Pattern UI_DATA_PREFS_RX = Pattern.compile(
            "abdu\\.data\\.prefs\\.");

    // Ratchet: data references to feature packages.
    // Resolving batch: data-feature decoupling (B3). Only shrink.
    private static final Pattern DATA_FEATURE_RX = Pattern.compile(
            "abdu\\.feature\\.");

    private static final Pattern STATIC_RULE_CALL = Pattern.compile(
            "\\b[A-Z][A-Za-z0-9_]*Rules\\s*\\.\\s*(?!defaultInstance\\b)[A-Za-z_]\\w*\\s*\\(");

    private static final Pattern DOMAIN_RULE_FQCN_CALL = Pattern.compile(
            "\\bio\\.github\\.abdu\\.domain\\.[A-Za-z0-9_.]*Rules\\.defaultInstance\\b");

    private static final Pattern FQCN_NEW_IMPL = Pattern.compile(
            "\\bnew\\s+(?:[A-Za-z_$]\\w*\\.)*[A-Z]\\w*Impl\\s*\\(");

    private static final Pattern IMPL_WORD = Pattern.compile("\\b[A-Z]\\w*Impl\\b");

    private static final Pattern IMPL_TYPE_DECL = Pattern.compile(
            "\\b(?:class|interface)\\s+[A-Z]\\w*Impl\\b");

    private static final Pattern CONCRETE_ENGINE_WORD = Pattern.compile(
            "\\b(ClassTree|ArscData|HexUndoHistory|PagedTextFile"
                    + "|EditorSessionImpl|EditorDocumentImpl)\\b");

    private static final Pattern DATA_LAYER_UI_PKG = Pattern.compile(
            "\\bio\\.github\\.abdu\\.ui\\.");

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
            for (Path rootDir : packageDirs(dir)) {
                String rootPrefix = rootDir.toString().replace('\\', '/');
                walk(rootDir, path -> {
                    String normalized = path.toString().replace('\\', '/');
                    String relUnderPkg = normalized.substring(rootPrefix.length() + 1);
                    if (!dir.equals("ui/editor") || !isKnownUiEngineImpl(relUnderPkg)) {
                        files.add(path);
                    }
                });
            }
        }
        for (String rel : EDITOR_DIP_SCOPE_FILES) {
            for (Path root : SRC_ROOTS) {
                Path p = root.resolve("io/github/abdu/" + rel);
                if (Files.exists(p)) files.add(p);
            }
        }

        Pattern ruleStatic = Pattern.compile(
                "\\b(AccessFlagRules|AnnotationValueRules|ManifestRules|CellValueRules"
                        + "|OrganizerRuleValidator|OrganizerConditionMatcher|NinePatchRules"
                        + "|ThemeColors|SoHexCodec|SoNumericRules|ArscQuery|ArscData)\\s*\\.\\s*(?!defaultInstance\\b)[A-Za-z_]\\w*\\s*\\(");
        Pattern dataRef = Pattern.compile("io\\.github\\.abdu\\.data\\.");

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
            String stem = suffix.substring(0, suffix.length() - ".java".length());
            // The prefix also covers same-package split helpers of the engine file.
            if (relUnderUiEditor.equals(suffix) || relUnderUiEditor.startsWith(stem)) return true;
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
        List<String> hits = scanPackagePattern("domain/", DOMAIN_UI_REF, true);
        assertTrue("domain/ must not reference app UI or Android UI types:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /** Gate G4: no domain package may reference the data layer. No allow-list. */
    @Test
    public void domainMayNotDependOnDataLayer() throws IOException {
        List<String> hits = scanPackagePattern("domain/", DOMAIN_DATA_REF);
        assertTrue("domain/ must not reference data.*:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /** Gate G5: platform Context never crosses into the business layer. */
    @Test
    public void domainMayNotUseAndroidContext() throws IOException {
        List<String> hits = scanPackagePattern("domain/", DOMAIN_CONTEXT_REF);
        assertTrue("domain/ must not reference android.content.Context:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /** Gate G6: the entire data layer stays free of UI packages and Android views. */
    @Test
    public void dataLayerMayNotDependOnUiOrAndroidViews() throws IOException {
        List<String> hits = scanPackagePattern("data/", DATA_LAYER_UI_PKG);
        hits.addAll(scanPackagePattern("data/", DATA_ANDROID_VIEW_REF));
        assertTrue("data/ must not reference ui.* or android.view.*:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /** ui/common is the base kit: it must never depend on engines or storage. */
    @Test
    public void uiCommonStaysEngineAndDataFree() throws IOException {
        List<String> hits = scanPackagePattern("ui/common/", UIKIT_FORBIDDEN_REF);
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
        List<String> hits = scanPackagePattern("ui/", STATIC_RULE_CALL);
        assertTrue("ui/ must not call *Rules static methods directly:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /** Use imports instead of inline domain rule FQCNs (three-layer architecture, section 18). */
    @Test
    public void domainRulesUseImportsInsteadOfInlineFqcn() throws IOException {
        List<String> hits = new ArrayList<>();
        for (Path root : SRC_ROOTS) {
            hits.addAll(scanLinePattern(root, DOMAIN_RULE_FQCN_CALL));
        }
        assertTrue("Domain rule singleton calls must use imports, not inline FQCN:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /**
     * Three-layer gate G3: the composition root returns interfaces to callers,
     * never concrete *Impl types. Internal 'new XxxImpl()' bodies are fine.
     */
    @Test
    public void compositionRootExposesInterfacesOnly() throws IOException {
        List<String> hits = new ArrayList<>();
        for (Path root : SRC_ROOTS) {
            Path sl = root.resolve("io/github/abdurazaaqmohammed/app/ServiceLocator.java");
            if (Files.exists(sl)) hits.addAll(scanCompositionRootImplReturns(sl));
        }
        assertTrue("ServiceLocator public methods must return interface types:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /**
     * Ratchet guard: legacy Rule 1 and Rule A allow-lists may only shrink,
     * never grow. D3 and strict-interface scope lists may only grow and must
     * retain every originally enrolled entry. Zero new exemptions for new code.
     */
    @Test
    public void threeLayerRatchetsNeverShrinkOrGrow() throws IOException {
        assertTrue("RULE1 store must not exceed frozen cap 1 (current "
                        + ViolationStore.load("RULE1").size() + ")",
                ViolationStore.load("RULE1").size() <= 1);
        assertTrue("RULE2 store must not exceed frozen cap 1 (current "
                        + ViolationStore.load("RULE2").size() + ")",
                ViolationStore.load("RULE2").size() <= 1);
        assertTrue("RULE_A store must not exceed frozen cap 30 (current "
                        + ViolationStore.load("RULE_A").size() + ")",
                ViolationStore.load("RULE_A").size() <= 30);
        assertTrue("RULE_B store must not exceed frozen cap 26 (current "
                        + ViolationStore.load("RULE_B").size() + ")",
                ViolationStore.load("RULE_B").size() <= 26);
        assertTrue("RULE3 store must not exceed frozen cap 96 (current "
                        + ViolationStore.load("RULE3").size() + ")",
                ViolationStore.load("RULE3").size() <= 96);
        assertTrue("RULE4 store must not exceed frozen cap 97 (current "
                        + ViolationStore.load("RULE4").size() + ")",
                ViolationStore.load("RULE4").size() <= 97);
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
                "ui/editor/arsc/ArscTextActivity.java", "ui/apk/ArscEditorActivity.java",
                "ui/apk/ArscEditorPlusActivity.java", "ui/apk/ArscQuerier.java",
                "ui/apk/ArscConfigUi.java",
                "re/bytecode/ClassMethodEditActivity.java",
                "re/bytecode/ClassAnnotationEditActivity.java",
                "re/bytecode/ClassAccessEditActivity.java",
                "re/jasm/ClassAnnotationEditor.java", "re/jasm/ClassAccessEditor.java",
                "ui/viewer/elf/SOEditorActivity.java",
                "re/translation/ArscTranslationActivity.java",
                "ui/apk/ArscTreeAdapter.java");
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
        List<String> hits = scanPackagePattern("domain/", APP_REFLECTION_RX);
        hits.addAll(scanPackagePattern("data/", APP_REFLECTION_RX));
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
        List<String> hits = scanPackagePattern("feature/", FEATURE_RE_UI_RX);
        hits.addAll(scanPackagePattern("re/", FEATURE_RE_UI_RX));
        int files = countDistinctFiles(hits);
        assertTrue("feature/+re/ files referencing non-common ui.* must stay <= 35 (current "
                + files + "):\n  " + String.join("\n  ", hits), files <= 35);
    }

    /**
     * Ratchet A2-G5b: ui/ may not reference data.prefs.
     * Resolving batch: UI-centralization W1. Cap may only shrink.
     */
    @Test
    public void uiDataPrefsRatchet() throws IOException {
        List<String> hits = scanPackagePattern("ui/", UI_DATA_PREFS_RX);
        int files = countDistinctFiles(hits);
        assertTrue("ui/ files referencing data.prefs must stay at 0 (current "
                + files + "):\n  " + String.join("\n  ", hits), files <= 0);
    }

    /**
     * Ratchet A2-G5c: data/ may not reference feature packages.
     * Resolving batch: data-feature decoupling (B3). Cap may only shrink.
     */
    @Test
    public void dataFeatureRatchet() throws IOException {
        List<String> hits = scanPackagePattern("data/", DATA_FEATURE_RX);
        int files = countDistinctFiles(hits);
        assertTrue("data/ files referencing feature.* must stay <= 0 (current "
                + files + "):\n  " + String.join("\n  ", hits), files <= 0);
    }

    /**
     * Gate G4b: domain files importing feature types must stay at zero.
     * The webpreview records move and the apk port inversion burned the
     * last edges. Raise this only with an explicit architecture decision.
     */
    @Test
    public void domainFeatureRatchet() throws IOException {
        List<String> hits = scanPackagePattern("domain/",
                Pattern.compile("import io\\.github\\.abdu\\.feature\\."));
        int files = countDistinctFiles(hits);
        assertTrue("domain/ files importing feature.* must stay <= 0 (current "
                + files + "):\n  " + String.join("\n  ", hits), files <= 0);
    }

    /**
     * Three-layer business-data gate (docs/THREE_LAYER_ARCHITECTURE.md
     * section 4): {@code feature/}, {@code mcp/} and {@code re/} are business
     * code. They must not reference {@code data.*} implementations. Cross-layer
     * capability goes through a domain port wired at the composition root.
     * Hard gate at zero; no allow-list. Fix a hit by routing through a port.
     */
    @Test
    public void businessMayNotReferenceDataLayer() throws IOException {
        Pattern dataRef = Pattern.compile(
                "\\bio\\.github\\.abdu\\.data\\.");
        List<String> hits = new ArrayList<>();
        for (String dir : List.of("feature", "re", "mcp")) {
            hits.addAll(scanPackagePattern(dir + "/", dataRef));
        }
        assertTrue("feature/, mcp/ and re/ must not reference data.*; route through"
                + " a domain port at the composition root:\n  "
                + String.join("\n  ", hits), hits.isEmpty());
    }

    /** Fixture proof for the business-data gate: clean file passes, data import fires. */
    @Test
    public void businessDataGateFixtureFires() throws IOException {
        Path root = Files.createTempDirectory("archgate-bizdata");
        try {
            writeFixture(root, "Clean.java",
                    "package io.github.abdu.feature.apk;",
                    "import io.github.abdu.domain.editor.dex.DexWorkspaceRepository;",
                    "class Clean {",
                    "    // data.DexWorkspaceStore in a comment stays masked",
                    "    DexWorkspaceRepository workspace;",
                    "}");
            Pattern dataRef = Pattern.compile(
                    "\\bio\\.github\\.abdu\\.data\\.");
            assertTrue(scanLinePattern(root, dataRef).isEmpty());

            writeFixture(root, "Dirty.java",
                    "package io.github.abdu.feature.apk;",
                    "import io.github.abdu.data.DexWorkspaceStore;",
                    "class Dirty { DexWorkspaceStore store; }");
            List<String> violations = scanLinePattern(root, dataRef);
            assertEquals(1, violations.size());
            assertTrue(violations.get(0).startsWith("Dirty.java -> "));
        } finally {
            deleteRecursively(root);
        }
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
                    "package io.github.abdu.domain.editor;",
                    "class Clean {",
                    "    // AccessFlagRules.staticCall() in comment must be masked",
                    "    int check(AccessFlagRules rules) {",
                    "        return rules.isPublic(1) ? 1 : 0;",
                    "    }",
                    "}");
            assertTrue(scanLinePattern(root, DOMAIN_UI_REF).isEmpty());
            assertTrue(scanLinePattern(root, STATIC_RULE_CALL).isEmpty());

            writeFixture(root, "DirtyUi.java",
                    "import io.github.abdu.ui.main.MainActivity;",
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
                    "package io.github.abdu.domain.editor;",
                    "class CleanDomain {",
                    "    // data.prefs and android.content.Context in comments stay masked",
                    "    int value() { return 1; }",
                    "}");
            assertTrue(scanLinePattern(root, DOMAIN_DATA_REF).isEmpty());
            assertTrue(scanLinePattern(root, DOMAIN_CONTEXT_REF).isEmpty());
            assertTrue(scanLinePattern(root, DATA_ANDROID_VIEW_REF).isEmpty());
            assertTrue(scanLinePattern(root, DATA_LAYER_UI_PKG).isEmpty());

            writeFixture(root, "DirtyLayer.java",
                    "import io.github.abdu.data.prefs.UiPrefs;",
                    "import io.github.abdu.ui.main.MainActivity;",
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
        return scanLinePattern(root, pattern, false);
    }

    /** Scans one package-relative directory in every module root that carries it. */
    private static List<String> scanPackagePattern(String pkgRel, Pattern pattern)
            throws IOException {
        return scanPackagePattern(pkgRel, pattern, false);
    }

    private static List<String> scanPackagePattern(String pkgRel, Pattern pattern,
            boolean maskLiterals) throws IOException {
        List<String> hits = new ArrayList<>();
        for (Path dir : packageDirs(pkgRel)) {
            hits.addAll(scanLinePattern(dir, pattern, maskLiterals));
        }
        return hits;
    }

    /** Masks quoted string literals so payload text cannot match a rule. */
    private static String maskStrings(String text) {
        StringBuilder out = new StringBuilder(text.length());
        boolean in = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"' && (i == 0 || text.charAt(i - 1) != '\\')) in = !in;
            out.append(in && c != '"' ? ' ' : c);
        }
        return out.toString();
    }

    private static List<String> scanLinePattern(Path root, Pattern pattern,
            boolean maskLiterals) throws IOException {
        List<String> hits = new ArrayList<>();
        walk(root, path -> {
            String rel = root.relativize(path).toString().replace('\\', '/');
            String text = maskComments(read(path));
            if (maskLiterals) text = maskStrings(text);
            for (String line : text.split("\n")) {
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
        List<String> created = new ArrayList<>();
        List<String> declared = new ArrayList<>();
        for (Path uiRoot : packageDirs("ui/")) {
            created.addAll(scanLinePattern(uiRoot, FQCN_NEW_IMPL));
            declared.addAll(scanLinePattern(uiRoot, IMPL_TYPE_DECL));
        }
        assertTrue("ui/ must not instantiate *Impl (FQCN included):\n  "
                + String.join("\n  ", created), created.isEmpty());
        assertTrue("ui/ must not declare *Impl classes; put implementations in data/ or domain impl homes:\n  "
                + String.join("\n  ", declared), declared.isEmpty());
    }

    /** Consumer trees of the three-layer rule "no concrete *Impl from consumer code". */
    private static final List<String> IMPL_CONSUMER_PACKAGES = List.of("feature/", "mcp/", "re/");

    /** Kotlin files under mp-ui/src/main. Resolving batch: UI stays Java. Only shrink. */
    private static final int MP_UI_KOTLIN_RATCHET = 4;

    private static final Pattern COMPOSE_IMPORT =
            Pattern.compile("^\\s*import\\s+androidx\\.compose\\.");

    private static final Pattern GRADLE_DEPENDENCY_LINE = Pattern.compile(
            "^\\s*(?:implementation|api|compileOnly|testImplementation"
                    + "|androidTestImplementation|kapt|annotationProcessor)\\b");

    private static final Pattern BANNED_BUILD_DEPENDENCY = Pattern.compile(
            "dagger|hilt|koin|guice|mockito|robolectric", Pattern.CASE_INSENSITIVE);

    private static final Pattern GRADLE_PROJECT_EDGE =
            Pattern.compile("project\\(\\s*['\"]:mp-data['\"]\\s*\\)");

    /** Backtick paths in docs/PUBLIC_APIS.md that name a main Java source file. */
    private static final Pattern DOC_JAVA_PATH = Pattern.compile(
            "`([^`\\n]+/src/main/java/[^`\\n]*\\.java)`");

    /** Stale source paths in docs/PUBLIC_APIS.md. Only shrink. */
    private static final int PUBLIC_APIS_MISSING_RATCHET = 0;

    /**
     * Consumer gate: code under feature/, mcp/ and re/ may not instantiate
     * *Impl classes (simple or fully-qualified new). {@code re/impl} is the
     * gateway implementation home and composes them, so it stays outside
     * the scope. No allow-list.
     */
    @Test
    public void consumerCodeMayNotReferenceImpls() throws IOException {
        List<String> created = new ArrayList<>();
        for (String pkg : IMPL_CONSUMER_PACKAGES) {
            for (String hit : scanPackagePattern(pkg, FQCN_NEW_IMPL)) {
                if (pkg.equals("re/") && hit.startsWith("impl/")) continue;
                created.add(pkg + hit);
            }
        }
        assertTrue("feature/, mcp/ and re/ must not instantiate *Impl; obtain engines"
                        + " through ServiceLocator or the documented factory:\n  "
                        + String.join("\n  ", created), created.isEmpty());
    }

    /**
     * UI pages stay Java and framework-only: no new Kotlin file under
     * mp-ui/src/main, and no {@code androidx.compose} import under any
     * {@code ui/} package.
     */
    @Test
    public void uiContainsNoKotlinOrCompose() throws IOException {
        long kotlin;
        try (Stream<Path> files = Files.walk(repoRoot().resolve("mp-ui/src/main"))) {
            kotlin = files.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".kt")).count();
        }
        assertTrue("Kotlin files under mp-ui/src/main must stay <= " + MP_UI_KOTLIN_RATCHET
                + " (current " + kotlin + ")", kotlin <= MP_UI_KOTLIN_RATCHET);
        List<String> compose = new ArrayList<>();
        for (Path root : SRC_ROOTS) {
            walk(root, path -> {
                if (!relPath(path).contains("/ui/")) return;
                for (String line : read(path).split("\n")) {
                    if (COMPOSE_IMPORT.matcher(line).find()) {
                        compose.add(relPath(path) + " -> " + line.trim());
                    }
                }
            });
        }
        assertTrue("ui/ must not import androidx.compose:\n  " + String.join("\n  ", compose),
                compose.isEmpty());
    }

    /** Gradle scripts of the repository; build outputs and ignored trees stay out. */
    private static List<Path> gradleFiles() throws IOException {
        Path root = repoRoot();
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).filter(p -> {
                String name = p.getFileName().toString();
                if (!name.endsWith(".gradle") && !name.endsWith(".gradle.kts")) return false;
                for (Path seg : root.relativize(p)) {
                    String s = seg.toString();
                    if (s.equals("build") || s.equals("tmp") || s.startsWith(".")) return false;
                }
                return true;
            }).toList();
        }
    }

    /** Build scripts carry no DI container and no test framework beyond JUnit. */
    @Test
    public void buildFilesBanDiAndTestFrameworks() throws IOException {
        List<String> hits = new ArrayList<>();
        for (Path file : gradleFiles()) {
            String rel = repoRoot().relativize(file).toString().replace('\\', '/');
            for (String line : read(file).split("\n")) {
                if (GRADLE_DEPENDENCY_LINE.matcher(line).find()
                        && BANNED_BUILD_DEPENDENCY.matcher(line).find()) {
                    hits.add(rel + " -> " + line.trim());
                }
            }
        }
        assertTrue("Gradle dependency lines must not add dagger, hilt, koin, guice,"
                        + " mockito or robolectric:\n  " + String.join("\n  ", hits), hits.isEmpty());
    }

    /** Module graph stays one-way: :mp-ui -> :mp-core <- :mp-data. */
    @Test
    public void mpUiDoesNotDependOnData() throws IOException {
        List<String> edges = new ArrayList<>();
        for (String line : read(repoRoot().resolve("mp-ui/build.gradle")).split("\n")) {
            if (GRADLE_PROJECT_EDGE.matcher(line).find()) edges.add(line.trim());
        }
        assertTrue("mp-ui/build.gradle must not depend on project(':mp-data'):\n  "
                + String.join("\n  ", edges), edges.isEmpty());
    }

    /** Every source path that docs/PUBLIC_APIS.md cites must exist. */
    @Test
    public void publicApiIndexEntriesExist() throws IOException {
        Path root = repoRoot();
        List<String> missing = new ArrayList<>();
        Matcher m = DOC_JAVA_PATH.matcher(read(root.resolve("docs/PUBLIC_APIS.md")));
        while (m.find()) {
            if (!Files.exists(root.resolve(m.group(1)))) missing.add(m.group(1));
        }
        assertTrue("Stale source paths in docs/PUBLIC_APIS.md must stay <= "
                        + PUBLIC_APIS_MISSING_RATCHET + " (current " + missing.size() + "):\n  "
                        + String.join("\n  ", missing),
                missing.size() <= PUBLIC_APIS_MISSING_RATCHET);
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
            List<String> dataUi = scanPackagePattern("data/" + cat + "/", DATA_LAYER_UI_PKG);
            assertTrue("data/" + cat + " must not reference ui.*:\n  "
                    + String.join("\n  ", dataUi), dataUi.isEmpty());
        }
        for (String cat : List.of("reader", "player")) {
            List<String> hits = new ArrayList<>();
            for (Path uiCat : packageDirs("ui/" + cat + "/")) {
                hits.addAll(scanFamilyUiRoot(uiCat));
            }
            assertTrue("ui/" + cat + " must use independent <family>/ folders and stay data/Impl-free:\n  "
                    + String.join("\n  ", hits), hits.isEmpty());
        }
        List<String> viewerHits = new ArrayList<>();
        for (Path viewerRoot : packageDirs("ui/viewer/")) {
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
                    "package io.github.abdu.ui.reader.pdf;",
                    "class PdfScreen { Object f = AccessFlagRules.defaultInstance(); }");
            assertTrue(scanLinePattern(cleanUi, FQCN_NEW_IMPL).isEmpty());
            assertTrue(scanLinePattern(cleanUi, IMPL_TYPE_DECL).isEmpty());
            assertTrue(scanLinePattern(cleanUi, STATIC_RULE_CALL).isEmpty());

            writeFixture(cleanUi, "DirtyImpl.java",
                    "class DirtyImpl {",
                    "    Object a = new io.github.abdu.domain.editor.theme.ThemeColorsImpl();",
                    "}");
            assertEquals(1, scanLinePattern(cleanUi, FQCN_NEW_IMPL).size());
            assertEquals(1, scanLinePattern(cleanUi, IMPL_TYPE_DECL).size());

            Path cleanReader = root.resolve("clean-reader");
            Path pdfDir = cleanReader.resolve("pdf");
            Files.createDirectories(pdfDir);
            writeFixture(pdfDir, "PdfReaderActivity.java",
                    "package io.github.abdu.ui.reader.pdf;",
                    "import io.github.abdu.domain.editor.EditorSession;",
                    "class PdfReaderActivity { EditorSession s; }");
            assertTrue(scanFamilyUiRoot(cleanReader).isEmpty());

            Path dirtyReader = root.resolve("dirty-reader");
            Files.createDirectories(dirtyReader.resolve("pdf"));
            writeFixture(dirtyReader, "LooseActivity.java",
                    "class LooseActivity {}");
            writeFixture(dirtyReader.resolve("pdf"), "BadActivity.java",
                    "import io.github.abdu.data.prefs.UiPrefs;",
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
            "io\\.github\\.abdu\\.feature\\."
                    + "|io\\.github\\.abdu\\.data\\."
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
        List<String> coupling = scanPackagePattern("ui/reader/", READER_FORBIDDEN_COUPLE);
        assertTrue("ui/reader must use domain interfaces only (no feature/data/prefs/concrete engine):\n  "
                + String.join("\n  ", coupling), coupling.isEmpty());

        List<String> tooLong = new ArrayList<>();
        for (Path dir : packageDirs("ui/reader/")) {
            walk(dir, path -> {
                int lines = read(path).split("\n").length;
                int limit = path.getFileName().toString().endsWith("Activity.java") ? 400 : 800;
                if (lines > limit) tooLong.add(relPath(path) + " has " + lines + " lines (limit " + limit + ")");
            });
        }
        for (Path dir : packageDirs("domain/reader/")) {
            walk(dir, path -> {
                int lines = read(path).split("\n").length;
                if (lines > 800) tooLong.add(relPath(path) + " has " + lines + " lines (limit 800)");
            });
        }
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
                    "package io.github.abdu.ui.reader.book;",
                    "import io.github.abdu.domain.reader.core.ReaderEngine;",
                    "class CleanBook { ReaderEngine engine; }");
            assertTrue(scanLinePattern(clean, READER_FORBIDDEN_COUPLE).isEmpty());

            writeFixture(clean, "DirtyBook.java",
                    "import io.github.abdu.feature.reader.ReaderStore;",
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
