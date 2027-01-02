package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import io.github.abdu.feature.apk.XposedPatcherDialogs;
import io.github.abdu.re.api.SignWrapper;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.dumper.PartitionDumperDialog;
import io.github.abdu.ui.files.OperationTasksDialog;
import io.github.abdu.ui.files.crypto.FileCryptoActivity;
import io.github.abdu.ui.viewer.image.StickerPreviewDialog;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferControl;

/**
 * Progress-dialog governance gate locking in the ProgressManager unification:
 *
 * <ol>
 *   <li>Every {@code new ProgressManager(...)} site must explicitly declare a control mode
 *       ({@code setControllable}, {@code setCancellable}, or {@code setNonCancellable} with a
 *       non-empty reason).
 *   <li>Every {@code setControllable(true)} site must wire real pause/cancel plumbing in its
 *       surrounding operation scope.
 *   <li>Legacy duplicate DEX progress classes and layouts stay deleted.
 *   <li>No new standalone blocking {@code AlertDialog + ProgressBar} progress dialogs are
 *       introduced outside {@link ProgressManager} (excluding the documented inline-UI allowlist).
 *   <li>Critical raw block-device flashing in {@code PartitionDumperDialog} remains strictly
 *       non-cancellable.
 * </ol>
 */
public class ProgressGovernanceTest {

    /**
     * Dialog/tray classes whose {@code new ProgressBar(} inside a dialog builder is an inline UI
     * element (app-picker spinner, sticker preview loader, task-queue item bar) rather than a
     * standalone blocking progress dialog.
     */
    private static final Set<String> INLINE_PROGRESS_BAR_ALLOWLIST = Set.of(
            "FileCryptoActivity.java",
            "StickerPreviewDialog.java",
            "OperationTasksDialog.java"
    );

    private static final Pattern NON_CANCELLABLE_EMPTY =
            Pattern.compile("\\.setNonCancellable\\(\\s*(?:\"\"|null)\\s*\\)");

    private static Path repoRoot() {
        Path dir = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (p.resolve("settings.gradle").toFile().isFile()) return p;
        }
        throw new IllegalStateException("repo root with app/src/main/res not found from " + dir);
    }

    private static List<Path> mainJavaFiles(Path root) throws IOException {
        List<Path> roots = List.of(
                root.resolve("app/src/main/java"),
                root.resolve("mp-ui/src/main/java"),
                root.resolve("mp-ui/src/full/java"),
                root.resolve("mp-ui/src/lite/java")
        );
        assertTrue("app/src/main/java missing", Files.isDirectory(roots.get(0)));
        assertTrue("mp-ui/src/main/java missing", Files.isDirectory(roots.get(1)));
        List<Path> out = new ArrayList<>();
        for (Path javaRoot : roots) {
            if (!Files.isDirectory(javaRoot)) continue;
            try (Stream<Path> s = Files.walk(javaRoot)) {
                s.filter(p -> p.toString().endsWith(".java"))
                        .forEach(out::add);
            }
        }
        return out;
    }

    /**
     * Strips single-line and block comments while preserving line breaks and keeping string/char
     * literals intact so URLs like {@code "https://..."} are not treated as comments.
     */
    private static String stripCommentsPreservingLines(String src) {
        StringBuilder out = new StringBuilder(src.length());
        int n = src.length();
        int i = 0;
        boolean inString = false;
        boolean inChar = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;

        while (i < n) {
            char c = src.charAt(i);
            char next = (i + 1 < n) ? src.charAt(i + 1) : '\0';

            if (inLineComment) {
                if (c == '\n') {
                    inLineComment = false;
                    out.append('\n');
                } else {
                    out.append(' ');
                }
                i++;
                continue;
            }
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    out.append("  ");
                    i += 2;
                } else {
                    out.append(c == '\n' ? '\n' : ' ');
                    i++;
                }
                continue;
            }
            if (inString) {
                out.append(c);
                if (c == '\\' && i + 1 < n) {
                    out.append(next);
                    i += 2;
                    continue;
                }
                if (c == '"') inString = false;
                i++;
                continue;
            }
            if (inChar) {
                out.append(c);
                if (c == '\\' && i + 1 < n) {
                    out.append(next);
                    i += 2;
                    continue;
                }
                if (c == '\'') inChar = false;
                i++;
                continue;
            }

            if (c == '/' && next == '/') {
                inLineComment = true;
                out.append("  ");
                i += 2;
                continue;
            }
            if (c == '/' && next == '*') {
                inBlockComment = true;
                out.append("  ");
                i += 2;
                continue;
            }
            if (c == '"') {
                inString = true;
                out.append(c);
                i++;
                continue;
            }
            if (c == '\'') {
                inChar = true;
                out.append(c);
                i++;
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    private static List<String> readCodeLines(Path file) throws IOException {
        String raw = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        String stripped = stripCommentsPreservingLines(raw);
        return Arrays.asList(stripped.split("\n", -1));
    }

    private static String sliceLines(List<String> lines, int startInclusive, int endExclusive) {
        int s = Math.max(0, startInclusive);
        int e = Math.min(lines.size(), endExclusive);
        StringBuilder sb = new StringBuilder();
        for (int i = s; i < e; i++) {
            sb.append(lines.get(i)).append('\n');
        }
        return sb.toString();
    }

    @Test
    public void everyProgressManagerIsExplicitlyClassified() throws IOException {
        Path root = repoRoot();
        List<String> violations = new ArrayList<>();
        int totalSites = 0;

        for (Path file : mainJavaFiles(root)) {
            if ("ProgressManager.java".equals(file.getFileName().toString())) continue;
            List<String> lines = readCodeLines(file);
            String rel = root.relativize(file).toString();

            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                Matcher emptyReason = NON_CANCELLABLE_EMPTY.matcher(line);
                if (emptyReason.find()) {
                    violations.add(rel + ":" + (i + 1) + " uses empty/null setNonCancellable reason");
                }
                if (!line.contains("new ProgressManager(")) continue;

                totalSites++;
                int end = Math.min(lines.size(), i + 25);
                StringBuilder window = new StringBuilder();
                for (int j = i; j < end; j++) {
                    if (j > i && lines.get(j).contains("new ProgressManager(")) break;
                    window.append(lines.get(j)).append('\n');
                }
                String w = window.toString();
                boolean classified = w.contains(".setControllable(")
                        || w.contains(".setCancellable(")
                        || w.contains(".setNonCancellable(");
                if (!classified) {
                    violations.add(rel + ":" + (i + 1) + " missing classification (" + line.trim() + ")");
                }
            }
        }

        assertTrue("Expected at least 150 ProgressManager sites, saw " + totalSites, totalSites >= 150);
        assertTrue("Unclassified/invalid ProgressManager sites:\n" + String.join("\n", violations),
                violations.isEmpty());
    }

    @Test
    public void controllableProgressManagersWireRealControl() throws IOException {
        Path root = repoRoot();
        List<String> violations = new ArrayList<>();

        for (Path file : mainJavaFiles(root)) {
            if ("ProgressManager.java".equals(file.getFileName().toString())) continue;
            List<String> lines = readCodeLines(file);
            String fullFile = String.join("\n", lines);
            String rel = root.relativize(file).toString();

            for (int i = 0; i < lines.size(); i++) {
                if (!lines.get(i).contains(".setControllable(true)")) continue;
                String scope = sliceLines(lines, i - 30, i + 150);
                boolean wired = scope.contains(".control(")
                        || scope.contains(".listener(")
                        || scope.contains("TransferControl")
                        || scope.contains(".isCancelling(")
                        || scope.contains(".isPaused(")
                        || scope.contains(".waitIfPaused(")
                        || scope.contains(".bindFuture(")
                        || scope.contains(".bindThread(")
                        || scope.contains(".bindProcess(")
                        || scope.contains(".onCancel(")
                        || (scope.contains("activeProgress = pm")
                                && (fullFile.contains(".control(") || fullFile.contains(".listener(")));
                if (!wired) {
                    violations.add(rel + ":" + (i + 1)
                            + " calls setControllable(true) without wiring control/cancellation in scope");
                }
            }
        }

        assertTrue("Controllable ProgressManager sites missing control wiring:\n"
                + String.join("\n", violations), violations.isEmpty());
    }

    @Test
    public void legacyProgressClassesAndLayoutsStayDeleted() {
        Path root = repoRoot();
        List<String> legacyPaths = List.of(
                "app/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/views/AlertProgress.java",
                "app/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/views/AlertCircularProgress.java",
                "app/src/main/java/io/github/abdurazaaqmohammed/re/dex/AlertProgress.java",
                "app/src/main/java/io/github/abdurazaaqmohammed/re/dex/AlertCircularProgress.java",
                "mp-ui/src/main/res/layout/progress_dlg.xml",
                "mp-ui/src/main/res/layout/circular_progress.xml"
        );
        for (String rel : legacyPaths) {
            assertFalse("Legacy progress file resurrected: " + rel,
                    Files.exists(root.resolve(rel)));
        }
    }

    @Test
    public void noCustomBlockingProgressDialogs() throws IOException {
        Path root = repoRoot();
        List<String> violations = new ArrayList<>();

        for (Path file : mainJavaFiles(root)) {
            String name = file.getFileName().toString();
            if ("ProgressManager.java".equals(name)
                    || INLINE_PROGRESS_BAR_ALLOWLIST.contains(name)) {
                continue;
            }
            List<String> lines = readCodeLines(file);
            String rel = root.relativize(file).toString();

            for (int i = 0; i < lines.size(); i++) {
                if (!lines.get(i).contains("new ProgressBar(")) continue;
                String window = sliceLines(lines, i - 40, i + 40);
                boolean buildsDialog = window.contains("BaseDialog.builder")
                        || window.contains("AlertDialog.Builder")
                        || window.contains("MaterialAlertDialogBuilder");
                if (buildsDialog && window.contains(".setView(")) {
                    violations.add(rel + ":" + (i + 1)
                            + " pairs new ProgressBar(...) with a dialog builder instead of ProgressManager");
                }
            }
        }

        assertTrue("Disallowed custom ProgressBar dialogs found:\n" + String.join("\n", violations),
                violations.isEmpty());
    }

    @Test
    public void nonCancellableCriticalFlashInvariant() throws IOException {
        Path root = repoRoot();
        Path dumper = root.resolve(
                "mp-ui/src/main/java/io/github/abdu/ui/dumper/PartitionDumperDialog.java");
        assertTrue("PartitionDumperDialog.java missing", Files.exists(dumper));
        List<String> lines = readCodeLines(dumper);

        int flashStart = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains("private static void flash(")) {
                if (sliceLines(lines, i, i + 20).contains("new ProgressManager(")) {
                    flashStart = i;
                    break;
                }
            }
        }
        assertTrue("Could not locate flash progress site in PartitionDumperDialog.java",
                flashStart >= 0);

        String window = sliceLines(lines, flashStart, flashStart + 35);
        assertTrue("Partition flash progress must stay strictly setNonCancellable(...)",
                window.contains(".setNonCancellable("));
        assertFalse("Partition flash progress must never be controllable or cancellable",
                window.contains(".setControllable(true)") || window.contains(".setCancellable(true)"));
    }

    @Test
    public void onlyPartitionFlashMayBeNonCancellable() throws IOException {
        Path root = repoRoot();
        List<String> violations = new ArrayList<>();
        int dumperNonCancellableCount = 0;

        for (Path file : mainJavaFiles(root)) {
            String name = file.getFileName().toString();
            if ("ProgressManager.java".equals(name)) continue;
            List<String> lines = readCodeLines(file);
            String rel = root.relativize(file).toString();
            for (int i = 0; i < lines.size(); i++) {
                if (!lines.get(i).contains(".setNonCancellable(")) continue;
                if ("PartitionDumperDialog.java".equals(name)) {
                    dumperNonCancellableCount++;
                } else {
                    violations.add(rel + ":" + (i + 1)
                            + " calls setNonCancellable(...); only PartitionDumperDialog.flash may be non-cancellable");
                }
            }
        }

        assertEquals("PartitionDumperDialog.java must have exactly 1 setNonCancellable site",
                1, dumperNonCancellableCount);
        assertTrue("Non-cancellable ProgressManager sites remain outside PartitionDumperDialog:\n"
                + String.join("\n", violations), violations.isEmpty());
    }

    @Test
    public void lspatchAuthRunsBeforeDeterminateCancellableProgress() throws IOException {
        Path root = repoRoot();
        Path xposed = root.resolve(
                "mp-ui/src/full/java/io/github/abdu/feature/apk/XposedPatcherDialogs.java");
        assertTrue("XposedPatcherDialogs.java missing", Files.exists(xposed));
        String code = String.join("\n", readCodeLines(xposed));

        int startPatchIdx = code.indexOf("private void startPatch(");
        int launchIdx = code.indexOf("private void launchPatchWorker(");
        assertTrue("startPatch not found", startPatchIdx >= 0);
        assertTrue("launchPatchWorker not found after startPatch", launchIdx > startPatchIdx);

        String startPatchBody = code.substring(startPatchIdx, launchIdx);
        assertTrue("startPatch must call SignWrapper.requireAuth",
                startPatchBody.contains("SignWrapper.requireAuth("));
        assertFalse("startPatch must not open ProgressManager before requireAuth completes",
                startPatchBody.contains("new ProgressManager("));

        int launchEndIdx = code.indexOf("private void exportUserKeys(");
        assertTrue("exportUserKeys not found after launchPatchWorker", launchEndIdx > launchIdx);
        String launchBody = code.substring(launchIdx, launchEndIdx);
        assertTrue("launchPatchWorker must construct determinate ProgressManager(context, false)",
                launchBody.contains("new ProgressManager(context, false)"));
        assertTrue("launchPatchWorker ProgressManager must be cancellable",
                launchBody.contains(".setCancellable(true)"));
        assertTrue("launchPatchWorker ProgressManager must bind the background Future",
                launchBody.contains(".bindFuture("));
    }

    @Test
    public void submittedFuturesWithProgressManagerAreBound() throws IOException {
        Path root = repoRoot();
        Pattern submittedFuture = Pattern.compile("\\bFuture<\\?>\\s+(\\w+)\\s*=\\s*.+\\.submit\\(");
        List<String> violations = new ArrayList<>();

        for (Path file : mainJavaFiles(root)) {
            if ("ProgressManager.java".equals(file.getFileName().toString())) continue;
            List<String> lines = readCodeLines(file);
            String rel = root.relativize(file).toString();
            for (int i = 0; i < lines.size(); i++) {
                Matcher m = submittedFuture.matcher(lines.get(i));
                if (!m.find()) continue;
                String before = sliceLines(lines, i - 60, i + 1);
                if (!before.contains("new ProgressManager(")) continue;
                String var = m.group(1);
                String after = sliceLines(lines, i, i + 260);
                if (!after.contains("bindFuture(" + var + ")")
                        && !after.contains(var + ".cancel(")) {
                    violations.add(rel + ":" + (i + 1) + " submits Future " + var
                            + " near ProgressManager without bindFuture(" + var + ")");
                }
            }
        }

        assertTrue("Unbound Future<?> near ProgressManager:\n" + String.join("\n", violations),
                violations.isEmpty());
    }

    @Test
    public void progressManagerDismissCallsOnFinished() throws IOException {
        Path root = repoRoot();
        Pattern createPm = Pattern.compile("\\bnew ProgressManager\\(");
        List<String> violations = new ArrayList<>();

        for (Path file : mainJavaFiles(root)) {
            if ("ProgressManager.java".equals(file.getFileName().toString())) continue;
            List<String> lines = readCodeLines(file);
            String rel = root.relativize(file).toString();
            for (int i = 0; i < lines.size(); i++) {
                if (!createPm.matcher(lines.get(i)).find()) continue;
                String win = sliceLines(lines, i, i + 170);
                if (win.contains(".dismiss(")
                        && !win.contains(".onFinished(")
                        && !win.contains("finishActiveProgress(")
                        && !win.contains("dismissProgress(")
                        && !win.contains("dismissSaveProgress(")) {
                    violations.add(rel + ":" + (i + 1) + " calls ProgressManager.dismiss() without onFinished()");
                }
            }
        }

        assertTrue("ProgressManager.dismiss() without onFinished():\n" + String.join("\n", violations),
                violations.isEmpty());
    }

    @Test
    public void apkkitDexWorkersDoNotSwallowInterruptedException() throws IOException {
        Path root = repoRoot();
        String[] paths = {
                "apkkit/src/main/java/com/android/tools/smali/baksmali/Baksmali.java",
                "apkkit/src/main/java/com/android/tools/smali/smali/Smali.java",
                "apkkit/src/main/java/com/reandroid/dex/model/DexLayout.java",
                "apkkit/src/main/java/com/android/tools/smali/dexlib2/writer/DexWriter.java",
        };
        Pattern emptyOrContinue = Pattern.compile(
                "catch\\s*\\(\\s*InterruptedException\\s+\\w+\\s*\\)\\s*\\{\\s*(?:continue;|\\})",
                Pattern.DOTALL);
        List<String> violations = new ArrayList<>();
        for (String rel : paths) {
            Path p = root.resolve(rel);
            assertTrue("Missing apkkit DEX worker file: " + rel, Files.exists(p));
            String code = String.join("\n", readCodeLines(p));
            Matcher m = emptyOrContinue.matcher(code);
            if (m.find()) {
                violations.add(rel + " swallows InterruptedException in worker wait loop");
            }
            assertTrue(rel + " must coordinate cancellation via DexTaskContext",
                    code.contains("DexTaskContext."));
        }
        assertTrue("Swallowed InterruptedException in apkkit DEX workers:\n" + String.join("\n", violations),
                violations.isEmpty());

        Path decompiler = root.resolve(
                "apkkit/src/main/java/com/reandroid/apkeditor/smali/SmaliDecompiler.java");
        assertTrue("Missing SmaliDecompiler.java", Files.exists(decompiler));
        String decompilerCode = String.join("\n", readCodeLines(decompiler));
        assertTrue("SmaliDecompiler must guard heap budget with DexTaskContext.fitsInternalDexBudget",
                decompilerCode.contains("DexTaskContext.fitsInternalDexBudget("));
        int jfIdx = decompilerCode.indexOf("Baksmali.disassembleDexFile(");
        int cacheIdx = decompilerCode.indexOf("writeDexCache(inputSource, mainDir);", jfIdx);
        assertTrue("Expected checkCancelled() between Baksmali.disassembleDexFile and writeDexCache",
                jfIdx > 0 && cacheIdx > jfIdx
                        && decompilerCode.substring(jfIdx, cacheIdx).contains("checkCancelled();"));
    }

    @Test
    public void apkkitFastIoAndParallelResDecodeInvariants() throws IOException {
        Path root = repoRoot();

        String cfnhCode = String.join("\n", readCodeLines(root.resolve(
                "apkkit/src/main/java/com/android/tools/smali/util/ClassFileNameHandler.java")));
        assertTrue("ClassFileNameHandler must probe case sensitivity via FileUtil.probeCaseSensitivity",
                cfnhCode.contains("FileUtil.probeCaseSensitivity("));
        assertTrue("ClassFileNameHandler must not call getCanonicalFile()",
                !cfnhCode.contains(".getCanonicalFile()"));
        assertTrue("ClassFileNameHandler must not call createNewFile()",
                !cfnhCode.contains(".createNewFile()"));

        String baksmaliCode = String.join("\n", readCodeLines(root.resolve(
                "apkkit/src/main/java/com/android/tools/smali/baksmali/Baksmali.java")));
        assertTrue("Baksmali must use DexTaskContext.computeIoThreads",
                baksmaliCode.contains("DexTaskContext.computeIoThreads("));
        assertTrue("Baksmali must open smali writers via FileUtil.openBufferedUtf8Writer",
                baksmaliCode.contains("FileUtil.openBufferedUtf8Writer("));

        String inputSourceCode = String.join("\n", readCodeLines(root.resolve(
                "apkkit/src/main/java/com/reandroid/archive/InputSource.java")));
        assertTrue("InputSource must reuse FileUtil.getIoBuffer()",
                inputSourceCode.contains("FileUtil.getIoBuffer()"));
        assertTrue("InputSource must not wrap FileOutputStream in an unclosed BufferedOutputStream",
                !inputSourceCode.contains("new BufferedOutputStream("));

        String zipInputCode = String.join("\n", readCodeLines(root.resolve(
                "apkkit/src/main/java/com/reandroid/archive/io/ZipFileInput.java")));
        assertTrue("ZipFileInput.getFileChannel must route ZipReadWorker threads to per-thread channels",
                zipInputCode.contains("instanceof ZipReadWorker"));
        assertTrue("ZipFileInput.close() must release worker channels via closeWorkers()",
                zipInputCode.contains("closeWorkers();"));

        String xmlDecoderCode = String.join("\n", readCodeLines(root.resolve(
                "apkkit/src/main/java/com/reandroid/apk/ApkModuleXmlDecoder.java")));
        assertTrue("ApkModuleXmlDecoder.decodeResFiles must parallelize via DexTaskContext.runZipWorkerRange",
                xmlDecoderCode.contains("DexTaskContext.runZipWorkerRange("));
    }
}
