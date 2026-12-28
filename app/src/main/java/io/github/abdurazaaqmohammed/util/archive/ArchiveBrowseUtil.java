package io.github.abdurazaaqmohammed.util.archive;

import io.github.abdurazaaqmohammed.util.io.FileUtils;

import io.github.abdurazaaqmohammed.util.archive.MpZstdInputStream;
import io.github.abdurazaaqmohammed.util.io.MultiFileSeekableByteChannel;
import io.github.abdurazaaqmohammed.util.archive.SplitArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;

import com.github.junrar.Archive;
import com.github.junrar.exception.RarException;
import com.github.junrar.rarfile.FileHeader;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.util.archive.payload.PayloadEntry;
import io.github.abdurazaaqmohammed.util.archive.payload.PayloadExtractor;
import io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser;
import org.apache.commons.compress.archivers.ar.ArArchiveEntry;
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream;
import org.apache.commons.compress.archivers.cpio.CpioArchiveEntry;
import org.apache.commons.compress.archivers.cpio.CpioArchiveInputStream;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.sevenz.SevenZMethod;
import org.apache.commons.compress.archivers.sevenz.SevenZMethodConfiguration;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.compress.compressors.lz4.FramedLZ4CompressorInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.InflaterInputStream;

/**
 * Format-generic read access to every archive type the panes can browse.
 *
 * The format is detected from the file's bytes (magic numbers, and a tar
 * header heuristic for the magic-less tar), never from the file name, so
 * "Open with → Archive viewer" works on any real archive even when its
 * extension is missing or wrong. Zip keeps flowing through {@link ZipCompat};
 * 7z, RAR, the tar family and the single-file compressors (gz/bz2/xz/zstd) are
 * read through commons-compress, junrar and the app's own vendored zstd
 * (app/src/main/cpp, built per ABI — zstd-jni has no Android natives and
 * aircompressor touches sun.misc.Unsafe fields Android lacks).
 * A gz/bz2/xz/zstd whose payload is a tar is
 * browsed as that tar, so mislabeled tar.gz archives still list real names.
 * Entry names are normalized to zip conventions everywhere: forward slashes
 * and a trailing slash on directories.
 */
public final class ArchiveBrowseUtil {

    /** Archive container kinds detectable from file content. */
    public enum ArchiveType {
        ZIP, SEVEN_Z, RAR, TAR, GZIP, BZIP2, XZ, ZSTD, BACKUP, PAYLOAD, CPIO, AR, LZ4,
        /** Not a recognizable archive (or one this build cannot list). */
        NONE
    }

    /** One raw archive entry; {@code path} ends with '/' when {@code isDirectory}. */
    public record RawEntry(String path, boolean isDirectory, long size, long lastModified) {
    }

    private static final int BUFFER_SIZE = 8192;
    private static final int TAR_BLOCK = 512;

    private ArchiveBrowseUtil() {
    }

    /**
     * Detects the archive container kind from the file's leading bytes. Never
     * throws; {@link ArchiveType#NONE} means "not a readable archive".
     */
    public static ArchiveType detectArchiveType(File file) {
        if (file == null || !file.isFile()) return ArchiveType.NONE;
        byte[] head = new byte[TAR_BLOCK];
        int n;
        try (InputStream in = FileUtils.getInputStream(file)) {
            n = readFully(in, head);
        } catch (Exception e) {
            return ArchiveType.NONE;
        }
        byte[] magic = head;
        if (n >= 4 && magic[0] == 'P' && magic[1] == 'K'
                && (magic[2] == 3 || magic[2] == 5 || magic[2] == 7)
                && (magic[3] == 4 || magic[3] == 6 || magic[3] == 8)) return ArchiveType.ZIP;
        if (n >= 6 && magic[0] == 0x37 && magic[1] == 0x7A && magic[2] == (byte) 0xBC
                && magic[3] == (byte) 0xAF && magic[4] == 0x27 && magic[5] == 0x1C)
            return ArchiveType.SEVEN_Z;
        if (n >= 6 && magic[0] == 'R' && magic[1] == 'a' && magic[2] == 'r'
                && magic[3] == '!' && magic[4] == 0x1A && magic[5] == 0x07) return ArchiveType.RAR;
        if (n >= 2 && magic[0] == 0x1F && magic[1] == (byte) 0x8B) return ArchiveType.GZIP;
        if (n >= 3 && magic[0] == 'B' && magic[1] == 'Z' && magic[2] == 'h') return ArchiveType.BZIP2;
        if (n >= 6 && magic[0] == (byte) 0xFD && magic[1] == 0x37 && magic[2] == 0x7A
                && magic[3] == 'X' && magic[4] == 'Z' && magic[5] == 0x00) return ArchiveType.XZ;
        if (n >= 4 && magic[0] == 0x28 && magic[1] == (byte) 0xB5 && magic[2] == 0x2F
                && magic[3] == (byte) 0xFD) return ArchiveType.ZSTD;
        if (n >= 4 && magic[0] == 0x04 && magic[1] == 0x22 && magic[2] == 0x4D
                && magic[3] == 0x18) return ArchiveType.LZ4;
        if (n >= 4 && magic[0] == 'C' && magic[1] == 'r' && magic[2] == 'A' && magic[3] == 'U')
            return ArchiveType.PAYLOAD;
        if (n >= 8 && magic[0] == '!' && magic[1] == '<' && magic[2] == 'a' && magic[3] == 'r'
                && magic[4] == 'c' && magic[5] == 'h' && magic[6] == '>' && magic[7] == '\n')
            return ArchiveType.AR;
        if (n >= 6 && magic[0] == '0' && magic[1] == '7' && magic[2] == '0' && magic[3] == '7'
                && magic[4] == '0' && (magic[5] == '1' || magic[5] == '2' || magic[5] == '7'))
            return ArchiveType.CPIO;
        ArchiveType type = looksLikeTar(head, n) ? ArchiveType.TAR : (n >= 14 && (new String(head, 0, Math.min(n, 64), StandardCharsets.US_ASCII).startsWith("MIUI BACKUP") || new String(head, 0, Math.min(n, 64), StandardCharsets.US_ASCII).startsWith("ANDROID BACKUP")) ? ArchiveType.BACKUP : ArchiveType.NONE);
        if (type != ArchiveType.NONE) return type;
        if (SplitArchiveUtil.isSplitArchive(file)) {
            File firstPart = SplitArchiveUtil.findFirstPart(file);
            if (firstPart != null && !firstPart.equals(file) && firstPart.exists()) {
                return detectArchiveType(firstPart);
            }
        }
        return ArchiveType.NONE;
    }

    /** True when the archive content can be listed in a pane. */
    public static boolean isBrowsable(File file) {
        return detectArchiveType(file) != ArchiveType.NONE;
    }

    /**
     * True when the file is a zip-family container whose entries can be edited
     * in place (zip4j) — zips, APKs and every other PK-prefixed container.
     */
    public static boolean isZipLike(File archive) {
        return detectArchiveType(archive) == ArchiveType.ZIP;
    }

    /**
     * Returns the parent directory prefix (with trailing '/') for an archive entry
     * path, or "" when the entry sits at archive root.
     */
    public static String parentDirOf(String entryPath) {
        if (entryPath == null || entryPath.isEmpty()) return "";
        String norm = entryPath.replace('\\', '/');
        while (norm.startsWith("/")) norm = norm.substring(1);
        while (norm.endsWith("/")) norm = norm.substring(0, norm.length() - 1);
        int slash = norm.lastIndexOf('/');
        return slash >= 0 ? norm.substring(0, slash + 1) : "";
    }

    /**
     * Returns the leaf entry name for an archive entry path, or "" when null/empty.
     */
    public static String entryNameOf(String entryPath) {
        if (entryPath == null || entryPath.isEmpty()) return "";
        String norm = entryPath.replace('\\', '/');
        while (norm.endsWith("/")) norm = norm.substring(0, norm.length() - 1);
        int slash = norm.lastIndexOf('/');
        return slash >= 0 ? norm.substring(slash + 1) : norm;
    }

    /** True when the leading bytes look like a tar archive block. */
    private static boolean looksLikeTar(byte[] head, int len) {
        if (len < TAR_BLOCK) return false;
        // POSIX ("ustar\0" + "00") and GNU ("ustar ", " \0") both spell ustar
        // at offset 257; v7 tars have no magic, so fall back to the checksum.
        if (head[257] == 'u' && head[258] == 's' && head[259] == 't'
                && head[260] == 'a' && head[261] == 'r') return true;
        if (head[0] == 0) return false;
        try {
            String chk = new String(head, 148, 8, StandardCharsets.ISO_8859_1).trim();
            if (chk.isEmpty() || !isOctal(chk)) return false;
            long stored = Long.parseLong(chk, 8);
            long sum = 0;
            for (int i = 0; i < TAR_BLOCK; i++)
                sum += (i >= 148 && i < 156) ? 0x20 : (head[i] & 0xFF);
            return sum == stored;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isOctal(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '7') return false;
        }
        return true;
    }

    private record CacheEntry(long lastModified, long length, List<RawEntry> entries, boolean encrypted) {}

    private record ListingResult(List<RawEntry> entries, boolean encrypted) {}

    private static final int MAX_CACHE_SIZE = 16;
    private static final Map<String, CacheEntry> entriesCache = Collections.synchronizedMap(
            new LinkedHashMap<String, CacheEntry>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
                    return size() > MAX_CACHE_SIZE;
                }
            }
    );

    public static void invalidateCache(File archive) {
        if (archive != null) {
            entriesCache.remove(archive.getAbsolutePath());
            ArchivePasswordSession.remove(archive);
        }
    }

    public static void clearCache() {
        entriesCache.clear();
        ArchivePasswordSession.clear();
    }

    /** Returns the cached session password for {@code archive}, or {@code null}. */
    @Nullable
    public static char[] getCachedPassword(File archive) {
        return ArchivePasswordSession.get(archive);
    }

    /** Caches a working password in memory for this archive version. */
    public static void putCachedPassword(File archive, @Nullable char[] password) {
        ArchivePasswordSession.put(archive, password);
    }

    /** Clears any cached password for {@code archive}. */
    public static void clearCachedPassword(File archive) {
        ArchivePasswordSession.remove(archive);
    }

    /** Every entry in the archive, directories marked by a trailing '/'. Cached in memory for instant browsing. */
    public static List<RawEntry> listEntries(File archive) throws IOException {
        return listEntries(archive, getCachedPassword(archive));
    }

    /** Lists entries in {@code archive} using {@code password} when headers are encrypted. */
    public static List<RawEntry> listEntries(File archive, @Nullable char[] password) throws IOException {
        if (archive == null || !archive.exists() || archive.length() == 0) {
            return new ArrayList<>();
        }
        String key = archive.getAbsolutePath();
        long mtime = archive.lastModified();
        long len = archive.length();
        CacheEntry ce = entriesCache.get(key);
        if (ce != null && ce.lastModified == mtime && ce.length == len) {
            return ce.entries;
        }
        ListingResult result = doListEntries(archive, password);
        entriesCache.put(key, new CacheEntry(mtime, len, result.entries, result.encrypted));
        return result.entries;
    }

    /**
     * Returns whether cached or inspected headers indicate {@code archive} contains encrypted entries.
     */
    public static boolean hasEncryptedEntries(File archive) {
        if (archive == null || !archive.exists() || archive.length() == 0) return false;
        CacheEntry ce = entriesCache.get(archive.getAbsolutePath());
        if (ce != null && ce.lastModified == archive.lastModified() && ce.length == archive.length()) {
            return ce.encrypted;
        }
        try {
            return ArchiveUtil.needsPassword(archive);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Verifies {@code password} against the first encrypted entry in {@code archive}.
     * Throws {@link ArchiveUtil.ArchivePasswordException} when incorrect.
     */
    public static void verifyPassword(File archive, @Nullable char[] password) throws IOException {
        if (archive == null || !archive.isFile()) throw new IOException("Not a file: " + archive);
        ArchiveType type = detectArchiveType(archive);
        if (type == ArchiveType.ZIP) {
            net.lingala.zip4j.model.FileHeader best = null;
            for (net.lingala.zip4j.model.FileHeader fh : ZipCompat.listHeaders(archive)) {
                if (fh.isDirectory() || !fh.isEncrypted()) continue;
                if (best == null
                        || (fh.getUncompressedSize() > 0 && best.getUncompressedSize() <= 0)
                        || (fh.getUncompressedSize() > 0 && fh.getUncompressedSize() < best.getUncompressedSize())) {
                    best = fh;
                }
            }
            if (best == null) return;
            try (InputStream in = ZipCompat.openEntry(archive, best.getFileName(), password)) {
                byte[] probe = new byte[4096];
                if (best.getUncompressedSize() <= 65536) {
                    while (in.read(probe) != -1) {
                        // Drain small encrypted entries so ZipCrypto CRC / AES MAC runs end-to-end.
                    }
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    in.read(probe);
                }
            } catch (IOException e) {
                if (ArchiveUtil.isPasswordError(e)) {
                    throw new ArchiveUtil.ArchivePasswordException(password != null && password.length > 0, e.getMessage(), e);
                }
                throw e;
            }
            return;
        }
        if (type == ArchiveType.SEVEN_Z) {
            try (SevenZFile sz = openSevenZ(archive, password)) {
                SevenZArchiveEntry entry;
                byte[] probe = new byte[64];
                while ((entry = sz.getNextEntry()) != null) {
                    if (!entry.isDirectory()) {
                        try {
                            //noinspection ResultOfMethodCallIgnored
                            sz.read(probe);
                        } catch (IOException | RuntimeException ex) {
                            throw wrapSevenZPasswordErrorIfNeeded(ex, password);
                        }
                        break;
                    }
                }
            }
            return;
        }
        if (type == ArchiveType.RAR) {
            try (Archive rar = openRarArchive(archive, password)) {
                for (FileHeader fh : rar.getFileHeaders()) {
                    if (!fh.isDirectory() && (fh.isEncrypted() || rar.isPasswordProtected())) {
                        try (InputStream in = rar.getInputStream(fh)) {
                            byte[] probe = new byte[64];
                            //noinspection ResultOfMethodCallIgnored
                            in.read(probe);
                        }
                        break;
                    }
                }
            } catch (RarException e) {
                if (isRarPasswordException(true, e)) {
                    throw new ArchiveUtil.ArchivePasswordException(password != null && password.length > 0,
                            "Wrong RAR password", e);
                }
                throw new IOException("Failed to verify RAR password", e);
            }
        }
    }

    private static ListingResult doListEntries(File archive, @Nullable char[] password) throws IOException {
        ArchiveType type = detectArchiveType(archive);
        switch (type) {
            case ZIP: {
                List<RawEntry> out = new ArrayList<>();
                boolean encrypted = false;
                for (net.lingala.zip4j.model.FileHeader fh : ZipCompat.listHeaders(archive)) {
                    if (fh.isEncrypted()) encrypted = true;
                    boolean dir = fh.isDirectory();
                    out.add(new RawEntry(normalizeDir(dir, fh.getFileName()), dir,
                            Math.max(0, fh.getUncompressedSize()),
                            Math.max(0, fh.getLastModifiedTime())));
                }
                return new ListingResult(out, encrypted);
            }
            case SEVEN_Z: {
                try (SevenZFile sz = openSevenZ(archive, password)) {
                    List<RawEntry> out = new ArrayList<>();
                    boolean encrypted = false;
                    for (SevenZArchiveEntry e : sz.getEntries()) {
                        if (!encrypted && e.getContentMethods() != null) {
                            for (SevenZMethodConfiguration mc : e.getContentMethods()) {
                                if (mc != null && mc.getMethod() == SevenZMethod.AES256SHA256) {
                                    encrypted = true;
                                    break;
                                }
                            }
                        }
                        String name = e.getName().replace('\\', '/');
                        if (name.isEmpty()) continue;
                        long mtime = e.getLastModifiedDate() != null ? e.getLastModifiedDate().getTime() : 0;
                        out.add(new RawEntry(normalizeDir(e.isDirectory(), name), e.isDirectory(),
                                Math.max(0, e.getSize()), mtime));
                    }
                    return new ListingResult(out, encrypted);
                }
            }
            case RAR:
                return listRarWithEncryptionFlag(archive, password);
            case TAR:
            case BACKUP:
                return new ListingResult(listTar(archive, type), false);
            case GZIP:
            case BZIP2:
            case XZ:
            case ZSTD:
            case LZ4: {
                // A compressor stream wrapping a tar is browsed as that tar, so
                // mislabeled .tar.gz archives list the tar's real entry names.
                if (isTarPayload(archive, type)) return new ListingResult(listTar(archive, type), false);
                return new ListingResult(listSingleCompressed(archive, type), false);
            }
            case PAYLOAD:
                return new ListingResult(listPayload(archive), false);
            case CPIO:
                return new ListingResult(listCpio(archive), false);
            case AR:
                return new ListingResult(listAr(archive), false);
            default:
                throw new IOException("Unsupported archive format: " + archive.getName());
        }
    }

    private static List<RawEntry> listPayload(File archive) throws IOException {
        PayloadParser.PayloadInfo info = PayloadParser.parse(archive);
        List<RawEntry> out = new ArrayList<>(info.partitions.size());
        for (PayloadEntry pe : info.partitions) {
            out.add(new RawEntry(pe.getFileName(), false, Math.max(0, pe.size), archive.lastModified()));
        }
        return out;
    }

    private static List<RawEntry> listCpio(File archive) throws IOException {
        try (CpioArchiveInputStream cpio = new CpioArchiveInputStream(new BufferedInputStream(new FileInputStream(archive)))) {
            List<RawEntry> out = new ArrayList<>();
            CpioArchiveEntry e;
            while ((e = cpio.getNextEntry()) != null) {
                String name = e.getName().replace('\\', '/');
                if (name.isEmpty() || "TRAILER!!!".equals(name) || stripSlash(name).isEmpty()) continue;
                long mtime = e.getTime() > 0 ? e.getTime() * 1000 : 0;
                out.add(new RawEntry(normalizeDir(e.isDirectory(), name), e.isDirectory(),
                        Math.max(0, e.getSize()), mtime));
            }
            return out;
        }
    }

    private static List<RawEntry> listAr(File archive) throws IOException {
        try (ArArchiveInputStream ar = new ArArchiveInputStream(new BufferedInputStream(new FileInputStream(archive)))) {
            List<RawEntry> out = new ArrayList<>();
            ArArchiveEntry e;
            while ((e = ar.getNextEntry()) != null) {
                String name = e.getName().replace('\\', '/').trim();
                if (name.isEmpty() || stripSlash(name).isEmpty()) continue;
                long mtime = e.getLastModified() > 0 ? e.getLastModified() * 1000 : 0;
                out.add(new RawEntry(normalizeDir(e.isDirectory(), name), e.isDirectory(),
                        Math.max(0, e.getSize()), mtime));
            }
            return out;
        }
    }

    /** True when the entry file name looks like an Android OTA payload image. */
    public static boolean isPayloadFileName(String name) {
        if (name == null || name.isEmpty()) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return "payload.bin".equals(lower)
                || lower.endsWith(".payload")
                || (lower.endsWith(".bin") && lower.contains("payload"));
    }

    /**
     * Splits a nested payload path inside a ZIP (e.g. {@code "ota/payload.bin/boot.img"} or
     * {@code "firmware_payload.bin"}) into {@code {payloadZipPath, innerPartitionName}}, or returns
     * {@code null} when no segment matches an OTA payload file name.
     */
    @Nullable
    public static String[] splitNestedPayloadPath(String entryPath) {
        if (entryPath == null || entryPath.isEmpty()) return null;
        String clean = entryPath.replace('\\', '/');
        while (clean.startsWith("/")) clean = clean.substring(1);
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        if (clean.isEmpty()) return null;
        int start = 0;
        int len = clean.length();
        while (start <= len) {
            int slash = clean.indexOf('/', start);
            String seg = slash == -1 ? clean.substring(start) : clean.substring(start, slash);
            if (isPayloadFileName(seg)) {
                String payloadPath = slash == -1 ? clean : clean.substring(0, slash);
                String inner = slash == -1 ? "" : clean.substring(slash + 1);
                return new String[]{payloadPath, inner};
            }
            if (slash == -1) break;
            start = slash + 1;
        }
        return null;
    }

    /**
     * Opens one entry for reading. The returned stream owns whatever archive
     * handle backs it and closes it when closed.
     */
    public static InputStream openEntry(File archive, String entryPath) throws IOException {
        return openEntry(archive, entryPath, getCachedPassword(archive));
    }

    /**
     * Opens one entry for reading using an optional {@code password}. The returned
     * stream owns whatever archive handle backs it and closes it when closed.
     */
    public static InputStream openEntry(File archive, String entryPath, @Nullable char[] password) throws IOException {
        ArchiveType type = detectArchiveType(archive);
        String want = stripSlash(normalize(entryPath));
        switch (type) {
            case ZIP: {
                String[] nested = splitNestedPayloadPath(entryPath);
                if (nested != null && !nested[1].isEmpty()) {
                    File tmp = File.createTempFile("mp_payload_entry_", ".img");
                    try {
                        extractEntry(archive, entryPath, tmp, password);
                        return new DeletingFileInputStream(tmp);
                    } catch (IOException | RuntimeException e) {
                        //noinspection ResultOfMethodCallIgnored
                        tmp.delete();
                        throw e;
                    }
                }
                return ZipCompat.openEntry(archive, entryPath, password);
            }
            case SEVEN_Z: {
                SevenZFile sz = openSevenZ(archive, password);
                try {
                    for (SevenZArchiveEntry e : sz.getEntries()) {
                        if (!stripSlash(normalize(e.getName())).equals(want)) continue;
                        if (e.isDirectory()) break;
                        return closeWith(sz, sz.getInputStream(e));
                    }
                } catch (IOException | RuntimeException e) {
                    closeQuietly(sz);
                    throw wrapSevenZPasswordErrorIfNeeded(e, password);
                }
                closeQuietly(sz);
                throw new IOException("Entry not found: " + entryPath);
            }
            case RAR: {
                // junrar only decodes into an OutputStream, so stage the entry in a
                // temp file and stream from that; the file deletes itself on close.
                File tmp = File.createTempFile("mp_rar_entry_", ".tmp");
                try {
                    extractRarEntry(archive, want, tmp, password);
                    return new DeletingFileInputStream(tmp);
                } catch (IOException | RuntimeException e) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    throw e;
                }
            }
            case TAR:
            case BACKUP:
                return openTarEntry(archive, type, want, entryPath);
            case GZIP:
            case BZIP2:
            case XZ:
            case ZSTD:
            case LZ4:
                if (isTarPayload(archive, type)) return openTarEntry(archive, type, want, entryPath);
                return openSingleCompressed(archive, type);
            case PAYLOAD: {
                File tmp = File.createTempFile("mp_payload_entry_", ".img");
                try {
                    extractEntry(archive, entryPath, tmp);
                    return new DeletingFileInputStream(tmp);
                } catch (IOException | RuntimeException e) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    throw e;
                }
            }
            case CPIO:
                return openCpioEntry(archive, want, entryPath);
            case AR:
                return openArEntry(archive, want, entryPath);
            default:
                throw new IOException("Unsupported archive format: " + archive.getName());
        }
    }

    private static InputStream openCpioEntry(File archive, String want, String originalPath) throws IOException {
        CpioArchiveInputStream cpio = new CpioArchiveInputStream(new BufferedInputStream(new FileInputStream(archive)));
        try {
            CpioArchiveEntry e;
            while ((e = cpio.getNextEntry()) != null) {
                if (!stripSlash(normalize(e.getName())).equals(want)) continue;
                if (e.isDirectory()) break;
                return cpio;
            }
        } catch (IOException | RuntimeException e) {
            closeQuietly(cpio);
            throw e;
        }
        closeQuietly(cpio);
        throw new IOException("Entry not found: " + originalPath);
    }

    private static InputStream openArEntry(File archive, String want, String originalPath) throws IOException {
        ArArchiveInputStream ar = new ArArchiveInputStream(new BufferedInputStream(new FileInputStream(archive)));
        try {
            ArArchiveEntry e;
            while ((e = ar.getNextEntry()) != null) {
                if (!stripSlash(normalize(e.getName().trim())).equals(want)) continue;
                if (e.isDirectory()) break;
                return ar;
            }
        } catch (IOException | RuntimeException e) {
            closeQuietly(ar);
            throw e;
        }
        closeQuietly(ar);
        throw new IOException("Entry not found: " + originalPath);
    }

    /** Extracts one entry into {@code outFile}, restoring its stored mtime. */
    public static void extractEntry(File archive, String entryPath, File outFile) throws IOException {
        extractEntry(archive, entryPath, outFile, getCachedPassword(archive));
    }

    /** Extracts one entry into {@code outFile} using an optional password, restoring its mtime. */
    public static void extractEntry(File archive, String entryPath, File outFile, @Nullable char[] password) throws IOException {
        ArchiveType type = detectArchiveType(archive);
        if (type == ArchiveType.ZIP) {
            String[] nested = splitNestedPayloadPath(entryPath);
            if (nested != null && !nested[1].isEmpty()) {
                extractNestedPayloadEntry(archive, nested[0], nested[1], outFile, password);
                return;
            }
            ZipCompat.extractEntry(archive, entryPath, outFile, password);
            return;
        }
        String want = stripSlash(normalize(entryPath));
        File parent = outFile.getParentFile();
        if (parent != null) //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        switch (type) {
            case SEVEN_Z: {
                try (SevenZFile sz = openSevenZ(archive, password)) {
                    for (SevenZArchiveEntry e : sz.getEntries()) {
                        if (!stripSlash(normalize(e.getName())).equals(want)) continue;
                        if (e.isDirectory()) {
                            //noinspection ResultOfMethodCallIgnored
                            outFile.mkdirs();
                            return;
                        }
                        try (InputStream in = sz.getInputStream(e); OutputStream os = new FileOutputStream(outFile)) {
                            copy(in, os);
                        } catch (IOException | RuntimeException ex) {
                            //noinspection ResultOfMethodCallIgnored
                            outFile.delete();
                            throw wrapSevenZPasswordErrorIfNeeded(ex, password);
                        }
                        if (e.getLastModifiedDate() != null) outFile.setLastModified(e.getLastModifiedDate().getTime());
                        return;
                    }
                }
                throw new IOException("Entry not found: " + entryPath);
            }
            case RAR:
                extractRarEntry(archive, want, outFile, password);
                return;
            case TAR:
            case BACKUP: {
                if (extractTarEntry(archive, type, want, outFile)) return;
                break;
            }
            case GZIP:
            case BZIP2:
            case XZ:
            case ZSTD:
            case LZ4: {
                if (isTarPayload(archive, type)) {
                    if (extractTarEntry(archive, type, want, outFile)) return;
                    break;
                }
                try (InputStream in = openSingleCompressed(archive, type); OutputStream os = new FileOutputStream(outFile)) {
                    copy(in, os);
                }
                return;
            }
            case PAYLOAD: {
                PayloadParser.PayloadInfo info = PayloadParser.parse(archive);
                for (PayloadEntry pe : info.partitions) {
                    if (pe.getFileName().equalsIgnoreCase(want) || pe.name.equalsIgnoreCase(want)) {
                        PayloadExtractor.extractPartitionToFile(archive, info, pe, outFile, null);
                        return;
                    }
                }
                throw new IOException("Partition not found in payload: " + entryPath);
            }
            case CPIO: {
                if (extractCpioEntry(archive, want, outFile)) return;
                break;
            }
            case AR: {
                if (extractArEntry(archive, want, outFile)) return;
                break;
            }
            default:
                throw new IOException("Unsupported archive format: " + archive.getName());
        }
        throw new IOException("Entry not found: " + entryPath);
    }

    public static void extractNestedPayloadEntry(File zipFile, String payloadZipPath, String partitionName, File outFile) throws IOException {
        extractNestedPayloadEntry(zipFile, payloadZipPath, partitionName, outFile, null);
    }

    public static void extractNestedPayloadEntry(File zipFile, String payloadZipPath, String partitionName,
                                                 File outFile, @Nullable char[] password) throws IOException {
        String cleanZipPath = payloadZipPath.replace('\\', '/');
        while (cleanZipPath.startsWith("/")) cleanZipPath = cleanZipPath.substring(1);
        String cacheKey = zipFile.getAbsolutePath() + "!" + cleanZipPath + ":" + zipFile.lastModified() + ":" + zipFile.length();
        PayloadParser.PayloadInfo info = PayloadParser.getCached(cacheKey);
        if (info == null) {
            try (InputStream in = ZipCompat.openEntry(zipFile, cleanZipPath, password)) {
                info = PayloadParser.parse(in, zipFile);
                PayloadParser.putCached(cacheKey, info);
            }
        }
        String want = stripSlash(normalize(partitionName));
        for (PayloadEntry pe : info.partitions) {
            if (pe.getFileName().equalsIgnoreCase(want) || pe.name.equalsIgnoreCase(want)) {
                PayloadExtractor.extractPartitionFromZip(zipFile, cleanZipPath, info, pe, outFile, null);
                return;
            }
        }
        throw new IOException("Partition " + partitionName + " not found in nested payload " + payloadZipPath);
    }

    /**
     * Extracts multiple requested entries from {@code archive}, scanning solid RAR/7z
     * archives in a single pass instead of re-opening per entry.
     */
    public static void extractEntries(File archive, Map<String, File> targetsByEntryPath,
                                      @Nullable char[] password,
                                      @Nullable FileUtils.TransferListener listener) throws IOException {
        if (targetsByEntryPath == null || targetsByEntryPath.isEmpty()) return;
        ArchiveType type = detectArchiveType(archive);
        if (type == ArchiveType.RAR) {
            extractRarEntries(archive, normalizeTargets(targetsByEntryPath), password, listener);
            return;
        }
        if (type == ArchiveType.SEVEN_Z) {
            extractSevenZEntries(archive, normalizeTargets(targetsByEntryPath), password, listener);
            return;
        }
        for (Map.Entry<String, File> item : targetsByEntryPath.entrySet()) {
            if (listener != null) listener.checkpoint();
            File target = item.getValue();
            if (listener != null) listener.onFile(archive, target);
            extractEntry(archive, item.getKey(), target, password);
            if (listener != null && target.isFile()) listener.onBytes(Math.max(0L, target.length()));
        }
    }

    private static Map<String, File> normalizeTargets(Map<String, File> rawTargets) {
        Map<String, File> map = new HashMap<>(rawTargets.size());
        for (Map.Entry<String, File> e : rawTargets.entrySet()) {
            map.put(stripSlash(normalize(e.getKey())), e.getValue());
        }
        return map;
    }

    private static void extractSevenZEntries(File archive, Map<String, File> wantMap,
                                             @Nullable char[] password,
                                             @Nullable FileUtils.TransferListener listener) throws IOException {
        int remaining = wantMap.size();
        try (SevenZFile sz = openSevenZ(archive, password)) {
            for (SevenZArchiveEntry e : sz.getEntries()) {
                if (listener != null) listener.checkpoint();
                String key = stripSlash(normalize(e.getName()));
                File outFile = wantMap.get(key);
                if (outFile == null) continue;
                File parent = outFile.getParentFile();
                if (parent != null) //noinspection ResultOfMethodCallIgnored
                    parent.mkdirs();
                if (e.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    outFile.mkdirs();
                } else {
                    if (listener != null) listener.onFile(archive, outFile);
                    try (InputStream in = sz.getInputStream(e); OutputStream os = new FileOutputStream(outFile)) {
                        copy(in, os);
                        if (listener != null) listener.onBytes(Math.max(0L, e.getSize()));
                    } catch (IOException | RuntimeException ex) {
                        //noinspection ResultOfMethodCallIgnored
                        outFile.delete();
                        throw wrapSevenZPasswordErrorIfNeeded(ex, password);
                    }
                    if (e.getLastModifiedDate() != null) {
                        //noinspection ResultOfMethodCallIgnored
                        outFile.setLastModified(e.getLastModifiedDate().getTime());
                    }
                }
                if (--remaining == 0) break;
            }
        }
    }

    static IOException wrapSevenZPasswordErrorIfNeeded(Exception e, @Nullable char[] password) {
        if (ArchiveUtil.isPasswordError(e)) {
            return e instanceof IOException ? (IOException) e : new IOException(e);
        }
        if (password != null && password.length > 0) {
            return new ArchiveUtil.ArchivePasswordException(true, "Failed to decrypt 7z entry", e);
        }
        return e instanceof IOException ? (IOException) e : new IOException(e);
    }

    private static boolean extractCpioEntry(File archive, String want, File outFile) throws IOException {
        try (CpioArchiveInputStream cpio = new CpioArchiveInputStream(new BufferedInputStream(new FileInputStream(archive)))) {
            CpioArchiveEntry e;
            while ((e = cpio.getNextEntry()) != null) {
                if (!stripSlash(normalize(e.getName())).equals(want)) continue;
                if (e.isDirectory()) {
                    outFile.mkdirs();
                    return true;
                }
                try (OutputStream os = new FileOutputStream(outFile)) {
                    copy(cpio, os);
                }
                if (e.getTime() > 0) outFile.setLastModified(e.getTime() * 1000);
                return true;
            }
        }
        return false;
    }

    private static boolean extractArEntry(File archive, String want, File outFile) throws IOException {
        try (ArArchiveInputStream ar = new ArArchiveInputStream(new BufferedInputStream(new FileInputStream(archive)))) {
            ArArchiveEntry e;
            while ((e = ar.getNextEntry()) != null) {
                if (!stripSlash(normalize(e.getName().trim())).equals(want)) continue;
                if (e.isDirectory()) {
                    outFile.mkdirs();
                    return true;
                }
                try (OutputStream os = new FileOutputStream(outFile)) {
                    copy(ar, os);
                }
                if (e.getLastModified() > 0) outFile.setLastModified(e.getLastModified() * 1000);
                return true;
            }
        }
        return false;
    }

    /** CRC-32 of one entry's uncompressed bytes, or -1 when it cannot be read. */
    public static long entryCrc32(File archive, String entryPath) {
        try (InputStream in = openEntry(archive, entryPath)) {
            CRC32 crc = new CRC32();
            byte[] buf = new byte[BUFFER_SIZE];
            int n;
            while ((n = in.read(buf)) != -1) crc.update(buf, 0, n);
            return crc.getValue();
        } catch (Exception e) {
            return -1L;
        }
    }

    /**
     * True when the payload inside a gz/bz2/xz/zstd starts with a tar header,
     * i.e. the file is a compressed tar regardless of its name.
     */
    public static boolean isTarPayload(File archive, ArchiveType wrapper) {
        try (InputStream in = openSingleCompressed(archive, wrapper)) {
            byte[] head = new byte[TAR_BLOCK];
            return readFully(in, head) == TAR_BLOCK && looksLikeTar(head, TAR_BLOCK);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Workaround for Apache Commons Compress upstream bug:
     * When a GNU long-name entry ('L') or long-link entry ('K') happens to have
     * a name in its tar header ending with '/', Commons Compress's isDirectory()
     * returns true, which causes read() to return -1 without reading the long name
     * data. The unread data is then parsed as the next header, causing
     * "IOException: Corrupted TAR archive".
     * Overriding getLongNameData() to normalize the header name prevents this.
     */
    public static class MpTarArchiveInputStream extends TarArchiveInputStream {
        public MpTarArchiveInputStream(InputStream is) {
            super(is);
        }

        @Override
        protected byte[] getLongNameData() throws IOException {
            TarArchiveEntry cur = getCurrentEntry();
            if (cur != null && cur.getName() != null && cur.getName().endsWith("/")) {
                cur.setName("././@LongLink");
            }
            return super.getLongNameData();
        }
    }

    private static List<RawEntry> listTar(File archive, ArchiveType wrapper) throws IOException {
        try (MpTarArchiveInputStream tar = new MpTarArchiveInputStream(openTar(archive, wrapper))) {
            List<RawEntry> out = new ArrayList<>();
            TarArchiveEntry e;
            while ((e = tar.getNextTarEntry()) != null) {
                String name = e.getName().replace('\\', '/');
                if (name.isEmpty()) continue;
                // "tar cf x.tar ." stores a "./" root marker; normalize()
                // turns it into "/" which is not a real child of the root.
                if (stripSlash(name).isEmpty()) continue;
                long mtime = e.getLastModifiedDate() != null ? e.getLastModifiedDate().getTime() : 0;
                out.add(new RawEntry(normalizeDir(e.isDirectory(), name), e.isDirectory(),
                        Math.max(0, e.getSize()), mtime));
            }
            return out;
        }
    }

    /** Scans a (possibly compressed) tar for one entry and copies it out. */
    private static boolean extractTarEntry(File archive, ArchiveType wrapper, String want, File outFile) throws IOException {
        try (MpTarArchiveInputStream tar = new MpTarArchiveInputStream(openTar(archive, wrapper))) {
            TarArchiveEntry e;
            while ((e = tar.getNextTarEntry()) != null) {
                if (!stripSlash(normalize(e.getName())).equals(want)) continue;
                if (e.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    outFile.mkdirs();
                    return true;
                }
                try (OutputStream os = new FileOutputStream(outFile)) {
                    copy(tar, os);
                }
                if (e.getLastModifiedDate() != null) outFile.setLastModified(e.getLastModifiedDate().getTime());
                return true;
            }
        }
        return false;
    }

    /** Positions a (possibly compressed) tar on one entry and returns it open. */
    private static InputStream openTarEntry(File archive, ArchiveType wrapper, String want, String originalPath) throws IOException {
        MpTarArchiveInputStream tar = new MpTarArchiveInputStream(openTar(archive, wrapper));
        try {
            TarArchiveEntry e;
            while ((e = tar.getNextTarEntry()) != null) {
                if (!stripSlash(normalize(e.getName())).equals(want)) continue;
                if (e.isDirectory()) break;
                return tar;
            }
        } catch (IOException | RuntimeException e) {
            closeQuietly(tar);
            throw e;
        }
        closeQuietly(tar);
        throw new IOException("Entry not found: " + originalPath);
    }

    /**
     * Opens the (optionally decompressed) byte stream of a tar archive. The
     * caller wraps the result in {@link TarArchiveInputStream} itself.
     */
    public static InputStream openTar(File archive, ArchiveType wrapper) throws IOException {
        if (wrapper == ArchiveType.BACKUP) {
            InputStream raw = new BufferedInputStream(new FileInputStream(archive));
            try {
                String line = readAsciiLine(raw);
                if (line == null) {
                    raw.close();
                    throw new IOException("Empty backup archive: " + archive.getName());
                }
                line = line.trim();
                if (line.startsWith("MIUI BACKUP")) {
                    boolean foundAndroidBackup = false;
                    for (int i = 0; i < 20; i++) {
                        line = readAsciiLine(raw);
                        if (line == null) break;
                        if (line.trim().startsWith("ANDROID BACKUP")) {
                            foundAndroidBackup = true;
                            break;
                        }
                    }
                    if (!foundAndroidBackup) {
                        raw.close();
                        throw new IOException("Invalid MIUI backup format: missing ANDROID BACKUP section");
                    }
                } else if (!line.startsWith("ANDROID BACKUP")) {
                    raw.close();
                    throw new IOException("Not an Android or MIUI backup: " + line);
                }
                String versionStr = readAsciiLine(raw);
                String compressionStr = readAsciiLine(raw);
                String encryptionStr = readAsciiLine(raw);
                if (encryptionStr != null && !"none".equalsIgnoreCase(encryptionStr.trim())) {
                    raw.close();
                    throw new IOException("Encrypted backups (" + encryptionStr + ") are not supported");
                }
                boolean isCompressed = compressionStr != null &&
                        !"0".equals(compressionStr.trim()) &&
                        !"none".equalsIgnoreCase(compressionStr.trim());
                return isCompressed ? new InflaterInputStream(raw) : raw;
            } catch (IOException e) {
                closeQuietly(raw);
                throw e;
            }
        }
        InputStream raw = new FileInputStream(archive);
        try {
            if (wrapper == ArchiveType.GZIP) return new GzipCompressorInputStream(raw, true);
            if (wrapper == ArchiveType.BZIP2) return new BZip2CompressorInputStream(raw, true);
            if (wrapper == ArchiveType.XZ) return new XZCompressorInputStream(raw, true);
            // The app's zstd stream closes the underlying stream too.
            if (wrapper == ArchiveType.ZSTD) return new MpZstdInputStream(raw);
            if (wrapper == ArchiveType.LZ4) return new FramedLZ4CompressorInputStream(raw, true);
            return raw;
        } catch (IOException e) {
            closeQuietly(raw);
            throw e;
        }
    }

    static String readAsciiLine(InputStream is) throws IOException {
        // header lines are short; a corrupt file with no newline would grow
        // the builder over the whole stream before hitting EOF
        StringBuilder sb = new StringBuilder();
        int b;
        while ((b = is.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') sb.append((char) b);
            if (sb.length() > 4096) {
                throw new IOException("Header line exceeds 4096 bytes, not a valid backup archive");
            }
        }
        return sb.length() == 0 && b == -1 ? null : sb.toString();
    }

    static Archive openRarArchive(File archive, @Nullable char[] password) throws IOException, RarException {
        String passStr = (password == null || password.length == 0) ? null : new String(password);
        File first = SplitArchiveUtil.findFirstPart(archive);
        if (first != null && SplitArchiveUtil.isRarSplit(first)) {
            return new Archive(new com.github.junrar.volume.FileVolumeManager(first), null, passStr);
        }
        return passStr == null ? new Archive(archive) : new Archive(archive, passStr);
    }

    static boolean isRarPasswordException(boolean encryptedEntry, RarException e) {
        if (ArchiveUtil.isPasswordError(e)) return true;
        if (!encryptedEntry) return false;
        if (e.getClass().getSimpleName().contains("Crc")) return true;
        String msg = e.getMessage();
        if (msg == null) return false;
        String lower = msg.toLowerCase(Locale.ROOT);
        return lower.contains("password") || lower.contains("crc") || lower.contains("decrypt");
    }

    private static ListingResult listRarWithEncryptionFlag(File archive, @Nullable char[] password) throws IOException {
        try (Archive rar = openRarArchive(archive, password)) {
            List<RawEntry> out = new ArrayList<>();
            boolean encrypted = rar.isPasswordProtected();
            for (FileHeader fh : rar.getFileHeaders()) {
                if (fh.isEncrypted()) encrypted = true;
                String name = fh.getFileName().replace('\\', '/');
                if (name.isEmpty()) continue;
                long mtime = fh.getMTime() != null ? fh.getMTime().getTime() : 0;
                out.add(new RawEntry(normalizeDir(fh.isDirectory(), name), fh.isDirectory(),
                        Math.max(0, fh.getUnpSize()), mtime));
            }
            return new ListingResult(out, encrypted);
        } catch (RarException e) {
            if (ArchiveUtil.isPasswordError(e)) {
                throw new ArchiveUtil.ArchivePasswordException(
                        password != null && password.length > 0,
                        "Failed to read RAR archive: " + archive.getName(), e);
            }
            throw new IOException("Failed to read RAR archive: " + archive.getName(), e);
        }
    }

    private static void extractRarEntry(File archive, String want, File outFile, @Nullable char[] password) throws IOException {
        Map<String, File> single = Collections.singletonMap(want, outFile);
        if (!extractRarEntries(archive, single, password, null)) {
            throw new IOException("Entry not found: " + want);
        }
    }

    private static boolean extractRarEntries(File archive, Map<String, File> wantMap,
                                             @Nullable char[] password,
                                             @Nullable FileUtils.TransferListener listener) throws IOException {
        boolean encryptedSeen = false;
        boolean matchedAny = false;
        int remaining = wantMap.size();
        try (Archive rar = openRarArchive(archive, password)) {
            for (FileHeader fh : rar.getFileHeaders()) {
                if (listener != null) listener.checkpoint();
                String key = stripSlash(normalize(fh.getFileName()));
                File outFile = wantMap.get(key);
                if (outFile == null) continue;
                matchedAny = true;
                File parent = outFile.getParentFile();
                if (parent != null) //noinspection ResultOfMethodCallIgnored
                    parent.mkdirs();
                if (fh.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    outFile.mkdirs();
                } else {
                    if (fh.isEncrypted() || rar.isPasswordProtected()) {
                        encryptedSeen = true;
                        if (password == null || password.length == 0) {
                            throw new ArchiveUtil.ArchivePasswordException(false,
                                    "RAR archive requires password: " + archive.getName());
                        }
                    }
                    if (listener != null) listener.onFile(archive, outFile);
                    try (OutputStream os = new FileOutputStream(outFile)) {
                        rar.extractFile(fh, os);
                        if (listener != null) listener.onBytes(Math.max(0L, fh.getFullUnpackSize()));
                    } catch (Throwable extractErr) {
                        //noinspection ResultOfMethodCallIgnored
                        outFile.delete();
                        throw extractErr;
                    }
                    if (fh.getMTime() != null) {
                        //noinspection ResultOfMethodCallIgnored
                        outFile.setLastModified(fh.getMTime().getTime());
                    }
                }
                if (--remaining == 0) break;
            }
            return matchedAny;
        } catch (RarException e) {
            if (isRarPasswordException(encryptedSeen, e)) {
                throw new ArchiveUtil.ArchivePasswordException(
                        password != null && password.length > 0,
                        "Failed to read RAR archive: " + archive.getName(), e);
            }
            throw new IOException("Failed to read RAR archive: " + archive.getName(), e);
        }
    }

    /**
     * A bare gz/bz2/xz holds exactly one unnamed payload. gzip stores the
     * original file name in its header, so that is used when present; the
     * archive's own name minus a known compressor extension is the fallback.
     */
    private static List<RawEntry> listSingleCompressed(File archive, ArchiveType type) throws IOException {
        String name = null;
        if (type == ArchiveType.GZIP) name = gzipStoredFileName(archive);
        if (name == null) name = stripCompressorExtension(archive.getName());
        long size = 0;
        long mtime = 0;
        if (type == ArchiveType.GZIP) {
            long len = archive.length();
            if (len >= 18) {
                try (RandomAccessFile raf = new RandomAccessFile(archive, "r")) {
                    byte[] head = new byte[8];
                    raf.readFully(head);
                    mtime = u4le(head, 4);
                    byte[] tail = new byte[4];
                    raf.seek(len - 4);
                    raf.readFully(tail);
                    size = u4le(tail, 0);
                }
            }
        }
        List<RawEntry> out = new ArrayList<>(1);
        out.add(new RawEntry(name, false, size, mtime));
        return out;
    }

    /** Opens the decompressed payload stream of a bare gz/bz2/xz file. */
    public static InputStream openSingleCompressed(File archive, ArchiveType type) throws IOException {
        InputStream raw = new FileInputStream(archive);
        try {
            if (type == ArchiveType.GZIP) return new GzipCompressorInputStream(raw, true);
            if (type == ArchiveType.BZIP2) return new BZip2CompressorInputStream(raw, true);
            if (type == ArchiveType.ZSTD) return new MpZstdInputStream(raw);
            if (type == ArchiveType.LZ4) return new FramedLZ4CompressorInputStream(raw, true);
            return new XZCompressorInputStream(raw, true);
        } catch (IOException e) {
            closeQuietly(raw);
            throw e;
        }
    }

    /** Original file name stored in a gzip header (FNAME field), or null. */
    private static String gzipStoredFileName(File archive) {
        try (InputStream in = FileUtils.getInputStream(archive)) {
            byte[] head = new byte[10];
            if (readFully(in, head) < 10) return null;
            int flags = head[3] & 0xFF;
            if ((flags & 0x08) == 0) return null;
            int skip = 0;
            if ((flags & 0x04) != 0) { // FEXTRA: two little-endian length bytes
                byte[] xlen = new byte[2];
                if (readFully(in, xlen) < 2) return null;
                skip = (xlen[0] & 0xFF) | ((xlen[1] & 0xFF) << 8);
            }
            for (int i = 0; i < skip; i++) if (in.read() < 0) return null;
            // Collect the raw FNAME bytes first: the gzip spec mandates
            // ISO-8859-1, but tools on Chinese systems write UTF-8 or GBK
            // names here. Decoding byte-by-byte as chars produced mojibake.
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            int b;
            while ((b = in.read()) > 0) raw.write(b);
            // FNAME must be NUL-terminated; reaching EOF means a malformed
            // header, so fall back to the archive's own file name.
            if (b != 0) return null;
            byte[] nameBytes = raw.toByteArray();
            if (nameBytes.length == 0) return null;
            Charset charset = ZipCharset.charsetFor(nameBytes, false);
            if (charset.equals(ZipCharset.legacyCharset())) {
                // gzip's historical/spec reading is ISO-8859-1. When the zip
                // heuristic has no better evidence, keep the old byte-for-byte
                // result (e.g. "café.txt" written as Latin-1) instead of CP437.
                charset = StandardCharsets.ISO_8859_1;
            }
            String name = new String(nameBytes, charset).replace('\\', '/');
            name = name.substring(name.lastIndexOf('/') + 1).trim();
            return name.isEmpty() ? null : name;
        } catch (Exception e) {
            return null;
        }
    }

    /** archive.tar.gz → archive.tar; archive.bin → archive.bin (unchanged). */
    public static String stripCompressorExtension(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String ext : new String[]{".tar.gz", ".tar.bz2", ".tar.xz", ".tar.zst", ".tar.lz4", ".tgz", ".tbz2", ".txz", ".tzst", ".gz", ".bz2", ".xz", ".zst", ".zstd", ".lz4"}) {
            if (lower.endsWith(ext) && name.length() > ext.length())
                return name.substring(0, name.length() - ext.length());
        }
        return name;
    }

    /**
     * Opens a 7z archive. With core library desugaring (NIO) enabled, the
     * {@code SevenZFile(File)} machinery — including its {@code File.toPath()}
     * call and the java.nio.file classes in static initializers — works below
     * API 26. Do not pass a platform {@link java.nio.channels.FileChannel}:
     * under the desugar layer that breaks 7z iteration under ART.
     */
    private static SevenZFile openSevenZRaw(File archive, @Nullable char[] password) throws IOException {
        File firstPart = SplitArchiveUtil.findFirstPart(archive);
        if (firstPart != null && SplitArchiveUtil.hasSiblingParts(firstPart)) {
            List<File> parts = SplitArchiveUtil.getOrderedParts(firstPart);
            MultiFileSeekableByteChannel channel = new MultiFileSeekableByteChannel(parts);
            return password == null ? new SevenZFile(channel) : new SevenZFile(channel, password);
        }
        return password == null ? new SevenZFile(archive) : new SevenZFile(archive, password);
    }

    private static boolean isSevenZHeaderPasswordProtected(File archive) {
        try (SevenZFile ignored = openSevenZRaw(archive, null)) {
            return false;
        } catch (org.apache.commons.compress.PasswordRequiredException e) {
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static SevenZFile openSevenZ(File archive, char[] password) throws IOException {
        try {
            return openSevenZRaw(archive, password);
        } catch (IOException | RuntimeException e) {
            if (password != null && password.length > 0
                    && !ArchiveUtil.isPasswordError(e)
                    && isSevenZHeaderPasswordProtected(archive)) {
                throw new ArchiveUtil.ArchivePasswordException(true, "Wrong 7z password", e);
            }
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException(e);
        }
    }

    private static String normalize(String path) {
        String out = path == null ? "" : path.replace('\\', '/').trim();
        while (out.startsWith("./")) out = out.substring(2);
        while (out.startsWith("/")) out = out.substring(1);
        return out;
    }

    private static String stripSlash(String path) {
        String out = normalize(path);
        while (out.endsWith("/")) out = out.substring(0, out.length() - 1);
        return out;
    }

    private static String normalizeDir(boolean isDirectory, String name) {
        String out = normalize(name);
        if (isDirectory) {
            if (!out.endsWith("/")) out += "/";
        } else {
            out = stripSlash(out);
        }
        return out;
    }

    private static long u4le(byte[] b, int off) {
        return (b[off] & 0xFFL) | ((b[off + 1] & 0xFFL) << 8)
                | ((b[off + 2] & 0xFFL) << 16) | ((b[off + 3] & 0xFFL) << 24);
    }

    private static int readFully(InputStream in, byte[] buf) throws IOException {
        int total = 0;
        while (total < buf.length) {
            int n = in.read(buf, total, buf.length - total);
            if (n < 0) break;
            total += n;
        }
        return total;
    }

    private static void copy(InputStream is, OutputStream os) throws IOException {
        byte[] buf = new byte[BUFFER_SIZE];
        int n;
        while ((n = is.read(buf)) != -1) os.write(buf, 0, n);
    }

    private static InputStream closeWith(final Closeable owner, InputStream stream) {
        return new FilterInputStream(stream) {
            private boolean closed;

            @Override
            public void close() throws IOException {
                if (closed) return;
                closed = true;
                try {
                    super.close();
                } finally {
                    closeQuietly(owner);
                }
            }
        };
    }

    private static void closeQuietly(Closeable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (IOException ignored) {
        }
    }

    /** Streams a temp file and removes it once fully read. */
    private static final class DeletingFileInputStream extends FilterInputStream {
        private final File file;
        private boolean closed;

        DeletingFileInputStream(File file) throws IOException {
            super(new FileInputStream(file));
            this.file = file;
        }

        @Override
        public void close() throws IOException {
            if (closed) return;
            closed = true;
            try {
                super.close();
            } finally {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }
}
