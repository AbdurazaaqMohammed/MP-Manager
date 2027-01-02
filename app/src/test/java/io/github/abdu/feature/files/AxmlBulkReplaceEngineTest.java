package io.github.abdu.feature.files;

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

import io.github.abdu.domain.files.AxmlReplaceMode;
import io.github.abdu.domain.files.AxmlReplaceOptions;
import io.github.abdu.domain.files.AxmlReplaceOutcome;
import io.github.abdu.domain.files.AxmlReplaceProgress;
import io.github.abdu.util.io.TransferCancelledException;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.files.AxmlBulkReplaceEngine;
import io.github.abdu.feature.files.AxmlStringPoolPatcher;

/**
 * Archive-level checks for {@link AxmlBulkReplaceEngine}: preservation of
 * directories/stored entries/timestamps, signature stripping, encrypted and
 * split rejection, oversize and bad-replacement handling. Uses the same
 * minimal binary document builder shape as {@link AxmlStringPoolPatcherTest}.
 */
public class AxmlBulkReplaceEngineTest {

    private static final long ENTRY_TIME = 1704067200000L; // 2024-01-01T00:00:00Z

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void archiveReplacePreservesStoredDirectoryAndUntouchedEntries() throws Exception {
        File zip = new File(folder.getRoot(), "sample.zip");
        byte[] changedDoc = document("hello", "android");
        byte[] untouchedDoc = document("other", "widget");
        byte[] plain = "<xml>hello</xml>".getBytes(StandardCharsets.UTF_8);
        byte[] binary = new byte[]{0, 1, 2, 'h', 'e', 'l', 'l', 'o'};
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            ZipEntry dir = new ZipEntry("res/");
            dir.setMethod(ZipEntry.STORED);
            dir.setSize(0);
            dir.setCrc(0);
            dir.setTime(ENTRY_TIME);
            zos.putNextEntry(dir);
            zos.closeEntry();
            addEntry(zos, "res/changed.xml", changedDoc, ZipEntry.STORED, ENTRY_TIME);
            addEntry(zos, "res/untouched.xml", untouchedDoc, ZipEntry.STORED, ENTRY_TIME);
            addEntry(zos, "res/plain.xml", plain, ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "data.bin", binary, ZipEntry.DEFLATED, ENTRY_TIME);
        }

        AxmlReplaceOutcome outcome = AxmlBulkReplaceEngine.run(zip, null,
                new AxmlReplaceOptions(AxmlReplaceMode.TEXT,
                        "hello", "hi there", false, true),
                true, null);

        assertFalse("error: " + outcome.error(), outcome.failed());
        assertFalse(outcome.cancelled());
        assertEquals(2, outcome.filesScanned());
        assertEquals(1, outcome.filesChanged());
        assertEquals(1, outcome.replacements());

        try (ZipFile zf = new ZipFile(zip)) {
            ZipEntry dir = zf.getEntry("res/");
            assertNotNull("directory entry must be preserved", dir);
            assertTrue(dir.isDirectory());

            ZipEntry untouched = zf.getEntry("res/untouched.xml");
            assertNotNull(untouched);
            assertEquals("untouched stored entry stays stored",
                    ZipEntry.STORED, untouched.getMethod());
            assertEquals(ENTRY_TIME, untouched.getTime());
            assertArrayEquals(untouchedDoc, readEntryBytes(zf, untouched));

            ZipEntry changed = zf.getEntry("res/changed.xml");
            assertNotNull(changed);
            assertEquals("changed stored entry stays stored",
                    ZipEntry.STORED, changed.getMethod());
            byte[] changedBytes = readEntryBytes(zf, changed);
            assertTrue(AxmlStringPoolPatcher.isBinary(changedBytes));
            assertTrue(containsAscii(changedBytes, "hi there"));
            assertFalse(containsAscii(changedBytes, "hello"));

            assertArrayEquals(plain, readEntryBytes(zf, zf.getEntry("res/plain.xml")));
            assertArrayEquals(binary, readEntryBytes(zf, zf.getEntry("data.bin")));
        }
    }

    @Test
    public void apkReplaceDropsStaleSignatureEntriesButZipKeepsThem() throws Exception {
        File apk = new File(folder.getRoot(), "app.apk");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(apk))) {
            addEntry(zos, "AndroidManifest.xml", document("hello"),
                    ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "META-INF/MANIFEST.MF", "hello manifest",
                    ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "META-INF/CERT.SF", "hello sf", ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "META-INF/CERT.RSA", "hello rsa", ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "META-INF/SIG-TEST", "hello sig", ZipEntry.DEFLATED, ENTRY_TIME);
        }

        AxmlReplaceOutcome outcome = AxmlBulkReplaceEngine.run(apk, null,
                textOptions("hello", "bye"), true, null);

        assertFalse("error: " + outcome.error(), outcome.failed());
        assertEquals(1, outcome.filesChanged());
        try (ZipFile zf = new ZipFile(apk)) {
            assertNotNull(zf.getEntry("AndroidManifest.xml"));
            assertTrue(containsAscii(
                    readEntryBytes(zf, zf.getEntry("AndroidManifest.xml")), "bye"));
            assertNull(zf.getEntry("META-INF/MANIFEST.MF"));
            assertNull(zf.getEntry("META-INF/CERT.SF"));
            assertNull(zf.getEntry("META-INF/CERT.RSA"));
            assertNull(zf.getEntry("META-INF/SIG-TEST"));
        }

        File zip = new File(folder.getRoot(), "plain.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            addEntry(zos, "AndroidManifest.xml", document("hello"),
                    ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "META-INF/CERT.SF", "hello sf", ZipEntry.DEFLATED, ENTRY_TIME);
        }
        AxmlReplaceOutcome zipOutcome = AxmlBulkReplaceEngine.run(zip, null,
                textOptions("hello", "bye"), true, null);
        assertFalse("error: " + zipOutcome.error(), zipOutcome.failed());
        try (ZipFile zf = new ZipFile(zip)) {
            assertNotNull("non-APK entries are kept as-is", zf.getEntry("META-INF/CERT.SF"));
        }
    }

    @Test
    public void encryptedArchiveIsRejectedAsFailedAndLeftUntouched() throws Exception {
        File zip = new File(folder.getRoot(), "encrypted.zip");
        net.lingala.zip4j.model.ZipParameters params =
                new net.lingala.zip4j.model.ZipParameters();
        params.setEncryptFiles(true);
        params.setEncryptionMethod(net.lingala.zip4j.model.enums.EncryptionMethod.AES);
        params.setFileNameInZip("AndroidManifest.xml");
        try (net.lingala.zip4j.ZipFile zf = new net.lingala.zip4j.ZipFile(zip)) {
            zf.setPassword("s3cr3t!".toCharArray());
            zf.addStream(new ByteArrayInputStream(document("hello")), params);
        }
        byte[] before = Files.readAllBytes(zip.toPath());

        AxmlReplaceOutcome outcome = AxmlBulkReplaceEngine.run(zip, null,
                textOptions("hello", "bye"), true, null);

        assertTrue("expected failed outcome, error=" + outcome.error(), outcome.failed());
        assertNotNull(outcome.error());
        assertFalse(outcome.cancelled());
        assertArrayEquals(before, Files.readAllBytes(zip.toPath()));
    }

    @Test
    public void splitArchiveIsRejectedAsFailedAndLeftUntouched() throws Exception {
        File zip = new File(folder.getRoot(), "archive.z01");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            addEntry(zos, "AndroidManifest.xml", document("hello"),
                    ZipEntry.DEFLATED, ENTRY_TIME);
        }
        byte[] before = Files.readAllBytes(zip.toPath());

        AxmlReplaceOutcome outcome = AxmlBulkReplaceEngine.run(zip, null,
                textOptions("hello", "bye"), true, null);

        assertTrue("expected failed outcome, error=" + outcome.error(), outcome.failed());
        assertArrayEquals(before, Files.readAllBytes(zip.toPath()));
    }

    @Test
    public void oversizeEntryIsSkippedByHeaderSizeWithoutLoading() throws Exception {
        File zip = new File(folder.getRoot(), "oversize.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            addEntry(zos, "AndroidManifest.xml", document("hello world this is a long pool string"),
                    ZipEntry.DEFLATED, ENTRY_TIME);
        }
        byte[] before = Files.readAllBytes(zip.toPath());

        // 8-byte cap seam: the header's uncompressed size alone rejects the
        // entry before any bytes are inflated.
        AxmlReplaceOutcome outcome = AxmlBulkReplaceEngine.run(zip, null,
                textOptions("hello", "bye"), true, null, 8);

        assertFalse("error: " + outcome.error(), outcome.failed());
        assertEquals(0, outcome.filesScanned());
        assertEquals(0, outcome.filesChanged());
        assertEquals(1, outcome.skipped());
        assertArrayEquals(before, Files.readAllBytes(zip.toPath()));
    }

    @Test
    public void badRegexReplacementIsRejectedBeforeScanOrApply() throws Exception {
        File zip = new File(folder.getRoot(), "regex.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            addEntry(zos, "AndroidManifest.xml", document("abc123"),
                    ZipEntry.DEFLATED, ENTRY_TIME);
        }
        byte[] before = Files.readAllBytes(zip.toPath());
        AxmlReplaceOptions bad = new AxmlReplaceOptions(
                AxmlReplaceMode.TEXT, "([0-9]+)", "$2", true, true);

        AxmlReplaceOutcome applied = AxmlBulkReplaceEngine.run(
                zip, null, bad, true, null);
        assertTrue("expected failed outcome, error=" + applied.error(), applied.failed());
        assertNotNull(applied.error());
        assertEquals(0, applied.filesScanned());
        assertArrayEquals(before, Files.readAllBytes(zip.toPath()));

        AxmlReplaceOutcome scanned = AxmlBulkReplaceEngine.run(
                zip, null, bad, false, null);
        assertTrue(scanned.failed());
        assertArrayEquals(before, Files.readAllBytes(zip.toPath()));
    }

    @Test
    public void cancelDuringScanReturnsCancelledAndLeavesArchiveUntouched() throws Exception {
        File zip = new File(folder.getRoot(), "cancel.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
            addEntry(zos, "a.xml", document("hello"), ZipEntry.DEFLATED, ENTRY_TIME);
            addEntry(zos, "b.xml", document("hello"), ZipEntry.DEFLATED, ENTRY_TIME);
        }
        byte[] before = Files.readAllBytes(zip.toPath());

        AxmlReplaceOutcome outcome = AxmlBulkReplaceEngine.run(zip, null,
                textOptions("hello", "bye"), true, cancellingProgress(2));

        assertTrue("expected cancelled outcome", outcome.cancelled());
        assertFalse(outcome.failed());
        assertArrayEquals(before, Files.readAllBytes(zip.toPath()));
    }

    // --------------------------------------------------------------- helpers

    private static AxmlReplaceOptions textOptions(String find, String replacement) {
        return new AxmlReplaceOptions(AxmlReplaceMode.TEXT,
                find, replacement, false, true);
    }

    private static AxmlReplaceProgress cancellingProgress(int throwOnCall) {
        return new AxmlReplaceProgress() {
            private int calls;

            @Override
            public void onFile(String entryName, int scanned) {
            }

            @Override
            public void checkpoint() {
                if (++calls >= throwOnCall) throw new TransferCancelledException();
            }
        };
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

    private static byte[] readEntryBytes(ZipFile zf, ZipEntry entry) throws IOException {
        assertNotNull("missing entry", entry);
        try (InputStream in = zf.getInputStream(entry);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }

    private static boolean containsAscii(byte[] bytes, String text) {
        return new String(bytes, StandardCharsets.ISO_8859_1).contains(text);
    }

    /** Minimal UTF-8 string-pool document, mirroring AxmlStringPoolPatcherTest. */
    private static byte[] document(String... strings) {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] offsets = new int[strings.length];
        for (int i = 0; i < strings.length; i++) {
            offsets[i] = data.size();
            byte[] bytes = strings[i].getBytes(StandardCharsets.UTF_8);
            writeLength(data, strings[i].length());
            writeLength(data, bytes.length);
            data.write(bytes, 0, bytes.length);
            data.write(0);
        }
        int header = 28;
        int stringsStart = header + strings.length * 4;
        int total = stringsStart + data.size();
        ByteArrayOutputStream pool = new ByteArrayOutputStream();
        writeShort(pool, 0x0001);
        writeShort(pool, header);
        writeInt(pool, total);
        writeInt(pool, strings.length);
        writeInt(pool, 0);
        writeInt(pool, 0x100);
        writeInt(pool, stringsStart);
        writeInt(pool, 0);
        for (int offset : offsets) writeInt(pool, offset);
        byte[] payload = data.toByteArray();
        pool.write(payload, 0, payload.length);
        byte[] poolBytes = pool.toByteArray();

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeShort(body, 0x0003);
        writeShort(body, 8);
        writeInt(body, 8 + poolBytes.length);
        body.write(poolBytes, 0, poolBytes.length);
        return body.toByteArray();
    }

    private static void writeShort(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    private static void writeLength(ByteArrayOutputStream out, int value) {
        if (value < 0x80) {
            out.write(value);
        } else {
            out.write(0x80 | (value >> 8));
            out.write(value & 0xff);
        }
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
        out.write((value >> 16) & 0xff);
        out.write((value >> 24) & 0xff);
    }
}
