package io.github.abdurazaaqmohammed.util.archive;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.util.archive.ArchiveIntegrityChecker;
import io.github.abdu.util.archive.ArchiveIntegrityReport;

public class ArchiveIntegrityCheckerTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void validStoredZipPasses() throws Exception {
        File zip = zip("a.txt", "hello world", "b.txt", "second file");
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip, null, null);
        assertNull(report.fatalError);
        assertTrue(report.isOk());
        assertEquals(2, report.entries.size());
        assertEquals(0, report.failedCount());
        assertTrue(report.bytesChecked > 0);
        assertTrue(report.entries.get(0).expectedCrc >= 0);
        assertEquals(report.entries.get(0).expectedCrc, report.entries.get(0).actualCrc);
    }

    @Test
    public void validDeflatedZipPasses() throws Exception {
        File zip = folder.newFile("deflated.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            for (int i = 0; i < 50; i++) {
                out.putNextEntry(new ZipEntry("dir/file" + i + ".txt"));
                out.write(("compressible line " + i + "\n").repeat(20)
                        .getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip, null, null);
        assertTrue(report.isOk());
        assertEquals(50, report.entries.size());
    }

    @Test
    public void corruptedStoredEntryReportsCrcMismatch() throws Exception {
        File zip = zip("payload.txt", "MARKER-0123456789-END");
        flipByteInPayload(zip, "MARKER-0123456789-END".getBytes(StandardCharsets.UTF_8));
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip, null, null);
        assertNull(report.fatalError);
        assertFalse(report.isOk());
        assertEquals(1, report.failedCount());
        assertNotNull(report.entries.get(0).error);
        assertTrue(report.entries.get(0).error.contains("CRC"));
    }

    @Test
    public void truncatedZipDoesNotPass() throws Exception {
        File zip = zip("data.bin", "0123456789".repeat(100));
        byte[] all = Files.readAllBytes(zip.toPath());
        File truncated = folder.newFile("truncated.zip");
        try (FileOutputStream out = new FileOutputStream(truncated)) {
            out.write(all, 0, all.length - 30);
        }
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(truncated, null, null);
        assertFalse(report.isOk());
        assertTrue(report.fatalError != null || report.failedCount() > 0);
    }

    @Test
    public void directoriesAreSkipped() throws Exception {
        File zip = folder.newFile("dirs.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("folder/"));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("folder/file.txt"));
            out.write("x".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip, null, null);
        assertEquals(1, report.entries.size());
        assertEquals("folder/file.txt", report.entries.get(0).path);
    }

    @Test
    public void emptyZipIsOk() throws Exception {
        File zip = folder.newFile("empty.zip");
        try (ZipOutputStream ignored = new ZipOutputStream(new FileOutputStream(zip))) {
            // no entries
        }
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip, null, null);
        assertTrue(report.isOk());
        assertEquals(0, report.entries.size());
    }

    @Test
    public void missingFileReportsFatalError() {
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(
                new File(folder.getRoot(), "nope.zip"), null, null);
        assertFalse(report.isOk());
        assertNotNull(report.fatalError);
    }

    @Test
    public void nonArchiveReportsFatalError() throws Exception {
        File file = folder.newFile("plain.bin");
        Files.write(file.toPath(), "not an archive".getBytes(StandardCharsets.UTF_8));
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(file, null, null);
        assertFalse(report.isOk());
        assertNotNull(report.fatalError);
    }

    @Test
    public void cancellationStopsEarly() throws Exception {
        File zip = folder.newFile("many.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            for (int i = 0; i < 20; i++) {
                out.putNextEntry(new ZipEntry("f" + i));
                out.write(("data" + i).getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        int[] calls = {0};
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip, null,
                new ArchiveIntegrityChecker.Listener() {
                    @Override
                    public boolean isCancelled() {
                        return calls[0] >= 3;
                    }

                    @Override
                    public void onProgress(int done, int total, String path) {
                        calls[0]++;
                    }
                });
        assertTrue(report.cancelled);
        assertFalse(report.isOk());
        assertTrue(report.entries.size() < 20);
    }

    /**
     * B1: a single large stored entry must abort mid-drain — not only at the
     * next entry — when the progress listener cancels from its per-buffer
     * checkpoint. The aborted entry gets no completed row and the run
     * returns promptly, well before the entry's buffers are exhausted.
     */
    @Test
    public void cancellationDuringSingleLargeEntryDrainAbortsWithoutRow() throws Exception {
        byte[] body = new byte[4 * 1024 * 1024];
        for (int i = 0; i < body.length; i++) body[i] = (byte) (i % 251);
        File zip = folder.newFile("big.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            putStored(out, "big.bin", body);
        }
        AtomicBoolean cancel = new AtomicBoolean(false);
        AtomicInteger checkpoints = new AtomicInteger(0);
        long started = System.nanoTime();
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip, null,
                new ArchiveIntegrityChecker.Listener() {
                    @Override
                    public boolean isCancelled() {
                        return cancel.get();
                    }

                    @Override
                    public void onProgress(int done, int total, String path) {
                    }

                    @Override
                    public boolean checkpoint() {
                        if (checkpoints.incrementAndGet() >= 3) cancel.set(true);
                        return !cancel.get();
                    }
                });
        long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
        assertTrue(report.cancelled);
        assertFalse(report.isOk());
        assertNull(report.fatalError);
        // No completed (and no failed) row for the aborted entry.
        assertEquals(0, report.entries.size());
        assertEquals(0, report.totalChecked);
        assertEquals(0, report.failedCount());
        int totalBuffers = body.length / (128 * 1024);
        assertTrue("checkpoint must fire mid-drain, got " + checkpoints.get(),
                checkpoints.get() >= 3 && checkpoints.get() < totalBuffers);
        assertTrue("mid-entry cancel must return promptly, took " + elapsedMs + "ms",
                elapsedMs < 10_000L);
    }

    /** B4: retained rows are capped, but the report totals stay true. */
    @Test
    public void retainedEntriesAreCappedButTotalsTracked() throws Exception {
        File zip = folder.newFile("many-ok.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            for (int i = 0; i < 1005; i++) {
                out.putNextEntry(new ZipEntry("f" + i));
                out.write(("data" + i).getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip, null, null);
        assertTrue(report.isOk());
        assertEquals(1005, report.totalChecked);
        assertEquals(0, report.failedCount());
        assertTrue(report.entries.size() < report.totalChecked);
        assertTrue(report.entries.size() <= 1000);
        assertTrue(report.entriesTruncated);
    }

    @Test
    public void validSevenZipPasses() throws Exception {
        File sevenZ = folder.newFile("sample.7z");
        try (SevenZOutputFile out = new SevenZOutputFile(sevenZ)) {
            writeSevenZEntry(out, "one.txt", "first payload");
            writeSevenZEntry(out, "two.txt", "second payload");
        }
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(sevenZ, null, null);
        assertNull(report.fatalError);
        assertTrue(report.isOk());
        assertEquals(2, report.entries.size());
        // Whether the 7z writer records a CRC varies with entry layout; when
        // one is present it must match, when absent the entry still passes.
        ArchiveIntegrityReport.Entry first = report.entries.get(0);
        assertTrue(first.ok);
        if (first.expectedCrc >= 0) {
            assertEquals(first.expectedCrc, first.actualCrc);
        }
    }

    @Test
    public void encryptedZipWithPasswordPasses() throws Exception {
        File zip = encryptedZip("secret.txt", "s3cret payload text", "hunter2");
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip,
                "hunter2".toCharArray(), null);
        assertNull(report.fatalError);
        assertTrue(report.isOk());
        assertEquals(1, report.entries.size());
        assertTrue(report.entries.get(0).ok);
        assertEquals(report.entries.get(0).expectedCrc, report.entries.get(0).actualCrc);
    }

    @Test
    public void encryptedZipWithoutPasswordReportsEntries() throws Exception {
        File zip = encryptedZip("secret.txt", "s3cret payload text", "hunter2");
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip, null, null);
        // The platform reader would abort at the central directory; the zip4j
        // fallback must still produce a readable per-entry report.
        assertNull(report.fatalError);
        assertFalse(report.isOk());
        assertEquals(1, report.entries.size());
        assertFalse(report.entries.get(0).ok);
        assertNotNull(report.entries.get(0).error);
    }

    @Test
    public void encryptedZipWithWrongPasswordReportsEntries() throws Exception {
        File zip = encryptedZip("secret.txt", "s3cret payload text", "hunter2");
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip,
                "wrong".toCharArray(), null);
        assertNull(report.fatalError);
        assertFalse(report.isOk());
        assertEquals(1, report.entries.size());
        assertFalse(report.entries.get(0).ok);
    }

    @Test
    public void multiEntryPartialCorruptionIsIsolated() throws Exception {
        File zip = folder.newFile("partial.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            putStored(out, "a.txt", "alpha-alpha-alpha".getBytes(StandardCharsets.UTF_8));
            putStored(out, "b.txt", "MARKER-bravo-bravo".getBytes(StandardCharsets.UTF_8));
            putStored(out, "c.txt", "charlie-charlie".getBytes(StandardCharsets.UTF_8));
        }
        flipByteInPayload(zip, "MARKER-bravo-bravo".getBytes(StandardCharsets.UTF_8));
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(zip, null, null);
        assertNull(report.fatalError);
        assertFalse(report.isOk());
        assertEquals(3, report.totalChecked);
        assertEquals(1, report.failedCount());
        assertEquals(3, report.entries.size());
        assertTrue(report.entries.get(0).ok);
        assertFalse(report.entries.get(1).ok);
        assertTrue(report.entries.get(1).error.contains("CRC"));
        assertTrue(report.entries.get(2).ok);
    }

    @Test
    public void aesZipPassesWithPasswordAndFailsWrong() throws Exception {
        File zip = aesZip("secret.txt", "aes payload text ".repeat(20), "hunter2");
        StringBuilder methods = new StringBuilder();
        try (java.util.zip.ZipFile probe = new java.util.zip.ZipFile(zip)) {
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = probe.entries();
            while (en.hasMoreElements()) {
                methods.append(en.nextElement().getMethod()).append(',');
            }
        } catch (Exception openFailed) {
            methods.append("open-throws");
        }
        ArchiveIntegrityReport ok = ArchiveIntegrityChecker.test(zip,
                "hunter2".toCharArray(), null);
        assertNull(ok.fatalError);
        assertTrue("AES report ok (methods=" + methods + ", fatal=" + ok.fatalError
                + ", failed=" + ok.failedCount()
                + ", err=" + (ok.entries.isEmpty() ? null : ok.entries.get(0).error) + ")",
                ok.isOk());
        assertEquals(1, ok.entries.size());

        ArchiveIntegrityReport wrong = ArchiveIntegrityChecker.test(zip,
                "wrong".toCharArray(), null);
        assertNull(wrong.fatalError);
        assertFalse(wrong.isOk());
        assertEquals(1, wrong.entries.size());
        assertFalse(wrong.entries.get(0).ok);
    }

    @Test
    public void singleStreamFormatsPass() throws Exception {
        byte[] body = "single stream payload".repeat(50).getBytes(StandardCharsets.UTF_8);

        File gz = folder.newFile("payload.txt.gz");
        try (java.io.OutputStream out = new org.apache.commons.compress.compressors
                .gzip.GzipCompressorOutputStream(new FileOutputStream(gz))) {
            out.write(body);
        }
        ArchiveIntegrityReport gzReport = ArchiveIntegrityChecker.test(gz, null, null);
        assertNull(gzReport.fatalError);
        assertTrue("gzip stream verifies", gzReport.isOk());
        assertEquals(1, gzReport.entries.size());

        File bz2 = folder.newFile("payload.txt.bz2");
        try (java.io.OutputStream out = new org.apache.commons.compress.compressors
                .bzip2.BZip2CompressorOutputStream(new FileOutputStream(bz2))) {
            out.write(body);
        }
        ArchiveIntegrityReport bzReport = ArchiveIntegrityChecker.test(bz2, null, null);
        assertNull(bzReport.fatalError);
        assertTrue("bzip2 stream verifies", bzReport.isOk());
        assertEquals(1, bzReport.entries.size());

        File xz = folder.newFile("payload.txt.xz");
        try (java.io.OutputStream out = new org.apache.commons.compress.compressors
                .xz.XZCompressorOutputStream(new FileOutputStream(xz))) {
            out.write(body);
        }
        ArchiveIntegrityReport xzReport = ArchiveIntegrityChecker.test(xz, null, null);
        assertNull(xzReport.fatalError);
        assertTrue("xz stream verifies", xzReport.isOk());
        assertEquals(1, xzReport.entries.size());
    }

    @Test
    public void corruptSingleStreamGzipDoesNotPass() throws Exception {
        byte[] body = "stream payload that will be damaged".repeat(20)
                .getBytes(StandardCharsets.UTF_8);
        File gz = folder.newFile("damaged.txt.gz");
        try (java.io.OutputStream out = new org.apache.commons.compress.compressors
                .gzip.GzipCompressorOutputStream(new FileOutputStream(gz))) {
            out.write(body);
        }
        byte[] all = Files.readAllBytes(gz.toPath());
        all[all.length / 2] ^= 0xFF;
        Files.write(gz.toPath(), all);
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(gz, null, null);
        assertFalse(report.isOk());
        assertTrue(report.fatalError != null || report.failedCount() > 0);
    }

    @Test
    public void splitZipProducesDefinitiveReport() throws Exception {
        File base = new File(folder.getRoot(), "split-fixture.zip");
        byte[] payload = new byte[2 * 1024 * 1024];
        new java.util.Random(42).nextBytes(payload);
        File fileA = folder.newFile("a.bin");
        Files.write(fileA.toPath(), payload);
        net.lingala.zip4j.ZipFile zf = new net.lingala.zip4j.ZipFile(base);
        net.lingala.zip4j.model.ZipParameters params =
                new net.lingala.zip4j.model.ZipParameters();
        params.setCompressionMethod(net.lingala.zip4j.model.enums.CompressionMethod.STORE);
        zf.createSplitZipFile(java.util.List.of(fileA), params, true, 65536);
        assertTrue("split actually produced multiple parts; dir="
                        + java.util.Arrays.toString(folder.getRoot().list()),
                new File(folder.getRoot(), "split-fixture.z01").isFile());

        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(base, null, null);
        assertNotNull(report);
        // Current behavior is pinned by the run: either the spanning zip reads
        // fully through the platform reader, or it surfaces as a fatal
        // container error. It must never pass silently with missing entries.
        assertTrue("split zip either verifies fully or fails loudly",
                report.isOk() ? report.totalChecked == 1 : report.fatalError != null);

        File firstPart = new File(folder.getRoot(), "split-fixture.z01");
        ArchiveIntegrityReport partReport = ArchiveIntegrityChecker.test(firstPart, null, null);
        assertNotNull(partReport);
        assertFalse("first split part alone must not pass as a whole archive",
                partReport.isOk());
    }

    @Test
    public void validTarPassesThroughGenericPath() throws Exception {        File tar = folder.newFile("sample.tar");
        try (TarArchiveOutputStream out = new TarArchiveOutputStream(new FileOutputStream(tar))) {
            byte[] body = "tar payload".getBytes(StandardCharsets.UTF_8);
            TarArchiveEntry entry = new TarArchiveEntry("inside.txt");
            entry.setSize(body.length);
            out.putArchiveEntry(entry);
            out.write(body);
            out.closeArchiveEntry();
        }
        ArchiveIntegrityReport report = ArchiveIntegrityChecker.test(tar, null, null);
        assertNull(report.fatalError);
        assertTrue(report.isOk());
        assertEquals(1, report.entries.size());
        assertEquals("inside.txt", report.entries.get(0).path);
    }

    /** Builds an AES-256 encrypted deflated zip entry via zip4j. */
    private File aesZip(String entryName, String text, String password) throws Exception {
        File zip = folder.newFile("aes.zip");
        net.lingala.zip4j.model.ZipParameters params =
                new net.lingala.zip4j.model.ZipParameters();
        params.setFileNameInZip(entryName);
        params.setEncryptFiles(true);
        params.setEncryptionMethod(net.lingala.zip4j.model.enums.EncryptionMethod.AES);
        params.setAesKeyStrength(net.lingala.zip4j.model.enums.AesKeyStrength.KEY_STRENGTH_256);
        params.setCompressionMethod(net.lingala.zip4j.model.enums.CompressionMethod.DEFLATE);
        new net.lingala.zip4j.ZipFile(zip, password.toCharArray()).addStream(
                new java.io.ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), params);
        return zip;
    }

    /**
     * Builds a zip whose single entry is standard-encrypted. The platform zip
     * reader rejects the central directory outright, which is exactly the path
     * the checker’s zip4j fallback has to cover.
     */
    private File encryptedZip(String entryName, String text, String password) throws Exception {
        File zip = folder.newFile("encrypted.zip");
        net.lingala.zip4j.model.ZipParameters params =
                new net.lingala.zip4j.model.ZipParameters();
        params.setFileNameInZip(entryName);
        params.setEncryptFiles(true);
        params.setEncryptionMethod(net.lingala.zip4j.model.enums.EncryptionMethod.ZIP_STANDARD);
        params.setCompressionMethod(net.lingala.zip4j.model.enums.CompressionMethod.STORE);
        new net.lingala.zip4j.ZipFile(zip, password.toCharArray()).addStream(
                new java.io.ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), params);
        return zip;
    }

    private static void writeSevenZEntry(SevenZOutputFile out, String name, String text)
            throws IOException {        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        SevenZArchiveEntry entry = new SevenZArchiveEntry();
        entry.setName(name);
        entry.setSize(body.length);
        out.putArchiveEntry(entry);
        out.write(body);
        out.closeArchiveEntry();
    }

    private File zip(String name, String content) throws Exception {
        return zip(name, content, null, null);
    }

    private File zip(String firstName, String firstContent, String secondName, String secondContent)
            throws Exception {
        File zip = folder.newFile("archive.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            putStored(out, firstName, firstContent.getBytes(StandardCharsets.UTF_8));
            if (secondName != null) {
                putStored(out, secondName, secondContent.getBytes(StandardCharsets.UTF_8));
            }
        }
        return zip;
    }

    /**
     * Writes an uncompressed entry with size and CRC filled in before the
     * header, so the payload sits verbatim in the file and a flipped byte is
     * caught by our CRC pass instead of by the inflater.
     */
    private static void putStored(ZipOutputStream out, String name, byte[] body) throws IOException {
        CRC32 crc = new CRC32();
        crc.update(body);
        ZipEntry entry = new ZipEntry(name);
        entry.setMethod(ZipEntry.STORED);
        entry.setSize(body.length);
        entry.setCompressedSize(body.length);
        entry.setCrc(crc.getValue());
        out.putNextEntry(entry);
        out.write(body);
        out.closeEntry();
    }

    /** Flips one byte inside the stored payload (after the local header). */
    private void flipByteInPayload(File zip, byte[] marker) throws Exception {
        byte[] all = Files.readAllBytes(zip.toPath());
        int index = indexOf(all, marker);
        assertTrue("marker must exist in the stored file", index > 0);
        try (RandomAccessFile raf = new RandomAccessFile(zip, "rw")) {
            raf.seek(index + marker.length - 2);
            int value = raf.read();
            raf.seek(index + marker.length - 2);
            raf.write(value ^ 0xFF);
        }
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }
}
