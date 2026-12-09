package io.github.abdurazaaqmohammed.feature.system;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java parser and filter for Linux/Android {@code /proc} process memory metrics
 * (PSS, VmRSS, Java Heap, UID/system classification) and system RAM summary.
 */
public final class ProcessMetricsReader {

    public enum ProcessFilter {
        ALL,
        USER,
        SYSTEM
    }

    public static final class MemSummary {
        public final long totalKb;
        public final long availableKb;
        public final long usedKb;

        public MemSummary(long totalKb, long availableKb) {
            this.totalKb = Math.max(0L, totalKb);
            this.availableKb = Math.max(0L, Math.min(this.totalKb, availableKb));
            this.usedKb = Math.max(0L, this.totalKb - this.availableKb);
        }
    }

    public static final class RawProcess {
        public final int pid;
        public final int uid;
        public final long rssKb;
        @NonNull
        public final String name;

        public RawProcess(int pid, int uid, long rssKb, @NonNull String name) {
            this.pid = pid;
            this.uid = uid;
            this.rssKb = Math.max(0L, rssKb);
            this.name = name;
        }
    }

    public static final class ProcessEntry {
        public final int pid;
        public final int uid;
        @NonNull
        public final String processName;
        @NonNull
        public final String packageName;
        @NonNull
        public final String displayName;
        public final long pssKb;
        public final long vmRssKb;
        public final long javaHeapKb;
        public final boolean systemProcess;

        public ProcessEntry(int pid,
                            int uid,
                            @NonNull String processName,
                            @NonNull String packageName,
                            @NonNull String displayName,
                            long pssKb,
                            long vmRssKb,
                            long javaHeapKb,
                            boolean systemProcess) {
            this.pid = pid;
            this.uid = uid;
            this.processName = processName;
            this.packageName = packageName;
            this.displayName = displayName;
            this.pssKb = Math.max(0L, pssKb);
            this.vmRssKb = Math.max(0L, vmRssKb);
            this.javaHeapKb = Math.max(0L, javaHeapKb);
            this.systemProcess = systemProcess;
        }
    }

    private ProcessMetricsReader() {
    }

    @NonNull
    public static MemSummary parseMemInfo(@Nullable String memInfoText) {
        if (memInfoText == null || memInfoText.isEmpty()) {
            return new MemSummary(0L, 0L);
        }
        long total = 0L;
        long available = -1L;
        long free = 0L;
        long buffers = 0L;
        long cached = 0L;

        String[] lines = memInfoText.split("\n");
        for (String line : lines) {
            if (line.startsWith("MemTotal:")) {
                total = parseKbValue(line);
            } else if (line.startsWith("MemAvailable:")) {
                available = parseKbValue(line);
            } else if (line.startsWith("MemFree:")) {
                free = parseKbValue(line);
            } else if (line.startsWith("Buffers:")) {
                buffers = parseKbValue(line);
            } else if (line.startsWith("Cached:")) {
                cached = parseKbValue(line);
            }
        }
        if (available < 0L) {
            available = free + buffers + cached;
        }
        return new MemSummary(total, available);
    }

    @NonNull
    public static MemSummary readSystemMemInfo() {
        String content = readFileText(new File("/proc/meminfo"), 8192);
        return parseMemInfo(content);
    }

    public static long parseVmRssKb(@Nullable String procStatusText) {
        return parseFieldKb(procStatusText, "VmRSS:");
    }

    public static int parseUid(@Nullable String procStatusText) {
        if (procStatusText == null || procStatusText.isEmpty()) {
            return -1;
        }
        String[] lines = procStatusText.split("\n");
        for (String line : lines) {
            if (line.startsWith("Uid:")) {
                String rest = line.substring(4).trim();
                String[] parts = rest.split("\\s+");
                if (parts.length > 0) {
                    try {
                        return Integer.parseInt(parts[0]);
                    } catch (NumberFormatException ignored) {
                        return -1;
                    }
                }
            }
        }
        return -1;
    }

    public static long parseSmapsPssKb(@Nullable String smapsRollupText) {
        return parseFieldKb(smapsRollupText, "Pss:");
    }

    public static boolean isSystemUid(int uid) {
        return uid >= 0 && uid % 100000 < 10000;
    }

    public static long readProcVmRssKb(int pid) {
        return parseVmRssKb(readFileText(new File("/proc/" + pid + "/status"), 8192));
    }

    public static long readProcPssKb(int pid) {
        return parseSmapsPssKb(readFileText(new File("/proc/" + pid + "/smaps_rollup"), 4096));
    }

    @NonNull
    public static List<RawProcess> parsePsOutput(@Nullable String psOutput) {
        if (psOutput == null || psOutput.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<RawProcess> out = new ArrayList<>();
        String[] lines = psOutput.split("\n");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;
            String[] parts = line.split("\\s+", 4);
            if (parts.length < 4) continue;
            int pid;
            try {
                pid = Integer.parseInt(parts[0]);
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (pid <= 0) continue;
            int uid = parseAndroidUid(parts[1]);
            long rssKb = 0L;
            try {
                rssKb = Math.max(0L, Long.parseLong(parts[2]));
            } catch (NumberFormatException ignored) {
            }
            String name = parts[3].trim();
            if (name.isEmpty() || name.startsWith("[")) continue;
            out.add(new RawProcess(pid, uid, rssKb, name));
        }
        return out;
    }

    private static int parseAndroidUid(@NonNull String token) {
        try {
            return Integer.parseInt(token);
        } catch (NumberFormatException ignored) {
        }
        if ("root".equals(token)) return 0;
        if ("system".equals(token)) return 1000;
        if ("radio".equals(token)) return 1001;
        if ("shell".equals(token)) return 2000;
        if (token.startsWith("u")) {
            int under = token.indexOf('_');
            if (under > 1 && under + 2 < token.length() && token.charAt(under + 1) == 'a') {
                try {
                    int userId = Integer.parseInt(token.substring(1, under));
                    int appOffset = Integer.parseInt(token.substring(under + 2));
                    return userId * 100000 + 10000 + appOffset;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return -1;
    }

    @NonNull
    public static List<ProcessEntry> filterAndSort(@NonNull List<ProcessEntry> entries,
                                                   @NonNull ProcessFilter filter,
                                                   @Nullable String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<ProcessEntry> out = new ArrayList<>();
        for (ProcessEntry e : entries) {
            if (filter == ProcessFilter.USER && e.systemProcess) continue;
            if (filter == ProcessFilter.SYSTEM && !e.systemProcess) continue;
            if (!q.isEmpty()) {
                boolean matches = e.displayName.toLowerCase(Locale.ROOT).contains(q)
                        || e.processName.toLowerCase(Locale.ROOT).contains(q)
                        || e.packageName.toLowerCase(Locale.ROOT).contains(q)
                        || String.valueOf(e.pid).contains(q);
                if (!matches) continue;
            }
            out.add(e);
        }
        out.sort(Comparator.comparingLong((ProcessEntry e) -> Math.max(e.pssKb, e.vmRssKb)).reversed()
                .thenComparing(e -> e.displayName, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    @NonNull
    public static String formatKb(long kb) {
        if (kb <= 0L) return "0 KB";
        if (kb < 1024L) return kb + " KB";
        double mb = kb / 1024.0;
        if (mb < 1024.0) {
            return String.format(Locale.US, "%.1f MB", mb);
        }
        double gb = mb / 1024.0;
        return String.format(Locale.US, "%.2f GB", gb);
    }

    private static long parseFieldKb(@Nullable String text, @NonNull String prefix) {
        if (text == null || text.isEmpty()) return 0L;
        String[] lines = text.split("\n");
        for (String line : lines) {
            if (line.startsWith(prefix)) {
                return parseKbValue(line);
            }
        }
        return 0L;
    }

    private static long parseKbValue(@NonNull String line) {
        int colon = line.indexOf(':');
        String rest = colon >= 0 ? line.substring(colon + 1).trim() : line.trim();
        String[] parts = rest.split("\\s+");
        if (parts.length == 0) return 0L;
        try {
            return Long.parseLong(parts[0]);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    @NonNull
    private static String readFileText(@NonNull File file, int maxBytes) {
        StringBuilder sb = new StringBuilder();
        try {
            if (!file.isFile() || !file.canRead()) return "";
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                char[] buf = new char[1024];
                int total = 0;
                int n;
                while (total < maxBytes && (n = reader.read(buf)) != -1) {
                    sb.append(buf, 0, n);
                    total += n;
                }
            }
        } catch (IOException | SecurityException ignored) {
        }
        return sb.toString();
    }
}
