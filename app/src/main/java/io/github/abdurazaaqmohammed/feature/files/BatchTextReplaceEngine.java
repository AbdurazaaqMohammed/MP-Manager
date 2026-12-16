package io.github.abdurazaaqmohammed.feature.files;

import androidx.annotation.NonNull;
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
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.IncrementalZipUpdater;
import io.github.abdurazaaqmohammed.util.archive.SplitArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * Batch find/replace for plain text files on disk and inside zip-family
 * archives. Pure synchronous code; callers run it on the io executor and pass
 * a {@link Progress} for cancellation.
 *
 * <p>Text files are decoded as strict UTF-8 so a misdetected binary is skipped
 * instead of being rewritten with replacement characters. Files up to
 * {@link #MAX_FILE_BYTES} are supported; larger ones are counted as skipped.
 *
 * <p>Archive rewrites go through {@link IncrementalZipUpdater} when it
 * supports the archive (the common case): untouched entries are copied
 * verbatim, so their compression method, timestamps, extra fields and
 * directory entries survive exactly, and only changed entries are
 * recompressed (a changed entry that was stored stays stored; entries the
 * updater rewrites get its default timestamp and no central extra beyond
 * alignment padding, a trade-off for copying everything else verbatim).
 * Archives the
 * incremental updater cannot handle (ZIP64 extras, duplicate entry names,
 * methods other than store/deflate, ...) fall back to a full zip4j rewrite
 * that still preserves each entry's method, timestamp and comment and
 * re-adds directory entries, but cannot preserve extra fields because
 * zip4j's {@code ZipParameters} has no extra-field support.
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
            int skipped, boolean cancelled, boolean failed, @Nullable String error) {
        public Outcome(int filesScanned, int filesChanged, int occurrences,
                int skipped, boolean cancelled) {
            this(filesScanned, filesChanged, occurrences, skipped, cancelled, false, null);
        }

        public Outcome(int filesScanned, int filesChanged, int occurrences,
                int skipped, boolean cancelled, boolean failed) {
            this(filesScanned, filesChanged, occurrences, skipped, cancelled, failed, null);
        }

        public static Outcome cancelled(int scanned, int changed, int occurrences, int skipped) {
            return new Outcome(scanned, changed, occurrences, skipped, true);
        }

        public static Outcome failure(int scanned, int changed, int occurrences, int skipped,
                @Nullable String error) {
            return new Outcome(scanned, changed, occurrences, skipped, false, true, error);
        }
    }

    public interface Progress {
        void onFile(File file, int scanned);

        default void onEntry(File archive, String entryName, int scanned) {
        }

        default void onProgress(String label, int done, int total) {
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
        try {
            validateReplacement(find, replacement, regex, matchCase);
        } catch (IllegalArgumentException e) {
            stats.failed = true;
            stats.error = Exceptions.briefMessage(e);
            return stats.toOutcome();
        }
        String rootCanonical;
        try {
            rootCanonical = root.getCanonicalPath();
        } catch (IOException e) {
            rootCanonical = root.getAbsolutePath();
        }
        Set<String> visitedDirs = new HashSet<>();
        visitedDirs.add(rootCanonical);
        try {
            List<File> files = new java.util.ArrayList<>();
            collectFolderFiles(root, rootCanonical, visitedDirs, subfolders, progress, stats, files);
            int totalFiles = files.size();
            for (int i = 0; i < totalFiles; i++) {
                if (stats.cancelled || stats.failed) break;
                if (checkpoint(progress, stats)) break;
                File f = files.get(i);
                if (progress != null) {
                    progress.onProgress(f.getAbsolutePath(), i + 1, totalFiles);
                    progress.onFile(f, stats.scanned);
                }
                ReplaceResult result;
                try {
                    result = replaceInFile(f, find, replacement, regex, matchCase, apply);
                } catch (TransferCancelledException e) {
                    stats.cancelled = true;
                    break;
                } catch (IOException e) {
                    if (apply) {
                        stats.failed = true;
                        stats.error = "Could not update " + f.getName() + ": " + Exceptions.briefMessage(e);
                        break;
                    }
                    stats.skipped++;
                    continue;
                } catch (RuntimeException e) {
                    if (TransferCancelledException.isCancellation(e)) {
                        stats.cancelled = true;
                        break;
                    }
                    stats.failed = true;
                    stats.error = Exceptions.briefMessage(e);
                    break;
                }
                if (result == null) {
                    stats.skipped++;
                    continue;
                }
                stats.scanned++;
                stats.occurrences += result.occurrences;
                if (result.changed) stats.changed++;
            }
        } catch (TransferCancelledException e) {
            stats.cancelled = true;
        } catch (RuntimeException e) {
            if (TransferCancelledException.isCancellation(e)) {
                stats.cancelled = true;
            } else if (!stats.cancelled && !stats.failed) {
                stats.failed = true;
                stats.error = Exceptions.briefMessage(e);
            }
        }
        return stats.toOutcome();
    }

    private static void collectFolderFiles(File dir, String rootCanonical, Set<String> visitedDirs,
            boolean subfolders, Progress progress, Stats stats, List<File> outFiles) {
        if (checkpoint(progress, stats)) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (stats.cancelled || stats.failed) return;
            if (checkpoint(progress, stats)) return;
            // Never follow symlinks out of (or around) the chosen root: a
            // symlinked directory could escape the root or loop back into it.
            // The canonical containment check and the visited set also guard
            // against junctions / bind mounts that Files.isSymbolicLink
            // does not report, so a loop can neither escape nor recurse
            // forever.
            if (Files.isSymbolicLink(f.toPath())) {
                stats.skipped++;
                continue;
            }
            String canonicalChild;
            try {
                canonicalChild = f.getCanonicalPath();
            } catch (IOException e) {
                stats.skipped++;
                continue;
            }
            if (!isAtOrUnderRoot(canonicalChild, rootCanonical)) {
                stats.skipped++;
                continue;
            }
            if (f.isDirectory()) {
                if (subfolders) {
                    if (!visitedDirs.add(canonicalChild)) {
                        stats.skipped++;
                        continue;
                    }
                    collectFolderFiles(f, rootCanonical, visitedDirs, subfolders, progress, stats, outFiles);
                }
                continue;
            }
            if (!f.isFile()) continue;
            if (isBinaryName(f.getName())) {
                stats.skipped++;
                continue;
            }
            outFiles.add(f);
        }
    }

    private static boolean checkpoint(@Nullable Progress progress, Stats stats) {
        if (progress == null) return false;
        try {
            progress.checkpoint();
        } catch (TransferCancelledException e) {
            stats.cancelled = true;
            return true;
        } catch (RuntimeException e) {
            if (TransferCancelledException.isCancellation(e)) {
                stats.cancelled = true;
                return true;
            }
            throw e;
        }
        if (progress.isCancelled()) {
            stats.cancelled = true;
            return true;
        }
        return false;
    }

    private static boolean isAtOrUnderRoot(String path, String root) {
        if (path.equals(root)) return true;
        String prefix = root.endsWith(File.separator) ? root : root + File.separator;
        if (path.startsWith(prefix)) return true;
        // Canonical paths keep the casing of the volume entry points, which
        // can differ between the root the user picked and children listed
        // from it on case-insensitive (Windows) volumes.
        if (path.equalsIgnoreCase(root)) return true;
        return path.length() >= prefix.length()
                && path.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    // --------------------------------------------------------------- archive

    public static Outcome runArchive(@NonNull File archive, @NonNull String find, @NonNull String replacement,
            boolean regex, boolean matchCase, boolean subfolders, boolean apply, @Nullable Progress progress) {
        return runArchive(archive, null, find, replacement, regex, matchCase, subfolders, apply, progress);
    }

    public static Outcome runArchive(@NonNull File archive, @Nullable ArchiveStagingSession stagingSession,
            @NonNull String find, @NonNull String replacement,
            boolean regex, boolean matchCase, boolean subfolders, boolean apply, @Nullable Progress progress) {
        Stats stats = new Stats();
        try {
            validateReplacement(find, replacement, regex, matchCase);
        } catch (IllegalArgumentException e) {
            stats.failed = true;
            stats.error = Exceptions.briefMessage(e);
            return stats.toOutcome();
        }
        List<FileHeader> headers;
        try {
            headers = ZipCompat.listHeaders(archive);
        } catch (TransferCancelledException e) {
            stats.cancelled = true;
            return stats.toOutcome();
        } catch (Exception e) {
            stats.failed = true;
            stats.error = "Could not read archive: " + Exceptions.briefMessage(e);
            return stats.toOutcome();
        }
        // Reject encrypted and split archives up front: neither can be
        // rewritten safely here, and failing later (mid-copy) would leave a
        // half-written archive or a misleading "no matches" result.
        for (FileHeader header : headers) {
            if (header.isEncrypted()) {
                stats.failed = true;
                stats.error = "Encrypted archives are not supported";
                return stats.toOutcome();
            }
        }
        if (isSplitArchive(archive, headers)) {
            stats.failed = true;
            stats.error = "Split archives are not supported";
            return stats.toOutcome();
        }

        if (stagingSession != null) {
            return runArchiveStaged(archive, stagingSession, find, replacement, regex, matchCase,
                    subfolders, apply, progress, stats);
        }

        boolean isApk = hasApkExtension(archive.getName());
        int totalCandidates = 0;
        for (FileHeader header : headers) {
            String name = header.getFileName().replace('\\', '/');
            if (header.isDirectory() || name.endsWith("/")) continue;
            if (isApk && isApkSignatureEntry(name)) continue;
            if (!subfolders && name.contains("/")) continue;
            if (!isBinaryName(name)) totalCandidates++;
        }
        int processedCandidates = 0;
        Map<Integer, ChangedEntry> changedByIndex = new LinkedHashMap<>();
        List<String> signatureEntries = new java.util.ArrayList<>();
        try {
            for (int i = 0; i < headers.size(); i++) {
                if (stats.cancelled || stats.failed) break;
                if (checkpoint(progress, stats)) break;
                FileHeader header = headers.get(i);
                String name = header.getFileName().replace('\\', '/');
                if (header.isDirectory() || name.endsWith("/")) continue;
                if (isApk && isApkSignatureEntry(name)) {
                    // Stale v1 signature material would not verify against
                    // rewritten entries; it is dropped when the APK is
                    // rewritten below and never counted as a match.
                    signatureEntries.add(name);
                    continue;
                }
                if (!subfolders && name.contains("/")) continue;
                if (isBinaryName(name)) {
                    stats.skipped++;
                    continue;
                }
                processedCandidates++;
                if (progress != null) progress.onProgress(name, processedCandidates, totalCandidates);
                byte[] bytes;
                try (InputStream is = ZipCompat.openEntry(archive, name)) {
                    bytes = readBounded(is);
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e)) {
                        stats.cancelled = true;
                        break;
                    }
                    stats.skipped++;
                    if (apply) {
                        stats.failed = true;
                        stats.error = "Could not read archive entry " + name + ": " + Exceptions.briefMessage(e);
                        break;
                    }
                    continue;
                }
                if (bytes == null) {
                    stats.skipped++;
                    continue;
                }
                if (progress != null) progress.onEntry(archive, name, stats.scanned);
                ReplaceResult result;
                try {
                    result = replaceInBytes(bytes, find, replacement, regex, matchCase);
                } catch (RuntimeException e) {
                    if (TransferCancelledException.isCancellation(e)) {
                        stats.cancelled = true;
                    } else {
                        stats.failed = true;
                        stats.error = Exceptions.briefMessage(e);
                    }
                    break;
                }
                if (result == null) {
                    stats.skipped++;
                    continue;
                }
                stats.scanned++;
                stats.occurrences += result.occurrences;
                if (result.changed) {
                    stats.changed++;
                    if (apply) {
                        try {
                            changedByIndex.put(i, new ChangedEntry(header,
                                    stageChangedBytes(archive, result.bytes)));
                        } catch (IOException e) {
                            stats.failed = true;
                            stats.error = "Could not stage replaced entry " + name + ": "
                                    + Exceptions.briefMessage(e);
                            break;
                        }
                    }
                }
            }

            if (stats.cancelled || stats.failed || !apply || changedByIndex.isEmpty()) {
                return stats.toOutcome();
            }
            try {
                commitArchiveRewrite(archive, headers, changedByIndex, signatureEntries, isApk,
                        progress, stats);
            } catch (TransferCancelledException e) {
                stats.cancelled = true;
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)) {
                    stats.cancelled = true;
                } else {
                    stats.failed = true;
                    stats.error = "Could not rewrite archive: " + Exceptions.briefMessage(e);
                }
            }
            return stats.toOutcome();
        } catch (TransferCancelledException e) {
            stats.cancelled = true;
            return stats.toOutcome();
        } catch (RuntimeException e) {
            if (TransferCancelledException.isCancellation(e)) {
                stats.cancelled = true;
            } else if (!stats.failed) {
                stats.failed = true;
                stats.error = Exceptions.briefMessage(e);
            }
            return stats.toOutcome();
        } finally {
            for (ChangedEntry changed : changedByIndex.values()) {
                if (changed.stagedFile != null) {
                    //noinspection ResultOfMethodCallIgnored
                    changed.stagedFile.delete();
                }
            }
        }
    }

    private record ChangedEntry(FileHeader header, @Nullable File stagedFile) {
    }

    private record StagedReplacement(String virtualPath, boolean existedInBase, @Nullable File stagedFile) {
    }

    private static Outcome runArchiveStaged(
            @NonNull File archive,
            @NonNull ArchiveStagingSession stagingSession,
            @NonNull String find,
            @NonNull String replacement,
            boolean regex,
            boolean matchCase,
            boolean subfolders,
            boolean apply,
            @Nullable Progress progress,
            Stats stats) {
        boolean isApk = hasApkExtension(archive.getName());
        List<StagedReplacement> stagedReplacements = new java.util.ArrayList<>();
        try {
            List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                    archive, ArchiveBrowseUtil.getCachedPassword(archive));
            List<ArchiveBrowseUtil.RawEntry> overlay = ArchiveStagingStore.applyOverlay(stagingSession, baseEntries);
            int totalCandidates = 0;
            for (ArchiveBrowseUtil.RawEntry re : overlay) {
                if (re.isDirectory() || re.path().endsWith("/")) continue;
                String name = re.path().replace('\\', '/');
                if (isApk && isApkSignatureEntry(name)) continue;
                if (!subfolders && name.contains("/")) continue;
                if (!isBinaryName(name)) totalCandidates++;
            }
            int processedCandidates = 0;
            for (ArchiveBrowseUtil.RawEntry re : overlay) {
                if (stats.cancelled || stats.failed) break;
                if (checkpoint(progress, stats)) break;
                if (re.isDirectory() || re.path().endsWith("/")) continue;
                String name = re.path().replace('\\', '/');
                if (isApk && isApkSignatureEntry(name)) continue;
                if (!subfolders && name.contains("/")) continue;
                if (isBinaryName(name)) {
                    stats.skipped++;
                    continue;
                }
                processedCandidates++;
                if (progress != null) progress.onProgress(name, processedCandidates, totalCandidates);
                ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(stagingSession, baseEntries, name);
                if (resolved == null) continue;
                byte[] bytes;
                try (InputStream is = (resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile())
                        ? new FileInputStream(resolved.stagedPayloadFile())
                        : ZipCompat.openEntry(archive, resolved.originBasePath())) {
                    bytes = readBounded(is);
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e)) {
                        stats.cancelled = true;
                        break;
                    }
                    stats.skipped++;
                    if (apply) {
                        stats.failed = true;
                        stats.error = "Could not read archive entry " + name + ": " + Exceptions.briefMessage(e);
                        break;
                    }
                    continue;
                }
                if (bytes == null) {
                    stats.skipped++;
                    continue;
                }
                if (progress != null) progress.onEntry(archive, name, stats.scanned);
                ReplaceResult result;
                try {
                    result = replaceInBytes(bytes, find, replacement, regex, matchCase);
                } catch (RuntimeException e) {
                    if (TransferCancelledException.isCancellation(e)) {
                        stats.cancelled = true;
                    } else {
                        stats.failed = true;
                        stats.error = Exceptions.briefMessage(e);
                    }
                    break;
                }
                if (result == null) {
                    stats.skipped++;
                    continue;
                }
                stats.scanned++;
                stats.occurrences += result.occurrences;
                if (result.changed) {
                    stats.changed++;
                    if (apply) {
                        try {
                            stagedReplacements.add(new StagedReplacement(
                                    name,
                                    resolved.originBasePath() != null,
                                    stageChangedBytes(archive, result.bytes)));
                        } catch (IOException e) {
                            stats.failed = true;
                            stats.error = "Could not stage replaced entry " + name + ": " + Exceptions.briefMessage(e);
                            break;
                        }
                    }
                }
            }
            if (stats.cancelled || stats.failed || !apply || stagedReplacements.isEmpty()) {
                return stats.toOutcome();
            }
            for (StagedReplacement sr : stagedReplacements) {
                if (checkpoint(progress, stats)) break;
                if (sr.stagedFile() != null) {
                    stagingSession.stageUpsertFile(sr.virtualPath(), sr.stagedFile(), sr.existedInBase(), null);
                }
            }
            return stats.toOutcome();
        } catch (TransferCancelledException e) {
            stats.cancelled = true;
            return stats.toOutcome();
        } catch (Exception e) {
            if (TransferCancelledException.isCancellation(e)) {
                stats.cancelled = true;
            } else if (!stats.failed) {
                stats.failed = true;
                stats.error = Exceptions.briefMessage(e);
            }
            return stats.toOutcome();
        } finally {
            for (StagedReplacement sr : stagedReplacements) {
                if (sr.stagedFile() != null) {
                    //noinspection ResultOfMethodCallIgnored
                    sr.stagedFile().delete();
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
            boolean isApk, @Nullable Progress progress, Stats stats) throws IOException {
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
        rewriteArchiveWithZip4j(archive, headers, changedByIndex, isApk, progress, stats);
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
            @Nullable Progress progress, Stats stats) throws IOException {
        File temp = new File(archive.getParentFile(), "." + archive.getName() + ".mprepl.tmp");
        if (temp.exists() && !temp.delete()) {
            throw new IOException("cannot create temp archive");
        }
        ZipFile output = null;
        try {
            output = new ZipFile(temp);
            for (int i = 0; i < headers.size(); i++) {
                if (checkpoint(progress, stats)) {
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
                ? File.createTempFile("mprepl_entry_", ".tmp", parent)
                : File.createTempFile("mprepl_entry_", ".tmp");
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
        // StringBuffer overloads: the StringBuilder ones are API 34+.
        StringBuffer sb = new StringBuffer(body.length());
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

    /**
     * Validates {@code find}/{@code replacement} before any scan or apply,
     * so an invalid pattern or a replacement that
     * {@link Matcher#appendReplacement} would reject (group reference beyond
     * the pattern, dangling {@code $} or {@code \}, unknown named group)
     * fails up front instead of throwing mid-apply.
     *
     * @throws IllegalArgumentException if the pattern is invalid
     *         ({@link PatternSyntaxException}) or the replacement is invalid
     *         for a regex search; a literal replacement is always valid
     */
    public static void validateReplacement(@NonNull String find, @NonNull String replacement,
            boolean regex, boolean matchCase) {
        if (!regex) return;
        Pattern pattern = buildPattern(find, true, matchCase);
        validateRegexReplacement(pattern, replacement);
    }

    /**
     * Regex-only counterpart of {@link #validateReplacement(String, String, boolean, boolean)}
     * for an already-compiled pattern. Mirrors the parsing of
     * {@link Matcher#appendReplacement}: {@code \} escapes the next char,
     * {@code $n} is a group reference (extra digits past a valid group
     * number stay literal, e.g. {@code $12} with one group twice is group 1
     * plus {@code "2"}), and {@code ${name}} names a capturing group.
     *
     * @throws IllegalArgumentException if the replacement would be rejected
     */
    public static void validateRegexReplacement(@NonNull Pattern pattern,
            @NonNull String replacement) {
        int groupCount = pattern.matcher("").groupCount();
        Set<String> namedGroups = null;
        for (int i = 0; i < replacement.length(); i++) {
            char c = replacement.charAt(i);
            if (c == '\\') {
                if (i + 1 >= replacement.length()) {
                    throw new IllegalArgumentException(
                            "Replacement ends with a dangling '\\'");
                }
                i++;
                continue;
            }
            if (c != '$') continue;
            if (i + 1 >= replacement.length()) {
                throw new IllegalArgumentException(
                        "Replacement ends with a dangling '$'");
            }
            char next = replacement.charAt(i + 1);
            if (next == '{') {
                int end = replacement.indexOf('}', i + 2);
                if (end < 0) {
                    throw new IllegalArgumentException(
                            "Replacement has an unclosed '${' group reference");
                }
                String name = replacement.substring(i + 2, end);
                if (name.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Replacement has an empty '${}' group reference");
                }
                if (namedGroups == null) namedGroups = namedGroupsOf(pattern);
                if (!namedGroups.contains(name)) {
                    throw new IllegalArgumentException(
                            "Replacement references unknown group {" + name + "}");
                }
                i = end;
                continue;
            }
            if (next < '0' || next > '9') {
                throw new IllegalArgumentException(
                        "Replacement has an illegal group reference '$" + next + "'");
            }
            int ref = next - '0';
            if (ref > groupCount) {
                throw new IllegalArgumentException("Replacement references group " + ref
                        + " but the pattern has only " + groupCount + " group(s)");
            }
            int j = i + 2;
            while (j < replacement.length()) {
                char d = replacement.charAt(j);
                if (d < '0' || d > '9') break;
                int candidate = ref * 10 + (d - '0');
                if (candidate > groupCount) break;
                ref = candidate;
                j++;
            }
            i = j - 1;
        }
    }

    private static Set<String> namedGroupsOf(Pattern pattern) {
        String source = pattern.pattern();
        Set<String> names = new HashSet<>();
        boolean inClass = false;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '\\') {
                i++;
                continue;
            }
            if (inClass) {
                if (c == ']') inClass = false;
                continue;
            }
            if (c == '[') {
                inClass = true;
                continue;
            }
            if (c == '(' && source.startsWith("(?<", i)) {
                int nameStart = i + 3;
                if (nameStart < source.length()
                        && source.charAt(nameStart) != '=' && source.charAt(nameStart) != '!') {
                    int end = source.indexOf('>', nameStart);
                    if (end > nameStart) names.add(source.substring(nameStart, end));
                }
            }
        }
        return names;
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
        boolean failed;
        @Nullable String error;

        Outcome toOutcome() {
            return new Outcome(scanned, changed, occurrences, skipped, cancelled, failed, error);
        }
    }
}
