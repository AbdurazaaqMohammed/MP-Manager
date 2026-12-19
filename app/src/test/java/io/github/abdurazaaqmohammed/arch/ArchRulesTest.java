package io.github.abdurazaaqmohammed.arch;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Import-boundary gate for the domain rules recorded in
 * {@code docs/DOMAIN_BOUNDARIES_PLAN.md}. Plain source scan — no Android, no
 * new dependencies — so it runs in the existing PR CI as a plain unit test.
 *
 * <p>Rule 1 (outside → re/): code outside the reverse-engineering domain may
 * import only {@code re.api.*}. The in-module gateway implementation lives
 * under {@code re/impl}, which counts as inside.</p>
 *
 * <p>Rule 2 (re/ → outside): the domain may not import the host shell
 * ({@code ui.main}, {@code feature.files}, {@code ui.viewer},
 * {@code feature.system}). Shared layers ({@code ui.common}, {@code ui.editor},
 * {@code util}, {@code data}, {@code domain}, {@code privilege}, {@code
 * plugins}) stay legal; screens due to relocate into the domain in later
 * batches are allow-listed until their move lands.</p>
 *
 * <p>The allow-lists below are ratchets: each PR must shrink them, never grow
 * them.</p>
 */
public class ArchRulesTest {

    /** Root of the main source tree, resolved relative to the checkout. */
    private static final Path SRC = findSrcRoot();

    /** Packages the reverse-engineering domain owns outright. */
    /**
     * Rule 1 exceptions — outside files that still import re-internal classes.
     * Each entry must disappear in the move batch that relocates the imported
     * class into {@code re/} (or flips the call-site to the gateway).
     */
    private static final List<String> RULE1_ALLOWED = List.of(
            // Composition root: the one place allowed to know the impl class
            // (standard DI wiring — everything else goes through re.api).
            "io/github/ratul/topactivity/App.java",
            // feature/system ↔ feature/dumper: both stay outside re/ (dumper is
            // a system-domain capability, decided 2026-12-13). dumper imports
            // feature.system back — resolved when dumper joins feature/system.
            "io/github/abdurazaaqmohammed/feature/system/ToolLauncher.java",
            "io/github/abdurazaaqmohammed/feature/system/SystemImageEngine.java",
            "io/github/abdurazaaqmohammed/feature/system/SystemImageMountManager.java",
            // Surviving consumers of the families that relocated in Phase 7/8 —
            // each flips to the gateway (or migrates into the domain) in its
            // follow-up slice; the list shrinks as those land.
            "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java",
            "io/github/abdurazaaqmohammed/ui/viewer/SharedEntryActivity.java",
            // apk file-management half that stayed in feature/apk — its
            // RE-affine half moved to re/apk; these call-sites flip to the
            // gateway in the dedicated slice after the re/ PR:
            "io/github/abdurazaaqmohammed/feature/apk/APKExtractorActivity.java",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2ApkSpecs.java",
            "io/github/abdurazaaqmohammed/feature/apk/Aapt2Optimizer.java",
            "io/github/abdurazaaqmohammed/feature/apk/ApkBatchTools.java",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInfoDialogs.java",
            "io/github/abdurazaaqmohammed/feature/apk/ApkInstallAnalysis.java",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizer.java",
            // Deep-optimize dialog (landed via #257 after this ratchet): same
            // apk file-management half, flips to the gateway with the group.
            "io/github/abdurazaaqmohammed/feature/apk/ApkOptimizeDialog.java",
            "io/github/abdurazaaqmohammed/feature/apk/ApkOverlayTools.java",
            "io/github/abdurazaaqmohammed/feature/apk/ApkResultHandler.java",
            "io/github/abdurazaaqmohammed/feature/apk/AppDetailsDialog.java",
            "io/github/abdurazaaqmohammed/feature/apk/InstallInfoDialog.java",
            "io/github/abdurazaaqmohammed/feature/apk/MergeUtil.java",
            "io/github/abdurazaaqmohammed/feature/apk/OverlayInjectorUtil.java",
            "io/github/abdurazaaqmohammed/feature/apk/flutter/FlutterToolsDialog.java",
            "io/github/abdurazaaqmohammed/data/prefs/MinimizedEditors.java",
            "io/github/abdurazaaqmohammed/feature/files/EntryDialogs.java",
            "io/github/abdurazaaqmohammed/feature/system/FridaConsoleActivity.java",
            "io/github/abdurazaaqmohammed/mcp/McpApkTools.java",
            "io/github/abdurazaaqmohammed/ui/editor/ArscResourceLanguage.java",
            "io/github/abdurazaaqmohammed/ui/editor/TextEditorActivity.java",
            "io/github/abdurazaaqmohammed/ui/editor/UnifiedEditorFragment.java",
            "io/github/abdurazaaqmohammed/ui/main/ApkManifestEditor.java",
            "io/github/abdurazaaqmohammed/ui/main/ApkToolsHandler.java",
            "io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java",
            "io/github/abdurazaaqmohammed/ui/main/MainActivity.java",
            "io/github/abdurazaaqmohammed/ui/main/SignatureKeyDialog.java",
            "io/github/abdurazaaqmohammed/util/io/RenameUtil.java",
            "io/github/abdurazaaqmohammed/util/misc/ToastInjectorUtil.java",
            "modder/hub/dexeditor/activity/DexEditorActivity.java",
            "modder/hub/dexeditor/smali/Smali2Java.java",
            "modder/hub/dexeditor/utils/DexBatchExporter.java",
            // dex-editor translation entry (Phase 7/8):
            "modder/hub/dexeditor/activity/TranslationModeActivity.java"
    );

    /**
     * Rule 2 exceptions — domain files still importing the host shell. The
     * apk screens brought their installer/signature flows with them; these
     * entries die when those flows decouple from MainActivity/UIHelper
     * (dedicated slice after the re/ PR).
     */
    private static final List<String> RULE2_ALLOWED = List.of(
            // DexTools renders drawable previews through ui.viewer's renderer.
            "io/github/abdurazaaqmohammed/re/dex/DexTools.java",
            // CompareDexActivity reads FileIconSpec for its picker icons.
            "io/github/abdurazaaqmohammed/re/compare/CompareDexActivity.java",
            // apk-family host couplings (signature/install/arsc/frida/privacy):
            "io/github/abdurazaaqmohammed/re/apk/ApkSignatureTools.java",
            "io/github/abdurazaaqmohammed/re/apk/ArscEditorPlusActivity.java",
            "io/github/abdurazaaqmohammed/re/apk/ArscTreeAdapter.java",
            "io/github/abdurazaaqmohammed/re/apk/JiaguUnpackDialog.java",
            "io/github/abdurazaaqmohammed/re/apk/SignWrapper.java",
            "io/github/abdurazaaqmohammed/re/apk/frida/FridaGadgetDialog.java",
            "io/github/abdurazaaqmohammed/re/apk/loginjection/LogInjectionDialog.java",
            "io/github/abdurazaaqmohammed/re/apk/privacy/PrivacyAuditDialog.java"
    );

    private static final Pattern IMPORT = Pattern.compile(
            "^\\s*import\\s+(?:static\\s+)?([\\w.]+)\\s*;", Pattern.MULTILINE);

    @Test
    public void outsideCodeMayImportOnlyReApi() throws IOException {
        List<String> violations = new ArrayList<>();
        walk(SRC, path -> {
            String rel = relPath(path);
            if (insideReDomain(rel)) return;
            String src = read(path);
            Matcher m = IMPORT.matcher(src);
            while (m.find()) {
                String target = m.group(1);
                if (target.startsWith("io.github.abdurazaaqmohammed.re.")
                        && !target.startsWith("io.github.abdurazaaqmohammed.re.api.")) {
                    violations.add(rel + " -> " + target);
                }
            }
        });
        assertTrue("Files outside the re/ domain import re internals"
                        + " (only re.api.* is allowed):\n  " + String.join("\n  ", violations)
                        + "\nEither route through io.github.abdurazaaqmohammed.re.api"
                        + " (see DOMAIN_BOUNDARIES_PLAN.md) or shrink, never grow, RULE1_ALLOWED.",
                violations.stream().filter(v -> !allowed(RULE1_ALLOWED, v)).toList().isEmpty());
    }

    @Test
    public void reDomainMayNotImportHostShell() throws IOException {
        List<String> violations = new ArrayList<>();
        Pattern forbidden = Pattern.compile(
                "io\\.github\\.abdurazaaqmohammed\\.(ui\\.main|feature\\.files|ui\\.viewer|feature\\.system)\\.");
        walk(SRC, path -> {
            String rel = relPath(path);
            if (!insideReDomain(rel)) return;
            String src = read(path);
            Matcher m = IMPORT.matcher(src);
            while (m.find()) {
                if (forbidden.matcher(m.group(1)).find()) {
                    violations.add(rel + " -> " + m.group(1));
                }
            }
        });
        assertTrue("Files inside the re/ domain import the host shell"
                        + " (ui.main / feature.files / ui.viewer / feature.system):\n  "
                        + String.join("\n  ", violations)
                        + "\nRoute through io.github.abdurazaaqmohammed.re.api.ReHost"
                        + " or shrink, never grow, RULE2_ALLOWED.",
                violations.stream().filter(v -> !allowed(RULE2_ALLOWED, v)).toList().isEmpty());
    }

    // ------------------------------------------------------------------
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

    private static boolean allowed(List<String> allowList, String violation) {
        for (String allowed : allowList) {
            if (violation.startsWith(allowed + " ->")) return true;
        }
        return false;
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
