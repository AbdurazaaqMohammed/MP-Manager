package io.github.abdurazaaqmohammed.util.archive;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Streams an archive and verifies every entry: CRC where the format exposes
 * one (ZIP, 7z) and declared size where it does not (TAR, RAR, single-stream
 * compressors). Designed for the archive integrity screen: per-entry
 * results, capped retained rows, and cancellation polled mid-entry.
 *
 * <p>ZIP and 7z are read directly, because both expose a stored CRC. Other
 * formats go through {@link ArchiveBrowseUtil#openEntry}, which already owns
 * the per-format readers and password handling; there a decode exception or a
 * short read is the failure signal.
 *
 * <p>This class never throws for a bad archive: the container failure lands in
 * {@link ArchiveIntegrityReport#fatalError} so the report stays displayable.
 * Callers run it on a worker thread.
 */
public final class ArchiveIntegrityChecker {

    /**
     * Progress / cancellation hook. {@link #onProgress} and
     * {@link #isCancelled()} are consulted between entries, and
     * {@link #checkpoint()} is polled while an entry drains.
     */
    public interface Listener {
        boolean isCancelled();

        void onProgress(int done, int total, String path);

        /**
         * Poll point invoked at least once per buffer while an entry is being
         * drained, so cancelling (or pausing) a single large entry still takes
         * effect mid-entry instead of only at the next entry. Returning
         * {@code false} aborts the entry being drained — no row is recorded
         * for it — and stops the whole run as cancelled.
         *
         * <p>The default delegates to {@link #isCancelled()}. A pause-capable
         * implementation parks here (for example by delegating to
         * {@code TransferControl.checkpoint()}) and returns {@code false}
         * once the operation is cancelled.
         */
        default boolean checkpoint() {
            return !isCancelled();
        }
    }

    private static final int BUFFER_BYTES = 128 * 1024;
    /** Retained ok rows cap; totals are tracked separately in the report. */
    private static final int MAX_RETAINED_OK_ENTRIES = 1000;
    /** Retained failed rows cap; totals are tracked separately in the report. */
    private static final int MAX_RETAINED_FAILED_ENTRIES = 1000;

    private ArchiveIntegrityChecker() {
    }

    /** Verifies the archive; returns a report even when the container is broken. */
    public static ArchiveIntegrityReport test(File archive, char[] password, Listener listener) {
        long started = System.nanoTime();
        String name = archive == null ? "" : archive.getName();
        if (archive == null || !archive.isFile()) {
            return failure(name, "missing", "The archive does not exist");
        }
        ArchiveBrowseUtil.ArchiveType type = ArchiveBrowseUtil.detectArchiveType(archive);
        if (type == ArchiveBrowseUtil.ArchiveType.NONE) {
            return failure(name, type.name(), "Not a recognizable archive");
        }
        Run run = new Run(listener);
        try {
            switch (type) {
                case ZIP:
                    run.testZip(archive, password);
                    break;
                case SEVEN_Z:
                    run.testSevenZ(archive, password);
                    break;
                default:
                    run.testGeneric(archive, password);
                    break;
            }
        } catch (IOException | RuntimeException e) {
            run.fatal = messageOf(e);
        }
        return new ArchiveIntegrityReport(name, type.name(), run.entries,
                run.fatal, run.cancelled, run.bytes, millisSince(started),
                run.checked, run.failed);
    }

    private static final class Run {
        final Listener listener;
        final List<ArchiveIntegrityReport.Entry> entries = new ArrayList<>();
        long bytes;
        boolean cancelled;
        String fatal;
        /** Completed entries (ok + failed), counted even when not retained. */
        int checked;
        /** Failed completed entries, counted even when not retained. */
        int failed;
        int retainedOk;
        int retainedFailed;

        Run(Listener listener) {
            this.listener = listener;
        }

        /**
         * Counts a completed entry and retains it only while its ok/failed
         * retention cap lasts, so the report row list stays bounded on
         * archives with 10^5+ entries while totals remain true.
         */
        void addEntry(ArchiveIntegrityReport.Entry entry) {
            checked++;
            if (entry.ok) {
                if (retainedOk < MAX_RETAINED_OK_ENTRIES) {
                    entries.add(entry);
                    retainedOk++;
                }
            } else {
                failed++;
                if (retainedFailed < MAX_RETAINED_FAILED_ENTRIES) {
                    entries.add(entry);
                    retainedFailed++;
                }
            }
        }

        void testZip(File archive, char[] password) throws IOException {
            ZipFile zip;
            try {
                zip = new ZipFile(archive);
            } catch (IOException e) {
                // The platform reader refuses to even open a zip whose central
                // directory flags an encrypted entry. Fall back to zip4j, which
                // understands the encryption, so results stay per-entry.
                if (looksEncrypted(e)) {
                    testZipEncrypted(archive, password);
                    return;
                }
                throw e;
            }
            try (ZipFile open = zip) {
                List<ZipEntry> files = new ArrayList<>();
                Enumeration<? extends ZipEntry> all = zip.entries();
                while (all.hasMoreElements()) {
                    ZipEntry entry = all.nextElement();
                    if (!entry.isDirectory()) files.add(entry);
                }
                // AES entries (method 99) open cleanly at the central directory
                // but the platform reader returns ciphertext garbage (stored
                // CRC is 0), so route them to zip4j up front (§8.100).
                for (ZipEntry entry : files) {
                    if (entry.getMethod() == 99) {
                        testZipEncrypted(archive, password);
                        return;
                    }
                }
                // Other encrypted entries throw on read; probe the first entry
                // so they still route to the zip4j pass.
                if (!files.isEmpty()) {
                    try (InputStream probe = zip.getInputStream(files.get(0))) {
                        probe.read();
                    } catch (IOException e) {
                        if (looksEncrypted(e)) {
                            testZipEncrypted(archive, password);
                            return;
                        }
                        throw e;
                    }
                }
                int total = files.size();
                for (int i = 0; i < total; i++) {
                    ZipEntry entry = files.get(i);
                    if (stopped(i, total, entry.getName())) return;
                    long expectedCrc = entry.getCrc();
                    long declared = entry.getSize();
                    try (InputStream in = new BufferedInputStream(zip.getInputStream(entry))) {
                        Read read = drain(in);
                        bytes += read.bytes;
                        String error = null;
                        if (declared >= 0 && read.bytes != declared) {
                            error = "Expected " + declared + " bytes, read " + read.bytes;
                        } else if (expectedCrc >= 0 && read.crc != expectedCrc) {
                            error = String.format("CRC mismatch: expected %08x, read %08x",
                                    expectedCrc, read.crc);
                        }
                        addEntry(new ArchiveIntegrityReport.Entry(entry.getName(), declared,
                                read.bytes, expectedCrc, read.crc, error == null, error));
                    } catch (Cancelled e) {
                        // Aborted mid-entry by the listener: no row for it.
                        cancelled = true;
                        return;
                    } catch (IOException | RuntimeException e) {
                        addEntry(new ArchiveIntegrityReport.Entry(entry.getName(), declared,
                                -1, expectedCrc, -1, false, messageOf(e)));
                    }
                }
            }
        }

        /**
         * Encrypted-zip pass. Sizes and CRCs come from the zip4j central
         * directory; a wrong or missing password surfaces as a per-entry
         * failure instead of a container error, so the report still lists
         * every file.
         */
        void testZipEncrypted(File archive, char[] password) throws IOException {
            net.lingala.zip4j.ZipFile zip = password == null
                    ? new net.lingala.zip4j.ZipFile(archive)
                    : new net.lingala.zip4j.ZipFile(archive, password);
            // zip4j streams read from the ZipFile handle, so it must stay open
            // for the whole pass and close on every exit, including throws.
            try (net.lingala.zip4j.ZipFile open = zip) {
                List<net.lingala.zip4j.model.FileHeader> files = new ArrayList<>();
                for (net.lingala.zip4j.model.FileHeader header : zip.getFileHeaders()) {
                    if (!header.isDirectory()) files.add(header);
                }
                int total = files.size();
                for (int i = 0; i < total; i++) {
                    net.lingala.zip4j.model.FileHeader header = files.get(i);
                    if (stopped(i, total, header.getFileName())) return;
                    long expectedCrc = header.getCrc();
                    long declared = header.getUncompressedSize();
                    try (InputStream in = new BufferedInputStream(zip.getInputStream(header))) {
                        Read read = drain(in);
                        bytes += read.bytes;
                        String error = null;
                        // AES entries carry CRC 0 in the header (the real CRC
                        // lives in the AES extra field); decryption integrity
                        // is still enforced by the size check + auth tag (§8.100).
                        boolean aes = header.getEncryptionMethod()
                                == net.lingala.zip4j.model.enums.EncryptionMethod.AES;
                        if (declared >= 0 && read.bytes != declared) {
                            error = "Expected " + declared + " bytes, read " + read.bytes;
                        } else if (!aes && expectedCrc >= 0 && read.crc != expectedCrc) {
                            error = String.format("CRC mismatch: expected %08x, read %08x",
                                    expectedCrc, read.crc);
                        }
                        addEntry(new ArchiveIntegrityReport.Entry(header.getFileName(), declared,
                                read.bytes, expectedCrc, read.crc, error == null, error));
                    } catch (Cancelled e) {
                        // Aborted mid-entry by the listener: no row for it.
                        cancelled = true;
                        return;
                    } catch (IOException | RuntimeException e) {
                        addEntry(new ArchiveIntegrityReport.Entry(header.getFileName(), declared,
                                -1, expectedCrc, -1, false, messageOf(e)));
                    }
                }
            }
        }

        private static boolean looksEncrypted(Throwable error) {
            for (Throwable cause = error; cause != null; cause = cause.getCause()) {
                String message = cause.getMessage();
                if (message != null) {
                    String lower = message.toLowerCase(java.util.Locale.ROOT);
                    if (lower.contains("encrypt") || lower.contains("password")) return true;
                }
            }
            return false;
        }

        void testSevenZ(File archive, char[] password) throws IOException {
            byte[] pass = password == null ? null
                    : new String(password).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            SevenZFile sevenZ = pass == null ? new SevenZFile(archive)
                    : new SevenZFile(archive, pass);
            try (SevenZFile open = sevenZ) {
                List<SevenZArchiveEntry> files = new ArrayList<>();
                for (SevenZArchiveEntry entry : sevenZ.getEntries()) {
                    if (!entry.isDirectory()) files.add(entry);
                }
                int total = files.size();
                for (int i = 0; i < total; i++) {
                    SevenZArchiveEntry entry = files.get(i);
                    if (stopped(i, total, entry.getName())) return;
                    long expectedCrc = entry.getHasCrc() ? entry.getCrcValue() : -1;
                    long declared = entry.getSize();
                    try (InputStream in = new BufferedInputStream(sevenZ.getInputStream(entry))) {
                        Read read = drain(in);
                        bytes += read.bytes;
                        String error = null;
                        if (declared >= 0 && read.bytes != declared) {
                            error = "Expected " + declared + " bytes, read " + read.bytes;
                        } else if (expectedCrc >= 0 && read.crc != expectedCrc) {
                            error = String.format("CRC mismatch: expected %08x, read %08x",
                                    expectedCrc, read.crc);
                        }
                        addEntry(new ArchiveIntegrityReport.Entry(entry.getName(), declared,
                                read.bytes, expectedCrc, read.crc, error == null, error));
                    } catch (Cancelled e) {
                        // Aborted mid-entry by the listener: no row for it.
                        cancelled = true;
                        return;
                    } catch (IOException | RuntimeException e) {
                        addEntry(new ArchiveIntegrityReport.Entry(entry.getName(), declared,
                                -1, expectedCrc, -1, false, messageOf(e)));
                    }
                }
            }
        }

        void testGeneric(File archive, char[] password) throws IOException {
            List<ArchiveBrowseUtil.RawEntry> files = new ArrayList<>();
            for (ArchiveBrowseUtil.RawEntry entry : ArchiveBrowseUtil.listEntries(archive, password)) {
                if (!entry.isDirectory()) files.add(entry);
            }
            int total = files.size();
            for (int i = 0; i < total; i++) {
                ArchiveBrowseUtil.RawEntry entry = files.get(i);
                if (stopped(i, total, entry.path())) return;
                try (InputStream in = new BufferedInputStream(
                        ArchiveBrowseUtil.openEntry(archive, entry.path(), password))) {
                    Read read = drain(in);
                    bytes += read.bytes;
                    String error = null;
                    if (entry.size() > 0 && read.bytes != entry.size()) {
                        error = "Expected " + entry.size() + " bytes, read " + read.bytes;
                    }
                    addEntry(new ArchiveIntegrityReport.Entry(entry.path(), entry.size(),
                            read.bytes, -1, -1, error == null, error));
                } catch (Cancelled e) {
                    // Aborted mid-entry by the listener: no row for it.
                    cancelled = true;
                    return;
                } catch (IOException | RuntimeException e) {
                    addEntry(new ArchiveIntegrityReport.Entry(entry.path(), entry.size(),
                            -1, -1, -1, false, messageOf(e)));
                }
            }
        }

        private boolean stopped(int done, int total, String path) {
            if (listener != null) {
                listener.onProgress(done, total, path);
                if (listener.isCancelled()) {
                    cancelled = true;
                    return true;
                }
            }
            return false;
        }

        /**
         * Drains one entry, polling {@link Listener#checkpoint()} after every
         * buffer so a cancel (or a pause park) lands mid-entry. When the
         * checkpoint refuses, the entry is aborted via {@link Cancelled} and
         * the caller records no row for it. There is no early bound against
         * the declared size: a mismatch is only judged after the drain.
         */
        Read drain(InputStream in) throws IOException {
            CRC32 crc = new CRC32();
            byte[] buffer = new byte[BUFFER_BYTES];
            long bytesRead = 0;
            int read;
            while ((read = in.read(buffer)) > 0) {
                crc.update(buffer, 0, read);
                bytesRead += read;
                if (listener != null && !listener.checkpoint()) {
                    cancelled = true;
                    throw new Cancelled();
                }
            }
            return new Read(bytesRead, crc.getValue());
        }

        /** Internal abort signal for a mid-entry checkpoint refusal. */
        private static final class Cancelled extends RuntimeException {
            Cancelled() {
                super("cancelled", null, false, false);
            }
        }
    }

    private static final class Read {
        final long bytes;
        final long crc;

        Read(long bytes, long crc) {
            this.bytes = bytes;
            this.crc = crc;
        }
    }

    private static ArchiveIntegrityReport failure(String name, String format, String error) {
        return new ArchiveIntegrityReport(name, format, new ArrayList<>(),
                error, false, 0, 0);
    }

    private static String messageOf(Throwable error) {
        String message = error.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return error.getClass().getSimpleName();
        }
        return message;
    }

    private static long millisSince(long startedNanos) {
        return Math.max(0, (System.nanoTime() - startedNanos) / 1_000_000L);
    }
}
