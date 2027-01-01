package io.github.abdurazaaqmohammed.domain.compare.rules;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.core.LineFilterMode;
import io.github.abdurazaaqmohammed.domain.compare.core.LineIgnoreMode;
import io.github.abdurazaaqmohammed.domain.compare.hex.HexRun;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipDiffItem;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipFilterMode;

/** Pure Java implementation of {@link CompareRules}. */
public final class CompareRulesImpl implements CompareRules {

    private static final int BYTES_PER_ROW = 8;
    private static final Set<String> TEXT_EXTENSIONS = Set.of(
            "txt", "json", "smali", "properties", "mf", "sf", "pro", "cfg", "conf",
            "ini", "yml", "yaml", "md", "html", "htm", "css", "js", "ts", "java",
            "kt", "c", "cpp", "h", "py", "sh", "gradle", "csv", "tsv", "svg", "version"
    );
    private static final Set<String> BINARY_EXTENSIONS = Set.of(
            "so", "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "ogg", "mp3",
            "wav", "m4a", "mp4", "ttf", "otf", "woff", "woff2", "bin", "dat", "db",
            "sqlite", "class", "o", "a", "pb", "flat", "prof", "profm", "rsa", "dsa",
            "ec", "der", "p12", "bks", "keystore", "jks", "kotlin_builtins"
    );

    public CompareRulesImpl() {
    }

    @Override
    public String displayName(String type) {
        if (type == null) return "";
        if (type.length() > 2 && type.charAt(0) == 'L' && type.endsWith(";")) {
            return type.substring(1, type.length() - 1);
        }
        return type;
    }

    @Override
    public String entryPathForClass(String type) {
        if (type == null) return "";
        return type.startsWith("L") && type.endsWith(";")
                ? type.substring(1, type.length() - 1)
                : type;
    }

    @Override
    public String sanitizeFileName(String name) {
        return name == null ? "" : name.replaceAll("[\\\\/:*?\"<>|]+", "_");
    }

    @Override
    public String suggestedTextDiffName(String name1, String name2) {
        String a = sanitizeFileName(name1 == null || name1.isEmpty() ? "old" : name1);
        String b = sanitizeFileName(name2 == null || name2.isEmpty() ? "new" : name2);
        String name = a + "_vs_" + b + ".diff";
        return name.length() > 96 ? "compare_text.diff" : name;
    }

    @Override
    public String suggestedMtcrName(boolean arscMode) {
        String timestamp = new SimpleDateFormat("yyyyMMddHHmmss", Locale.US).format(new Date());
        String prefix = arscMode ? "Compare arsc_" : "Compare dex_";
        return prefix + timestamp + ".mtcr";
    }

    @Override
    public String exportPreferenceKey(boolean arscMode) {
        return arscMode ? "compare_arsc_export" : "compare_dex_export";
    }

    @Override
    public File exportCacheDir(File appCacheDir, boolean arscMode) {
        return new File(appCacheDir, exportPreferenceKey(arscMode));
    }

    @Override
    public String pendingExportFileName() {
        String timestamp = new SimpleDateFormat("yyyyMMddHHmmss", Locale.US).format(new Date());
        return "pending_" + timestamp + "_" + System.nanoTime() + ".mtcr";
    }

    /** Enum lookup by name with a fallback for null and unknown names. */
    private static <E extends Enum<E>> E parseMode(String name, Class<E> type, E fallback) {
        if (name == null) return fallback;
        try {
            return Enum.valueOf(type, name);
        } catch (Exception ignored) {
            return fallback;
        }
    }

    @Override
    public LineIgnoreMode parseLineIgnoreMode(String name, LineIgnoreMode fallback) {
        return parseMode(name, LineIgnoreMode.class, fallback);
    }

    @Override
    public LineFilterMode parseLineFilterMode(String name, LineFilterMode fallback) {
        return parseMode(name, LineFilterMode.class, fallback);
    }

    @Override
    public long parseHexOffset(String raw) {
        if (raw == null) return -1;
        String text = raw.trim();
        if (text.isEmpty()) return -1;
        if (text.startsWith("0x") || text.startsWith("0X")) text = text.substring(2);
        text = text.replace(" ", "");
        if (text.isEmpty()) return -1;
        try {
            return Long.parseUnsignedLong(text, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public int hexOffsetWidth(long leftSize, long rightSize) {
        long largestOffset = Math.max(1, Math.max(leftSize, rightSize) - 1);
        return Math.min(8, Math.max(4, Long.toHexString(largestOffset).length()));
    }

    @Override
    public long hexRowCount(HexRun run) {
        if (run == null) return 0;
        return Math.max((run.aLength + BYTES_PER_ROW - 1) / BYTES_PER_ROW,
                (run.bLength + BYTES_PER_ROW - 1) / BYTES_PER_ROW);
    }

    @Override
    public int[] buildHexFilteredRows(List<HexRun> runs, int maxRows) {
        if (runs == null) return new int[0];
        long count = 0;
        for (HexRun run : runs) {
            if (run != null && run.type != HexRun.TYPE_EQUAL) count += hexRowCount(run);
        }
        if (count > maxRows) return null;
        int[] rows = new int[(int) count];
        int cursor = 0;
        long rowBase = 0;
        for (HexRun run : runs) {
            if (run == null) continue;
            long runRows = hexRowCount(run);
            if (run.type != HexRun.TYPE_EQUAL) {
                for (long r = 0; r < runRows; r++) rows[cursor++] = (int) (rowBase + r);
            }
            rowBase += runRows;
        }
        return rows;
    }

    @Override
    public long hexRowForOffset(List<HexRun> runs, boolean leftSide, long offset) {
        if (runs == null) return -1;
        long rowBase = 0;
        for (HexRun run : runs) {
            if (run == null) continue;
            long start = leftSide ? run.aStart : run.bStart;
            long length = leftSide ? run.aLength : run.bLength;
            if (length > 0 && offset >= start && offset < start + length) {
                return rowBase + (offset - start) / BYTES_PER_ROW;
            }
            rowBase += hexRowCount(run);
        }
        return -1;
    }

    @Override
    public long nextHexDiffRow(List<HexRun> runs, long topRow) {
        if (runs == null || runs.isEmpty()) return -1;
        int runIndex = topRow < 0 ? -1 : findHexRun(runs, topRow);
        int target = -1;
        int start = runIndex < 0 ? 0 : runIndex;
        if (runIndex >= 0 && runs.get(runIndex).type != HexRun.TYPE_EQUAL) start = runIndex + 1;
        for (int i = start; i < runs.size(); i++) {
            if (runs.get(i).type != HexRun.TYPE_EQUAL) {
                target = i;
                break;
            }
        }
        if (target < 0) {
            for (int i = 0; i <= runIndex && i < runs.size(); i++) {
                if (runs.get(i).type != HexRun.TYPE_EQUAL) {
                    target = i;
                    break;
                }
            }
        }
        return target >= 0 ? firstRowOf(runs, target) : -1;
    }

    @Override
    public long prevHexDiffRow(List<HexRun> runs, long topRow) {
        if (runs == null || runs.isEmpty()) return -1;
        int runIndex = topRow < 0 ? -1 : findHexRun(runs, topRow);
        int target = -1;
        int start = runIndex < 0 ? runs.size() - 1 : runIndex - 1;
        for (int i = start; i >= 0; i--) {
            if (runs.get(i).type != HexRun.TYPE_EQUAL) {
                target = i;
                break;
            }
        }
        if (target < 0) {
            for (int i = runs.size() - 1; i >= 0; i--) {
                if (runs.get(i).type != HexRun.TYPE_EQUAL) {
                    target = i;
                    break;
                }
            }
        }
        return target >= 0 ? firstRowOf(runs, target) : -1;
    }

    private static long firstRowOf(List<HexRun> runs, int index) {
        long row = 0;
        for (int i = 0; i < index; i++) row += hexRows(runs.get(i));
        return row;
    }

    private static long hexRows(HexRun run) {
        if (run == null) return 0;
        return Math.max((run.aLength + BYTES_PER_ROW - 1) / BYTES_PER_ROW,
                (run.bLength + BYTES_PER_ROW - 1) / BYTES_PER_ROW);
    }

    private static int findHexRun(List<HexRun> runs, long row) {
        int low = 0;
        int high = runs.size() - 1;
        long totalRows = 0;
        for (HexRun run : runs) totalRows += hexRows(run);
        while (low <= high) {
            int mid = (low + high) >>> 1;
            long start = 0;
            for (int i = 0; i < mid; i++) start += hexRows(runs.get(i));
            long end = mid + 1 < runs.size() ? start + hexRows(runs.get(mid)) : totalRows;
            if (row < start) high = mid - 1;
            else if (row >= end) low = mid + 1;
            else return mid;
        }
        return -1;
    }

    @Override
    public List<ZipDiffItem> filterZipItems(List<ZipDiffItem> all, ZipFilterMode mode, String query) {
        List<ZipDiffItem> out = new ArrayList<>();
        if (all == null) return out;
        ZipFilterMode active = mode == null ? ZipFilterMode.ALL : mode;
        String q = (query == null ? "" : query).toLowerCase(Locale.ROOT);
        for (ZipDiffItem item : all) {
            if (item == null) continue;
            if (active == ZipFilterMode.MODIFIED && item.status != ZipDiffItem.Status.MODIFIED) continue;
            if (active == ZipFilterMode.ADDED && item.status != ZipDiffItem.Status.ADDED) continue;
            if (active == ZipFilterMode.REMOVED && item.status != ZipDiffItem.Status.REMOVED) continue;
            if (!q.isEmpty() && !item.fileName.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(item);
        }
        return out;
    }

    @Override
    public ZipEntryTarget routeForZipEntry(String fileName) {
        String ext = extensionOf(fileName).toLowerCase(Locale.ROOT);
        if ("zip".equals(ext) || "apk".equals(ext) || "jar".equals(ext)) {
            return ZipEntryTarget.NESTED_ARCHIVE;
        }
        if ("arsc".equals(ext)) return ZipEntryTarget.ARSC;
        if ("dex".equals(ext)) return ZipEntryTarget.DEX;
        if ("xml".equals(ext)) return ZipEntryTarget.AXML;
        if (TEXT_EXTENSIONS.contains(ext)) return ZipEntryTarget.TEXT;
        if (BINARY_EXTENSIONS.contains(ext)) return ZipEntryTarget.BINARY_HEX;
        return ZipEntryTarget.SNIFF;
    }

    private static String extensionOf(String name) {
        if (name == null) return "";
        int lastSlash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        int lastDot = name.lastIndexOf('.');
        if (lastDot < 0 || lastSlash > lastDot || lastDot + 1 >= name.length()) return "";
        return name.substring(lastDot + 1);
    }

    @Override
    public boolean looksBinaryBytes(byte[] buffer, int length) {
        if (buffer == null || length <= 0) return false;
        int n = Math.min(length, buffer.length);
        if (n <= 0) return false;
        int controlCount = 0;
        for (int i = 0; i < n; i++) {
            int b = buffer[i] & 0xFF;
            if (b == 0) return true;
            if (b < 0x20 && b != '\t' && b != '\n' && b != '\r' && b != '\f') {
                controlCount++;
            }
        }
        return (controlCount * 100) / n > 30;
    }

    @Override
    public String buildDiffPlainText(List<LineDiff> lines) {
        StringBuilder sb = new StringBuilder();
        if (lines == null) return sb.toString();
        for (LineDiff line : lines) {
            if (line == null || line.tag == null) continue;
            switch (line.tag) {
                case DELETE -> sb.append("- ").append(line.oldLine).append('\n');
                case INSERT -> sb.append("+ ").append(line.newLine).append('\n');
                case CHANGE -> {
                    sb.append("- ").append(line.oldLine).append('\n');
                    sb.append("+ ").append(line.newLine).append('\n');
                }
                default -> sb.append("  ").append(line.oldLine).append('\n');
            }
        }
        return sb.toString();
    }

    @Override
    public String joinNames(List<String> names) {
        if (names == null || names.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String name : names) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(name);
        }
        return sb.toString();
    }

    @Override
    public String joinFileNames(List<File> files) {
        StringBuilder sb = new StringBuilder();
        if (files == null) return sb.toString();
        for (File file : files) {
            if (file == null) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(file.getName());
        }
        return sb.toString();
    }

    @Override
    public String shortText(String text) {
        if (text == null) return "";
        String clean = text.replace('\n', ' ').trim();
        return clean.length() <= 240 ? clean : clean.substring(0, 239) + "\u2026";
    }
}
