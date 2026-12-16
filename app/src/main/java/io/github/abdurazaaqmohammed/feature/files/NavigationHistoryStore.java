package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import androidx.preference.PreferenceManager;

import java.io.File;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.util.io.SafFs;

/**
 * Persists dual-pane navigation and opened-file history across app restarts.
 * The stored format uses percent-encoded text lines.
 * Unit tests do not mock the Android JSON classes.
 * This format avoids those classes in the encode and decode paths.
 */
public final class NavigationHistoryStore {

    static final String PREF_KEY = "pane_navigation_history_v1";
    static final String PREF_KEY_MAX_ITEMS = "navigation_history_max_items";
    static final String PREF_KEY_RETENTION_DAYS = "navigation_history_retention_days";
    static final int MAX_ENTRIES_PER_PANE = 100;
    static final int DEFAULT_MAX_ITEMS = 100;
    static final int MIN_MAX_ITEMS = 10;
    static final int MAX_MAX_ITEMS = 500;
    static final int DEFAULT_RETENTION_DAYS = 0;
    static final int MAX_RETENTION_DAYS = 3650;
    private static final long MILLIS_PER_DAY = 86_400_000L;
    private static final String HEADER = "MPNAV1";

    private NavigationHistoryStore() {}

    public static final class Snapshot {
        public final List<NavigationHistoryEntry> pane1;
        public final int pane1Index;
        public final List<NavigationHistoryEntry> pane2;
        public final int pane2Index;

        public Snapshot(List<NavigationHistoryEntry> pane1, int pane1Index,
                        List<NavigationHistoryEntry> pane2, int pane2Index) {
            this.pane1 = pane1;
            this.pane1Index = pane1Index;
            this.pane2 = pane2;
            this.pane2Index = pane2Index;
        }
    }

    /** Returns the configured per-pane item limit. */
    public static int getMaxItems(Context context) {
        try {
            if (context == null) return DEFAULT_MAX_ITEMS;
            int value = PreferenceManager.getDefaultSharedPreferences(context)
                    .getInt(PREF_KEY_MAX_ITEMS, DEFAULT_MAX_ITEMS);
            return clampMaxItems(value);
        } catch (Exception e) {
            return DEFAULT_MAX_ITEMS;
        }
    }

    /** Returns the configured retention in days. Zero means never expire. */
    public static int getRetentionDays(Context context) {
        try {
            if (context == null) return DEFAULT_RETENTION_DAYS;
            int value = PreferenceManager.getDefaultSharedPreferences(context)
                    .getInt(PREF_KEY_RETENTION_DAYS, DEFAULT_RETENTION_DAYS);
            return clampRetentionDays(value);
        } catch (Exception e) {
            return DEFAULT_RETENTION_DAYS;
        }
    }

    static int clampMaxItems(int value) {
        if (value <= 0) return DEFAULT_MAX_ITEMS;
        return Math.max(MIN_MAX_ITEMS, Math.min(value, MAX_MAX_ITEMS));
    }

    static int clampRetentionDays(int value) {
        if (value < 0) return DEFAULT_RETENTION_DAYS;
        return Math.min(value, MAX_RETENTION_DAYS);
    }

    /** Holds the trimmed entries and the remapped cursor index. */
    public static final class PruneResult {
        public final List<NavigationHistoryEntry> entries;
        public final int index;

        public PruneResult(List<NavigationHistoryEntry> entries, int index) {
            this.entries = entries;
            this.index = index;
        }
    }

    /**
     * Drops expired entries and then drops the oldest entries beyond the limit.
     * The function keeps a legacy zero-time entry for the retention check.
     * The function counts a legacy entry toward the item limit.
     * The function maps the cursor to the nearest surviving entry.
     */
    public static PruneResult prune(List<NavigationHistoryEntry> entries, int cursor,
                                     int maxItems, int retentionDays, long nowMillis) {
        List<NavigationHistoryEntry> kept = new ArrayList<>();
        List<Integer> keptOriginalIndices = new ArrayList<>();
        if (entries != null) {
            long retentionMillis = retentionDays > 0 ? retentionDays * MILLIS_PER_DAY : 0L;
            for (int i = 0; i < entries.size(); i++) {
                NavigationHistoryEntry entry = entries.get(i);
                if (entry == null) continue;
                long visitedAt = entry.visitedAtMillis();
                boolean expired = retentionDays > 0 && visitedAt != 0L
                        && nowMillis - visitedAt > retentionMillis;
                if (expired) continue;
                kept.add(entry);
                keptOriginalIndices.add(i);
            }
        }
        int limit = maxItems > 0 ? maxItems : DEFAULT_MAX_ITEMS;
        if (kept.size() > limit) {
            int start = kept.size() - limit;
            kept = new ArrayList<>(kept.subList(start, kept.size()));
            keptOriginalIndices = new ArrayList<>(keptOriginalIndices.subList(start, keptOriginalIndices.size()));
        }
        if (kept.isEmpty()) return new PruneResult(kept, -1);
        int mapped = 0;
        for (int i = 0; i < keptOriginalIndices.size(); i++) {
            if (keptOriginalIndices.get(i) <= cursor) mapped = i;
        }
        return new PruneResult(kept, mapped);
    }

    public static void save(Context context,
                            List<NavigationHistoryEntry> pane1, int pane1Index,
                            List<NavigationHistoryEntry> pane2, int pane2Index) {
        if (context == null) return;
        try {
            String raw = encode(pane1, pane1Index, pane2, pane2Index, getMaxItems(context));
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit()
                    .putString(PREF_KEY, raw)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    public static Snapshot load(Context context) {
        if (context == null) return null;
        try {
            String raw = PreferenceManager.getDefaultSharedPreferences(context)
                    .getString(PREF_KEY, null);
            if (raw == null || raw.isEmpty()) return null;
            return decode(raw);
        } catch (Exception ignored) {
            return null;
        }
    }

    static String encode(List<NavigationHistoryEntry> pane1, int pane1Index,
                         List<NavigationHistoryEntry> pane2, int pane2Index) {
        return encode(pane1, pane1Index, pane2, pane2Index, DEFAULT_MAX_ITEMS);
    }

    static String encode(List<NavigationHistoryEntry> pane1, int pane1Index,
                         List<NavigationHistoryEntry> pane2, int pane2Index, int maxItems) {
        StringBuilder out = new StringBuilder(HEADER);
        int[] idx1 = {pane1Index};
        List<String> lines1 = encodeList(pane1, idx1, maxItems);
        out.append("\nP1\t").append(idx1[0]);
        for (String line : lines1) out.append('\n').append(line);
        int[] idx2 = {pane2Index};
        List<String> lines2 = encodeList(pane2, idx2, maxItems);
        out.append("\nP2\t").append(idx2[0]);
        for (String line : lines2) out.append('\n').append(line);
        return out.toString();
    }

    static Snapshot decode(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        String[] lines = raw.split("\n", -1);
        if (lines.length == 0 || !HEADER.equals(lines[0])) return null;
        List<NavigationHistoryEntry> p1 = new ArrayList<>();
        List<NavigationHistoryEntry> p2 = new ArrayList<>();
        int i1 = -1;
        int i2 = -1;
        List<NavigationHistoryEntry> current = null;
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("P1\t")) {
                current = p1;
                i1 = parseIndex(line.substring(3), p1);
            } else if (line.startsWith("P2\t")) {
                current = p2;
                i2 = parseIndex(line.substring(3), p2);
            } else if (current != null) {
                NavigationHistoryEntry entry = decodeEntry(line);
                if (entry != null) current.add(entry);
            }
        }
        return new Snapshot(p1, clampIndex(i1, p1.size()), p2, clampIndex(i2, p2.size()));
    }

    private static List<String> encodeList(List<NavigationHistoryEntry> list, int[] indexHolder, int maxItems) {
        List<String> out = new ArrayList<>();
        if (list == null || list.isEmpty()) {
            indexHolder[0] = -1;
            return out;
        }
        int limit = maxItems > 0 ? maxItems : DEFAULT_MAX_ITEMS;
        int start = Math.max(0, list.size() - limit);
        int origIdx = indexHolder[0];
        int mappedIdx = origIdx < start ? 0 : Integer.MAX_VALUE;
        for (int i = start; i < list.size(); i++) {
            if (i == origIdx) mappedIdx = out.size();
            NavigationHistoryEntry e = list.get(i);
            if (e == null || e.file() == null) continue;
            // getPath keeps synthetic saf: paths intact for SafFs.wrap.
            // getAbsolutePath prepends a working directory and breaks them.
            String path = e.file().getPath();
            if (path.isEmpty()) continue;
            StringBuilder flags = new StringBuilder();
            if (e.isZip()) flags.append('z');
            if (e.isOpenedFile()) flags.append('f');
            if (flags.length() == 0) flags.append('-');
            String zipPath = e.zipPath() == null ? "" : e.zipPath();
            out.add(percentEncode(path) + '\t' + flags + '\t' + percentEncode(zipPath)
                    + '\t' + e.visitedAtMillis());
        }
        indexHolder[0] = clampIndex(mappedIdx, out.size());
        return out;
    }

    private static NavigationHistoryEntry decodeEntry(String line) {
        if (line == null || line.isEmpty()) return null;
        String[] parts = line.split("\t", -1);
        if (parts.length == 0) return null;
        String path = percentDecode(parts[0]);
        if (path == null || path.isEmpty()) return null;
        String flags = parts.length > 1 ? parts[1] : "";
        boolean isZip = flags.indexOf('z') >= 0;
        boolean isFile = flags.indexOf('f') >= 0;
        String zipPath = parts.length > 2 ? percentDecode(parts[2]) : null;
        if (zipPath != null && zipPath.isEmpty()) zipPath = null;
        long visitedAtMillis = 0L;
        if (parts.length > 3) {
            try {
                visitedAtMillis = Long.parseLong(parts[3].trim());
            } catch (Exception ignored) {
                visitedAtMillis = 0L;
            }
        }
        File file = new File(path);
        // Restore provider documents as SafFile. Plain File breaks byte access.
        // The prefix check avoids loading SafFs for ordinary paths in tests.
        if (path.startsWith(SafFs.PREFIX)) file = SafFs.wrap(file);
        return new NavigationHistoryEntry(file, isZip, zipPath, isFile, visitedAtMillis);
    }

    private static int parseIndex(String text, List<?> list) {
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception ignored) {
            // The clamp step maps this value to the last entry.
            return Integer.MAX_VALUE;
        }
    }

    private static String percentEncode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            return value;
        }
    }

    private static String percentDecode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return null;
        }
    }

    private static int clampIndex(int idx, int size) {
        if (size <= 0) return -1;
        if (idx < 0) return -1;
        return Math.min(idx, size - 1);
    }
}
