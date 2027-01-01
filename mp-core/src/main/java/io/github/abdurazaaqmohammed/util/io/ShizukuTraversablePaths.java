package io.github.abdurazaaqmohammed.util.io;

import io.github.abdurazaaqmohammed.util.text.ShellQuote;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Discovers known shell-listable subpaths inside traverse-only ({@code --x})
 * system directories such as {@code /data}, {@code /data/local}, and
 * {@code /data/misc} when using Shizuku ({@code uid=2000}).
 */
public final class ShizukuTraversablePaths {

    public static final String ENTRY_MARKER = "__MP_TRAVERSABLE__:";

    private static final List<String> KNOWN_ACCESSIBLE_PATHS = Collections.unmodifiableList(Arrays.asList(
            "/data/anr",
            "/data/bootchart",
            "/data/tombstones",
            "/data/local/tmp",
            "/data/local/traces",
            "/data/local/tests",
            "/data/misc/perfetto-traces",
            "/data/misc/profman",
            "/data/misc/trace",
            "/data/misc/wmtrace",
            "/data/misc/a11ytrace",
            "/data/misc/snapshot",
            "/data/misc/bootstat",
            "/data/misc/prereboot",
            "/data/vendor/tombstones",
            "/data/media/0",
            "/mnt/user/0/emulated/0",
            "/mnt/pass_through/0/emulated/0"
    ));

    private ShizukuTraversablePaths() {
    }

    /** Metadata record emitted by the batched traversable-child probe script. */
    public static final class ProbedChild {
        public final String name;
        public final String lsLine;

        public ProbedChild(String name, String lsLine) {
            this.name = name;
            this.lsLine = lsLine;
        }
    }

    /**
     * Returns {@code true} when {@code path} is a registered shell-accessible leaf
     * subpath, sits underneath one, or is an intermediate restricted ancestor below
     * {@code /} leading to one (e.g. {@code /data}, {@code /data/local}, {@code /data/misc}).
     */
    public static boolean isTraversableOrDescendant(String path) {
        String norm = PathGuards.normalizePath(path);
        if (norm.isEmpty() || "/".equals(norm)) return false;
        for (String known : KNOWN_ACCESSIBLE_PATHS) {
            if (norm.equals(known)
                    || norm.startsWith(known + "/")
                    || known.startsWith(norm + "/")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Maps each direct child name of {@code parentPath} that leads to a known
     * shell-accessible directory to the ordered list of probe paths to test.
     */
    public static Map<String, List<String>> candidateTargetsByDirectChild(String parentPath) {
        String norm = PathGuards.normalizePath(parentPath);
        if (norm.isEmpty()) return Collections.emptyMap();

        String prefix = "/".equals(norm) ? "/" : norm + "/";
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        for (String known : KNOWN_ACCESSIBLE_PATHS) {
            if (!known.startsWith(prefix)) continue;
            String remainder = known.substring(prefix.length());
            if (remainder.isEmpty()) continue;

            int slash = remainder.indexOf('/');
            String childName = slash >= 0 ? remainder.substring(0, slash) : remainder;
            String childPath = prefix + childName;

            List<String> probes = grouped.computeIfAbsent(childName, k -> {
                List<String> list = new ArrayList<>();
                list.add(childPath);
                return list;
            });
            if (!childPath.equals(known) && !probes.contains(known)) {
                probes.add(known);
            }
        }
        return grouped;
    }

    /**
     * Builds a single shell command that checks every direct candidate under
     * {@code parentPath} and outputs only those that can be listed directly or
     * lead to a listable descendant. Returns {@code null} if {@code parentPath}
     * has no known traversable children.
     */
    public static String buildProbeCommand(String parentPath) {
        String norm = PathGuards.normalizePath(parentPath);
        Map<String, List<String>> candidates = candidateTargetsByDirectChild(norm);
        if (candidates.isEmpty()) return null;

        String prefix = "/".equals(norm) ? "/" : norm + "/";
        StringBuilder sb = new StringBuilder();
        sb.append("test -d ").append(ShellQuote.quoteForSh(norm)).append(" || exit 4;");

        for (Map.Entry<String, List<String>> entry : candidates.entrySet()) {
            String childName = entry.getKey();
            String childPath = prefix + childName;
            String childArg = ShellQuote.quoteForSh(childPath);
            List<String> probes = entry.getValue();

            sb.append(" if [ -d ").append(childArg).append(" ] && (");
            for (int i = 0; i < probes.size(); i++) {
                if (i > 0) sb.append(" || ");
                sb.append("LC_ALL=C ls -A -- ")
                        .append(ShellQuote.quoteForSh(probes.get(i)))
                        .append(" >/dev/null 2>&1");
            }
            sb.append("); then printf '").append(ENTRY_MARKER).append("%s\\n' ")
                    .append(ShellQuote.quoteForSh(childName))
                    .append("; LC_ALL=C ls -ldL -- ").append(childArg)
                    .append(" 2>/dev/null || LC_ALL=C ls -ld -- ").append(childArg)
                    .append(" 2>/dev/null; fi;");
        }
        sb.append(" true");
        return sb.toString();
    }

    /** Parses the stdout emitted by {@link #buildProbeCommand(String)}. */
    public static List<ProbedChild> parseProbeRecords(String stdout) {
        if (stdout == null || stdout.isEmpty()) return Collections.emptyList();
        String[] lines = stdout.split("\\r?\\n");
        List<ProbedChild> result = new ArrayList<>();
        String pendingName = null;
        for (String line : lines) {
            if (line == null) continue;
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.startsWith(ENTRY_MARKER)) {
                if (pendingName != null) {
                    result.add(new ProbedChild(pendingName, null));
                }
                String name = trimmed.substring(ENTRY_MARKER.length()).trim();
                pendingName = name.isEmpty() ? null : name;
            } else if (pendingName != null) {
                result.add(new ProbedChild(pendingName, trimmed));
                pendingName = null;
            }
        }
        if (pendingName != null) {
            result.add(new ProbedChild(pendingName, null));
        }
        return result;
    }
}
