package io.github.abdurazaaqmohammed.res;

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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * String-resource governance gate (see tools/strings_sync.py and the string
 * governance plan). Locks in the W1 cleanup so dead keys cannot rot back:
 *
 * 1. No orphan translations: every locale <string> key must exist in the
 *    default values dir (single source of truth).
 * 2. No unreferenced default strings: every default key is referenced from
 *    Java/Kotlin (R.string.x), XML (@string/x) or the explicit allowlist
 *    below (keys reachable only through runtime getIdentifier-style
 *    concatenation, which static scans cannot see).
 * 3. Duplicate-value ratchet: identical visible text under several keys is
 *    consolidation debt; the budget only shrinks as merges land (never grows).
 *
 * Pure JVM: walks the repo source tree from the module/working directory;
 * no Android framework involved.
 */
public class StringGovernanceTest {

    /** Keys a static scan cannot prove used (runtime-concatenated lookups). */
    private static final Set<String> REFERENCE_ALLOWLIST = Set.of();

    private static final Pattern STRING_DEF =
            Pattern.compile("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", Pattern.DOTALL);
    private static final Pattern ARRAY_DEF =
            Pattern.compile("<(?:string-array|plurals) name=\"([^\"]+)\"");
    private static final Pattern JAVA_REF = Pattern.compile(
            "R\\.(?:string|plurals|array)\\.([A-Za-z0-9_]+)");
    private static final Pattern XML_REF = Pattern.compile(
            "@(?:string|array|plurals)/([A-Za-z0-9_]+)");

    /** Ratchet: fail if exact-duplicate value groups exceed the current count. */
    private static final int DUPLICATE_GROUP_BUDGET = 41;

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

    private static Set<String> names(Pattern pattern, String txt) {
        Set<String> out = new HashSet<>();
        Matcher m = pattern.matcher(txt);
        while (m.find()) out.add(m.group(1));
        return out;
    }

    private static Set<String> defaultKeys(Path res) throws IOException {
        Set<String> keys = new HashSet<>();
        try (Stream<Path> s = Files.list(res.resolve("values"))) {
            for (Path x : s.filter(p -> p.toString().endsWith(".xml")).toArray(Path[]::new)) {
                String t = read(x);
                keys.addAll(names(STRING_DEF, t));
                keys.addAll(names(ARRAY_DEF, t)); // arrays/plurals translate under the same key
            }
        }
        return keys;
    }

    private static Set<String> referencedKeys(Path repo) throws IOException {
        Set<String> refs = new HashSet<>();
        List<Path> sources = new ArrayList<>();
        Path app = repo.resolve("app/src");
        if (Files.isDirectory(app)) {
            try (Stream<Path> s = Files.walk(app)) {
                // .java/.kt contribute R.string refs; every .xml (layouts,
                // manifests AND values arrays whose <item>@string/x</item>
                // entries are real references) contributes @string refs.
                // Definition attributes (<string name=..>) are never matched
                // by the @string/ pattern, so locale files add no false refs.
                s.filter(p -> p.toString().endsWith(".java")
                        || p.toString().endsWith(".kt")
                        || p.toString().endsWith(".xml"))
                 .forEach(sources::add);
            }
        }
        for (Path p : sources) {
            // java/kt: R.string refs; xml (layouts, values arrays, manifests): @string refs
            refs.addAll(names(JAVA_REF, read(p)));
            refs.addAll(names(XML_REF, read(p)));
        }
        return refs;
    }

    @Test
    public void noOrphanTranslations() throws IOException {
        Path res = repoRoot().resolve("app/src/main/res");
        Set<String> base = defaultKeys(res);
        assertFalse("default strings must not be empty", base.isEmpty());
        List<String> violations = new ArrayList<>();
        try (Stream<Path> locales = Files.list(res)) {
            for (Path d : locales.toArray(Path[]::new)) {
                String name = d.getFileName().toString();
                if (!name.startsWith("values-")) continue;
                Path f = d.resolve("strings.xml");
                if (!Files.exists(f)) continue;
                Set<String> keys = names(STRING_DEF, read(f));
                for (String k : keys) {
                    if (!base.contains(k)) violations.add(name + ": " + k);
                }
            }
        }
        assertTrue("orphan translation keys exist (default deleted, locale still ships them);\n"
                + String.join("\n", violations), violations.isEmpty());
    }

    @Test
    public void noUnreferencedDefaultStrings() throws IOException {
        Path repo = repoRoot();
        Path res = repo.resolve("app/src/main/res");
        Set<String> refs = referencedKeys(repo);
        assertFalse("reference scan found nothing — scanner broken", refs.isEmpty());
        Set<String> unused = new HashSet<>(defaultKeys(res));
        unused.removeAll(refs);
        unused.removeAll(REFERENCE_ALLOWLIST);
        // Flavor-only keys referenced from app/src/full|lite are covered by the
        // app/src walk above; anything left here is genuinely dead weight.
        assertTrue("unreferenced default strings shipped to every user (delete them or "
                + "add to REFERENCE_ALLOWLIST with a runtime-lookup reason):\n"
                + String.join("\n", new ArrayList<>(unused).stream().sorted().toArray(String[]::new)),
                unused.isEmpty());
    }

    @Test
    public void duplicateValueBudgetDoesNotGrow() throws IOException {
        Path res = repoRoot().resolve("app/src/main/res");
        Map<String, List<String>> byValue = new HashMap<>();
        int keyCount = 0;
        try (Stream<Path> s = Files.list(res.resolve("values"))) {
            for (Path x : s.filter(p -> p.toString().endsWith(".xml")).toArray(Path[]::new)) {
                String base = read(x);
                Set<String> keys = names(STRING_DEF, base);
                keyCount += keys.size();
                for (String k : keys) {
                    Matcher m = Pattern.compile("<string name=\"" + Pattern.quote(k)
                            + "\"[^>]*>(.*?)</string>", Pattern.DOTALL).matcher(base);
                    if (!m.find()) continue;
                    String v = m.group(1).replaceAll("\\s+", " ").trim();
                    if (v.length() > 12 && !v.contains("%")) byValue.computeIfAbsent(v, z -> new ArrayList<>()).add(k);
                }
            }
        }
        List<String> dupGroups = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : byValue.entrySet()) {
            if (e.getValue().size() > 1) dupGroups.add(e.getValue() + " = " + e.getKey());
        }
        assertFalse("duplicate scan found nothing — scanner broken", dupGroups.isEmpty() && keyCount > 100);
        assertTrue("duplicate-value groups grew: " + dupGroups.size() + " > budget "
                + DUPLICATE_GROUP_BUDGET + "\n" + String.join("\n", dupGroups),
                dupGroups.size() <= DUPLICATE_GROUP_BUDGET);
    }

    @Test
    public void allowlistKeysAreReachable() {
        // Guard against allowlist rot: an entry that later becomes statically
        // referenced (or deleted from strings.xml) should be pruned by hand.
        // Reachability itself is asserted by noUnreferencedDefaultStrings; here
        // we only assert the allowlist stays small and documented.
        assertTrue("REFERENCE_ALLOWLIST grew beyond sanity; consolidate it",
                REFERENCE_ALLOWLIST.size() <= 32);
        assertEquals(Set.of(), REFERENCE_ALLOWLIST);
    }
}
