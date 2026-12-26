package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.util.io.BatchTextReplaceEngine;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class BatchTextReplaceEngineTest {

    private static final long ENTRY_TIME = 1704067200000L; // 2024-01-01T00:00:00Z

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void folderReplaceChangesTextFilesAndLeavesBinaryUntouched() throws Exception {
        File root = folder.newFolder("root");
        writeText(new File(root, "a.txt"), "hello world hello");
        File sub = new File(root, "sub");
        assertTrue(sub.mkdir());
        writeText(new File(sub, "b.txt"), "hello");
        byte[] binary = new byte[]{'h', 'e', 'l', 'l', 'o', 0, (byte) 0xFF, (byte) 0xFE};
        File pic = new File(root, "pic.png");
        Files.write(pic.toPath(), binary);

        BatchTextReplaceEngine.Outcome outcome = BatchTextReplaceEngine.runFolder(
                root, "hello", "bye", false, true, true, true, null);

        assertFalse(outcome.failed());
        assertFalse(outcome.cancelled());
        assertEquals(2, outcome.filesChanged());
        assertEquals(3, outcome.occurrences());
        assertEquals(2, outcome.filesScanned());
        assertEquals("bye world bye", readText(new File(root, "a.txt")));
        assertEquals("bye", readText(new File(sub, "b.txt")));
        assertArrayEquals(binary, Files.readAllBytes(pic.toPath()));
    }

    @Test
    public void folderScanDoesNotModifyFiles() throws Exception {
        File root = folder.newFolder("scanroot");
        writeText(new File(root, "a.txt"), "hello");

        BatchTextReplaceEngine.Outcome outcome = BatchTextReplaceEngine.runFolder(
                root, "hello", "bye", false, true, false, false, null);

        assertFalse(outcome.failed());
        assertEquals(1, outcome.filesChanged());
        assertEquals("hello", readText(new File(root, "a.txt")));
    }

    @Test
    public void archiveReplacePreservesStoredDirectoryAndUntouchedTimestamp() throws Exception {
        File zip = new File(folder.getRoot(), "sample.zip");
        byte[] binary = new byte[]{0, 1, 2, 'h', 'e', 'l', 'l', 'o'};
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            ZipEntry dir = new ZipEntry("dir/");
            dir.setMethod(ZipEntry.STORED);
            dir.setSize(0);
            dir.setCrc(0);
            dir.setTime(ENTRY_TIME);
            zos.putNextEntry(dir);
            zos.closeEntry();

            addEntry(zos, "dir/changed.txt", "hello stored", ZipEntry.STORED, ENTRY_TIME);
            addEntry(zos, "dir/untouched.txt", "keep me hello", ZipEntry.STORED, ENTRY_TIME);
            addEntry(zos, "data.bin", binary, ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "notes.txt", "hello deflated", ZipEntry.DEFLATED, ENTRY_TIME);
        }

        BatchTextReplaceEngine.Outcome outcome = BatchTextReplaceEngine.runArchive(
                zip, "hello", "bye", false, true, false, true, null);

        assertFalse("error: " + outcome.error(), outcome.failed());
        assertFalse(outcome.cancelled());
        // subfolders=false: only the root-level text entry is rewritten.
        assertEquals(1, outcome.filesChanged());
        assertEquals(1, outcome.occurrences());

        try (ZipFile zf = new ZipFile(zip)) {
            ZipEntry dir = zf.getEntry("dir/");
            assertNotNull("directory entry must be preserved", dir);
            assertTrue(dir.isDirectory());

            ZipEntry untouched = zf.getEntry("dir/untouched.txt");
            assertNotNull(untouched);
            assertEquals("untouched stored entry stays stored",
                    ZipEntry.STORED, untouched.getMethod());
            assertEquals(ENTRY_TIME, untouched.getTime());
            assertEquals("keep me hello", readEntry(zf, untouched));

            ZipEntry changed = zf.getEntry("notes.txt");
            assertNotNull(changed);
            assertEquals("bye deflated", readEntry(zf, changed));

            ZipEntry bin = zf.getEntry("data.bin");
            assertNotNull(bin);
            assertArrayEquals(binary, readEntryBytes(zf, bin));
        }
    }

    @Test
    public void archiveReplaceKeepsChangedStoredEntryStored() throws Exception {
        File zip = new File(folder.getRoot(), "stored.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            addEntry(zos, "stored.txt", "hello hello hello hello",
                    ZipEntry.STORED, ENTRY_TIME);
        }

        BatchTextReplaceEngine.Outcome outcome = BatchTextReplaceEngine.runArchive(
                zip, "hello", "bye", false, true, false, true, null);

        assertFalse("error: " + outcome.error(), outcome.failed());
        assertEquals(1, outcome.filesChanged());
        try (ZipFile zf = new ZipFile(zip)) {
            ZipEntry entry = zf.getEntry("stored.txt");
            assertNotNull(entry);
            assertEquals(ZipEntry.STORED, entry.getMethod());
            assertEquals(entry.getSize(), entry.getCompressedSize());
            assertEquals("bye bye bye bye", readEntry(zf, entry));
        }
    }

    @Test
    public void apkReplaceDropsStaleSignatureEntriesButZipKeepsThem() throws Exception {
        File apk = new File(folder.getRoot(), "app.apk");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(apk))) {
            addEntry(zos, "classes.txt", "hello dex", ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "META-INF/MANIFEST.MF", "hello manifest",
                    ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "META-INF/CERT.SF", "hello sf", ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "META-INF/CERT.RSA", "hello rsa", ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "META-INF/SIG-TEST", "hello sig", ZipEntry.DEFLATED, ENTRY_TIME);
        }

        BatchTextReplaceEngine.Outcome apkOutcome = BatchTextReplaceEngine.runArchive(
                apk, "hello", "bye", false, true, false, true, null);
        assertFalse("error: " + apkOutcome.error(), apkOutcome.failed());
        assertEquals(1, apkOutcome.filesChanged());
        try (ZipFile zf = new ZipFile(apk)) {
            assertEquals("bye dex", readEntry(zf, zf.getEntry("classes.txt")));
            assertNull(zf.getEntry("META-INF/MANIFEST.MF"));
            assertNull(zf.getEntry("META-INF/CERT.SF"));
            assertNull(zf.getEntry("META-INF/CERT.RSA"));
            assertNull(zf.getEntry("META-INF/SIG-TEST"));
        }

        File zip = new File(folder.getRoot(), "plain.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            addEntry(zos, "a.txt", "hello", ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "META-INF/CERT.SF", "hello sf", ZipEntry.DEFLATED, ENTRY_TIME);
        }
        BatchTextReplaceEngine.Outcome zipOutcome = BatchTextReplaceEngine.runArchive(
                zip, "hello", "bye", false, true, true, true, null);
        assertFalse("error: " + zipOutcome.error(), zipOutcome.failed());
        try (ZipFile zf = new ZipFile(zip)) {
            assertNotNull("non-APK entries are kept as-is", zf.getEntry("META-INF/CERT.SF"));
            assertEquals("bye sf", readEntry(zf, zf.getEntry("META-INF/CERT.SF")));
        }
    }

    @Test
    public void encryptedArchiveIsRejectedAsFailedAndLeftUntouched() throws Exception {
        File zip = new File(folder.getRoot(), "encrypted.zip");
        net.lingala.zip4j.model.ZipParameters params =
                new net.lingala.zip4j.model.ZipParameters();
        params.setEncryptFiles(true);
        params.setEncryptionMethod(net.lingala.zip4j.model.enums.EncryptionMethod.AES);
        params.setFileNameInZip("note.txt");
        try (net.lingala.zip4j.ZipFile zf = new net.lingala.zip4j.ZipFile(zip)) {
            zf.setPassword("s3cr3t!".toCharArray());
            zf.addStream(new ByteArrayInputStream(
                    "hello secret".getBytes(StandardCharsets.UTF_8)), params);
        }
        byte[] before = Files.readAllBytes(zip.toPath());

        BatchTextReplaceEngine.Outcome outcome = BatchTextReplaceEngine.runArchive(
                zip, "hello", "bye", false, true, false, true, null);

        assertTrue("expected failed outcome, error=" + outcome.error(), outcome.failed());
        assertFalse(outcome.cancelled());
        assertArrayEquals(before, Files.readAllBytes(zip.toPath()));
    }

    @Test
    public void splitArchiveIsRejectedAsFailedAndLeftUntouched() throws Exception {
        File zip = new File(folder.getRoot(), "archive.z01");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            addEntry(zos, "a.txt", "hello", ZipEntry.DEFLATED, ENTRY_TIME);
        }
        byte[] before = Files.readAllBytes(zip.toPath());

        BatchTextReplaceEngine.Outcome outcome = BatchTextReplaceEngine.runArchive(
                zip, "hello", "bye", false, true, false, true, null);

        assertTrue(outcome.failed());
        assertArrayEquals(before, Files.readAllBytes(zip.toPath()));
    }

    @Test
    public void badRegexReplacementIsRejectedBeforeApply() throws Exception {
        File root = folder.newFolder("regexroot");
        File target = new File(root, "a.txt");
        writeText(target, "abc123");

        BatchTextReplaceEngine.Outcome outcome = BatchTextReplaceEngine.runFolder(
                root, "([0-9]+)", "$2", true, true, false, true, null);

        assertTrue("expected failed outcome, error=" + outcome.error(), outcome.failed());
        assertNotNull(outcome.error());
        assertEquals(0, outcome.filesScanned());
        assertEquals("abc123", readText(target));

        // Dangling '$' and a trailing backslash are rejected the same way.
        assertTrue(BatchTextReplaceEngine.runFolder(root, "([0-9]+)", "pay $",
                true, true, false, true, null).failed());
        assertTrue(BatchTextReplaceEngine.runFolder(root, "([0-9]+)", "pay \\",
                true, true, false, true, null).failed());
        assertTrue(BatchTextReplaceEngine.runFolder(root, "(?<word>[0-9]+)", "${missing}",
                true, true, false, false, null).failed());
        assertEquals("abc123", readText(target));

        // Valid group references validate and apply.
        BatchTextReplaceEngine.validateRegexReplacement(
                BatchTextReplaceEngine.buildPattern("(?<word>[0-9]+)", true, true), "${word}!");
        BatchTextReplaceEngine.Outcome ok = BatchTextReplaceEngine.runFolder(
                root, "([0-9]+)", "[$1]", true, true, false, true, null);
        assertFalse("error: " + ok.error(), ok.failed());
        assertEquals("abc[123]", readText(target));
    }

    @Test
    public void cancelMidFolderReplaceReturnsCancelledOutcome() throws Exception {
        File root = folder.newFolder("cancelroot");
        writeText(new File(root, "a.txt"), "hello");
        writeText(new File(root, "b.txt"), "hello");
        writeText(new File(root, "c.txt"), "hello");

        BatchTextReplaceEngine.Outcome outcome = BatchTextReplaceEngine.runFolder(
                root, "hello", "bye", false, true, false, true, cancellingProgress(3));

        assertTrue("expected cancelled outcome", outcome.cancelled());
        assertFalse(outcome.failed());
    }

    @Test
    public void cancelDuringArchiveApplyLeavesArchiveUntouched() throws Exception {
        File zip = new File(folder.getRoot(), "cancel.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            addEntry(zos, "a.txt", "hello", ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "b.txt", "hello", ZipEntry.DEFLATED, ENTRY_TIME);
        }
        byte[] before = Files.readAllBytes(zip.toPath());

        BatchTextReplaceEngine.Outcome outcome = BatchTextReplaceEngine.runArchive(
                zip, "hello", "bye", false, true, false, true, cancellingProgress(2));

        assertTrue(outcome.cancelled());
        assertFalse(outcome.failed());
        assertArrayEquals(before, Files.readAllBytes(zip.toPath()));
    }

    @Test(timeout = 20000)
    public void symlinkLoopDoesNotHangOrEscapeRoot() throws Exception {
        File root = folder.newFolder("linkroot");
        File outside = folder.newFolder("outside");
        File outsideFile = new File(outside, "secret.txt");
        writeText(outsideFile, "hello outside");
        writeText(new File(root, "a.txt"), "hello");
        try {
            Files.createSymbolicLink(new File(root, "loop").toPath(), root.toPath());
            Files.createSymbolicLink(new File(root, "escape").toPath(), outside.toPath());
            Files.createSymbolicLink(new File(root, "linked.txt").toPath(),
                    outsideFile.toPath());
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            Assume.assumeTrue("symlink creation unsupported on this host: " + e, false);
            return;
        }

        BatchTextReplaceEngine.Outcome outcome = BatchTextReplaceEngine.runFolder(
                root, "hello", "bye", false, true, true, true, null);

        assertFalse("error: " + outcome.error(), outcome.failed());
        assertEquals("hello outside", readText(outsideFile));
        assertEquals("bye", readText(new File(root, "a.txt")));
    }

    // --------------------------------------------------------------- helpers

    private static BatchTextReplaceEngine.Progress cancellingProgress(int throwOnCall) {
        return new BatchTextReplaceEngine.Progress() {
            private int calls;

            @Override
            public void onFile(File file, int scanned) {
            }

            @Override
            public void checkpoint() {
                if (++calls >= throwOnCall) throw new TransferCancelledException();
            }
        };
    }

    private static void writeText(File file, String text) throws IOException {
        Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static String readText(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static void addEntry(ZipOutputStream zos, String name, String text,
            int method, long time) throws IOException {
        addEntry(zos, name, text.getBytes(StandardCharsets.UTF_8), method, time);
    }

    private static void addEntry(ZipOutputStream zos, String name, byte[] data,
            int method, long time) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setMethod(method);
        entry.setTime(time);
        if (method == ZipEntry.STORED) {
            entry.setSize(data.length);
            CRC32 crc = new CRC32();
            crc.update(data);
            entry.setCrc(crc.getValue());
        }
        zos.putNextEntry(entry);
        zos.write(data);
        zos.closeEntry();
    }

    private static String readEntry(ZipFile zf, ZipEntry entry) throws IOException {
        assertNotNull("missing entry", entry);
        return new String(readEntryBytes(zf, entry), StandardCharsets.UTF_8);
    }

    private static byte[] readEntryBytes(ZipFile zf, ZipEntry entry) throws IOException {
        try (InputStream in = zf.getInputStream(entry);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }
}
