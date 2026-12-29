package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;

import androidx.annotation.Nullable;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionMethod;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.files.PlainXmlSearchScanner;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.IncrementalZipUpdater;
import io.github.abdurazaaqmohammed.util.archive.SplitArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.BatchTextReplaceEngine;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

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
 *
 * <p>Archive rewrites mirror {@link BatchTextReplaceEngine}: they go through
 * {@link IncrementalZipUpdater} when it supports the archive (untouched
 * entries, directory entries, stored entries, timestamps and extras are
 * copied verbatim; a changed entry that was stored stays stored) and fall
 * back to a full zip4j rewrite preserving each entry's method, timestamp and
 * comment. Encrypted and split archives are rejected up front as a failed
 * outcome, and META-INF signature entries are dropped when an APK is
 * rewritten so stale v1 signatures are never copied onto changed content.
 */
public final class AxmlBulkReplaceEngine {

    public enum Mode { TEXT, STRING, RES_ID, COLOR }

    /** Entries larger than this are counted skipped without being loaded. */
    public static final int MAX_ENTRY_BYTES = AxmlStringPoolPatcher.MAX_DOC_BYTES;

    public record Options(Mode mode, String find, String replacement,
            boolean regex, boolean matchCase) {
    }

    public record Outcome(int filesScanned, int filesChanged, int replacements,
            int skipped, boolean cancelled, boolean failed, @Nullable String error) {
        public Outcome(int filesScanned, int filesChanged, int replacements,
                int skipped, boolean cancelled) {
            this(filesScanned, filesChanged, replacements, skipped, cancelled, false, null);
        }

        public Outcome(int filesScanned, int filesChanged, int replacements,
                int skipped, boolean cancelled, boolean failed) {
            this(filesScanned, filesChanged, replacements, skipped, cancelled, failed, null);
        }

        public static Outcome cancelled(int scanned, int changed, int replacements, int skipped) {
            return new Outcome(scanned, changed, replacements, skipped, true);
        }

        public static Outcome failure(int scanned, int changed, int replacements, int skipped,
                @Nullable String error) {
            return new Outcome(scanned, changed, replacements, skipped, false, true, error);
        }
    }

    public interface Progress {
        void onFile(String entryName, int scanned);

        default void onProgress(String entryName, int done, int total) {
        }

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
        return run(archive, context, null, options, apply, progress, MAX_ENTRY_BYTES);
    }

    public static Outcome run(File archive, Context context,
            @Nullable ArchiveStagingSession stagingSession, Options options,
            boolean apply, Progress progress) {
        return run(archive, context, stagingSession, options, apply, progress, MAX_ENTRY_BYTES);
    }

    /** Package-private cap seam so tests can exercise oversize rejection. */
    static Outcome run(File archive, Context context, Options options,
            boolean apply, Progress progress, int maxEntryBytes) {
        return run(archive, context, null, options, apply, progress, maxEntryBytes);
    }

    static Outcome run(File archive, Context context,
            @Nullable ArchiveStagingSession stagingSession, Options options,
            boolean apply, Progress progress, int maxEntryBytes) {
        Counting counting = new Counting();
        try {
            validateOptions(options);
        } catch (IllegalArgumentException e) {
            counting.failed = true;
            counting.error = Exceptions.briefMessage(e);
            return counting.outcome();
        }
        List<FileHeader> headers;
        try {
            headers = ZipCompat.listHeaders(archive);
        } catch (TransferCancelledException e) {
            counting.cancelled = true;
            return counting.outcome();
        } catch (Exception e) {
            counting.failed = true;
            counting.error = "Could not read archive: " + Exceptions.briefMessage(e);
            return counting.outcome();
        }
        // Reject encrypted and split archives up front: neither can be
        // rewritten safely here, and failing later (mid-copy) would leave a
        // half-written archive or a misleading "no matches" result.
        for (FileHeader header : headers) {
            if (header.isEncrypted()) {
                counting.failed = true;
                counting.error = "Encrypted archives are not supported";
                return counting.outcome();
            }
        }
        if (isSplitArchive(archive, headers)) {
            counting.failed = true;
            counting.error = "Split archives are not supported";
            return counting.outcome();
        }

        if (stagingSession != null) {
            return runStaged(archive, stagingSession, options, apply, progress, maxEntryBytes, counting);
        }

        boolean isApk = hasApkExtension(archive.getName());
        int totalXml = 0;
        for (FileHeader header : headers) {
            String name = header.getFileName().replace('\\', '/');
            if (header.isDirectory() || name.endsWith("/")) continue;
            if (isApk && isApkSignatureEntry(name)) continue;
            if (name.toLowerCase(Locale.ROOT).endsWith(".xml")) totalXml++;
        }
        int processedXml = 0;
        Map<Integer, ChangedEntry> changedByIndex = new LinkedHashMap<>();
        List<String> signatureEntries = new ArrayList<>();
        try {
            // One ArchiveReader handle for the whole walk. Opening the zip
            // per entry re-parses the central directory thousands of times;
            // that, not the patcher, made large APK scans slow. The reader
            // is closed before any commit so no open handle can block the
            // archive rename on Windows.
            try (ZipCompat.ArchiveReader reader = ZipCompat.openReader(archive)) {
                for (int i = 0; i < headers.size(); i++) {
                    if (counting.cancelled || counting.failed) break;
                    if (checkpoint(progress, counting)) break;
                    FileHeader header = headers.get(i);
                    String name = header.getFileName().replace('\\', '/');
                    if (header.isDirectory() || name.endsWith("/")) continue;
                    if (isApk && isApkSignatureEntry(name)) {
                        // Stale v1 signature material would not verify
                        // against rewritten entries; it is dropped when
                        // the APK is rewritten below and never scanned.
                        signatureEntries.add(name);
                        continue;
                    }
                    if (!name.toLowerCase(Locale.ROOT).endsWith(".xml")) continue;
                    processedXml++;
                    if (progress != null) progress.onProgress(name, processedXml, totalXml);
                    // Cap by the declared size before loading anything: the
                    // patcher rejects documents over its own cap, so there
                    // is no reason to inflate an oversize entry first.
                    if (header.getUncompressedSize() > maxEntryBytes) {
                        counting.skipped++;
                        continue;
                    }
                    byte[] bytes;
                    try (InputStream is = reader.openEntry(name)) {
                        bytes = readBounded(is, maxEntryBytes);
                    } catch (Exception e) {
                        if (TransferCancelledException.isCancellation(e)) {
                            counting.cancelled = true;
                            break;
                        }
                        if (apply) {
                            counting.failed = true;
                            counting.error = "Could not read archive entry " + name
                                    + ": " + Exceptions.briefMessage(e);
                            break;
                        }
                        counting.skipped++;
                        continue;
                    }
                    if (bytes == null) {
                        // Actual size exceeded the cap despite its header.
                        counting.skipped++;
                        continue;
                    }
                    if (!PlainXmlSearchScanner.isBinaryXml(bytes)) continue;
                    if (progress != null) progress.onFile(name, counting.scanned);

                    AxmlStringPoolPatcher.Result result;
                    try {
                        result = AxmlStringPoolPatcher.replace(bytes, options.mode(),
                                options.find(), options.replacement(),
                                options.regex(), options.matchCase());
                    } catch (RuntimeException e) {
                        if (TransferCancelledException.isCancellation(e)) {
                            counting.cancelled = true;
                        } else if (apply) {
                            counting.failed = true;
                            counting.error = Exceptions.briefMessage(e);
                        } else {
                            counting.skipped++;
                            continue;
                        }
                        break;
                    }
                    if (result == null) {
                        counting.skipped++;
                        continue;
                    }

                    counting.scanned++;
                    counting.replacements += result.replacements();
                    if (result.changed()) {
                        counting.changed++;
                        if (apply) {
                            try {
                                changedByIndex.put(i, new ChangedEntry(header,
                                        stageChangedBytes(archive, result.bytes())));
                            } catch (IOException e) {
                                counting.failed = true;
                                counting.error = "Could not stage replaced entry " + name
                                        + ": " + Exceptions.briefMessage(e);
                                break;
                            }
                        }
                    }
                }
            }

            if (counting.cancelled || counting.failed || !apply || changedByIndex.isEmpty()) {
                return counting.outcome();
            }
            try {
                commitArchiveRewrite(archive, headers, changedByIndex, signatureEntries,
                        isApk, progress, counting);
            } catch (TransferCancelledException e) {
                counting.cancelled = true;
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)) {
                    counting.cancelled = true;
                } else {
                    counting.failed = true;
                    counting.error = "Could not rewrite archive: " + Exceptions.briefMessage(e);
                }
            }
            return counting.outcome();
        } catch (TransferCancelledException e) {
            counting.cancelled = true;
            return counting.outcome();
        } catch (IOException e) {
            if (!counting.failed) {
                counting.failed = true;
                counting.error = "Could not read archive: " + Exceptions.briefMessage(e);
            }
            return counting.outcome();
        } catch (RuntimeException e) {
            if (TransferCancelledException.isCancellation(e)) {
                counting.cancelled = true;
            } else if (!counting.failed) {
                counting.failed = true;
                counting.error = Exceptions.briefMessage(e);
            }
            return counting.outcome();
        } finally {
            for (ChangedEntry changed : changedByIndex.values()) {
                if (changed.stagedFile != null) {
                    //noinspection ResultOfMethodCallIgnored
                    changed.stagedFile.delete();
                }
            }
        }
    }

    /**
     * Validates the pattern (and, for TEXT, the regex replacement) before any
     * scan or apply, reusing {@link BatchTextReplaceEngine}'s validator so an
     * invalid pattern or a group reference {@code Matcher.replaceAll} would
     * reject fails up front instead of mid-apply. STRING mode replaces whole
     * values literally, so only its pattern is compiled here.
     */
    private static void validateOptions(Options options) {
        if (options == null || options.mode() == null || options.find() == null
                || options.replacement() == null) {
            throw new IllegalArgumentException("Missing replace options");
        }
        if (!options.regex()) return;
        if (options.mode() == Mode.TEXT) {
            BatchTextReplaceEngine.validateReplacement(options.find(), options.replacement(),
                    true, options.matchCase());
        } else if (options.mode() == Mode.STRING) {
            BatchTextReplaceEngine.buildPattern(options.find(), true, options.matchCase());
        }
        // RES_ID / COLOR ignore the pattern entirely (the dialog hides the
        // regex toggle for them), matching AxmlStringPoolPatcher.
    }

    private static boolean checkpoint(@Nullable Progress progress, Counting counting) {
        if (progress == null) return false;
        try {
            progress.checkpoint();
        } catch (TransferCancelledException e) {
            counting.cancelled = true;
            return true;
        } catch (RuntimeException e) {
            if (TransferCancelledException.isCancellation(e)) {
                counting.cancelled = true;
                return true;
            }
            throw e;
        }
        if (progress.isCancelled()) {
            counting.cancelled = true;
            return true;
        }
        return false;
    }

    private record ChangedEntry(FileHeader header, @Nullable File stagedFile) {
    }

    private record StagedAxmlChange(String virtualPath, boolean existedInBase, @Nullable File stagedFile) {
    }

    private static Outcome runStaged(
            File archive,
            ArchiveStagingSession stagingSession,
            Options options,
            boolean apply,
            @Nullable Progress progress,
            int maxEntryBytes,
            Counting counting) {
        boolean isApk = hasApkExtension(archive.getName());
        List<StagedAxmlChange> stagedChanges = new ArrayList<>();
        try {
            List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                    archive, ArchiveBrowseUtil.getCachedPassword(archive));
            List<ArchiveBrowseUtil.RawEntry> overlay = ArchiveStagingStore.applyOverlay(stagingSession, baseEntries);
            int totalXml = 0;
            for (ArchiveBrowseUtil.RawEntry re : overlay) {
                if (re.isDirectory() || re.path().endsWith("/")) continue;
                String name = re.path().replace('\\', '/');
                if (isApk && isApkSignatureEntry(name)) continue;
                if (name.toLowerCase(Locale.ROOT).endsWith(".xml")) totalXml++;
            }
            int processedXml = 0;
            try (ZipCompat.ArchiveReader reader = ZipCompat.openReader(archive)) {
                for (ArchiveBrowseUtil.RawEntry re : overlay) {
                    if (counting.cancelled || counting.failed) break;
                    if (checkpoint(progress, counting)) break;
                    if (re.isDirectory() || re.path().endsWith("/")) continue;
                    String name = re.path().replace('\\', '/');
                    if (isApk && isApkSignatureEntry(name)) continue;
                    if (!name.toLowerCase(Locale.ROOT).endsWith(".xml")) continue;
                    processedXml++;
                    if (progress != null) progress.onProgress(name, processedXml, totalXml);
                    if (re.size() > maxEntryBytes) {
                        counting.skipped++;
                        continue;
                    }
                    ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(stagingSession, baseEntries, name);
                    if (resolved == null) continue;
                    byte[] bytes;
                    try (InputStream is = (resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile())
                            ? new FileInputStream(resolved.stagedPayloadFile())
                            : reader.openEntry(resolved.originBasePath())) {
                        bytes = readBounded(is, maxEntryBytes);
                    } catch (Exception e) {
                        if (TransferCancelledException.isCancellation(e)) {
                            counting.cancelled = true;
                            break;
                        }
                        if (apply) {
                            counting.failed = true;
                            counting.error = "Could not read archive entry " + name + ": " + Exceptions.briefMessage(e);
                            break;
                        }
                        counting.skipped++;
                        continue;
                    }
                    if (bytes == null) {
                        counting.skipped++;
                        continue;
                    }
                    if (!PlainXmlSearchScanner.isBinaryXml(bytes)) continue;
                    if (progress != null) progress.onFile(name, counting.scanned);
                    AxmlStringPoolPatcher.Result result;
                    try {
                        result = AxmlStringPoolPatcher.replace(bytes, options.mode(),
                                options.find(), options.replacement(),
                                options.regex(), options.matchCase());
                    } catch (RuntimeException e) {
                        if (TransferCancelledException.isCancellation(e)) {
                            counting.cancelled = true;
                        } else if (apply) {
                            counting.failed = true;
                            counting.error = Exceptions.briefMessage(e);
                        } else {
                            counting.skipped++;
                            continue;
                        }
                        break;
                    }
                    if (result == null) {
                        counting.skipped++;
                        continue;
                    }
                    counting.scanned++;
                    counting.replacements += result.replacements();
                    if (result.changed()) {
                        counting.changed++;
                        if (apply) {
                            try {
                                stagedChanges.add(new StagedAxmlChange(
                                        name,
                                        resolved.originBasePath() != null,
                                        stageChangedBytes(archive, result.bytes())));
                            } catch (IOException e) {
                                counting.failed = true;
                                counting.error = "Could not stage replaced entry " + name + ": " + Exceptions.briefMessage(e);
                                break;
                            }
                        }
                    }
                }
            }
            if (counting.cancelled || counting.failed || !apply || stagedChanges.isEmpty()) {
                return counting.outcome();
            }
            for (StagedAxmlChange sc : stagedChanges) {
                if (checkpoint(progress, counting)) break;
                if (sc.stagedFile() != null) {
                    stagingSession.stageUpsertFile(sc.virtualPath(), sc.stagedFile(), sc.existedInBase(), null);
                }
            }
            return counting.outcome();
        } catch (TransferCancelledException e) {
            counting.cancelled = true;
            return counting.outcome();
        } catch (Exception e) {
            if (TransferCancelledException.isCancellation(e)) {
                counting.cancelled = true;
            } else if (!counting.failed) {
                counting.failed = true;
                counting.error = Exceptions.briefMessage(e);
            }
            return counting.outcome();
        } finally {
            for (StagedAxmlChange sc : stagedChanges) {
                if (sc.stagedFile() != null) {
                    //noinspection ResultOfMethodCallIgnored
                    sc.stagedFile().delete();
                }
            }
        }
    }

    /**
     * Writes the rewritten archive. Prefers {@link IncrementalZipUpdater},
     * which copies untouched entries (including directory entries, stored
     * entries and their timestamps/extras) verbatim; falls back to a full
     * zip4j rewrite preserving per-entry method/timestamp/comment when the
     * incremental updater cannot represent the archive.
     */
    private static void commitArchiveRewrite(File archive, List<FileHeader> headers,
            Map<Integer, ChangedEntry> changedByIndex, List<String> signatureEntries,
            boolean isApk, @Nullable Progress progress, Counting counting) throws IOException {
        IncrementalZipUpdater updater = null;
        boolean incrementalUsable = false;
        try {
            updater = new IncrementalZipUpdater(archive);
            incrementalUsable = updater.isSupported()
                    && canUseIncremental(updater, headers, changedByIndex, signatureEntries);
        } catch (Exception e) {
            if (TransferCancelledException.isCancellation(e)) {
                throw new TransferCancelledException();
            }
            updater = null;
            incrementalUsable = false;
        }
        if (updater != null && incrementalUsable) {
            for (Map.Entry<Integer, ChangedEntry> entry : changedByIndex.entrySet()) {
                String name = headers.get(entry.getKey()).getFileName().replace('\\', '/');
                IncrementalZipUpdater.ZipEntryRecord existing =
                        updater.getExistingEntries().get(name);
                // A changed entry that was stored stays stored (and is
                // aligned by the updater); deflated entries may be stored
                // by the updater only when deflating would not shrink them.
                boolean compress = existing == null || existing.method != 0;
                File staged = entry.getValue().stagedFile;
                if (staged != null) {
                    updater.addOrReplace(name, staged, compress);
                } else {
                    throw new IOException("Missing staged data for entry: " + name);
                }
            }
            for (String signature : signatureEntries) {
                updater.delete(signature);
            }
            updater.commitTo(archive);
            return;
        }
        rewriteArchiveWithZip4j(archive, headers, changedByIndex, isApk, progress, counting);
    }

    private static boolean canUseIncremental(IncrementalZipUpdater updater,
            List<FileHeader> headers, Map<Integer, ChangedEntry> changedByIndex,
            List<String> signatureEntries) {
        Map<String, IncrementalZipUpdater.ZipEntryRecord> existing = updater.getExistingEntries();
        for (Integer index : changedByIndex.keySet()) {
            String name = headers.get(index).getFileName().replace('\\', '/');
            if (!existing.containsKey(name)) return false;
        }
        for (String signature : signatureEntries) {
            if (!existing.containsKey(signature)) return false;
        }
        return true;
    }

    private static void rewriteArchiveWithZip4j(File archive, List<FileHeader> headers,
            Map<Integer, ChangedEntry> changedByIndex, boolean isApk,
            @Nullable Progress progress, Counting counting) throws IOException {
        File temp = new File(archive.getParentFile(), "." + archive.getName() + ".axml.tmp");
        if (temp.exists() && !temp.delete()) {
            throw new IOException("cannot create temp archive");
        }
        ZipFile output = null;
        try {
            output = new ZipFile(temp);
            for (int i = 0; i < headers.size(); i++) {
                if (checkpoint(progress, counting)) {
                    throw new TransferCancelledException();
                }
                FileHeader header = headers.get(i);
                String name = header.getFileName().replace('\\', '/');
                if (isApk && isApkSignatureEntry(name)) continue;
                ZipParameters params = new ZipParameters();
                params.setFileNameInZip(name);
                // ZipCompat headers carry epoch millis in lastModifiedTime.
                if (header.getLastModifiedTime() > 0) {
                    params.setLastModifiedFileTime(header.getLastModifiedTime());
                }
                if (header.getFileComment() != null) {
                    params.setFileComment(header.getFileComment());
                }
                boolean directory = header.isDirectory() || name.endsWith("/");
                if (directory) {
                    params.setCompressionMethod(CompressionMethod.STORE);
                    output.addStream(new ByteArrayInputStream(new byte[0]), params);
                    continue;
                }
                CompressionMethod method = header.getCompressionMethod() == CompressionMethod.STORE
                        ? CompressionMethod.STORE : CompressionMethod.DEFLATE;
                params.setCompressionMethod(method);
                ChangedEntry changed = changedByIndex.get(i);
                if (changed != null && changed.stagedFile != null) {
                    try (InputStream is = new FileInputStream(changed.stagedFile)) {
                        output.addStream(is, params);
                    }
                } else {
                    try (InputStream is = ZipCompat.openEntry(archive, name)) {
                        output.addStream(is, params);
                    }
                }
            }
            output.close();
            output = null;
            replaceFile(archive, temp);
        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (Exception ignored) {
                }
            }
            // On success replaceFile renamed temp into place, so this only
            // removes a left-behind partial archive after a failure.
            if (temp.exists()) temp.delete();
        }
    }

    private static File stageChangedBytes(File archive, byte[] bytes) throws IOException {
        File parent = archive.getAbsoluteFile().getParentFile();
        File staged = parent != null
                ? File.createTempFile("axml_entry_", ".tmp", parent)
                : File.createTempFile("axml_entry_", ".tmp");
        try (FileOutputStream out = new FileOutputStream(staged)) {
            out.write(bytes);
        } catch (IOException | RuntimeException e) {
            //noinspection ResultOfMethodCallIgnored
            staged.delete();
            throw e;
        }
        return staged;
    }

    private static boolean isSplitArchive(File archive, List<FileHeader> headers) {
        String lower = archive.getName().toLowerCase(Locale.ROOT);
        if (lower.matches(".*\\.z\\d+$") || lower.endsWith(".zip.001")
                || lower.matches(".*\\.\\d{2,}$") || lower.matches(".*\\.part\\d+\\.[^.]+$")) {
            return true;
        }
        try {
            if (SplitArchiveUtil.getOrderedParts(archive).size() > 1) return true;
        } catch (RuntimeException ignored) {
        }
        for (FileHeader header : headers) {
            if (header.getDiskNumberStart() != 0) return true;
        }
        try (ZipFile zf = new ZipFile(archive)) {
            if (zf.isSplitArchive()) return true;
        } catch (Exception ignored) {
            // zip4j cannot open every method ZipCompat can list; the name,
            // sibling-part and disk-number checks above already ran.
        }
        return false;
    }

    private static boolean hasApkExtension(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(".apk");
    }

    private static boolean isApkSignatureEntry(String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        if (!upper.startsWith("META-INF/")) return false;
        String rest = upper.substring("META-INF/".length());
        if (rest.contains("/")) return false;
        return rest.equals("MANIFEST.MF") || rest.startsWith("SIG-")
                || rest.endsWith(".SF") || rest.endsWith(".RSA")
                || rest.endsWith(".DSA") || rest.endsWith(".EC");
    }

    // ------------------------------------------------------------------ values

    private static String stripIdPrefix(String value) {
        if (value == null) return "";
        String v = value.trim();
        if (v.startsWith("@") || v.startsWith("?")) v = v.substring(1);
        return v;
    }

    public static Long parseResourceId(String value) {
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
    public static Integer parseColor(String value) {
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

    @Nullable
    private static byte[] readBounded(InputStream is, int maxBytes) throws IOException {
        int initial = Math.max(1024, Math.min(Math.max(0, maxBytes), is.available()));
        ByteArrayOutputStream bos = new ByteArrayOutputStream(initial);
        byte[] buffer = new byte[64 * 1024];
        int total = 0;
        int read;
        while ((read = is.read(buffer)) > 0) {
            total += read;
            if (total > maxBytes) return null;
            bos.write(buffer, 0, read);
        }
        return bos.toByteArray();
    }

    private static void replaceFile(File target, File temp) throws IOException {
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
        boolean failed;
        @Nullable String error;

        Outcome outcome() {
            return new Outcome(scanned, changed, replacements, skipped, cancelled, failed, error);
        }
    }
}
