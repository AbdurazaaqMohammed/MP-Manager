package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.api.ShellSession.ShellResult;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure static parsers for shell marker lines and account files. Bodies moved
 * from RootManager without changes.
 */
final class ShellMarkerOps {

    private ShellMarkerOps() {
    }

    static int parseCount(ShellResult r) {
        try {
            if (r != null && r.isSuccess() && r.output() != null) return Integer.parseInt(r.output().trim());
        } catch (Exception ignored) {
        }
        return -1;
    }

    /** Reads an {@code @@NAME <n>} line out of a shell result. */
    static int parseCountMarker(ShellResult r, String marker) {
        if (r == null || r.output() == null) return 0;
        for (String line : r.output().split("\n")) {
            String t = line.trim();
            if (!t.startsWith(marker)) continue;
            try {
                return Math.max(0, Integer.parseInt(t.substring(marker.length()).trim()));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    /**
     * Reads the {@code @@MPM <bytes> <files>} total line and the
     * {@code @@MPI <index> <bytes> <files>} per-path lines emitted by
     * {@link RootManager#measureSet}.
     */
    static FileUtils.MeasureSet parseMeasureSet(ShellResult r, int expected) {
        if (r == null || r.output() == null) return null;
        FileUtils.Measure total = null;
        List<FileUtils.Measure> each = new ArrayList<>();
        for (int i = 0; i < expected; i++) each.add(new FileUtils.Measure(0, 0L));
        boolean sawAny = false;
        for (String line : r.output().split("\n")) {
            String t = line.trim();
            if (t.startsWith("@@MPM ")) {
                String[] parts = t.substring(6).trim().split("\\s+");
                if (parts.length < 2) continue;
                try {
                    total = new FileUtils.Measure(Math.max(1, Integer.parseInt(parts[1])),
                            Math.max(0L, Long.parseLong(parts[0])));
                    sawAny = true;
                } catch (NumberFormatException ignored) {
                }
            } else if (t.startsWith("@@MPI ")) {
                String[] parts = t.substring(6).trim().split("\\s+");
                if (parts.length < 3) continue;
                try {
                    int idx = Integer.parseInt(parts[0]);
                    if (idx >= 0 && idx < each.size()) {
                        each.set(idx, new FileUtils.Measure(Math.max(0, Integer.parseInt(parts[2])),
                                Math.max(0L, Long.parseLong(parts[1]))));
                    }
                    sawAny = true;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (!sawAny) return null;
        if (total == null) {
            int files = 0;
            long bytes = 0L;
            for (FileUtils.Measure m : each) {
                files += m.files;
                bytes += m.bytes;
            }
            total = new FileUtils.Measure(Math.max(1, files), bytes);
        }
        return new FileUtils.MeasureSet(total, each);
    }

    static void parsePasswd(String content, List<String> users) {
        for (String line : content.split("\n")) {
            String[] parts = line.split(":");
            if (parts.length >= 3 && !parts[0].trim().isEmpty()) {
                String name = parts[0].trim();
                String uid = parts[2].trim();
                if (uid.matches("\\d+")) {
                    String entry = name + " (" + uid + ")";
                    boolean exists = false;
                    for (String u : users) {
                        if (u.equals(entry)) { exists = true; break; }
                    }
                    if (!exists) users.add(entry);
                }
            }
        }
    }

    static void parseGroup(String content, List<String> groups) {
        for (String line : content.split("\n")) {
            String[] parts = line.split(":");
            if (parts.length >= 3 && !parts[0].trim().isEmpty()) {
                String name = parts[0].trim();
                String gid = parts[2].trim();
                if (gid.matches("\\d+")) {
                    String entry = name + " (" + gid + ")";
                    boolean exists = false;
                    for (String g : groups) {
                        if (g.equals(entry)) { exists = true; break; }
                    }
                    if (!exists) groups.add(entry);
                }
            }
        }
    }
}
