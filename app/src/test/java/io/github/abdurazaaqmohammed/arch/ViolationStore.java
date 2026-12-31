package io.github.abdurazaaqmohammed.arch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * File-backed store for the exact-pair violation allow-lists.
 *
 * <p>Each rule keeps one text file under
 * {@code app/src/test/resources/arch/<RULE>.txt}. One entry per line in the
 * exact-pair form {@code path -> fully.qualified.Target}. Blank lines and
 * {@code #} comments are ignored.</p>
 *
 * <p>The store shrinks automatically. When {@link ArchRulesTest} finds an
 * entry that matches no live violation, it calls {@link #shrink}, which
 * rewrites the store file without the stale entries and returns them. The
 * test then fails once with the pruned list. Commit the rewritten file and
 * rerun the test; the rerun passes. Growth stays impossible: a live
 * violation with no store entry fails the rule test.</p>
 *
 * <p>Refuse the prune when the live scan returns nothing. An empty live set
 * with a non-empty store signals a broken scan, not a clean tree.</p>
 */
final class ViolationStore {

    private ViolationStore() {
    }

    /** Reads the entries of one rule store. */
    static List<String> load(String rule) throws IOException {
        List<String> entries = new ArrayList<>();
        for (String line : Files.readAllLines(storeFile(rule), StandardCharsets.UTF_8)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            entries.add(trimmed);
        }
        return entries;
    }

    /**
     * Rewrites the store keeping only the entries that match a live
     * violation. Returns the pruned entries in store order. Keeps the order
     * of the surviving entries unchanged.
     */
    static List<String> shrink(String rule, Set<String> live) throws IOException {
        List<String> current = load(rule);
        List<String> kept = new ArrayList<>();
        for (String entry : current) {
            if (live.contains(entry)) {
                kept.add(entry);
            }
        }
        if (kept.size() == current.size()) {
            throw new IllegalStateException(
                    "shrink called for " + rule + " but no entry is stale");
        }
        StringBuilder out = new StringBuilder();
        out.append("# Exact-pair allow-list for ").append(rule).append(".\n");
        out.append("# The test prunes stale entries and fails once; commit the"
                + " file and rerun.\n");
        out.append("# Never grow. One entry per line: path ->"
                + " fully.qualified.Target\n");
        for (String entry : kept) {
            out.append(entry).append('\n');
        }
        Path file = storeFile(rule);
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, out.toString().getBytes(StandardCharsets.UTF_8));
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        List<String> pruned = new ArrayList<>(current);
        pruned.removeAll(kept);
        return pruned;
    }

    private static Path storeFile(String rule) throws IOException {
        Path src = ArchRulesTest.srcRoot();
        Path dir = src.resolve("../../test/resources/arch").normalize();
        Files.createDirectories(dir);
        return dir.resolve(rule + ".txt");
    }
}
