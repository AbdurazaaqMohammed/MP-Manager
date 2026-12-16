package io.github.abdurazaaqmohammed.feature.reader;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * Per-book reader state: last position, bookmarks and quotes.
 *
 * <p>One small text file per book under {@code reader-store/}. The book id is
 * a hash of the path plus the size and the modification time, with a content
 * hash fallback (first 256 KiB) so a moved or re-downloaded identical file
 * still finds its state. Line format with URL-encoded values keeps this
 * class free of any JSON dependency and unit-testable on the JVM.</p>
 */
public final class ReaderStore {

    public static final class Bookmark {
        public final int unit;
        public final float fraction;
        public final String label;
        public final long createdAt;

        public Bookmark(int unit, float fraction, String label, long createdAt) {
            this.unit = unit;
            this.fraction = fraction;
            this.label = label == null ? "" : label;
            this.createdAt = createdAt;
        }
    }

    public static final class Quote {
        public final int unit;
        public final String text;
        public final String note;
        public final int colorIndex;
        public final long createdAt;
        /** Chapter text before the quote (anchor context; may be empty). */
        public final String prefix;
        /** Chapter text after the quote (anchor context; may be empty). */
        public final String suffix;
        /** Page-point rect {x0,y0,x1,y1} for PDF selections; NaN when absent. */
        public final float rectX0;
        public final float rectY0;
        public final float rectX1;
        public final float rectY1;

        public Quote(int unit, String text, String note, int colorIndex, long createdAt) {
            this(unit, text, note, colorIndex, createdAt, "", "", null);
        }

        public Quote(int unit, String text, String note, int colorIndex, long createdAt,
                     String prefix, String suffix) {
            this(unit, text, note, colorIndex, createdAt, prefix, suffix, null);
        }

        public Quote(int unit, String text, String note, int colorIndex, long createdAt,
                     String prefix, String suffix, float[] rect) {
            this.unit = unit;
            this.text = text == null ? "" : text;
            this.note = note == null ? "" : note;
            this.colorIndex = colorIndex;
            this.createdAt = createdAt;
            this.prefix = prefix == null ? "" : prefix;
            this.suffix = suffix == null ? "" : suffix;
            if (rect != null && rect.length == 4) {
                rectX0 = rect[0];
                rectY0 = rect[1];
                rectX1 = rect[2];
                rectY1 = rect[3];
            } else {
                rectX0 = rectY0 = rectX1 = rectY1 = Float.NaN;
            }
        }

        public boolean hasRect() {
            return !Float.isNaN(rectX0);
        }

        public float[] rect() {
            return hasRect() ? new float[]{rectX0, rectY0, rectX1, rectY1} : null;
        }
    }

    public static final class BookState {
        public int unit = 0;
        public float fraction = 0f;
        public long lastOpenedAt = 0L;
        public final List<Bookmark> bookmarks = new ArrayList<>();
        public final List<Quote> quotes = new ArrayList<>();
    }

    private final File dir;

    public ReaderStore(File dir) {
        this.dir = dir;
    }

    /** Stable id from path+size+mtime, plus a content-hash alias lookup. */
    public String bookId(File file) {
        String seed = file.getAbsolutePath() + "|" + file.length() + "|" + file.lastModified();
        return sha256Hex(seed.getBytes(StandardCharsets.UTF_8));
    }

    public String contentId(File file) {
        try (FileInputStream in = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[16 * 1024];
            long remaining = 256L * 1024;
            long total = file.length();
            digest.update(("reader-content|" + total).getBytes(StandardCharsets.UTF_8));
            int read;
            while (remaining > 0 && (read = in.read(buffer, 0, (int) Math.min(buffer.length, remaining))) > 0) {
                digest.update(buffer, 0, read);
                remaining -= read;
            }
            return "content-" + toHex(digest.digest());
        } catch (Exception e) {
            return null;
        }
    }

    public File stateFile(File book) {
        return new File(dir, bookId(book) + ".txt");
    }

    /** Load state by path id first, then by content id alias. Never throws. */
    public BookState load(File book) {
        File primary = stateFile(book);
        BookState state = read(primary);
        if (state != null) return state;
        String alias = contentId(book);
        if (alias != null) {
            BookState aliased = read(new File(dir, alias + ".txt"));
            if (aliased != null) return aliased;
        }
        // Never-opened books have lastOpenedAt 0; save() stamps the time.
        return new BookState();
    }

    /** Persist under both ids so a moved file keeps its place. Never throws to caller. */
    public void save(File book, BookState state) {
        if (book == null || state == null) return;
        state.lastOpenedAt = System.currentTimeMillis();
        write(stateFile(book), state);
        String alias = contentId(book);
        if (alias != null) write(new File(dir, alias + ".txt"), state);
    }

    public BookState read(File file) {
        if (file == null || !file.isFile()) return null;
        BookState state = new BookState();
        boolean any = false;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq < 0) continue;
                String key = line.substring(0, eq);
                String value = decode(line.substring(eq + 1));
                any = true;
                if (key.equals("unit")) state.unit = parseInt(value, 0);
                else if (key.equals("fraction")) state.fraction = parseFloat(value, 0f);
                else if (key.equals("lastOpenedAt")) state.lastOpenedAt = parseLong(value, 0L);
                else if (key.startsWith("bookmark.")) {
                    String[] parts = value.split("\t", -1);
                    if (parts.length >= 4) {
                        state.bookmarks.add(new Bookmark(parseInt(parts[0], 0),
                                parseFloat(parts[1], 0f), parts[2], parseLong(parts[3], 0L)));
                    }
                } else if (key.startsWith("quote.")) {
                    String[] parts = value.split("\t", -1);
                    if (parts.length >= 5) {
                        // Optional trailing anchor fields (prefix/suffix) keep
                        // the format readable by older builds (parts >= 5).
                        String prefix = parts.length > 5 ? parts[5] : "";
                        String suffix = parts.length > 6 ? parts[6] : "";
                        float[] rect = null;
                        if (parts.length > 10) {
                            rect = new float[]{parseFloat(parts[7], Float.NaN),
                                    parseFloat(parts[8], Float.NaN),
                                    parseFloat(parts[9], Float.NaN),
                                    parseFloat(parts[10], Float.NaN)};
                            if (Float.isNaN(rect[0])) rect = null;
                        }
                        state.quotes.add(new Quote(parseInt(parts[0], 0), parts[1], parts[2],
                                parseInt(parts[3], 0), parseLong(parts[4], 0L), prefix, suffix,
                                rect));
                    }
                }
            }
        } catch (Exception e) {
            return null;
        }
        return any ? state : null;
    }

    public void write(File file, BookState state) {
        try {
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return;
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            File tmp = new File(file.getAbsolutePath() + ".tmp");
            try (OutputStreamWriter out = new OutputStreamWriter(
                    new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
                out.write("unit=" + state.unit + "\n");
                out.write("fraction=" + state.fraction + "\n");
                out.write("lastOpenedAt=" + state.lastOpenedAt + "\n");
                int i = 0;
                for (Bookmark b : state.bookmarks) {
                    String raw = b.unit + "\t" + b.fraction + "\t" + clean(b.label)
                            + "\t" + b.createdAt;
                    out.write("bookmark." + (i++) + "=" + encode(raw) + "\n");
                }
                i = 0;
                for (Quote q : state.quotes) {
                    String raw = q.unit + "\t" + clean(q.text) + "\t" + clean(q.note)
                            + "\t" + q.colorIndex + "\t" + q.createdAt
                            + "\t" + clean(q.prefix) + "\t" + clean(q.suffix)
                            + "\t" + q.rectX0 + "\t" + q.rectY0
                            + "\t" + q.rectX1 + "\t" + q.rectY1;
                    out.write("quote." + (i++) + "=" + encode(raw) + "\n");
                }
            }
            if (!tmp.renameTo(file)) {
                tmp.delete();
            }
        } catch (Exception ignored) {
        }
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }

    static String encode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return value;
        }
    }

    static String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return value;
        }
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

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return toHex(digest.digest(data));
        } catch (Exception e) {
            return Integer.toHexString(java.util.Arrays.hashCode(data));
        }
    }

    public static String toHex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(Character.forDigit((b >> 4) & 0xF, 16));
            out.append(Character.forDigit(b & 0xF, 16));
        }
        return out.toString();
    }

    public static void deleteTree(File file) {
        if (file == null) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteTree(child);
        }
        file.delete();
    }

    public static String readTextFile(File file, long maxBytes) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int read;
            long total = 0;
            while ((read = in.read(buffer)) > 0) {
                total += read;
                if (total > maxBytes) throw new IOException("File exceeds limit");
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
