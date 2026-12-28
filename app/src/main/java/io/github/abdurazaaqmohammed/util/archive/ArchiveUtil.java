package io.github.abdurazaaqmohammed.util.archive;

import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.archive.MpZstdOutputStream;
import io.github.abdurazaaqmohammed.util.archive.SplitArchiveUtil;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.archive.ZipProgressPump;
import io.github.abdurazaaqmohammed.util.io.ZipTransferControl;

import org.apache.commons.compress.PasswordRequiredException;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.sevenz.SevenZMethod;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream;
import com.github.junrar.Archive;
import com.github.junrar.exception.RarException;
import com.github.junrar.exception.UnsupportedRarEncryptedException;
import com.github.junrar.exception.WrongPasswordException;
import com.github.junrar.rarfile.FileHeader;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.InflaterInputStream;

public class ArchiveUtil {

    /** 256 KB: sweet spot between FUSE page size overhead, storage throughput and JVM GC pressure. */
    private static final int BUFFER_SIZE = 256 * 1024;

    public static boolean isMiuiOrAndroidBackup(File file) {
        if (file == null || file.isDirectory()) return false;
        try (InputStream is = FileUtils.getInputStream(file)) {
            byte[] buf = new byte[256];
            int n = is.read(buf);
            if (n < 11) return false;
            String header = new String(buf, 0, n, StandardCharsets.UTF_8);
            return header.startsWith("MIUI BACKUP") || header.startsWith("ANDROID BACKUP");
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean isSupportedArchive(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".zip") || lower.endsWith(".7z") || lower.endsWith(".rar") || lower.endsWith(".tar")
                || lower.endsWith(".tar.gz") || lower.endsWith(".tgz")
                || lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2")
                || lower.endsWith(".tar.xz") || lower.endsWith(".txz")
                || lower.endsWith(".tar.zst") || lower.endsWith(".tzst")
                || lower.endsWith(".gz") || lower.endsWith(".bz2") || lower.endsWith(".xz")
                || lower.endsWith(".zst") || lower.endsWith(".zstd")
                || lower.endsWith(".apex") || lower.endsWith(".capex")
                || lower.endsWith(".epub") || lower.endsWith(".cbz") || lower.endsWith(".cbr")
                || lower.endsWith(".docx") || lower.endsWith(".xlsx") || lower.endsWith(".pptx")
                || lower.endsWith(".odt") || lower.endsWith(".ods") || lower.endsWith(".odp")
                || lower.endsWith(".jar") || lower.endsWith(".aar") || lower.endsWith(".ipa")
                || lower.endsWith(".pak") || lower.endsWith(".mtz") || lower.endsWith(".whl")
                || lower.endsWith(".unitypackage")
                || lower.endsWith(".win") || lower.matches(".*\\.win\\d+$")
                || lower.endsWith(".cpio") || lower.endsWith(".cpi")
                || lower.endsWith(".deb") || lower.endsWith(".ar")
                || lower.endsWith(".lz4")
                || lower.equals("payload.bin") || lower.endsWith(".payload")
                || SplitArchiveUtil.isSplitArchiveName(fileName);
    }

    public static String[] getSupportedCreateExts() {
        return new String[] { ".zip", ".7z", ".tar", ".tar.gz", ".tgz", ".tar.bz2", ".tbz2", ".tar.zst", ".tzst", ".gz", ".bz2", ".xz", ".zst" };
    }

    public static void extract(File archive, File destDir) throws IOException {
        extract(archive, destDir, false);
    }

    public static void extract(File archive, File destDir, boolean preserveTime) throws IOException {
        extract(archive, destDir, preserveTime, null);
    }

    public static void extract(File archive, File destDir, boolean preserveTime, char[] password) throws IOException {
        extract(archive, destDir, preserveTime, password, null);
    }

    /**
     * Extracts an archive, optionally with a password for encrypted zip/7z.
     * A null password extracts normally; encrypted archives then fail with a
     * password exception that callers can use to prompt and retry.
     *
     * The format comes from the file's bytes via {@link ArchiveBrowseUtil},
     * not the file name, so extraction works on archives with missing or
     * wrong extensions too.
     *
     * @param listener receives the entry currently being written and the bytes
     *                 as they land, so a progress dialog can show a live rate
     */
    public static void extract(File archive, File destDir, boolean preserveTime, char[] password,
                               FileUtils.TransferListener listener) throws IOException {
        if (!destDir.exists()) destDir.mkdirs();
        ArchiveBrowseUtil.ArchiveType type = ArchiveBrowseUtil.detectArchiveType(archive);
        switch (type) {
            case ZIP:
                extractZip(archive, destDir, preserveTime, password, listener);
                return;
            case SEVEN_Z:
                extract7z(archive, destDir, preserveTime, password, listener);
                return;
            case RAR:
                extractRar(archive, destDir, preserveTime, password, listener);
                return;
            case TAR:
                extractTar(new BufferedInputStream(new FileInputStream(archive), BUFFER_SIZE), archive,
                        destDir, preserveTime, listener);
                return;
            case GZIP:
            case BZIP2:
            case XZ:
            case ZSTD:
            case LZ4:
                if (ArchiveBrowseUtil.isTarPayload(archive, type)) {
                    extractTar(ArchiveBrowseUtil.openTar(archive, type), archive, destDir, preserveTime, listener);
                } else {
                    extractSingleCompressed(ArchiveBrowseUtil.openSingleCompressed(archive, type), archive,
                            destDir, ArchiveBrowseUtil.stripCompressorExtension(archive.getName()), listener);
                }
                return;
            case PAYLOAD:
                extractPayload(archive, destDir, listener);
                return;
            case CPIO:
                extractCpio(archive, destDir, preserveTime, listener);
                return;
            case AR:
                extractAr(archive, destDir, preserveTime, listener);
                return;
            default:
                if (isMiuiOrAndroidBackup(archive)) extractBackupArchive(archive, destDir, preserveTime, listener);
                else throw new IOException("Unsupported archive format: " + archive.getName());
        }
    }

    private static void extractPayload(File archive, File destDir, FileUtils.TransferListener listener) throws IOException {
        io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.PayloadInfo info =
                io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.parse(archive);
        for (io.github.abdurazaaqmohammed.util.archive.payload.PayloadEntry pe : info.partitions) {
            if (listener != null) listener.checkpoint();
            File out = new File(destDir, pe.getFileName());
            if (listener != null) {
                listener.onFile(archive, out);
                listener.onFileSize(pe.size);
            }
            io.github.abdurazaaqmohammed.util.archive.payload.PayloadExtractor.extractPartition(archive, info, pe, destDir, null);
            if (listener != null) listener.onBytes(pe.size);
        }
    }

    private static void extractCpio(File archive, File destDir, boolean preserveTime, FileUtils.TransferListener listener) throws IOException {
        try (org.apache.commons.compress.archivers.cpio.CpioArchiveInputStream cpio =
                     new org.apache.commons.compress.archivers.cpio.CpioArchiveInputStream(new BufferedInputStream(new FileInputStream(archive), BUFFER_SIZE))) {
            org.apache.commons.compress.archivers.cpio.CpioArchiveEntry e;
            byte[] buf = new byte[BUFFER_SIZE];
            while ((e = cpio.getNextEntry()) != null) {
                if (listener != null) listener.checkpoint();
                String name = e.getName().replace('\\', '/');
                if (name.isEmpty() || "TRAILER!!!".equals(name)) continue;
                File target = resolveDestFile(destDir, name);
                if (e.isDirectory()) {
                    target.mkdirs();
                } else if (!target.equals(destDir)) {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    if (listener != null) {
                        listener.onFile(archive, target);
                        listener.onFileSize(e.getSize());
                    }
                    try (OutputStream os = new FileOutputStream(target)) {
                        int r;
                        while ((r = cpio.read(buf)) != -1) {
                            if (listener != null) listener.checkpoint();
                            os.write(buf, 0, r);
                            if (listener != null) listener.onBytes(r);
                        }
                    }
                    if (preserveTime && e.getTime() > 0) target.setLastModified(e.getTime() * 1000);
                }
            }
        }
    }

    private static void extractAr(File archive, File destDir, boolean preserveTime, FileUtils.TransferListener listener) throws IOException {
        try (org.apache.commons.compress.archivers.ar.ArArchiveInputStream ar =
                     new org.apache.commons.compress.archivers.ar.ArArchiveInputStream(new BufferedInputStream(new FileInputStream(archive), BUFFER_SIZE))) {
            org.apache.commons.compress.archivers.ar.ArArchiveEntry e;
            byte[] buf = new byte[BUFFER_SIZE];
            while ((e = ar.getNextEntry()) != null) {
                if (listener != null) listener.checkpoint();
                String name = e.getName().replace('\\', '/').trim();
                if (name.isEmpty()) continue;
                File target = resolveDestFile(destDir, name);
                if (e.isDirectory()) {
                    target.mkdirs();
                } else if (!target.equals(destDir)) {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    if (listener != null) {
                        listener.onFile(archive, target);
                        listener.onFileSize(e.getLength());
                    }
                    try (OutputStream os = new FileOutputStream(target)) {
                        int r;
                        while ((r = ar.read(buf)) != -1) {
                            if (listener != null) listener.checkpoint();
                            os.write(buf, 0, r);
                            if (listener != null) listener.onBytes(r);
                        }
                    }
                    if (preserveTime && e.getLastModified() > 0) target.setLastModified(e.getLastModified() * 1000);
                }
            }
        }
    }

    private static void extractBackupArchive(File archive, File destDir, boolean preserveTime,
                                             FileUtils.TransferListener listener) throws IOException {
        InputStream raw = new BufferedInputStream(FileUtils.getInputStream(archive));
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

        InputStream tarStream = isCompressed ? new InflaterInputStream(raw) : raw;
        extractTar(tarStream, archive, destDir, preserveTime, listener);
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

    public static void create(File output, List<File> sources) throws IOException {
        create(output, sources, null);
    }

    /**
     * @param listener receives every file written and the bytes as they land
     */
    public static void create(File output, List<File> sources, FileUtils.TransferListener listener) throws IOException {
        String lower = output.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".7z")) create7z(output, sources, listener);
        else if (lower.endsWith(".tar")) createTar(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE), sources, listener);
        else if (lower.endsWith(".tgz")) createTar(new GzipCompressorOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources, listener);
        else if (lower.endsWith(".tar.gz")) createTar(new GzipCompressorOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources, listener);
        else if (lower.endsWith(".tbz2")) createTar(new BZip2CompressorOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources, listener);
        else if (lower.endsWith(".tar.bz2")) createTar(new BZip2CompressorOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources, listener);
        else if (lower.endsWith(".txz")) createTar(new XZCompressorOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources, listener);
        else if (lower.endsWith(".tar.xz")) createTar(new XZCompressorOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources, listener);
        else if (lower.endsWith(".tzst")) createTar(new MpZstdOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources, listener);
        else if (lower.endsWith(".tar.zst")) createTar(new MpZstdOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources, listener);
        else if (lower.endsWith(".gz") && sources.size() == 1) compressSingle(new GzipCompressorOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources.get(0), output, listener);
        else if (lower.endsWith(".bz2") && sources.size() == 1) compressSingle(new BZip2CompressorOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources.get(0), output, listener);
        else if (lower.endsWith(".xz") && sources.size() == 1) compressSingle(new XZCompressorOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources.get(0), output, listener);
        else if (lower.endsWith(".zst") && sources.size() == 1) compressSingle(new MpZstdOutputStream(new BufferedOutputStream(new FileOutputStream(output), BUFFER_SIZE)), sources.get(0), output, listener);
        else {
            // Known single-file methods with the wrong number of sources get a
            // clear error instead of "Unsupported archive format".
            for (String single : new String[]{".gz", ".bz2", ".xz", ".zst"}) {
                if (lower.endsWith(single)) {
                    throw new IOException(single + " compresses a single file only — use " +
                            (single.equals(".gz") ? ".tar.gz" : single.equals(".bz2") ? ".tar.bz2"
                                    : single.equals(".xz") ? ".tar.xz" : ".tar.zst")
                            + " for multiple files");
                }
            }
            throw new IOException("Unsupported archive format: " + output.getName());
        }
    }

    private static void extract7z(File archive, File destDir, boolean preserveTime, char[] password,
                                  FileUtils.TransferListener listener) throws IOException {
        // Opened through ArchiveBrowseUtil.openSevenZ: with core library
        // desugaring (NIO) the SevenZFile(File) machinery works below API 26.
        try (SevenZFile sevenZFile = ArchiveBrowseUtil.openSevenZ(archive, password)) {
            SevenZArchiveEntry entry;
            while ((entry = sevenZFile.getNextEntry()) != null) {
                // Stop between entries, so a cancel does not wait for the
                // current entry to finish writing.
                if (listener != null) listener.checkpoint();
                File out = resolveDestFile(destDir, entry.getName());
                if (entry.isDirectory()) out.mkdirs();
                else {
                    if (listener != null) {
                        listener.onFile(archive, out);
                        listener.onFileSize(entry.getSize());
                    }
                    File parent = out.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (OutputStream os = new BufferedOutputStream(new FileOutputStream(out))) {
                        copy(sevenZFile.getInputStream(entry), os, listener);
                    } catch (IOException | RuntimeException ex) {
                        //noinspection ResultOfMethodCallIgnored
                        out.delete();
                        throw ArchiveBrowseUtil.wrapSevenZPasswordErrorIfNeeded(ex, password);
                    }
                    if (preserveTime && entry.getLastModifiedDate() != null) {
                        //noinspection ResultOfMethodCallIgnored
                        out.setLastModified(entry.getLastModifiedDate().getTime());
                    }
                }
            }
        }
    }

    /**
     * Zip extraction via zip4j: extractAll handles nested folders, mtimes and
     * parent dirs, and refuses entries escaping the destination (canonical
     * path check), so no manual traversal sanitizing is needed here.
     *
     * Archives using a compression method zip4j does not implement (XZ,
     * Zstandard, bzip2, LZMA) abort its central-directory read, so the same
     * guarantee is provided by {@link ZipCompat} for those.
     *
     * Legacy-name archives get the charset their central directory points at
     * (GBK for legacy Chinese zips, Big5 for Traditional-Chinese ones,
     * CP437/ISO-8859-1 for Western ones), so the names written to disk match
     * the ones browsing showed. Archives where no single charset decodes every
     * entry (legacy GBK beside UTF-8 names, Unicode Path extra fields) extract
     * through the per-entry aware {@link ZipCompat#extractAll} when no password
     * is involved; with a password zip4j runs anyway, but its header names are
     * first corrected from the per-entry decode via the shared local-header
     * offsets, so encrypted archives still land with correct filenames.
     */
    private static void extractZip(File archive, File destDir, boolean preserveTime, char[] password,
                                   FileUtils.TransferListener listener) throws IOException {
        File target = SplitArchiveUtil.isZipSplit(archive) ? SplitArchiveUtil.findFirstPart(archive) : archive;
        if (target == null || !target.exists()) target = archive;
        TransferControl token = listener == null ? null : listener.control();
        ZipCharset.Plan plan = ZipCharset.planFor(target);
        // Split zips keep their central directory in the last part, which the
        // plain-Java fallback cannot read across parts; zip4j stays on for them.
        if (plan == ZipCharset.Plan.MIXED && password == null
                && !SplitArchiveUtil.isZipSplit(archive)) {
            ZipCompat.extractAll(target, destDir, preserveTime, token);
            return;
        }
        try (ZipFile zf = ZipCharset.apply(new ZipFile(target), plan)) {
            if (password != null) zf.setPassword(password);
            if (plan == ZipCharset.Plan.MIXED) {
                ZipCompat.correctZip4jHeaderNames(zf, target);
            }
            // Attached before the pump starts: the bridge may replace zip4j's
            // monitor, and the pump has to poll the one zip4j actually writes
            // through or the dialog would freeze.
            ZipTransferControl control = token == null ? null : ZipTransferControl.attach(zf, token);
            // zip4j reports progress through its own monitor; the pump turns that
            // into byte deltas and the entry currently being written.
            ZipProgressPump pump = null;
            if (listener != null) {
                final Map<String, Long> entrySizes = new HashMap<>();
                try {
                    for (net.lingala.zip4j.model.FileHeader zfh : zf.getFileHeaders()) {
                        if (zfh == null || zfh.isDirectory() || zfh.getFileName() == null) continue;
                        entrySizes.put(zfh.getFileName().replace('\\', '/'), zfh.getUncompressedSize());
                    }
                } catch (Exception ignored) {
                }
                final String destRoot = destDir.getAbsolutePath().replace('\\', '/');
                final String destPrefix = destRoot.endsWith("/") ? destRoot : destRoot + "/";
                pump = new ZipProgressPump(zf.getProgressMonitor(), listener, path -> {
                    listener.onFile(archive, new File(path));
                    String normPath = path.replace('\\', '/');
                    String key = normPath.startsWith(destPrefix) ? normPath.substring(destPrefix.length()) : normPath;
                    Long sz = entrySizes.get(key);
                    if (sz != null && sz > 0) listener.onFileSize(sz);
                });
                pump.start();
            }
            try {
                zf.extractAll(destDir.getAbsolutePath());
            } finally {
                if (pump != null) pump.stop();
                if (control != null) control.detach();
            }
            // A cancelled extraction unwinds through the archive code, which
            // reports it as its own exception; the control knows the truth.
            if (token != null && token.isCancelled()) {
                throw new TransferCancelledException();
            }
            if (!preserveTime) {
                resetTimestamps(destDir, System.currentTimeMillis());
            }
        } catch (ZipException e) {
            // A cancelled extraction must never fall through to the fallback
            // reader: that would restart the work the user just stopped.
            if (token != null && token.isCancelled()) throw new TransferCancelledException();
            if (TransferCancelledException.isCancellation(e)) throw new TransferCancelledException();
            if (password != null || isPasswordError(e)) throw e;
            ZipCompat.extractAll(archive, destDir, preserveTime, token);
        }
    }

    private static void resetTimestamps(File dir, long now) {
        if (dir == null) return;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) resetTimestamps(child, now);
                else //noinspection ResultOfMethodCallIgnored
                    child.setLastModified(now);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        dir.setLastModified(now);
    }

    /**
     * True when the archive cannot be opened without a password. The format
     * is detected from content: zip checks the central-directory flag; 7z
     * (when only contents are encrypted) is detected by attempting to open it.
     * Other formats return false.
     */
    public static boolean needsPassword(File archive) throws IOException {
        ArchiveBrowseUtil.ArchiveType type = ArchiveBrowseUtil.detectArchiveType(archive);
        if (type == ArchiveBrowseUtil.ArchiveType.ZIP) {
            try (ZipFile zf = new ZipFile(archive)) {
                return zf.isEncrypted();
            } catch (ZipException e) {
                // zip4j cannot walk archives with unknown compression methods;
                // ask the central directory directly instead of failing.
                for (net.lingala.zip4j.model.FileHeader fh : ZipCompat.listHeaders(archive)) {
                    if (fh.isEncrypted()) return true;
                }
                return false;
            }
        }
        if (type == ArchiveBrowseUtil.ArchiveType.SEVEN_Z) {
            try (SevenZFile ignored = ArchiveBrowseUtil.openSevenZ(archive, null)) {
                return false;
            } catch (PasswordRequiredException e) {
                return true;
            }
        }
        if (type == ArchiveBrowseUtil.ArchiveType.RAR) {
            // RAR file headers stay readable without the password (unless the
            // archive header itself is encrypted), so ask the library whether
            // any entry needs one instead of waiting for extraction to fail.
            try (Archive rar = ArchiveBrowseUtil.openRarArchive(archive, null)) {
                if (rar.isPasswordProtected()) return true;
                for (FileHeader fh : rar.getFileHeaders()) {
                    if (fh.isEncrypted()) return true;
                }
                return false;
            } catch (RarException e) {
                if (isPasswordError(e)) return true;
                throw new IOException("Failed to read RAR archive", e);
            }
        }
        return false;
    }

    /** Raised when an encrypted archive or entry requires or rejects a password. */
    public static class ArchivePasswordException extends IOException {
        public final boolean wrongPassword;

        public ArchivePasswordException(boolean wrongPassword, String message) {
            super(message);
            this.wrongPassword = wrongPassword;
        }

        public ArchivePasswordException(boolean wrongPassword, String message, Throwable cause) {
            super(message, cause);
            this.wrongPassword = wrongPassword;
        }
    }

    /**
     * True when the failure is a password problem (missing or wrong), as
     * opposed to a corrupted archive or I/O error, so the caller can re-prompt.
     */
    public static boolean isPasswordError(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ArchivePasswordException) return true;
            if (t instanceof ZipException
                    && ((ZipException) t).getType() == ZipException.Type.WRONG_PASSWORD)
                return true;
            if (t instanceof PasswordRequiredException) return true;
            if (t instanceof WrongPasswordException) return true;
            if (t instanceof UnsupportedRarEncryptedException) return true;
            if (ArchivePasswordSession.isKnownPasswordMessage(t.getMessage())) return true;
            if (t == t.getCause()) break;
        }
        return false;
    }

    private static void extractRar(File archive, File destDir, boolean preserveTime, char[] password,
                                   FileUtils.TransferListener listener) throws IOException {
        boolean encryptedSeen = false;
        try (Archive rar = ArchiveBrowseUtil.openRarArchive(archive, password)) {
            if (rar.isPasswordProtected() && (password == null || password.length == 0)) {
                throw new ArchivePasswordException(false, "RAR archive requires password");
            }
            FileHeader fh;
            while ((fh = rar.nextFileHeader()) != null) {
                if (listener != null) listener.checkpoint();
                File out = resolveDestFile(destDir, fh.getFileName());
                if (fh.isDirectory()) out.mkdirs();
                else {
                    if (fh.isEncrypted() || rar.isPasswordProtected()) {
                        encryptedSeen = true;
                        if (password == null || password.length == 0) {
                            throw new ArchivePasswordException(false, "RAR archive requires password");
                        }
                    }
                    if (listener != null) {
                        listener.onFile(archive, out);
                        listener.onFileSize(fh.getFullUnpackSize());
                    }
                    File parent = out.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (OutputStream os = new BufferedOutputStream(new FileOutputStream(out))) {
                        rar.extractFile(fh, os);
                        if (listener != null) listener.onBytes(Math.max(0L, fh.getFullUnpackSize()));
                    } catch (Throwable extractErr) {
                        //noinspection ResultOfMethodCallIgnored
                        out.delete();
                        throw extractErr;
                    }
                    if (preserveTime && fh.getMTime() != null) {
                        //noinspection ResultOfMethodCallIgnored
                        out.setLastModified(fh.getMTime().getTime());
                    }
                }
            }
        } catch (RarException e) {
            if (ArchiveBrowseUtil.isRarPasswordException(encryptedSeen, e)) {
                throw new ArchivePasswordException(password != null && password.length > 0,
                        "Failed to extract RAR archive", e);
            }
            throw new IOException("Failed to extract RAR archive", e);
        }
    }

    private static void extractTar(InputStream tarInput, File archive, File destDir, boolean preserveTime,
                                   FileUtils.TransferListener listener) throws IOException {
        try (ArchiveBrowseUtil.MpTarArchiveInputStream tais = new ArchiveBrowseUtil.MpTarArchiveInputStream(tarInput)) {
            TarArchiveEntry entry;
            while ((entry = tais.getNextTarEntry()) != null) {
                if (listener != null) listener.checkpoint();
                File out = resolveDestFile(destDir, entry.getName());
                if (entry.isDirectory()) out.mkdirs();
                else {
                    if (listener != null) {
                        listener.onFile(archive, out);
                        listener.onFileSize(entry.getSize());
                    }
                    File parent = out.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (OutputStream os = new BufferedOutputStream(new FileOutputStream(out))) {
                        copy(tais, os, listener);
                    }
                    if (preserveTime && entry.getLastModifiedDate() != null) {
                        //noinspection ResultOfMethodCallIgnored
                        out.setLastModified(entry.getLastModifiedDate().getTime());
                    }
                }
            }
        }
    }

    private static void extractSingleCompressed(InputStream compressedInput, File archive, File destDir,
                                                String baseName, FileUtils.TransferListener listener) throws IOException {
        try (InputStream is = compressedInput) {
            File out = new File(destDir, baseName);
            if (listener != null) listener.onFile(archive, out);
            try (OutputStream os = new BufferedOutputStream(new FileOutputStream(out))) {
                copy(is, os, listener);
            }
        }
    }

    private static void compressSingle(OutputStream compressedOutput, File source, File output,
                                       FileUtils.TransferListener listener) throws IOException {
        try (OutputStream os = new BufferedOutputStream(compressedOutput)) {
            if (listener != null) {
                listener.onFile(source, output);
                listener.onFileSize(source.length());
            }
            try (InputStream is = new BufferedInputStream(new FileInputStream(source))) {
                copy(is, os, listener);
            }
        }
    }

    private static void create7z(File output, List<File> sources, FileUtils.TransferListener listener) throws IOException {
        try (SevenZOutputFile sevenZOutput = new SevenZOutputFile(output)) {
            sevenZOutput.setContentCompression(SevenZMethod.LZMA2);
            for (File source : sources) addToSevenZ(sevenZOutput, source, source.isDirectory() ? source.getName() + "/" : source.getName(), output, listener);
        }
    }

    private static void addToSevenZ(SevenZOutputFile sevenZOutput, File file, String entryName, File output,
                                    FileUtils.TransferListener listener) throws IOException {
        if (listener != null) listener.checkpoint();
        SevenZArchiveEntry entry = sevenZOutput.createArchiveEntry(file, entryName);
        sevenZOutput.putArchiveEntry(entry);
        if (file.isDirectory()) {
            sevenZOutput.closeArchiveEntry();
            File[] children = file.listFiles();
            if (children != null) for (File child : children) addToSevenZ(sevenZOutput, child, entryName + child.getName() + (child.isDirectory() ? "/" : ""), output, listener);
        } else {
            if (listener != null) {
                listener.onFile(file, output);
                listener.onFileSize(file.length());
            }
            try (InputStream is = new BufferedInputStream(new FileInputStream(file))) {
                copySevenZ(is, sevenZOutput, listener);
            }
            sevenZOutput.closeArchiveEntry();
        }
    }

    private static void copySevenZ(InputStream is, SevenZOutputFile os, FileUtils.TransferListener listener) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int length;
        while ((length = is.read(buffer)) > 0) {
            if (listener != null) listener.checkpoint();
            os.write(buffer, 0, length);
            if (listener != null) listener.onBytes(length);
        }
    }

    private static void createTar(OutputStream tarOutput, List<File> sources, FileUtils.TransferListener listener) throws IOException {
        try (TarArchiveOutputStream taos = new TarArchiveOutputStream(tarOutput)) {
            taos.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_STAR);
            taos.setLongFileMode(TarArchiveOutputStream.LONGFILE_GNU);
            taos.setAddPaxHeadersForNonAsciiNames(true);
            for (File source : sources) addToTar(taos, source, source.isDirectory() ? source.getName() + "/" : source.getName(), listener);
        }
    }

    private static void addToTar(TarArchiveOutputStream taos, File file, String entryName,
                                 FileUtils.TransferListener listener) throws IOException {
        if (listener != null) listener.checkpoint();
        TarArchiveEntry entry = new TarArchiveEntry(file, entryName);
        taos.putArchiveEntry(entry);
        if (file.isDirectory()) {
            taos.closeArchiveEntry();
            File[] children = file.listFiles();
            if (children != null) for (File child : children) addToTar(taos, child, entryName + child.getName() + (child.isDirectory() ? "/" : ""), listener);
        } else {
            if (listener != null) {
                listener.onFile(file, null);
                listener.onFileSize(file.length());
            }
            try (InputStream is = new BufferedInputStream(new FileInputStream(file))) {
                copy(is, taos, listener);
            }
            taos.closeArchiveEntry();
        }
    }

    /**
     * Resolves an archive entry name to a path relative to the destination.
     * Path components are processed left to right so a single pass cannot
     * resurrect "..": a crafted name like "....//file" (which the old
     * single-pass regex turned back into "..//file") is kept as the literal
     * name "..../file" instead of normalizing to "../file".
     */
    private static String sanitizeEntryName(String entryName) {
        String cleaned = entryName.replace('\\', '/');
        Deque<String> parts = new ArrayDeque<>();
        for (String part : cleaned.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) parts.pollLast();
            else parts.addLast(part);
        }
        return String.join("/", parts);
    }

    /**
     * Final traversal guard: the sanitized entry must resolve inside destDir.
     * Throws when an entry still tries to escape it.
     */
    private static File resolveDestFile(File destDir, String entryName) throws IOException {
        File out = new File(destDir, sanitizeEntryName(entryName));
        String canonicalDest = destDir.getCanonicalPath();
        String canonicalOut = out.getCanonicalPath();
        if (!canonicalOut.equals(canonicalDest) && !canonicalOut.startsWith(canonicalDest + File.separator)) {
            throw new IOException("Blocked archive entry escaping the destination: " + entryName);
        }
        return out;
    }

    private static void copy(InputStream is, OutputStream os) throws IOException {
        copy(is, os, null);
    }

    private static void copy(InputStream is, OutputStream os, FileUtils.TransferListener listener) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int length;
        while ((length = is.read(buffer)) > 0) {
            // The checkpoint sits between chunks, so a pause stops the copy
            // here and a cancel unwinds it before the next write.
            if (listener != null) listener.checkpoint();
            os.write(buffer, 0, length);
            if (listener != null) listener.onBytes(length);
        }
    }
}
