package io.github.abdurazaaqmohammed.feature.files;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.util.archive.ZipCompat;

/**
 * Batch find/replace for plain text files on disk and inside zip-family
 * archives. Pure synchronous code; callers run it on the io executor and pass
 * a {@link Progress} for cancellation.
 *
 * <p>Text files are decoded as strict UTF-8 so a misdetected binary is skipped
 * instead of being rewritten with replacement characters. Files up to
 * {@link #MAX_FILE_BYTES} are supported; larger ones are counted as skipped.
 */
public final class BatchTextReplaceEngine {

    public static final int MAX_FILE_BYTES = 12 * 1024 * 1024;

    private static final String[] BINARY_EXTENSIONS = {
            ".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp", ".ico", ".9.png",
            ".so", ".dex", ".arsc", ".pdf", ".mp3", ".mp4", ".ogg", ".wav", ".flac",
            ".webm", ".mkv", ".ttf", ".otf", ".woff", ".woff2", ".zip", ".jar",
            ".apk", ".7z", ".gz", ".xz", ".bz2", ".zst", ".lz4", ".class"
    };

    private BatchTextReplaceEngine() {
    }

    public record Outcome(int filesScanned, int filesChanged, int occurrences,
            int skipped, boolean cancelled) {
        public static Outcome cancelled(int scanned, int changed, int occurrences, int skipped) {
            return new Outcome(scanned, changed, occurrences, skipped, true);
        }
    }

    public interface Progress {
        void onFile(File file, int scanned);

        default void onEntry(File archive, String entryName, int scanned) {
        }

        default boolean isCancelled() {
            return false;
        }

        default void checkpoint() {
        }
    }

    // ------------------------------------------------------------------ disk

    public static Outcome runFolder(@NonNull File root, @NonNull String find, @NonNull String replacement,
            boolean regex, boolean matchCase, boolean subfolders, boolean apply, @Nullable Progress progress) {
        Stats stats = new Stats();
        replaceInFolder(root, find, replacement, regex, matchCase, subfolders, apply, progress, stats);
        return stats.toOutcome();
    }

    private static void replaceInFolder(File dir, String find, String replacement,
            boolean regex, boolean matchCase, boolean subfolders, boolean apply,
            Progress progress, Stats stats) {
        if (progress != null) {
            progress.checkpoint();
            if (progress.isCancelled()) {
                stats.cancelled = true;
                return;
            }
        }
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (stats.cancelled) return;
            if (progress != null) {
                progress.checkpoint();
                if (progress.isCancelled()) {
                    stats.cancelled = true;
                    return;
                }
            }
            if (f.isDirectory()) {
                if (subfolders) {
                    replaceInFolder(f, find, replacement, regex, matchCase, subfolders, apply, progress, stats);
                }
                continue;
            }
            if (!f.isFile()) continue;
            if (isBinaryName(f.getName())) {
                stats.skipped++;
                continue;
            }
            if (progress != null) progress.onFile(f, stats.scanned);
            ReplaceResult result;
            try {
                result = replaceInFile(f, find, replacement, regex, matchCase, apply);
            } catch (IOException e) {
                stats.skipped++;
                continue;
            }
            if (result == null) {
                stats.skipped++;
                continue;
            }
            stats.scanned++;
            stats.occurrences += result.occurrences;
            if (result.changed) stats.changed++;
        }
    }

    // --------------------------------------------------------------- archive

    public static Outcome runArchive(@NonNull File archive, @NonNull String find, @NonNull String replacement,
            boolean regex, boolean matchCase, boolean subfolders, boolean apply, @Nullable Progress progress) {
        Stats stats = new Stats();
        List<FileHeader> headers;
        try {
            headers = ZipCompat.listHeaders(archive);
        } catch (IOException e) {
            return stats.toOutcome();
        }

        File temp = null;
        ZipFile output = null;
        try {
            if (apply) {
                temp = new File(archive.getParentFile(), "." + archive.getName() + ".mprepl.tmp");
                if (temp.exists() && !temp.delete()) {
                    throw new IOException("cannot create temp archive");
                }
                output = new ZipFile(temp);
            }
            for (FileHeader header : headers) {
                if (stats.cancelled) return stats.toOutcome();
                if (progress != null) {
                    progress.checkpoint();
                    if (progress.isCancelled()) {
                        stats.cancelled = true;
                        return stats.toOutcome();
                    }
                }
                String name = header.getFileName().replace('\\', '/');
                if (header.isDirectory()) continue;
                if (!subfolders && name.contains("/")) {
                    if (apply && output != null) copyEntry(archive, output, header, name);
                    continue;
                }
                if (isBinaryName(name)) {
                    stats.skipped++;
                    if (apply && output != null) copyEntry(archive, output, header, name);
                    continue;
                }
                byte[] bytes;
                try (InputStream is = ZipCompat.openEntry(archive, name)) {
                    bytes = readBounded(is);
                } catch (Exception e) {
                    stats.skipped++;
                    if (apply && output != null) copyEntry(archive, output, header, name);
                    continue;
                }
                if (bytes == null) {
                    stats.skipped++;
                    if (apply && output != null) copyEntry(archive, output, header, name);
                    continue;
                }
                if (progress != null) progress.onEntry(archive, name, stats.scanned);
                ReplaceResult result = replaceInBytes(bytes, find, replacement, regex, matchCase);
                if (result == null) {
                    stats.skipped++;
                    if (apply && output != null) copyEntry(archive, output, header, name);
                    continue;
                }
                stats.scanned++;
                stats.occurrences += result.occurrences;
                if (result.changed) stats.changed++;
                if (apply && output != null) {
                    ZipParameters params = new ZipParameters();
                    params.setFileNameInZip(name);
                    output.addStream(new java.io.ByteArrayInputStream(result.bytes), params);
                }
            }

            if (apply && output != null) {
                output.close();
                output = null;
                if (stats.changed == 0) {
                    if (temp != null) temp.delete();
                } else {
                    replaceFile(archive, temp);
                }
            }
        } catch (Exception e) {
            stats.skipped++;
        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (Exception ignored) {
                }
            }
            if (temp != null && temp.exists()) temp.delete();
        }
        return stats.toOutcome();
    }

    private static void copyEntry(File archive, ZipFile output, FileHeader header, String name) throws IOException {
        try (InputStream is = ZipCompat.openEntry(archive, name)) {
            ZipParameters params = new ZipParameters();
            params.setFileNameInZip(name);
            output.addStream(is, params);
        }
    }

    // ---------------------------------------------------------------- shared

    private record ReplaceResult(byte[] bytes, int occurrences, boolean changed) {
    }

    private static ReplaceResult replaceInFile(File file, String find, String replacement,
            boolean regex, boolean matchCase, boolean apply) throws IOException {
        byte[] bytes;
        try (InputStream is = new FileInputStream(file)) {
            bytes = readBounded(is);
        }
        if (bytes == null || file.length() > MAX_FILE_BYTES) return null;
        ReplaceResult result = replaceInBytes(bytes, find, replacement, regex, matchCase);
        if (result == null) return null;
        if (apply && result.changed) {
            long modified = file.lastModified();
            writeReplacingFile(file, result.bytes, modified);
        }
        return result;
    }

    @Nullable
    private static ReplaceResult replaceInBytes(byte[] bytes, String find, String replacement,
            boolean regex, boolean matchCase) {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        String text;
        try {
            text = decoder.decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
        if (text.indexOf('\0') >= 0) return null;

        boolean bom = text.startsWith("\uFEFF");
        String body = bom ? text.substring(1) : text;
        Pattern pattern;
        try {
            pattern = buildPattern(find, regex, matchCase);
        } catch (PatternSyntaxException e) {
            return null;
        }
        Matcher matcher = pattern.matcher(body);
        StringBuilder sb = new StringBuilder(body.length());
        int occurrences = 0;
        while (matcher.find()) {
            occurrences++;
            matcher.appendReplacement(sb, regex
                    ? replacement
                    : Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        String replaced = sb.toString();
        if (bom) replaced = "\uFEFF" + replaced;
        boolean changed = !replaced.equals(text);
        return new ReplaceResult(replaced.getBytes(StandardCharsets.UTF_8), occurrences, changed);
    }

    public static Pattern buildPattern(String find, boolean regex, boolean matchCase) {
        int flags = matchCase ? 0 : Pattern.CASE_INSENSITIVE;
        return Pattern.compile(regex ? find : Pattern.quote(find), flags);
    }

    @Nullable
    private static byte[] readBounded(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(Math.max(1024, is.available()));
        byte[] buffer = new byte[64 * 1024];
        int total = 0;
        int read;
        while ((read = is.read(buffer)) > 0) {
            total += read;
            if (total > MAX_FILE_BYTES) return null;
            bos.write(buffer, 0, read);
        }
        return bos.toByteArray();
    }

    private static void writeReplacingFile(File file, byte[] bytes, long modified) throws IOException {
        File parent = file.getParentFile();
        if (parent == null) throw new IOException("no parent");
        File temp = new File(parent, "." + file.getName() + ".mprepl.tmp");
        File backup = new File(parent, "." + file.getName() + ".mprepl.bak");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(bytes);
            out.getFD().sync();
        }
        if (backup.exists()) backup.delete();
        if (!file.renameTo(backup)) {
            temp.delete();
            throw new IOException("cannot back up " + file.getName());
        }
        if (!temp.renameTo(file)) {
            backup.renameTo(file);
            temp.delete();
            throw new IOException("cannot replace " + file.getName());
        }
        backup.delete();
        if (modified > 0) file.setLastModified(modified);
    }

    private static void replaceFile(File target, File temp) throws IOException {
        File backup = new File(target.getParentFile(), "." + target.getName() + ".mprepl.bak");
        if (backup.exists()) backup.delete();
        if (!target.renameTo(backup)) throw new IOException("cannot back up archive");
        if (!temp.renameTo(target)) {
            backup.renameTo(target);
            throw new IOException("cannot replace archive");
        }
        backup.delete();
    }

    private static boolean isBinaryName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String ext : BINARY_EXTENSIONS) {
            if (lower.endsWith(ext)) return true;
        }
        return false;
    }

    private static final class Stats {
        int scanned;
        int changed;
        int occurrences;
        int skipped;
        boolean cancelled;

        Outcome toOutcome() {
            return new Outcome(scanned, changed, occurrences, skipped, cancelled);
        }
    }
}
