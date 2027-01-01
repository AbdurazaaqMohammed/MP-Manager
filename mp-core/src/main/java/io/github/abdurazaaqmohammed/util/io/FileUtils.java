package io.github.abdurazaaqmohammed.util.io;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import io.github.abdurazaaqmohammed.utils.LegacyUtils;
import io.github.abdurazaaqmohammed.util.io.FileChannelCopy;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SharedStorageCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

import org.apache.commons.io.FilenameUtils;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.function.Predicate;
import java.security.KeyStore;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile;

public class FileUtils {
    /** Called from the copying thread as work advances, so a progress dialog can show the current item, its endpoints and a live byte rate. Both methods are cheap and must never block. */
    public interface TransferListener {
        /** A new item is about to be written. {@code destination} may be null. */
        void onFile(File source, File destination);

        /**
         * Reports the uncompressed/expected size in bytes of the current item
         * so a per-file progress bar can be drawn. Pass {@code -1} when unknown.
         */
        default void onFileSize(long totalBytes) {
        }

        /** Returns true when this listener supports separate pinned-label and per-file-count callbacks for parallel recursive transfers. */
        default boolean supportsPinnedProgress() {
            return false;
        }

        /**
         * Updates the displayed file label and expected size without incrementing
         * the completed-items counter. Used by parallel transfers so the UI stays
         * pinned to the largest active file.
         */
        default void onPinnedFile(File source, File destination, long totalBytes) {
            onFile(source, destination);
            onFileSize(totalBytes);
        }

        /**
         * Counts one file without altering the displayed file label or per-file
         * progress counters. Used alongside {@link #onPinnedFile}.
         */
        default void onFileCounted(File source, File destination) {
        }

        /** {@code count} more bytes were written. */
        void onBytes(long count);

        /**
         * Safe point where a long operation may be paused or cancelled.
         *
         * <p>The copy, delete and archive loops call this between chunks and
         * between entries. The default implementation does nothing, so every
         * existing listener keeps working; a listener that wants real pause and
         * cancel support overrides it and delegates to a
         * {@link TransferControl#checkpoint()}.
         *
         * <p>Implementations may throw {@link TransferCancelledException} to
         * unwind the operation.
         */
        default void checkpoint() throws TransferCancelledException {
        }

        /**
         * The control that owns this transfer, or null when the transfer cannot
         * be paused or cancelled.
         *
         * <p>Code that delegates the work to an external engine — a zip4j
         * archive, an elevated shell — needs the control itself, not just the
         * checkpoint, because stopping that engine means flipping its own
         * flags rather than throwing.
         */
        default TransferControl control() {
            return null;
        }
    }

    /** File/byte totals for a set of roots, used to size a progress bar up front. */
    public static final class Measure {
        public int files;
        public long bytes;
        /** Directories walked, so a delete can count entries rather than files. */
        public int dirs;

        public Measure() {
        }

        public Measure(int files, long bytes) {
            this.files = files;
            this.bytes = bytes;
        }

        /** Every entry the walk will visit, which is what a delete removes. */
        public int entries() {
            return (int) Math.min(Integer.MAX_VALUE, (long) files + dirs);
        }
    }

    /**
     * A total plus the same numbers broken down per input path.
     *
     * <p>The breakdown is what lets an elevated batch copy report a running
     * counter: the shell script cannot measure anything itself while copying,
     * so each item's share is measured once up front and the copy step only has
     * to add those known shares together.
     */
    public static final class MeasureSet {
        public final Measure total;
        public final List<Measure> each;

        public MeasureSet(Measure total, List<Measure> each) {
            this.total = total;
            this.each = each;
        }
    }

    public static final String[] IMAGE_EXTS = {
            ".jpg", ".jpeg", ".png", ".gif", ".bmp", ".webp", ".ico", ".tiff", ".tif", ".heic", ".heif",
            ".svg", ".svgz", ".ai", ".psd", ".dng", ".raw", ".eps", ".indd", ".blend", ".fbx", ".obj", ".dae",
            ".gltf", ".glb", ".stl", ".stp", ".step", ".iges", ".dwg", ".dxf"
    };
    public static final String[] FONT_EXTS = {".ttf", ".otf", ".woff", ".woff2"};
    public static final String[] VIDEO_EXTS = {
            ".mp4", ".mkv", ".webm", ".avi", ".3gp", ".mov", ".ts", ".m4v", ".flv", ".wmv",
            ".m2ts", ".ogv"
    };
    public static final String[] AUDIO_EXTS = {
            ".mp3", ".wav", ".flac", ".ogg", ".m4a", ".m4b", ".aac", ".wma", ".opus", ".mp2",
            ".aif", ".aiff", ".amr", ".caf", ".mid", ".midi", ".mod", ".s3m", ".xm", ".it", ".oga", ".sf2",
            ".mka", ".ac3", ".eac3"
    };
    public static final String[] ARCHIVE_EXTS = {
            ".zip", ".rar", ".7z", ".tar", ".gz", ".bz2", ".xz", ".zst", ".zstd", ".tar.zst", ".tzst",
            ".apex", ".capex", ".aar", ".jar", ".deb", ".rpm", ".cpio", ".cbr", ".cbz", ".epub",
            ".mtz", ".obb", ".pak", ".unitypackage", ".squashfs"
    };
    public static final String[] TEXT_EXTS = {
            ".txt", ".log", ".xml", ".json", ".html", ".xhtml", ".css", ".js", ".mjs", ".cjs", ".ts", ".jsx", ".tsx",
            ".java", ".kt", ".kts", ".md", ".markdown", ".mdown", ".mkd", ".mkdn", ".mdwn", ".smali", ".pro", ".gradle", ".properties", ".prop",
            ".conf", ".cfg", ".ini", ".yaml", ".yml", ".toml", ".rc", ".csv", ".tsv", ".bash", ".zsh",
            ".py", ".pyw", ".c", ".cpp", ".cc", ".cxx", ".h", ".hpp", ".hxx", ".hh", ".rs", ".go",
            ".swift", ".dart", ".lua", ".php", ".rb", ".pl", ".sql", ".scss", ".sass", ".less",
            ".vue", ".svelte", ".twig", ".hbs", ".liquid", ".srt", ".vtt", ".ass", ".lrc",
            ".env", ".diff", ".patch", ".service", ".graphql", ".proto", ".pbtxt", ".lock",
            ".dts", ".fstab", ".te", ".cil", ".kl", ".kcm", ".idc", ".asm", ".s", ".zig",
            ".nim", ".scala", ".clj", ".erl", ".ex", ".exs", ".groovy", ".tex", ".har", ".asn",
            ".mib", ".hex", ".sfz", ".fbs", ".apk_manifest", ".cue", ".m3u", ".m3u8", ".pls",
            ".djvu", ".ipynb", ".m", ".r", ".lsp", ".geojson", ".ndjson", ".gpx", ".kml", ".kmz",
            ".ics", ".vcf", ".sha256", ".md5sum", ".srec", ".wat", ".ovpn", ".wireguard"
    };
    public static final String[] HTML_EXTS = {".html", ".htm", ".xhtml"};
    public static boolean matchExt(String ext, String[] extensions) {
        if (ext == null) return false;
        String lower = ext.toLowerCase(Locale.ROOT);
        for (String e : extensions) if (e.equals(lower)) return true;
        if (extensions == ARCHIVE_EXTS && (lower.equals(".win") || lower.matches("\\.win\\d+$"))) return true;
        return false;
    }

    public static boolean isImageFile(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String ext : IMAGE_EXTS) if (lower.endsWith(ext)) return true;
        return false;
    }

    public static final String[] ELF_EXTS = {".so", ".elf", ".o", ".ko"};

    public static boolean isElf(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase(Locale.ROOT);
        for (String ext : ELF_EXTS) {
            if (lower.endsWith(ext) || lower.contains(ext + ".")) return true;
        }
        return false;
    }

    public static boolean hasElfMagic(File file) {
        if (file == null || !file.isFile()) return false;
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] header = new byte[4];
            return fis.read(header) == 4 && header[0] == 0x7F && header[1] == 'E' && header[2] == 'L' && header[3] == 'F';
        } catch (Exception ignored) { return false; }
    }

    public static boolean isElfFile(File file) {
        if (file == null || !file.exists() || !file.isFile() || file.length() < 4) return false;
        return hasElfMagic(file) || isElf(file.getName());
    }

    private static boolean containsSubarray(byte[] data, int dataLen, byte[] sub) {
        if (sub.length == 0 || dataLen < sub.length) return false;
        int limit = dataLen - sub.length;
        for (int i = 0; i <= limit; i++) {
            boolean match = true;
            for (int j = 0; j < sub.length; j++) {
                if (data[i + j] != sub[j]) {
                    match = false;
                    break;
                }
            }
            if (match) return true;
        }
        return false;
    }
    public static boolean doesNotHaveStoragePerm(Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ? !Environment.isExternalStorageManager() : Build.VERSION.SDK_INT > 22 && context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_DENIED;
    }

    public static boolean isAxml(InputStream inputStream) throws IOException {
        if (inputStream == null) return false;
        boolean markSupported = inputStream.markSupported();
        InputStream is = markSupported ? inputStream
                : new BufferedInputStream(inputStream);
        is.mark(8);
        byte[] magic = new byte[8];
        int read = 0;
        try {
            while (read < 8) {
                int n = is.read(magic, read, 8 - read);
                if (n == -1) break;
                read += n;
            }
        } finally {
            try { is.reset(); } catch (IOException ignored) { }
        }
        if (read < 2) return false;
        // Binary Android XML magic: chunk type RES_XML_TYPE (0x0003) + header size 0x0008 (LE)
        // bytes: 03 00 08 00
        if (read >= 4 && (magic[0] & 0xFF) == 0x03 && (magic[1] & 0xFF) == 0x00
                && (magic[2] & 0xFF) == 0x08 && (magic[3] & 0xFF) == 0x00) {
            return true;
        }
        // Plain-text XML (even without <?xml header) starts with optional BOM/whitespace then '<'.
        // Binary garbage decoded as text could also contain '<', so magic check above is authoritative.
        int i = 0;
        // Skip UTF-8 BOM
        if (read >= 3 && (magic[0] & 0xFF) == 0xEF && (magic[1] & 0xFF) == 0xBB && (magic[2] & 0xFF) == 0xBF) i = 3;
        // Skip UTF-16 BOMs
        else if (read >= 2 && (((magic[0] & 0xFF) == 0xFF && (magic[1] & 0xFF) == 0xFE)
                || ((magic[0] & 0xFF) == 0xFE && (magic[1] & 0xFF) == 0xFF))) i = 2;
        while (i < read && (magic[i] == ' ' || magic[i] == '\t' || magic[i] == '\r' || magic[i] == '\n')) i++;
        if (i >= read) return false;
        // NUL byte in the first bytes => binary, but not AXML magic => not AXML
        for (int k = 0; k < read; k++) if (magic[k] == 0) return false;
        return false;
    }

    public static boolean isAxml(File file) {
        if (file == null || !file.isFile()) return false;
        try (InputStream is = getInputStream(file)) {
            return isAxml(is);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isAbx(InputStream inputStream) throws IOException {
        if (inputStream == null) return false;
        boolean markSupported = inputStream.markSupported();
        InputStream is = markSupported ? inputStream
                : new BufferedInputStream(inputStream);
        is.mark(8);
        byte[] magic = new byte[4];
        int read = 0;
        try {
            while (read < 4) {
                int n = is.read(magic, read, 4 - read);
                if (n == -1) break;
                read += n;
            }
        } finally {
            try { is.reset(); } catch (IOException ignored) { }
        }
        return read == 4 && (magic[0] & 0xFF) == 0x41 && (magic[1] & 0xFF) == 0x42
                && (magic[2] & 0xFF) == 0x58 && (magic[3] & 0xFF) == 0x00;
    }

    public static boolean isAbx(File file) {
        if (file == null || !file.isFile()) return false;
        try (InputStream is = getInputStream(file)) {
            return isAbx(is);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean looksLikeAxmlText(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.isEmpty() || t.charAt(0) != '<') return false;
        return t.contains("xmlns:android=\"http://schemas.android.com/apk/res/android\"")
                || t.contains("xmlns:android='http://schemas.android.com/apk/res/android'")
                || t.contains("<manifest")
                || t.contains("<resources");
    }
     public static File copyFileFromAssetsAndGetFile(String fileName, Context context) throws IOException {
        File destinationFile = new File(context.getFilesDir(), fileName);
        if(!destinationFile.exists()) try(InputStream is = context.getAssets().open(fileName)) {
            copyFile(is, destinationFile);
        }
        return destinationFile;
    }
    
    private static final Object DEBUG_KEYSTORE_LOCK = new Object();
    private static volatile String sValidatedKeystorePath;
    private static volatile long sValidatedKeystoreSize = -1L;
    private static volatile long sValidatedKeystoreMtime = -1L;

    public static File getDebugKeystore(Context context) throws IOException {
        File destinationFile = new File(context.getFilesDir(), "debug.keystore");
        String path = destinationFile.getAbsolutePath();
        if (destinationFile.isFile()) {
            long len = destinationFile.length();
            long mtime = destinationFile.lastModified();
            if (len > 0 && path.equals(sValidatedKeystorePath)
                    && len == sValidatedKeystoreSize && mtime == sValidatedKeystoreMtime) {
                return destinationFile;
            }
        }
        synchronized (DEBUG_KEYSTORE_LOCK) {
            if (!destinationFile.exists() || !isDebugKeystoreValid(destinationFile)) {
                try (InputStream is = context.getAssets().open("debug.keystore")) {
                    copyFile(is, destinationFile);
                }
            }
            if (destinationFile.isFile()) {
                sValidatedKeystorePath = path;
                sValidatedKeystoreSize = destinationFile.length();
                sValidatedKeystoreMtime = destinationFile.lastModified();
            }
        }
        return destinationFile;
    }

    public static boolean isDebugKeystoreValid(File file) {
        if (file == null || !file.isFile()) return false;
        try (InputStream is = new FileInputStream(file)) {
            KeyStore ks = KeyStore.getInstance("JKS");
            ks.load(is, "android".toCharArray());
            return ks.size() > 0;
        } catch (Exception e) {
            return false;
        }
    }

    public static File getUnusedFile(File file) {
        int i = 0;
        while(file.exists()) {
            i++;
            String fileName = file.getName();
            String extension = FilenameUtils.getExtension(fileName);
            file = new File(file.getParentFile(), fileName.replace('.' + extension, "").replaceFirst("_\\d+$", "") + '_' + i + '.' + extension);
        }
        return file;
    }

    public static File getUnusedFile(String file) {
        return getUnusedFile(new File(file));
    }

    /** User-facing conflict naming styles for duplicate file operations. */
    public enum ConflictStyle {
        /** report_1.xlsx, report_2.xlsx … */
        UNDERSCORE,
        /** report (1).xlsx, report (2).xlsx … (legacy look) */
        PAREN,
        /** report_20261218_164930.xlsx; same-second clashes append _1. */
        TIMESTAMP
    }

    /**
     * Returns a sibling name of {@code name} that {@code exists} does not
     * know, formatted with the requested conflict style. The caller owns
     * the existence test so elevated and SAF listings keep working.
     */
    public static String getUnusedName(String name, ConflictStyle style,
            Predicate<String> exists) {
        if (!exists.test(name)) return name;
        String base;
        String dot;
        int dotAt = name.lastIndexOf('.');
        if (dotAt > 0) {
            base = name.substring(0, dotAt);
            dot = name.substring(dotAt);
        } else {
            // Covers extension-less names and dotfiles like .gitignore.
            base = name;
            dot = "";
        }
        if (style == ConflictStyle.TIMESTAMP) {
            String stamped = base + '_'
                    + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",
                            java.util.Locale.US).format(new java.util.Date()) + dot;
            if (!exists.test(stamped)) return stamped;
            for (int i = 1; i < 1000; i++) {
                String suffixed = base + '_' + new java.text.SimpleDateFormat(
                        "yyyyMMdd_HHmmss", java.util.Locale.US)
                        .format(new java.util.Date()) + '_' + i + dot;
                if (!exists.test(suffixed)) return suffixed;
            }
            // Do not return the clashing name. Use a nanotime suffix.
            for (;;) {
                String candidate = base + '_' + System.nanoTime() + dot;
                if (!exists.test(candidate)) return candidate;
            }
        }
        String separator = style == ConflictStyle.PAREN ? " (" : "_";
        String closer = style == ConflictStyle.PAREN ? ")" : "";
        for (int i = 1; i < 10000; i++) {
            String candidate = base + separator + i + closer + dot;
            if (!exists.test(candidate)) return candidate;
        }
        // Do not return the clashing name. Use a nanotime suffix.
        for (;;) {
            String candidate = base + separator + System.nanoTime() + closer + dot;
            if (!exists.test(candidate)) return candidate;
        }
    }

    public static void copyFolder(File src, File dest) throws IOException {
        copyFolder(src, dest, null);
    }

    /**
     * Recursive copy that reports every file it starts and every chunk it writes,
     * so a single walk can drive both the item counter and the byte rate.
     */
    public static void copyFolder(File src, File dest, TransferListener listener) throws IOException {
        ParallelCopyTree.copy(src, dest, listener);
    }

    public static OutputStream getOutputStream(String filepath) throws IOException {
        return getOutputStream(new File(filepath));
    }

    public static OutputStream getOutputStream(File file) throws IOException {
        try {
            return openOutputStream(file);
        } catch (IOException error) {
            if (!SharedStorageCompat.recoverDestination(file)) throw error;
            return openOutputStream(file);
        }
    }

    private static OutputStream openOutputStream(File file) throws IOException {
        return LegacyUtils.supportsFileChannel ?
        Files.newOutputStream(file.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)
                : new FileOutputStream(file);
    }

    /** Exclusive creation, with recovery for a file removed behind FUSE's back. */
    public static boolean createNewFile(File file) throws IOException {
        try {
            if (file.createNewFile()) return true;
            return SharedStorageCompat.recoverDestination(file);
        } catch (IOException error) {
            if (!SharedStorageCompat.recoverDestination(file)) throw error;
            return true;
        }
    }

    private static FileChannel openOutputChannel(File file) throws IOException {
        try {
            return FileChannel.open(file.toPath(), StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException error) {
            if (!SharedStorageCompat.recoverDestination(file)) throw error;
            return FileChannel.open(file.toPath(), StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
        }
    }

    /**
     * Human-readable diagnostics for a failed create/rename/delete on
     * {@code target}: existence/writability of the target and its parent, plus
     * a hint when the path sits on a removable (secondary) storage volume,
     * which Android only lets apps write through SAF or an elevated backend.
     */
    public static String describeWriteProblem(Context context, File target) {
        StringBuilder sb = new StringBuilder("Path: ").append(target.getAbsolutePath());
        try {
            sb.append("\nExists: ").append(target.exists());
            File parent = target.getParentFile();
            if (parent == null) {
                sb.append("\nParent: (none)");
            } else {
                sb.append("\nParent exists: ").append(parent.exists());
                sb.append("\nParent writable: ").append(parent.canWrite());
            }
            sb.append("\nElevated access available: ").append(PrivilegeManager.Files.fileOpsOn(context));
        } catch (Exception ignored) {
        }
        if (isOnSecondaryVolume(target)) {
            sb.append("\nThis is a removable storage volume (SD card). Android restricts writes there; try root/Shizuku access, or on Android 10 the system only allows SAF access to it.");
        }
        return sb.toString();
    }

    /** True for paths like /storage/0000-0000/... (removable/secondary volumes). */
    public static boolean isOnSecondaryVolume(File f) {
        try {
            String p = f.getAbsolutePath();
            if (!p.startsWith("/storage/")) return false;
            String rest = p.substring("/storage/".length());
            int slash = rest.indexOf('/');
            String vol = slash == -1 ? rest : rest.substring(0, slash);
            return vol.matches("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}");
        } catch (Exception e) {
            return false;
        }
    }

    public static void copyFile(File sourceFile, File destinationFile) throws IOException {
        copyFile(sourceFile, destinationFile, null);
    }

    /**
     * Copies {@code sourceFile} to {@code destinationFile}.
     *
     * <p>With a listener the transfer is chunked at {@value #TRANSFER_CHUNK} so
     * the caller gets a byte counter that actually moves during a large file;
     * without one the original single-shot path is kept untouched.
     */
    public static void copyFile(File sourceFile, File destinationFile, TransferListener listener) throws IOException {
        if (listener != null) {
            listener.onFile(sourceFile, destinationFile);
            listener.onFileSize(sourceFile.length());
        }
        if (sourceFile.getCanonicalFile().equals(destinationFile.getCanonicalFile())) {
            throw new IOException("Source and destination are the same file: " + sourceFile);
        }
        // FileChannel.transferTo delegates to sendfile(2) on Linux — the kernel
        // copies data without any user-space buffer, making this the fastest
        // possible file copy on Android internal and shared storage.
        if (LegacyUtils.supportsFileChannel) {
            if (destinationFile.exists() && Files.isSameFile(sourceFile.toPath(), destinationFile.toPath())) {
                throw new IOException("Source and destination are the same file: " + sourceFile);
            }
            boolean destinationOpened = false;
            try (FileChannel src = FileChannel.open(sourceFile.toPath(), StandardOpenOption.READ);
                 FileChannel dst = openOutputChannel(destinationFile)) {
                destinationOpened = true;
                FileChannelCopy.copy(src, dst, listener == null ? Long.MAX_VALUE : TRANSFER_CHUNK,
                        listener == null ? null : listener::checkpoint,
                        listener == null ? null : listener::onBytes);
            } catch (IOException | TransferCancelledException e) {
                // Do not leave a truncated file for the caller to mistake for a
                // successful copy. The source remains intact.
                if (destinationOpened) destinationFile.delete();
                throw e;
            }
            return;
        }
        try (InputStream is = getInputStream(sourceFile);
             OutputStream os = getOutputStream(destinationFile)) {
            copyFile(is, os, listener);
        }
    }

    /**
     * Copies {@code src} to {@code dst} and gives {@code dst} the modified time of
     * {@code src}. Backup copies (".bak") must carry the original file's mtime so
     * they still sort and read like the file they preserve.
     */
    public static void backupCopy(File src, File dst) throws IOException {
        long mtime = src.lastModified();
        copyFile(src, dst);
        if (mtime > 0) dst.setLastModified(mtime);
    }

    public static boolean backupOnce(File original) {
        try {
            if (original == null || !original.isFile()) return false;
            File bak = new File(original.getPath() + ".bak");
            if (bak.exists()) return true;
            backupCopy(original, bak);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void copyFile(File in, OutputStream os) throws IOException {
        try(InputStream is = getInputStream(in)) {
            copyFile(is, os);
        }
    }

    public static void copyFile(InputStream is, File destinationFile) throws IOException {
        try (OutputStream os = getOutputStream(destinationFile)) {
            copyFile(is, os);
        }
    }

    /** I/O buffer size: 64 KB gives good throughput on FUSE / shared storage. */
    private static final int IO_BUFFER_SIZE = 65536;

    /** Granularity of the reported transfer progress: 1 MB keeps the UI smooth. */
    private static final long TRANSFER_CHUNK = 1024L * 1024L;

    public static void copyFile(InputStream is, OutputStream os) throws IOException {
        // Pure Java loop: the platform android.os.FileUtils.copy shortcut
        // breaks JVM unit tests, which do not mock the android framework.
        // Semantics are identical to the platform copy.
        byte[] buffer = new byte[IO_BUFFER_SIZE];
        int length;
        while ((length = is.read(buffer)) > 0) os.write(buffer, 0, length);
    }

    /** Streaming copy that reports every chunk it writes. */
    public static void copyFile(InputStream is, OutputStream os, TransferListener listener) throws IOException {
        byte[] buffer = new byte[IO_BUFFER_SIZE];
        int length;
        while ((length = is.read(buffer)) > 0) {
            if (listener != null) listener.checkpoint();
            os.write(buffer, 0, length);
            if (listener != null) listener.onBytes(length);
        }
    }

    public static InputStream getInputStream(File file) throws IOException {
        if (file instanceof ShizukuFile) {
            file = PrivilegeManager.Shizuku.materialize(null, file);
        }
        if (file instanceof SafFile) {
            // Provider documents stream through the ContentResolver; a path
            // like "saf:..." has no java.io backing to open.
            return ((SafFile) file).openInput();
        }
        return LegacyUtils.supportsFileChannel ?
                Files.newInputStream(file.toPath(), StandardOpenOption.READ)
                : new FileInputStream(file);
    }

    public static InputStream getInputStream(String filePath) throws IOException {
        return getInputStream(new File(filePath));
    }

    public static File getUnusedFile(File appFolder, String name) {
        return getUnusedFile(new File(appFolder, name));
    }

    /**
     * Counts the files a copy, move, delete or compress will touch, so a
     * progress dialog can show a real total instead of a spinner.
     *
     * <p>The walk happens before any work starts, so it stops at {@code cap}
     * entries; without that a huge tree would cost more than the operation it
     * is measuring. The result is always at least one so the progress bar has a
     * usable maximum.
     */
    /**
     * One walk that yields both the file count and the byte size of the work, so
     * the progress dialog can show a real total and a remaining-bytes figure
     * without paying for two traversals of the same tree.
     *
     * <p>The count matches {@link #countFilesForProgress(Collection, int)} exactly
     * (a directory with children counts as 0, an empty one as 1) and stops at
     * {@code cap} entries. The result always reports at least one file so a
     * progress bar has a usable maximum.
     */
    public static Measure measure(Collection<File> roots, int cap) {
        Measure acc = new Measure();
        if (roots == null) {
            acc.files = 1;
            return acc;
        }
        for (File root : roots) {
            if (acc.files >= cap) break;
            measureInto(root, cap, acc);
        }
        if (acc.files < 1) acc.files = 1;
        return acc;
    }

    public static Measure measure(File root, int cap) {
        Measure acc = new Measure();
        measureInto(root, cap, acc);
        if (acc.files < 1) acc.files = 1;
        return acc;
    }

    private static void measureInto(File root, int cap, Measure acc) {
        if (root == null || acc.files >= cap) return;
        File[] children = root.listFiles();
        if (children == null || children.length == 0) {
            acc.files += 1;
            acc.bytes += safeLength(root);
            if (root.isDirectory()) acc.dirs += 1;
            return;
        }
        if (root.isDirectory()) acc.dirs += 1;
        for (File child : children) {
            if (acc.files >= cap) break;
            if (child.isDirectory()) {
                measureInto(child, cap, acc);
            } else {
                acc.files += 1;
                acc.bytes += safeLength(child);
            }
        }
    }

    /**
     * Deletes {@code root} recursively, reporting every entry as it goes so a
     * progress dialog gets a counter that actually moves.
     *
     * <p>{@code Util.deleteDir} removes a whole tree in one opaque call, which is
     * why a delete used to jump from 0% to 100%: the caller had nothing to
     * report in between. Here each unlink is its own step.
     *
     * <p>Symlinks are removed, never followed, so a link pointing outside the
     * tree cannot take its target with it.
     *
     * @return true when nothing of the tree is left behind
     */
    private static final ParallelDeleteTree.StatProvider ANDROID_STAT_PROVIDER = (file, outSize) -> {
        StructStat st = lstatSafe(file);
        if (st != null) {
            if (OsConstants.S_ISLNK(st.st_mode)) {
                if (outSize != null && outSize.length > 0) outSize[0] = 0L;
                return ParallelDeleteTree.StatProvider.TYPE_LINK;
            }
            if (OsConstants.S_ISDIR(st.st_mode)) {
                if (outSize != null && outSize.length > 0) outSize[0] = 0L;
                return ParallelDeleteTree.StatProvider.TYPE_DIR;
            }
            if (OsConstants.S_ISREG(st.st_mode)) {
                if (outSize != null && outSize.length > 0) outSize[0] = Math.max(0L, st.st_size);
                return ParallelDeleteTree.StatProvider.TYPE_FILE;
            }
            if (outSize != null && outSize.length > 0) outSize[0] = 0L;
            return ParallelDeleteTree.StatProvider.TYPE_UNKNOWN;
        }
        if (file.isDirectory()) {
            if (outSize != null && outSize.length > 0) outSize[0] = 0L;
            return ParallelDeleteTree.StatProvider.TYPE_DIR;
        }
        if (file.isFile()) {
            if (outSize != null && outSize.length > 0) outSize[0] = safeLength(file);
            return ParallelDeleteTree.StatProvider.TYPE_FILE;
        }
        if (outSize != null && outSize.length > 0) outSize[0] = 0L;
        return ParallelDeleteTree.StatProvider.TYPE_UNKNOWN;
    };

    private static ParallelDeleteTree.Callbacks deleteCallbacks(TransferListener listener) {
        if (listener == null) return null;
        return new ParallelDeleteTree.Callbacks() {
            @Override
            public void onDeleted(File file, long size) {
                listener.onFile(file, null);
                if (size > 0L) listener.onBytes(size);
            }

            @Override
            public void checkpoint() {
                listener.checkpoint();
            }
        };
    }

    public static boolean deleteTree(File root, TransferListener listener) {
        return ParallelDeleteTree.delete(root, ANDROID_STAT_PROVIDER, deleteCallbacks(listener), false);
    }

    /** Work-stealing parallel recursive delete for large directory trees (e.g. FUSE storage). */
    public static boolean deleteTreeParallel(File root, TransferListener listener) {
        return ParallelDeleteTree.delete(root, ANDROID_STAT_PROVIDER, deleteCallbacks(listener), true);
    }

    /** True if {@code dir} is a small flat directory better unlinked sequentially. */
    public static boolean isSmallFlatDir(File dir) {
        return ParallelDeleteTree.isSmallFlatDir(dir, ANDROID_STAT_PROVIDER);
    }

    private static StructStat lstatSafe(File f) {
        try {
            return Os.lstat(f.getAbsolutePath());
        } catch (Exception e) {
            return null;
        }
    }

    /** {@code st_mode} from lstat, or -1 when it cannot be read. */
    private static int lstatMode(File f) {
        StructStat st = lstatSafe(f);
        return st != null ? st.st_mode : -1;
    }

    /** True for a symbolic link; {@code File.isDirectory()} would follow it. */
    public static boolean isSymlink(File f) {
        if (f == null) return false;
        return OsConstants.S_ISLNK(lstatMode(f));
    }

    /**
     * Returns true when {@code a} and {@code b} name the same file.
     * Returns false when either argument is null.
     * The method compares canonical files when possible.
     * The method compares absolute files when a canonical call fails.
     */
    public static boolean sameFile(File a, File b) {
        if (a == null || b == null) return false;
        try {
            return a.getCanonicalFile().equals(b.getCanonicalFile());
        } catch (IOException e) {
            return a.getAbsoluteFile().equals(b.getAbsoluteFile());
        }
    }

    private static long safeLength(File f) {
        try {
            return f.isFile() ? f.length() : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    public static int countFilesForProgress(Collection<File> roots, int cap) {
        int total = 0;
        if (roots == null) return 1;
        for (File root : roots) {
            if (total >= cap) break;
            total += countFilesForProgress(root, cap - total);
        }
        return Math.max(1, total);
    }

    public static int countFilesForProgress(File root, int cap) {
        if (root == null) return 0;
        if (cap <= 0) return 0;
        File[] children = root.listFiles();
        if (children == null || children.length == 0) return 1;
        int total = 0;
        for (File child : children) {
            if (total >= cap) break;
            total += child.isDirectory() ? countFilesForProgress(child, cap - total) : 1;
        }
        return total;
    }

    /** Body verbatim from {@code feature/database/DatabaseRuntimeLibs.java} lines 662-666. */
    public static void deleteQuietly(File file) {
        if (file != null && file.exists() && !file.delete()) file.deleteOnExit();
    }
}
