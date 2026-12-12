package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.files.PlainXmlSearchScanner;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;

/**
 * Bulk replace across every binary AXML inside a zip-family archive.
 *
 * <p>Files are edited through {@link AxmlStringPoolPatcher}: only the string
 * pool chunk and typed attribute values are rewritten, so a scan costs
 * milliseconds per file even on APKs with large resource tables. Plain XML
 * entries are left untouched. Mode semantics:
 * <ul>
 *   <li>{@link Mode#TEXT} raw find/replace across pool strings.</li>
 *   <li>{@link Mode#STRING} whole pool strings only.</li>
 *   <li>{@link Mode#RES_ID} numeric references (@0x…, ?0x…), pool and typed.</li>
 *   <li>{@link Mode#COLOR} ARGB colors, pool and typed.</li>
 * </ul>
 */
public final class AxmlBulkReplaceEngine {

    public enum Mode { TEXT, STRING, RES_ID, COLOR }

    public record Options(Mode mode, String find, String replacement,
            boolean regex, boolean matchCase) {
    }

    public record Outcome(int filesScanned, int filesChanged, int replacements,
            int skipped, boolean cancelled) {
    }

    public interface Progress {
        void onFile(String entryName, int scanned);

        default boolean isCancelled() {
            return false;
        }

        default void checkpoint() {
        }
    }

    private AxmlBulkReplaceEngine() {
    }

    public static Outcome run(File archive, Context context, Options options,
            boolean apply, Progress progress) {
        Counting counting = new Counting();
        List<FileHeader> headers;
        try {
            headers = ZipCompat.listHeaders(archive);
        } catch (IOException e) {
            return counting.outcome();
        }

        File temp = null;
        ZipFile output = null;
        EntryReader reader = null;
        try {
            // One archive handle for the whole walk. Opening the zip per entry
            // re-parses the central directory thousands of times; that, not the
            // patcher, made large APK scans slow.
            reader = new EntryReader(archive);
            if (apply) {
                temp = new File(archive.getParentFile(), "." + archive.getName() + ".axml.tmp");
                if (temp.exists() && !temp.delete()) throw new IOException("temp archive busy");
                output = new ZipFile(temp);
            }

            for (FileHeader header : headers) {
                if (progress != null) {
                    progress.checkpoint();
                    if (progress.isCancelled()) {
                        counting.cancelled = true;
                        break;
                    }
                }
                String name = header.getFileName().replace('\\', '/');
                if (header.isDirectory()) continue;
                boolean xml = name.toLowerCase(Locale.ROOT).endsWith(".xml");
                if (!xml) {
                    if (apply && output != null) copy(reader, output, header, name);
                    continue;
                }

                byte[] bytes;
                try (InputStream is = reader.open(header, name)) {
                    bytes = readAll(is);
                } catch (Exception e) {
                    counting.skipped++;
                    if (apply && output != null) copy(reader, output, header, name);
                    continue;
                }
                if (!PlainXmlSearchScanner.isBinaryXml(bytes)) {
                    if (apply && output != null) copy(reader, output, header, name);
                    continue;
                }
                if (progress != null) progress.onFile(name, counting.scanned);

                AxmlStringPoolPatcher.Result result;
                try {
                    result = AxmlStringPoolPatcher.replace(bytes, options.mode(),
                            options.find(), options.replacement(),
                            options.regex(), options.matchCase());
                } catch (Exception e) {
                    counting.skipped++;
                    if (apply && output != null) copy(reader, output, header, name);
                    continue;
                }
                if (result == null) {
                    counting.skipped++;
                    if (apply && output != null) copy(reader, output, header, name);
                    continue;
                }

                counting.scanned++;
                counting.replacements += result.replacements();
                if (result.changed()) counting.changed++;

                if (apply && output != null) {
                    ZipParameters params = new ZipParameters();
                    params.setFileNameInZip(name);
                    output.addStream(new ByteArrayInputStream(
                            result.changed() ? result.bytes() : bytes), params);
                }
            }

            if (apply && output != null) {
                output.close();
                output = null;
                if (counting.changed == 0) {
                    if (temp != null) temp.delete();
                } else {
                    swapIn(archive, temp);
                }
            }
        } catch (Exception e) {
            counting.skipped++;
        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (Exception ignored) {
                }
            }
            if (reader != null) reader.close();
            if (temp != null && temp.exists()) temp.delete();
        }
        return counting.outcome();
    }

    private static void copy(EntryReader reader, ZipFile output, FileHeader header,
            String name) throws IOException {
        try (InputStream is = reader.open(header, name)) {
            ZipParameters params = new ZipParameters();
            params.setFileNameInZip(name);
            output.addStream(is, params);
        }
    }

    /**
     * Keeps one zip4j handle open for the duration of a walk. Falls back to
     * {@link ZipCompat#openEntry} for archives or entries zip4j cannot stream
     * (legacy charsets, unsupported methods), so correctness is unchanged.
     */
    private static final class EntryReader {
        private final File archive;
        private final ZipFile zip;

        EntryReader(File archive) {
            this.archive = archive;
            ZipFile opened = null;
            try {
                opened = new ZipFile(archive);
                opened.getFileHeaders();
            } catch (Exception e) {
                if (opened != null) {
                    try {
                        opened.close();
                    } catch (Exception ignored) {
                    }
                }
                opened = null;
            }
            this.zip = opened;
        }

        InputStream open(FileHeader header, String name) throws IOException {
            if (zip != null) {
                try {
                    FileHeader resolved = zip.getFileHeader(header.getFileName());
                    if (resolved == null) resolved = zip.getFileHeader(name);
                    if (resolved != null) return zip.getInputStream(resolved);
                } catch (Exception ignored) {
                    // fall through to the charset-aware compatibility path
                }
            }
            return ZipCompat.openEntry(archive, name);
        }

        void close() {
            if (zip != null) {
                try {
                    zip.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    // ------------------------------------------------------------------ values

    private static String stripIdPrefix(String value) {
        if (value == null) return "";
        String v = value.trim();
        if (v.startsWith("@") || v.startsWith("?")) v = v.substring(1);
        return v;
    }

    static Long parseResourceId(String value) {
        if (value == null) return null;
        String v = stripIdPrefix(value).toLowerCase(Locale.ROOT);
        if (v.startsWith("0x")) v = v.substring(2);
        if (v.isEmpty() || v.length() > 8 || v.contains("/")) return null;
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            boolean hex = c >= '0' && c <= '9' || c >= 'a' && c <= 'f';
            if (!hex) return null;
        }
        try {
            return Long.parseLong(v, 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Parses #RGB, #ARGB, #RRGGBB and #AARRGGBB into an ARGB int. */
    static Integer parseColor(String value) {
        if (value == null) return null;
        String v = value.trim();
        if (!v.startsWith("#")) return null;
        v = v.substring(1);
        try {
            switch (v.length()) {
                case 3: {
                    int r = Integer.parseInt(v.substring(0, 1), 16);
                    int g = Integer.parseInt(v.substring(1, 2), 16);
                    int b = Integer.parseInt(v.substring(2, 3), 16);
                    return 0xFF000000 | r * 17 << 16 | g * 17 << 8 | b * 17;
                }
                case 4: {
                    int a = Integer.parseInt(v.substring(0, 1), 16);
                    int r = Integer.parseInt(v.substring(1, 2), 16);
                    int g = Integer.parseInt(v.substring(2, 3), 16);
                    int b = Integer.parseInt(v.substring(3, 4), 16);
                    return a * 17 << 24 | r * 17 << 16 | g * 17 << 8 | b * 17;
                }
                case 6: {
                    return 0xFF000000 | Integer.parseInt(v, 16);
                }
                case 8: {
                    return (int) Long.parseLong(v, 16);
                }
                default:
                    return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ----------------------------------------------------------------- helpers

    private static byte[] readAll(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(Math.max(1024, is.available()));
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = is.read(buffer)) > 0) {
            bos.write(buffer, 0, read);
        }
        return bos.toByteArray();
    }

    private static void swapIn(File target, File temp) throws IOException {
        File backup = new File(target.getParentFile(), "." + target.getName() + ".axml.bak");
        if (backup.exists()) backup.delete();
        if (!target.renameTo(backup)) throw new IOException("cannot back up archive");
        if (!temp.renameTo(target)) {
            backup.renameTo(target);
            throw new IOException("cannot replace archive");
        }
        backup.delete();
    }

    private static final class Counting {
        int scanned;
        int changed;
        int replacements;
        int skipped;
        boolean cancelled;

        Outcome outcome() {
            return new Outcome(scanned, changed, replacements, skipped, cancelled);
        }
    }
}
