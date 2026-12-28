package io.github.abdurazaaqmohammed.feature.reader;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;

/**
 * Library index + collections, persisted as one line-format file by book id
 * (the ReaderStore path/size/mtime hash, with the content-hash alias kept
 * alongside so moved or renamed copies retain shelf state).
 *
 * <p>Line format: {@code id|contentId|size|mtime|fav|shelf|removed|info}
 * where info is tab-separated URL-encoded BookInfo fields. A record is
 * reused on rescan only when size and mtime still match.</p>
 */
public final class ReaderLibraryStore {

    public static final int SHELF_NONE = 0;
    public static final int SHELF_TO_READ = 1;
    public static final int SHELF_READ = 2;

    public static final class Entry {
        public final String bookId;
        public String contentId = "";
        public ReaderMetadata.BookInfo info;
        public boolean favorite;
        public int shelf = SHELF_NONE;
        public boolean removed;
        /** When true, this copy is shown separately instead of merged. */
        public boolean unmerged;
        /** Book ids of merged-away duplicate copies (transient, scan-time only). */
        public java.util.List<String> duplicateBookIds = java.util.Collections.emptyList();
        /** Last-opened time from ReaderStore; refreshed at scan time, not persisted here. */
        public long lastOpenedAt;
        /** Reading position from ReaderStore; refreshed at scan time, not persisted here. */
        public int readUnit;
        public float readFraction;

        public Entry(String bookId) {
            this.bookId = bookId;
        }

        /** True when the cached metadata still describes the file on disk. */
        boolean matches(File file) {
            return info != null && info.size == file.length()
                    && info.modified == file.lastModified();
        }
    }

    private final File file;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<String, Entry> byContentId = new LinkedHashMap<>();

    public ReaderLibraryStore(File dir) {
        this.file = new File(dir, "library-index.txt");
        load();
    }

    public Map<String, Entry> entries() {
        return entries;
    }

    public Entry byBookId(String bookId) {
        return entries.get(bookId);
    }

    public Entry byContentId(String contentId) {
        return contentId == null ? null : byContentId.get(contentId);
    }

    /** Insert or replace the metadata for a book, preserving collection flags. */
    public Entry put(ReaderStore ids, File file, ReaderMetadata.BookInfo info) {
        String bookId = ids.bookId(file);
        Entry entry = entries.get(bookId);
        if (entry == null) {
            entry = new Entry(bookId);
            entries.put(bookId, entry);
        }
        boolean unchanged = entry.matches(file);
        entry.info = info;
        if (entry.contentId == null || entry.contentId.isEmpty()) {
            String contentId = ids.contentId(file);
            if (contentId != null) {
                entry.contentId = contentId;
                byContentId.put(contentId, entry);
            }
        }
        // Changed file under the same path: a former removal no longer applies.
        if (!unchanged) entry.removed = false;
        return entry;
    }

    public void setFavorite(String bookId, boolean favorite) {
        Entry entry = entries.get(bookId);
        if (entry != null) entry.favorite = favorite;
    }

    public void setShelf(String bookId, int shelf) {
        Entry entry = entries.get(bookId);
        if (entry != null) entry.shelf = shelf;
    }

    public void setRemoved(String bookId, boolean removed) {
        Entry entry = entries.get(bookId);
        if (entry != null) entry.removed = removed;
    }

    public void setUnmerged(String bookId, boolean unmerged) {
        Entry entry = entries.get(bookId);
        if (entry != null) entry.unmerged = unmerged;
    }

    public void load() {
        entries.clear();
        byContentId.clear();
        if (!file.isFile()) return;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                Entry entry = parseLine(line);
                if (entry != null) {
                    entries.put(entry.bookId, entry);
                    if (entry.contentId != null && !entry.contentId.isEmpty()) {
                        byContentId.put(entry.contentId, entry);
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    /** Persist all entries. Best-effort: never throws to the caller. */
    public void save() {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            File tmp = new File(file.getAbsolutePath() + ".tmp");
            try (OutputStreamWriter out = new OutputStreamWriter(
                    new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
                for (Entry entry : entries.values()) {
                    out.write(toLine(entry));
                    out.write('\n');
                }
            }
            if (!tmp.renameTo(file)) tmp.delete();
        } catch (Exception ignored) {
        }
    }

    private static String toLine(Entry entry) {
        ReaderMetadata.BookInfo info = entry.info;
        StringBuilder out = new StringBuilder();
        out.append(entry.bookId).append('|');
        out.append(entry.contentId == null ? "" : entry.contentId).append('|');
        out.append(entry.favorite ? 1 : 0).append('|');
        out.append(entry.shelf).append('|');
        out.append(entry.removed ? 1 : 0).append('|');
        if (info != null) {
            out.append(ReaderStore.encode(String.join("\t",
                    nullToEmpty(info.path),
                    clean(info.title),
                    clean(info.author),
                    clean(info.series),
                    Float.toString(info.seriesIndex),
                    info.format == null ? "" : info.format.name(),
                    Long.toString(info.size),
                    Long.toString(info.modified),
                    Integer.toString(info.unitCount))));
        }
        out.append('|').append(entry.unmerged ? '1' : '0');
        return out.toString();
    }

    private static Entry parseLine(String line) {
        String[] parts = line.split("\\|", -1);
        if (parts.length < 5 || parts[0].isEmpty()) return null;
        Entry entry = new Entry(parts[0]);
        entry.contentId = parts[1];
        entry.favorite = "1".equals(parts[2]);
        entry.shelf = parseInt(parts[3], SHELF_NONE);
        entry.removed = "1".equals(parts[4]);
        entry.unmerged = parts.length > 6 && "1".equals(parts[6]);
        if (parts.length >= 6 && !parts[5].isEmpty()) {
            String[] fields = ReaderStore.decode(parts[5]).split("\t", -1);
            if (fields.length >= 9) {
                ReaderMetadata.BookInfo info = new ReaderMetadata.BookInfo();
                info.path = fields[0];
                info.title = fields[1];
                info.author = fields[2];
                info.series = fields[3];
                info.seriesIndex = parseFloat(fields[4], 0f);
                try {
                    info.format = fields[5].isEmpty() ? null
                            : ReaderFormat.valueOf(fields[5]);
                } catch (IllegalArgumentException e) {
                    info.format = null;
                }
                info.size = parseLong(fields[6], 0L);
                info.modified = parseLong(fields[7], 0L);
                info.unitCount = parseInt(fields[8], 0);
                entry.info = info;
            }
        }
        return entry;
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static int parseInt(String value, int fallback) {
        try { return Integer.parseInt(value.trim()); } catch (Exception e) { return fallback; }
    }

    private static long parseLong(String value, long fallback) {
        try { return Long.parseLong(value.trim()); } catch (Exception e) { return fallback; }
    }

    private static float parseFloat(String value, float fallback) {
        try { return Float.parseFloat(value.trim()); } catch (Exception e) { return fallback; }
    }
}
