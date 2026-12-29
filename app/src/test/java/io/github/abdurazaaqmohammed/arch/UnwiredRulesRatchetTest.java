package io.github.abdurazaaqmohammed.arch;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.Test;

/**
 * Ratchet against domain rules that only tests call.
 * A concrete singleton *Rules class must be referenced in production source.
 * Frozen entries may only leave the set after wiring or deletion.
 */
public class UnwiredRulesRatchetTest {

    private static final int MAX_UNWIRED_RULES = 0;

    private static final Set<String> FROZEN_UNWIRED_RULES = new LinkedHashSet<>(List.of(
    ));

    private static final Pattern SINGLETON_HANDLE =
            Pattern.compile("\\b(?:defaultInstance|DEFAULT_INSTANCE)\\b");
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[A-Za-z0-9_]+");

    private static volatile Set<String> cachedLiveUnwired;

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
        Set<String> cached = cachedLiveUnwired;
        if (cached != null) return cached;
        Path src = sourceRoot();
        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(src)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(files::add);
        }
        List<String> contents = new ArrayList<>();
        for (Path p : files) contents.add(Files.readString(p));
        // Index identifier tokens once; token membership equals regex word-boundary matching.
        Map<String, BitSet> wordFiles = new HashMap<>();
        Matcher matcher = TOKEN_PATTERN.matcher("");
        for (int j = 0; j < files.size(); j++) {
            matcher.reset(contents.get(j));
            while (matcher.find()) {
                wordFiles.computeIfAbsent(matcher.group(), k -> new BitSet()).set(j);
            }
        }
        Set<String> unwired = new LinkedHashSet<>();
        for (int i = 0; i < files.size(); i++) {
            String rel = src.relativize(files.get(i)).toString().replace('\\', '/');
            if (!rel.startsWith("io/github/abdurazaaqmohammed/domain/") || !rel.endsWith("Rules.java")) continue;
            String text = contents.get(i);
            String simple = rel.substring(rel.lastIndexOf('/') + 1, rel.length() - 5);
            Pattern classDecl = Pattern.compile("(?m)^\\s*(?:public\\s+|final\\s+|abstract\\s+)*class\\s+"
                    + Pattern.quote(simple) + "\\b");
            if (!classDecl.matcher(text).find() || !SINGLETON_HANDLE.matcher(text).find()) continue;
            BitSet hits = wordFiles.get(simple);
            boolean found = false;
            if (hits != null) {
                int first = hits.nextSetBit(0);
                found = first >= 0 && !(first == i && hits.nextSetBit(first + 1) < 0);
            }
            if (!found) {
                String pkg = text.substring(text.indexOf("package ") + 8, text.indexOf(';')).trim();
                unwired.add(pkg + "." + simple);
            }
        }
        cachedLiveUnwired = unwired;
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
