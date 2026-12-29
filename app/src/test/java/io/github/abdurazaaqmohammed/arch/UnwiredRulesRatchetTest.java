package io.github.abdurazaaqmohammed.arch;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.Test;

/**
 * Ratchet against domain rules that only tests call.
 * A concrete singleton *Rules class must be referenced in production source.
 * Frozen entries may only leave the set after wiring or deletion.
 */
public class UnwiredRulesRatchetTest {

    private static final int MAX_UNWIRED_RULES = 30;

    private static final Set<String> FROZEN_UNWIRED_RULES = new LinkedHashSet<>(List.of(
            "io.github.abdurazaaqmohammed.domain.apk.ExtractSizeRules",
            "io.github.abdurazaaqmohammed.domain.compare.DiffStatsRules",
            "io.github.abdurazaaqmohammed.domain.editor.DocumentTransformRules",
            "io.github.abdurazaaqmohammed.domain.editor.EditorPreferenceRules",
            "io.github.abdurazaaqmohammed.domain.editor.EditorSafetyRules",
            "io.github.abdurazaaqmohammed.domain.editor.EditorUiStateRules",
            "io.github.abdurazaaqmohammed.domain.editor.FileMenuRules",
            "io.github.abdurazaaqmohammed.domain.editor.FindReplaceRules",
            "io.github.abdurazaaqmohammed.domain.editor.SyntaxChoiceRules",
            "io.github.abdurazaaqmohammed.domain.editor.dex.BatchExportRules",
            "io.github.abdurazaaqmohammed.domain.editor.dex.OptionsMenuStateRules",
            "io.github.abdurazaaqmohammed.domain.editor.dex.SmaliImportRules",
            "io.github.abdurazaaqmohammed.domain.editor.hex.HexFormatRules",
            "io.github.abdurazaaqmohammed.domain.files.BookmarkLabelRules",
            "io.github.abdurazaaqmohammed.domain.files.BuiltinToolRules",
            "io.github.abdurazaaqmohammed.domain.files.FileClickRules",
            "io.github.abdurazaaqmohammed.domain.files.MenuOrderRules",
            "io.github.abdurazaaqmohammed.domain.files.OperationConfirmRules",
            "io.github.abdurazaaqmohammed.domain.files.SelectionSetRules",
            "io.github.abdurazaaqmohammed.domain.image.ImageMathRules",
            "io.github.abdurazaaqmohammed.domain.main.BackExitRules",
            "io.github.abdurazaaqmohammed.domain.main.ExitConfirmRules",
            "io.github.abdurazaaqmohammed.domain.main.FolderListFilterRules",
            "io.github.abdurazaaqmohammed.domain.main.PropertiesFormatRules",
            "io.github.abdurazaaqmohammed.domain.re.ArscLabelFormatRules",
            "io.github.abdurazaaqmohammed.domain.settings.AccessVisibilityRules",
            "io.github.abdurazaaqmohammed.domain.settings.BackupIntervalRules",
            "io.github.abdurazaaqmohammed.domain.settings.FontFolderSettingsRules",
            "io.github.abdurazaaqmohammed.domain.settings.OtherPageRules",
            "io.github.abdurazaaqmohammed.domain.settings.SettingsOptionsRules"
    ));

    private static final Pattern SINGLETON_HANDLE =
            Pattern.compile("\\b(?:defaultInstance|DEFAULT_INSTANCE)\\b");

    @Test
    public void noNewUnwiredConcreteRules() throws IOException {
        Set<String> liveUnwired = findLiveUnwiredRules();
        assertTrue("FROZEN_UNWIRED_RULES exceeds frozen cap (never add entries): "
                + FROZEN_UNWIRED_RULES.size() + " > " + MAX_UNWIRED_RULES,
                FROZEN_UNWIRED_RULES.size() <= MAX_UNWIRED_RULES);
        List<String> added = new ArrayList<>(liveUnwired);
        added.removeAll(FROZEN_UNWIRED_RULES);
        assertTrue("New unwired *Rules classes are forbidden (wire production or do not add):\n  "
                + String.join("\n  ", added), added.isEmpty());
    }

    @Test
    public void frozenEntriesPruneWhenWiredOrDeleted() throws IOException {
        Set<String> liveUnwired = findLiveUnwiredRules();
        List<String> stale = new ArrayList<>(FROZEN_UNWIRED_RULES);
        stale.removeAll(liveUnwired);
        assertTrue("These frozen entries are now wired or deleted; remove them from the ratchet:\n  "
                + String.join("\n  ", stale), stale.isEmpty());
    }

    @Test
    public void referenceMatcherIgnoresOwnClass() {
        Pattern p = Pattern.compile("SampleOnlyRules");
        assertFalse(matchesAny(p, java.util.Map.entry("io/github/SampleOnlyRules.java",
                "class SampleOnlyRules {}"), "io/github/SampleOnlyRules.java"));
        assertTrue(matchesAny(p, java.util.Map.entry("io/github/Host.java",
                "SampleOnlyRules r = SampleOnlyRules.defaultInstance;"),
                "io/github/SampleOnlyRules.java"));
    }

    private static boolean matchesAny(Pattern p, java.util.Map.Entry<String, String> file, String ownRel) {
        if (file.getKey().equals(ownRel)) return false;
        return p.matcher(file.getValue()).find();
    }

    private static Set<String> findLiveUnwiredRules() throws IOException {
        Path src = sourceRoot();
        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(src)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(files::add);
        }
        List<String> contents = new ArrayList<>();
        for (Path p : files) contents.add(Files.readString(p));
        Set<String> unwired = new LinkedHashSet<>();
        for (int i = 0; i < files.size(); i++) {
            String rel = src.relativize(files.get(i)).toString().replace('\\', '/');
            if (!rel.startsWith("io/github/abdurazaaqmohammed/domain/") || !rel.endsWith("Rules.java")) continue;
            String text = contents.get(i);
            String simple = rel.substring(rel.lastIndexOf('/') + 1, rel.length() - 5);
            Pattern classDecl = Pattern.compile("(?m)^\\s*(?:public\\s+|final\\s+|abstract\\s+)*class\\s+"
                    + Pattern.quote(simple) + "\\b");
            if (!classDecl.matcher(text).find() || !SINGLETON_HANDLE.matcher(text).find()) continue;
            Pattern ref = Pattern.compile("\\b" + Pattern.quote(simple) + "\\b");
            boolean found = false;
            for (int j = 0; j < files.size() && !found; j++) {
                if (j == i) continue;
                if (ref.matcher(contents.get(j)).find()) found = true;
            }
            if (!found) {
                String pkg = text.substring(text.indexOf("package ") + 8, text.indexOf(';')).trim();
                unwired.add(pkg + "." + simple);
            }
        }
        return unwired;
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
