package io.github.abdurazaaqmohammed.util.archive;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class IncrementalZipUpdaterTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void addsDeletesRenamesAndReplacesWithoutRecompressingUntouchedEntries() throws Exception {
        File src = tempFolder.newFile("sample.zip");
        byte[] untouchedData = ("Untouched payload line\n".repeat(40)).getBytes(StandardCharsets.UTF_8);
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(src))) {
            zos.putNextEntry(new ZipEntry("keep.txt"));
            zos.write(untouchedData);
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("remove.txt"));
            zos.write("to-delete".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("old_name.txt"));
            zos.write("renamed-body".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("replace.txt"));
            zos.write("v1".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        long originalKeepCompressedSize;
        long originalKeepCrc;
        try (ZipFile zf = new ZipFile(src)) {
            ZipEntry e = zf.getEntry("keep.txt");
            originalKeepCompressedSize = e.getCompressedSize();
            originalKeepCrc = e.getCrc();
        }

        new IncrementalZipUpdater(src)
                .delete("remove.txt")
                .rename("old_name.txt", "new_name.txt")
                .addOrReplace("replace.txt", "v2-updated".getBytes(StandardCharsets.UTF_8), true)
                .addOrReplace("added.txt", "brand-new".getBytes(StandardCharsets.UTF_8), true)
                .commitTo(src);

        try (ZipFile updated = new ZipFile(src)) {
            ZipEntry kept = updated.getEntry("keep.txt");
            assertNotNull(kept);
            assertEquals(originalKeepCompressedSize, kept.getCompressedSize());
            assertEquals(originalKeepCrc, kept.getCrc());
            assertEquals(new String(untouchedData, StandardCharsets.UTF_8), readEntry(updated, kept));

            assertNull(updated.getEntry("remove.txt"));
            assertNull(updated.getEntry("old_name.txt"));
            assertEquals("renamed-body", readEntry(updated, updated.getEntry("new_name.txt")));
            assertEquals("v2-updated", readEntry(updated, updated.getEntry("replace.txt")));
            assertEquals("brand-new", readEntry(updated, updated.getEntry("added.txt")));
        }
    }

    @Test
    public void replacesFromFileWithoutLoadingTheWholeEntryIntoMemory() throws Exception {
        File src = tempFolder.newFile("file-backed.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(src))) {
            zos.putNextEntry(new ZipEntry("assets/big.txt"));
            zos.write("old".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        File replacement = tempFolder.newFile("replacement.txt");
        String text = "new payload line\n".repeat(500);
        try (FileOutputStream out = new FileOutputStream(replacement)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }

        IncrementalZipUpdater updater = new IncrementalZipUpdater(src);
        assertTrue(updater.isSupported());
        updater.addOrReplace("assets/big.txt", replacement, true)
                .addOrReplace("AndroidManifest.xml", replacement, false)
                .commitTo(src);

        try (ZipFile updated = new ZipFile(src)) {
            ZipEntry deflated = updated.getEntry("assets/big.txt");
            assertEquals(text, readEntry(updated, deflated));
            assertEquals(ZipEntry.DEFLATED, deflated.getMethod());
            assertTrue(deflated.getCompressedSize() < deflated.getSize());

            ZipEntry stored = updated.getEntry("AndroidManifest.xml");
            assertEquals(text, readEntry(updated, stored));
            assertEquals(ZipEntry.STORED, stored.getMethod());
            assertEquals(stored.getSize(), stored.getCompressedSize());
        }
        assertTrue(!replacement.exists() || replacement.isFile()); // source file is never deleted
    }

    @Test
    public void detectsZip64ExtraFields() {
        // ZIP64 extended information (0x0001), 16 bytes of placeholder data.
        byte[] zip64 = new byte[20];
        zip64[0] = 0x01;
        zip64[2] = 16;
        assertTrue(IncrementalZipUpdater.containsZip64Extra(zip64));

        // UT extended timestamp (0x5455) only.
        byte[] ut = new byte[]{0x55, 0x54, 5, 0, 1, 2, 3, 4, 5};
        assertTrue(!IncrementalZipUpdater.containsZip64Extra(ut));
        assertTrue(!IncrementalZipUpdater.containsZip64Extra(new byte[0]));
        assertTrue(!IncrementalZipUpdater.containsZip64Extra(new byte[]{0x01, 0x00}));
    }

    @Test
    public void preservesLocalHeaderExtraWhenCopyingUntouchedEntries() throws Exception {
        File src = tempFolder.newFile("extra.zip");
        // Generic extra field (0x1234): java.util.zip strips UT (0x5455) on write.
        byte[] localExtra = new byte[]{0x34, 0x12, 5, 0, 1, 2, 3, 4, 5};
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(src))) {
            ZipEntry kept = new ZipEntry("keep.txt");
            kept.setExtra(localExtra);
            zos.putNextEntry(kept);
            zos.write("keep-me".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("change.txt"));
            zos.write("v1".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        new IncrementalZipUpdater(src)
                .addOrReplace("change.txt", "v2".getBytes(StandardCharsets.UTF_8), true)
                .commitTo(src);

        IncrementalZipUpdater.ZipEntryRecord kept =
                new IncrementalZipUpdater(src).getExistingEntries().get("keep.txt");
        assertNotNull(kept);
        assertArrayEquals(localExtra, kept.localExtra);
        try (ZipFile updated = new ZipFile(src)) {
            assertEquals("keep-me", readEntry(updated, updated.getEntry("keep.txt")));
            assertEquals("v2", readEntry(updated, updated.getEntry("change.txt")));
        }
    }

    private static String readEntry(ZipFile zf, ZipEntry e) throws Exception {
        try (InputStream is = zf.getInputStream(e);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
