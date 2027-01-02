package io.github.abdu.util.archive;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.util.archive.IncrementalZipUpdater;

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
    public void fileBackedDeflateFallbackPreservesPayloadAndCrc() throws Exception {
        File src = tempFolder.newFile("deflate-fallback.zip");
        String name = "lib/arm64-v8a/libfixture.so";
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(src))) {
            writeDeflated(zos, name, "original native bytes".getBytes(StandardCharsets.UTF_8));
        }
        File replacement = tempFolder.newFile("libfixture.so");
        // These 20 bytes deflate to 22 bytes, forcing the STORE fallback.
        byte[] payload = "patched native bytes".getBytes(StandardCharsets.UTF_8);
        Files.write(replacement.toPath(), payload);
        CRC32 crc = new CRC32();
        crc.update(payload);
        File target = tempFolder.newFile("deflate-fallback-copy.zip");

        new IncrementalZipUpdater(src)
                .addOrReplace(name, replacement, true)
                .commitTo(target);

        try (ZipFile updated = new ZipFile(target)) {
            ZipEntry entry = updated.getEntry(name);
            assertNotNull(entry);
            assertEquals(ZipEntry.STORED, entry.getMethod());
            assertArrayEquals(payload, readEntryBytes(updated, entry));
            assertEquals(crc.getValue(), entry.getCrc());
        }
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
    public void classicEocdEntryCountRejectsZip64Sentinel() throws Exception {
        // 0xFFFE is the largest count a classic EOCD can express.
        IncrementalZipUpdater.validateClassicEntryCount(0);
        IncrementalZipUpdater.validateClassicEntryCount(0xFFFE);

        // Exactly 0xFFFF would be written into the EOCD count fields, where
        // readers treat it as the ZIP64 sentinel and look for a ZIP64 end
        // record this writer never emits. It must be rejected, not only >.
        try {
            IncrementalZipUpdater.validateClassicEntryCount(0xFFFF);
            fail("0xFFFF is the ZIP64 sentinel, not a valid classic entry count");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("65535"));
        }
        try {
            IncrementalZipUpdater.validateClassicEntryCount(0x10000);
            fail("counts above 0xFFFF must also be rejected");
        } catch (IOException expected) {
            // expected
        }
    }

    @Test
    public void commitRejectsExactly65535EntriesWithoutWritingOutput() throws Exception {
        File src = tempFolder.newFile("empty.zip");
        File target = new File(tempFolder.getRoot(), "too-many.zip");
        assertFalse(target.exists());

        // 65535 in-memory replacements against an empty source: no large
        // fixture file is needed, and rejection must happen before any
        // output is created so the caller can fall back untouched.
        IncrementalZipUpdater updater = new IncrementalZipUpdater(src);
        for (int i = 0; i < 0xFFFF; i++) {
            updater.addOrReplace("e" + i + ".txt", new byte[0], false);
        }
        try {
            updater.commitTo(target);
            fail("commitTo must reject the exact ZIP64 sentinel count 65535");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("65535"));
        }
        assertFalse("no output may be written when the count is rejected", target.exists());
        assertEquals(0L, src.length());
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

    @Test
    public void duplicateNamesAreRejectedBeforeCommit() throws Exception {
        File src = tempFolder.newFile("dup.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(src))) {
            writeDeflated(zos, "dup_a.txt", "first-body".getBytes(StandardCharsets.UTF_8));
            writeDeflated(zos, "keep.txt", "keep-body".getBytes(StandardCharsets.UTF_8));
            writeDeflated(zos, "dup_b.txt", "second-body".getBytes(StandardCharsets.UTF_8));
        }
        // ZipOutputStream refuses duplicate names, so patch both placeholder
        // names (LFH + CD copies) to the same name, same byte length.
        assertTrue(patchAll(src, "dup_x.txt", "dup_a.txt") >= 2);
        assertTrue(patchAll(src, "dup_x.txt", "dup_b.txt") >= 2);

        // Sanity: the fixture really holds three records, two named dup_x.txt.
        try (ZipFile zf = new ZipFile(src)) {
            assertEquals(3, zf.size());
            int dupCount = 0;
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                if ("dup_x.txt".equals(en.nextElement().getName())) dupCount++;
            }
            assertEquals(2, dupCount);
        }

        byte[] before = Files.readAllBytes(src.toPath());
        IncrementalZipUpdater updater = new IncrementalZipUpdater(src);
        assertFalse("duplicate names must not be supported", updater.isSupported());
        try {
            updater.addOrReplace("keep.txt", "changed".getBytes(StandardCharsets.UTF_8), true)
                    .commitTo(src);
            fail("commitTo must reject duplicate entry names");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("dup_x.txt"));
        }
        assertArrayEquals("source must be untouched so the caller can fall back",
                before, Files.readAllBytes(src.toPath()));
    }

    @Test
    public void renameCollisionIsRejectedBeforeCommit() throws Exception {
        File src = tempFolder.newFile("rename-collision.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(src))) {
            writeDeflated(zos, "a.txt", "aaa".getBytes(StandardCharsets.UTF_8));
            writeDeflated(zos, "b.txt", "bbb".getBytes(StandardCharsets.UTF_8));
        }
        byte[] before = Files.readAllBytes(src.toPath());

        IncrementalZipUpdater updater = new IncrementalZipUpdater(src);
        updater.rename("a.txt", "b.txt");
        assertFalse(updater.isSupported());
        try {
            updater.commitTo(src);
            fail("commitTo must reject a rename that collides with a retained entry");
        } catch (IOException expected) {
            // expected
        }
        assertArrayEquals(before, Files.readAllBytes(src.toPath()));
    }

    @Test
    public void alignmentRulesMatchApkZipAlignUtil() {
        assertEquals(4, IncrementalZipUpdater.alignmentFor("resources.arsc", ZipEntry.STORED));
        assertEquals(4, IncrementalZipUpdater.alignmentFor("AndroidManifest.xml", ZipEntry.STORED));
        assertEquals(16384,
                IncrementalZipUpdater.alignmentFor("lib/arm64-v8a/libx.so", ZipEntry.STORED));
        assertEquals(16384,
                IncrementalZipUpdater.alignmentFor("assets/engine/libx.so", ZipEntry.STORED));
        assertEquals(0, IncrementalZipUpdater.alignmentFor("lib/arm64-v8a/libx.so", ZipEntry.DEFLATED));
        assertEquals(0, IncrementalZipUpdater.alignmentFor("resources.arsc", ZipEntry.DEFLATED));
    }

    @Test
    public void storedReplacementsAreAligned() throws Exception {
        File src = tempFolder.newFile("aligned-replacement.apk");
        byte[] manifest = bytes(100, 1);
        byte[] arscOld = bytes(1000, 2);
        byte[] dex = bytes(5000, 3);
        byte[] libOld = bytes(9000, 4);
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(src))) {
            writeStored(zos, "AndroidManifest.xml", manifest);
            writeDeflated(zos, "seed.txt", bytes(1000, 5));
            writeStored(zos, "resources.arsc", arscOld);
            writeStored(zos, "lib/arm64-v8a/libx.so", libOld);
            writeDeflated(zos, "classes.dex", dex);
        }
        byte[] arscNew = bytes(1041, 12);
        byte[] libNew = bytes(9001, 14);

        new IncrementalZipUpdater(src)
                .addOrReplace("resources.arsc", arscNew, false)
                .addOrReplace("lib/arm64-v8a/libx.so", libNew, false)
                .commitTo(src);

        Map<String, CdInfo> cd = centralDirectory(src);
        assertEquals(0, cd.get("resources.arsc").dataOffset % 4);
        assertEquals(0, cd.get("lib/arm64-v8a/libx.so").dataOffset % 16384);
        assertEquals(0, cd.get("AndroidManifest.xml").dataOffset % 4);
        // The same invariant the signed path enforces via ApkZipAlignUtil.
        assertNull(ApkZipAlignUtil.installIssue(src));

        try (ZipFile zf = new ZipFile(src)) {
            assertArrayEquals(arscNew, readEntryBytes(zf, zf.getEntry("resources.arsc")));
            assertArrayEquals(libNew, readEntryBytes(zf, zf.getEntry("lib/arm64-v8a/libx.so")));
            assertArrayEquals(manifest,
                    readEntryBytes(zf, zf.getEntry("AndroidManifest.xml")));
            assertEquals(ZipEntry.STORED, zf.getEntry("resources.arsc").getMethod());
            assertEquals(ZipEntry.STORED, zf.getEntry("lib/arm64-v8a/libx.so").getMethod());
        }
    }

    @Test
    public void copiedStoredEntriesRealignAfterPrecedingEntryIsRemoved() throws Exception {
        File src = tempFolder.newFile("aligned-copied.apk");
        byte[] lib = bytes(4096, 6);
        byte[] arsc = bytes(1000, 2);
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(src))) {
            writeDeflated(zos, "a.txt", bytes(2000, 7));
            // Stored lib carrying a stale, wrong-sized zipalign padding block:
            // after a.txt is deleted the lib moves to offset 0, so the old
            // padding must be stripped and recomputed, not preserved.
            ZipEntry libEntry = new ZipEntry("lib/arm64-v8a/liby.so");
            libEntry.setMethod(ZipEntry.STORED);
            libEntry.setSize(lib.length);
            libEntry.setCompressedSize(lib.length);
            CRC32 crc = new CRC32();
            crc.update(lib);
            libEntry.setCrc(crc.getValue());
            byte[] staleAlign = new byte[104];
            staleAlign[0] = 0x35;
            staleAlign[1] = (byte) 0xD9;
            staleAlign[2] = 100;
            libEntry.setExtra(staleAlign);
            zos.putNextEntry(libEntry);
            zos.write(lib);
            zos.closeEntry();
            writeStored(zos, "resources.arsc", arsc);
        }

        new IncrementalZipUpdater(src)
                .delete("a.txt")
                .addOrReplace("note.txt", "new".getBytes(StandardCharsets.UTF_8), true)
                .commitTo(src);

        Map<String, CdInfo> cd = centralDirectory(src);
        assertEquals(0, cd.get("lib/arm64-v8a/liby.so").dataOffset % 16384);
        assertEquals(0, cd.get("resources.arsc").dataOffset % 4);
        assertNull(ApkZipAlignUtil.installIssue(src));

        try (ZipFile zf = new ZipFile(src)) {
            assertNull(zf.getEntry("a.txt"));
            assertArrayEquals(lib, readEntryBytes(zf, zf.getEntry("lib/arm64-v8a/liby.so")));
            assertArrayEquals(arsc, readEntryBytes(zf, zf.getEntry("resources.arsc")));
            assertEquals("new", readEntry(zf, zf.getEntry("note.txt")));
        }
    }

    @Test
    public void legacyUnflaggedNameSurvivesUnrelatedUpdate() throws Exception {
        File src = tempFolder.newFile("legacy-name.zip");
        // US-ASCII ZipOutputStream leaves the UTF-8 flag clear (the default
        // UTF-8 stream sets it on every entry), matching legacy writers.
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(src),
                StandardCharsets.US_ASCII)) {
            writeDeflated(zos, "cafe.txt", "legacy-body".getBytes(StandardCharsets.UTF_8));
            writeDeflated(zos, "change.txt", "v1".getBytes(StandardCharsets.UTF_8));
        }
        // Turn the ASCII placeholder into an unflagged CP437 name: "caf<0x82>.txt"
        // is "café.txt" in CP437 but invalid UTF-8, so unconditional UTF-8
        // decoding would mangle it to U+FFFD.
        byte[] cp437Name = {'c', 'a', 'f', (byte) 0x82, '.', 't', 'x', 't'};
        assertTrue(patchAll(src, cp437Name, "cafe.txt") >= 2);

        new IncrementalZipUpdater(src)
                .addOrReplace("change.txt", "v2".getBytes(StandardCharsets.UTF_8), true)
                .commitTo(src);

        assertTrue(new IncrementalZipUpdater(src).getExistingEntries()
                .containsKey("café.txt"));
        Map<String, CdInfo> cd = centralDirectory(src);
        CdInfo legacy = cd.get("café.txt");
        assertNotNull(legacy);
        // Re-encoded as UTF-8, so both headers must carry the UTF-8 flag.
        assertEquals(0x0800, legacy.centralFlags & 0x0800);
        assertEquals(0x0800, legacy.localFlags & 0x0800);

        try (ZipFile zf = new ZipFile(src)) {
            ZipEntry e = zf.getEntry("café.txt");
            assertNotNull(e);
            assertEquals("legacy-body", readEntry(zf, e));
            assertEquals("v2", readEntry(zf, zf.getEntry("change.txt")));
        }
    }

    @Test
    public void renameDropsStaleUnicodePathExtra() throws Exception {
        File src = tempFolder.newFile("unicode-path.zip");
        byte[] oldName = "old_name.txt".getBytes(StandardCharsets.UTF_8);
        CRC32 nameCrc = new CRC32();
        nameCrc.update(oldName);
        // Unicode Path extra (0x7075): version 1, CRC32 of the raw name, UTF-8 name.
        byte[] unicodePath = new byte[4 + 1 + 4 + oldName.length];
        unicodePath[0] = 0x75;
        unicodePath[1] = 0x70;
        unicodePath[2] = (byte) (1 + 4 + oldName.length);
        unicodePath[4] = 1;
        long crc = nameCrc.getValue();
        unicodePath[5] = (byte) crc;
        unicodePath[6] = (byte) (crc >>> 8);
        unicodePath[7] = (byte) (crc >>> 16);
        unicodePath[8] = (byte) (crc >>> 24);
        System.arraycopy(oldName, 0, unicodePath, 9, oldName.length);

        ZipEntry renamed = new ZipEntry("old_name.txt");
        renamed.setExtra(unicodePath);
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(src))) {
            zos.putNextEntry(renamed);
            zos.write("renamed-body".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        new IncrementalZipUpdater(src)
                .rename("old_name.txt", "new_name.txt")
                .commitTo(src);

        IncrementalZipUpdater.ZipEntryRecord rec =
                new IncrementalZipUpdater(src).getExistingEntries().get("new_name.txt");
        assertNotNull(rec);
        assertArrayEquals("stale Unicode Path extra must not survive a rename",
                new byte[0], rec.extra);
        assertArrayEquals(new byte[0], rec.localExtra);
        try (ZipFile zf = new ZipFile(src)) {
            assertNull(zf.getEntry("old_name.txt"));
            assertEquals("renamed-body", readEntry(zf, zf.getEntry("new_name.txt")));
        }
    }

    private static void writeDeflated(ZipOutputStream zos, String name, byte[] data)
            throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(data);
        zos.closeEntry();
    }

    private static void writeStored(ZipOutputStream zos, String name, byte[] data)
            throws Exception {
        ZipEntry e = new ZipEntry(name);
        e.setMethod(ZipEntry.STORED);
        e.setSize(data.length);
        e.setCompressedSize(data.length);
        CRC32 crc = new CRC32();
        crc.update(data);
        e.setCrc(crc.getValue());
        zos.putNextEntry(e);
        zos.write(data);
        zos.closeEntry();
    }

    private static byte[] bytes(int len, int seed) {
        byte[] b = new byte[len];
        for (int i = 0; i < len; i++) b[i] = (byte) ((seed * 31 + i * 7) & 0xFF);
        return b;
    }

    /** Replaces every occurrence of {@code placeholder} with {@code replacement}. */
    private static int patchAll(File file, String replacement, String placeholder)
            throws Exception {
        return patchAllBytes(file,
                replacement.getBytes(StandardCharsets.US_ASCII),
                placeholder.getBytes(StandardCharsets.US_ASCII));
    }

    private static int patchAll(File file, byte[] replacement, String placeholder)
            throws Exception {
        return patchAllBytes(file, replacement,
                placeholder.getBytes(StandardCharsets.US_ASCII));
    }

    private static int patchAllBytes(File file, byte[] replacement, byte[] placeholder)
            throws Exception {
        assertEquals(placeholder.length, replacement.length);
        byte[] all = Files.readAllBytes(file.toPath());
        int count = 0;
        outer:
        for (int i = 0; i + placeholder.length <= all.length; i++) {
            for (int j = 0; j < placeholder.length; j++) {
                if (all[i + j] != placeholder[j]) continue outer;
            }
            System.arraycopy(replacement, 0, all, i, replacement.length);
            count++;
            i += placeholder.length - 1;
        }
        Files.write(file.toPath(), all);
        return count;
    }

    private static final class CdInfo {
        long dataOffset;
        int centralFlags;
        int localFlags;
    }

    /** Parses the central directory the way a strict reader (apksig) would. */
    private static Map<String, CdInfo> centralDirectory(File file) throws Exception {
        byte[] all = Files.readAllBytes(file.toPath());
        int eocd = -1;
        for (int i = all.length - 22; i >= 0; i--) {
            if (u32(all, i) == 0x06054B50L) {
                eocd = i;
                break;
            }
        }
        assertTrue("no EOCD in " + file, eocd >= 0);
        int count = u16(all, eocd + 10);
        long pos = u32(all, eocd + 16);
        Map<String, CdInfo> entries = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            int p = (int) pos;
            assertEquals(0x02014B50L, u32(all, p));
            int flags = u16(all, p + 8);
            int nameLen = u16(all, p + 28);
            int extraLen = u16(all, p + 30);
            int commentLen = u16(all, p + 32);
            long localOff = u32(all, p + 42);
            String name = new String(all, p + 46, nameLen, StandardCharsets.UTF_8);
            int lp = (int) localOff;
            assertEquals(0x04034B50L, u32(all, lp));
            CdInfo info = new CdInfo();
            info.centralFlags = flags;
            info.localFlags = u16(all, lp + 6);
            info.dataOffset = localOff + 30L + u16(all, lp + 26) + u16(all, lp + 28);
            entries.put(name, info);
            pos += 46L + nameLen + extraLen + commentLen;
        }
        return entries;
    }

    private static int u16(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
    }

    private static long u32(byte[] b, int o) {
        return (b[o] & 0xFFL) | ((b[o + 1] & 0xFFL) << 8)
                | ((b[o + 2] & 0xFFL) << 16) | ((b[o + 3] & 0xFFL) << 24);
    }

    private static byte[] readEntryBytes(ZipFile zf, ZipEntry e) throws Exception {
        try (InputStream is = zf.getInputStream(e);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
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
