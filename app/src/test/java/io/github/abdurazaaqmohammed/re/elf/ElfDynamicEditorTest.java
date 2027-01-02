package io.github.abdurazaaqmohammed.re.elf;

import io.github.abdu.re.api.ElfDynamicEditor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import io.github.abdu.re.api.ElfPatch;
import io.github.abdu.re.api.ElfPatchQueue;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import io.github.abdu.re.elf.ElfSavePipeline;

public class ElfDynamicEditorTest {

    private static final int DYN_OFF = 0x100;
    private static final int STR_OFF = 0x200;
    private static final int SHSTR_OFF = 0x280;
    private static final int SH_OFF = 0x400;

    private static final String LIB_A = "libalpha.so";
    private static final String LIB_B = "libbeta.so";
    private static final String SONAME = "libseven.so";

    private static byte[] buildElf(boolean stripped) {
        String dynstr = "\0" + LIB_A + "\0" + LIB_B + "\0" + SONAME + "\0";
        byte[] dynstrBytes = dynstr.getBytes(StandardCharsets.US_ASCII);
        int sonameOff = 1 + LIB_A.length() + 1 + LIB_B.length() + 1;
        int flags1 = 0; // computed below
        long[][] entries = {
                {1, 1}, {1, 1 + LIB_A.length() + 1}, {14, sonameOff},
                {30, 1}, {0x6ffffffb, 0}, {20, 7},
                {0x6ffffff9, 2}, {5, 0x1000 + STR_OFF}, {10, dynstrBytes.length},
                {0x6ffffffa, 0}
        };
        byte[] shstrtab = "\0.dynstr\0.dynamic\0.shstrtab\0".getBytes(StandardCharsets.US_ASCII);
        int total = 0x500;
        ByteBuffer b = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        b.put((byte) 0x7F).put((byte) 'E').put((byte) 'L').put((byte) 'F');
        b.put((byte) 2).put((byte) 1).put((byte) 1).put((byte) 0);
        b.position(16);
        b.putShort((short) 3);
        b.putShort((short) 0xB7);
        b.putInt(1);
        b.putLong(1);
        b.putLong(stripped ? 64 : 0);
        b.putLong(stripped ? 0 : SH_OFF);
        b.putInt(0);
        b.putShort((short) 64);
        if (stripped) {
            b.putShort((short) 56);
            b.putShort((short) 2);
            b.putShort((short) 0);
            b.putShort((short) 0);
            b.putShort((short) 0);
        } else {
            b.putShort((short) 0);
            b.putShort((short) 0);
            b.putShort((short) 64);
            b.putShort((short) 4);
            b.putShort((short) 3);
        }
        b.position(DYN_OFF);
        for (long[] e : entries) {
            b.putLong(e[0]);
            b.putLong(e[1]);
        }
        b.putLong(0).putLong(0);
        b.position(DYN_OFF + (entries.length + 1) * 16);
        // Add overlap suffix test string after dynamic table end (0x1a0 < 0x200).
        b.position(STR_OFF);
        b.put(dynstrBytes);
        b.position(SHSTR_OFF);
        b.put(shstrtab);
        if (stripped) {
            int phOff = 64;
            b.position(phOff);
            b.putInt(1).putInt(4).putLong(0).putLong(0x1000).putLong(0x1000)
                    .putLong(total).putLong(total).putLong(0x1000);
            b.putInt(2).putInt(6).putLong(DYN_OFF).putLong(0x1000 + DYN_OFF)
                    .putLong(0x1000 + DYN_OFF).putLong((entries.length + 1) * 16L)
                    .putLong((entries.length + 1) * 16L).putLong(8);
        } else {
            b.position(SH_OFF + 64);
            // .dynstr: name offset 1, type 3, flags 0, addr 0x1200, offset STR_OFF
            b.putInt(1).putInt(3).putLong(0).putLong(0x1200).putLong(STR_OFF)
                    .putLong(dynstrBytes.length).putInt(0).putInt(0).putLong(1).putLong(0);
            b.position(SH_OFF + 128);
            // .dynamic: name offset 9, type 6, link 1, entsize 16
            b.putInt(9).putInt(6).putLong(3).putLong(0x1100).putLong(DYN_OFF)
                    .putLong((entries.length + 1) * 16L).putInt(1).putInt(0).putLong(8).putLong(16);
            b.position(SH_OFF + 192);
            // .shstrtab: name offset 18, type 3
            b.putInt(18).putInt(3).putLong(0).putLong(0).putLong(SHSTR_OFF)
                    .putLong(shstrtab.length).putInt(0).putInt(0).putLong(1).putLong(0);
        }
        return b.array();
    }

    private static File writeTemp(byte[] data) throws IOException {
        File f = File.createTempFile("elf-dyn-test-", ".so");
        f.deleteOnExit();
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(data);
        }
        return f;
    }

    private static void expectFailure(String message, ThrowingRunnable r) {
        try {
            r.run();
            fail(message);
        } catch (IOException expected) {
            assertNotNull(expected.getMessage());
        } catch (Exception ex) {
            fail(message + ": " + ex);
        }
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    @Test
    public void inspectReadsSectionsLibrariesAndTags() throws Exception {
        File file = writeTemp(buildElf(false));
        ElfDynamicEditor.Snapshot snap = ElfDynamicEditor.inspect(file);
        assertTrue(snap.is64);
        assertEquals(16, snap.entrySize);
        assertEquals(DYN_OFF, snap.dynamicOffset);
        assertEquals(STR_OFF, snap.dynstrOffset);
        assertEquals(10, snap.entries.size());
        List<ElfDynamicEditor.Entry> needed = snap.neededEntries();
        assertEquals(2, needed.size());
        assertEquals(LIB_A, needed.get(0).stringValue);
        assertEquals(STR_OFF + 1, needed.get(0).stringOffset);
        assertEquals(LIB_A.length() + 1, needed.get(0).slotLength);
        assertEquals(LIB_B, needed.get(1).stringValue);
        ElfDynamicEditor.Entry soname = snap.entry(2);
        assertEquals("DT_SONAME", soname.tagName);
        assertTrue(soname.stringValued);
        assertEquals(SONAME, soname.stringValue);
        assertEquals(30, snap.entry(3).tag);
        assertFalse(snap.entry(3).stringValued);
        assertEquals("DT_FLAGS", snap.entry(3).tagName);
        assertEquals(2, snap.entry(6).value);
        assertEquals("DT_RELACOUNT", snap.entry(6).tagName);
    }

    @Test
    public void renameStringFitsSlotAndRejectsInvalidInput() throws Exception {
        File file = writeTemp(buildElf(false));
        ElfDynamicEditor.Snapshot snap = ElfDynamicEditor.inspect(file);
        ElfDynamicEditor.Entry a = snap.entry(0);

        ElfDynamicEditor.PreparedPatch sameLen =
                ElfDynamicEditor.renameString(file, snap, 0, "libXXXXX.so");
        assertEquals(STR_OFF + 1, sameLen.offset);
        assertEquals(a.slotLength, sameLen.replacement.length);
        assertArrayEquals("libXXXXX.so\0".getBytes(StandardCharsets.UTF_8), sameLen.replacement);

        ElfDynamicEditor.PreparedPatch shorter =
                ElfDynamicEditor.renameString(file, snap, 0, "libx.so");
        assertEquals("libx.so\0".length(), shorter.replacement.length);
        assertArrayEquals("libalpha.so".substring(0, shorter.original.length)
                .getBytes(StandardCharsets.UTF_8), shorter.original);

        expectFailure("too long", () ->
                ElfDynamicEditor.renameString(file, snap, 0, "libverylongname.so"));
        expectFailure("unchanged", () ->
                ElfDynamicEditor.renameString(file, snap, 0, LIB_A));
        expectFailure("empty", () ->
                ElfDynamicEditor.renameString(file, snap, 0, ""));
        expectFailure("control", () ->
                ElfDynamicEditor.renameString(file, snap, 0, "bad\nname"));
        expectFailure("numeric entry", () ->
                ElfDynamicEditor.renameString(file, snap, 3, "flag"));
        expectFailure("bad index", () ->
                ElfDynamicEditor.renameString(file, snap, 99, "x"));
    }

    @Test
    public void renameStringRejectsOverlappingStringSlotsAndStaleFiles() throws Exception {
        byte[] data = buildElf(false);
        // Point DT_RPATH (inserted in place of DT_RELCOUNT) at "alpha.so" inside LIB_A.
        int rpathOffset = 1 + "lib".length();
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int entryOffset = DYN_OFF + 9 * 16;
        b.putLong(entryOffset, 15); // DT_RPATH
        b.putLong(entryOffset + 8, rpathOffset);
        // Also fix DT_STRTAB to the current string table.
        File file = writeTemp(data);
        ElfDynamicEditor.Snapshot snap = ElfDynamicEditor.inspect(file);
        assertEquals("alpha.so", snap.entry(9).stringValue);
        expectFailure("overlap", () ->
                ElfDynamicEditor.renameString(file, snap, 0, "libXXXXX.so"));

        // A rename that ends before the overlapping suffix is accepted.
        ElfDynamicEditor.PreparedPatch shortPatch =
                ElfDynamicEditor.renameString(file, snap, 0, "li");
        assertArrayEquals("li\0".getBytes(StandardCharsets.UTF_8), shortPatch.replacement);

        // Changing the file after inspect makes the prepared patch stale.
        File stale = writeTemp(buildElf(false));
        ElfDynamicEditor.Snapshot staleSnap = ElfDynamicEditor.inspect(stale);
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(stale, "rw")) {
            raf.seek(STR_OFF + 1);
            raf.write('X');
        }
        expectFailure("stale string", () ->
                ElfDynamicEditor.renameString(stale, staleSnap, 0, "libx.so"));

        File staleNumeric = writeTemp(buildElf(false));
        ElfDynamicEditor.Snapshot staleNumericSnap = ElfDynamicEditor.inspect(staleNumeric);
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(staleNumeric, "rw")) {
            raf.seek(staleNumericSnap.entry(3).valueOffset);
            raf.write(9);
        }
        expectFailure("stale numeric", () ->
                ElfDynamicEditor.setNumericValue(staleNumeric, staleNumericSnap, 3, 2));
    }

    @Test
    public void numericPatchValidatesTagsAndEncodesValues() throws Exception {
        File file = writeTemp(buildElf(false));
        ElfDynamicEditor.Snapshot snap = ElfDynamicEditor.inspect(file);

        ElfDynamicEditor.PreparedPatch flags =
                ElfDynamicEditor.setNumericValue(file, snap, 3, 0x19);
        assertEquals(snap.entry(3).valueOffset, flags.offset);
        assertArrayEquals(new byte[]{1, 0, 0, 0, 0, 0, 0, 0}, flags.original);
        assertArrayEquals(new byte[]{0x19, 0, 0, 0, 0, 0, 0, 0}, flags.replacement);

        ElfDynamicEditor.PreparedPatch flags1 =
                ElfDynamicEditor.setNumericValue(file, snap, 4, 0x08000008L);
        assertArrayEquals(new byte[]{8, 0, 0, 8, 0, 0, 0, 0}, flags1.replacement);

        ElfDynamicEditor.PreparedPatch count =
                ElfDynamicEditor.setNumericValue(file, snap, 6, 123);
        assertEquals(123, ByteBuffer.wrap(count.replacement).order(ByteOrder.LITTLE_ENDIAN).getLong());

        expectFailure("flags bit", () ->
                ElfDynamicEditor.setNumericValue(file, snap, 3, 0x20));
        expectFailure("flags1 bit", () ->
                ElfDynamicEditor.setNumericValue(file, snap, 4, 0x10000000L));
        expectFailure("pltrel valid 17", () ->
                ElfDynamicEditor.setNumericValue(file, snap, 5, 8));
        ElfDynamicEditor.PreparedPatch pltrel =
                ElfDynamicEditor.setNumericValue(file, snap, 5, 17);
        assertEquals(17, ByteBuffer.wrap(pltrel.replacement).order(ByteOrder.LITTLE_ENDIAN).getLong());
        expectFailure("strtab protected", () ->
                ElfDynamicEditor.setNumericValue(file, snap, 7, 0x2000));
        expectFailure("string tag numeric", () ->
                ElfDynamicEditor.setNumericValue(file, snap, 0, 4));
        expectFailure("unchanged", () ->
                ElfDynamicEditor.setNumericValue(file, snap, 6, 2));

        assertEquals(0x1AL, ElfDynamicEditor.parseNumericValue("0x1A"));
        assertEquals(0xFFFFFFFFL, ElfDynamicEditor.parseNumericValue("4294967295"));
        assertEquals(-1L, ElfDynamicEditor.parseNumericValue("0xFFFFFFFFFFFFFFFF"));
        expectFailure("negative", () -> ElfDynamicEditor.parseNumericValue("-1"));
        expectFailure("empty value", () -> ElfDynamicEditor.parseNumericValue("  "));
        expectFailure("garbage value", () -> ElfDynamicEditor.parseNumericValue("0xZZ"));
    }

    @Test
    public void patchesApplyThroughQueueAndSurviveSavePipeline() throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"), "elf-dyn-save-" + System.nanoTime());
        assertTrue(dir.mkdirs());
        File target = new File(dir, "target.so");
        try (FileOutputStream out = new FileOutputStream(target)) {
            out.write(buildElf(false));
        }
        ElfDynamicEditor.Snapshot snap = ElfDynamicEditor.inspect(target);
        ElfDynamicEditor.PreparedPatch rename =
                ElfDynamicEditor.renameString(target, snap, 0, "libnew.so");
        ElfDynamicEditor.PreparedPatch flags =
                ElfDynamicEditor.setNumericValue(target, snap, 3, 0x0A);
        ElfPatchQueue queue = new ElfPatchQueue();
        ElfPatch p1 = queue.add(target, rename.offset, rename.replacement, rename.label);
        ElfPatch p2 = queue.add(target, flags.offset, flags.replacement, flags.label);
        assertNotNull(p1);
        assertNotNull(p2);
        // Overlapping patch on the same string is rejected by the queue.
        expectFailure("queue overlap", () ->
                queue.add(target, rename.offset, new byte[]{1}, "dup"));
        ElfSavePipeline.Result result = ElfSavePipeline.saveWithBackup(target, queue.enabled(), dir);
        assertEquals(2, result.appliedCount);
        ElfDynamicEditor.Snapshot after = ElfDynamicEditor.inspect(target);
        assertEquals("libnew.so", after.entry(0).stringValue);
        assertEquals(0x0A, after.entry(3).value);
        assertEquals(LIB_B, after.entry(1).stringValue);
        assertNotNull(result.backup);
        for (File f : dir.listFiles()) f.delete();
        dir.delete();
    }

    @Test
    public void strippedSectionsFallBackToProgramHeaders() throws Exception {
        File file = writeTemp(buildElf(true));
        ElfDynamicEditor.Snapshot snap = ElfDynamicEditor.inspect(file);
        assertEquals(DYN_OFF, snap.dynamicOffset);
        assertEquals(STR_OFF, snap.dynstrOffset);
        assertEquals(2, snap.neededEntries().size());
        assertEquals(LIB_A, snap.entry(0).stringValue);
        assertEquals(0x1000 + STR_OFF, snap.entry(7).value);
        ElfDynamicEditor.PreparedPatch p =
                ElfDynamicEditor.renameString(file, snap, 0, "libok.so");
        assertArrayEquals("libok.so\0".getBytes(StandardCharsets.UTF_8), p.replacement);
        ElfDynamicEditor.PreparedPatch f =
                ElfDynamicEditor.setNumericValue(file, snap, 3, 0x08);
        assertEquals(0x08, f.replacement[0] & 0xFF);
    }

    private static byte[] buildElf32() {
        int dynOff = 0x100;
        int strOff = 0x180;
        byte[] dynstr = "\0lib32.so\0libtwo.so\0".getBytes(StandardCharsets.US_ASCII);
        int total = 0x400;
        ByteBuffer b = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        b.put((byte) 0x7F).put((byte) 'E').put((byte) 'L').put((byte) 'F');
        b.put((byte) 1).put((byte) 1).put((byte) 1).put((byte) 0);
        b.position(16);
        b.putShort((short) 3);        // ET_DYN
        b.putShort((short) 40);       // EM_ARM
        b.putInt(1);                  // version
        b.putInt(0x1000);             // entry
        b.putInt(52);                 // phoff
        b.putInt(0);                  // shoff
        b.putInt(0);                  // flags
        b.putShort((short) 52);       // ehsize
        b.putShort((short) 32);       // phentsize
        b.putShort((short) 2);        // phnum
        b.putShort((short) 40);       // shentsize
        b.putShort((short) 0);        // shnum
        b.putShort((short) 0);        // shstrndx
        b.position(52);
        // PT_LOAD
        b.putInt(1).putInt(0).putInt(0x1000).putInt(0x1000)
                .putInt(total).putInt(total).putInt(5).putInt(0x1000);
        // PT_DYNAMIC: 6 entries of 8 bytes.
        b.putInt(2).putInt(dynOff).putInt(0x1000 + dynOff).putInt(0x1000 + dynOff)
                .putInt(48).putInt(48).putInt(6).putInt(4);
        b.position(dynOff);
        b.putInt(1).putInt(1);                    // DT_NEEDED
        b.putInt(30).putInt(1);                   // DT_FLAGS
        b.putInt(0x6ffffff9).putInt(2);           // DT_RELACOUNT
        b.putInt(5).putInt(0x1000 + strOff);      // DT_STRTAB
        b.putInt(10).putInt(dynstr.length);       // DT_STRSZ
        b.putInt(0).putInt(0);                    // DT_NULL
        b.position(strOff);
        b.put(dynstr);
        return b.array();
    }

    @Test
    public void elf32RejectsValuesBeyond32Bits() throws Exception {
        File f32 = writeTemp(buildElf32());
        ElfDynamicEditor.Snapshot snap = ElfDynamicEditor.inspect(f32);
        assertFalse(snap.is64);
        assertEquals(8, snap.entrySize);
        assertEquals(0x180, snap.dynstrOffset);
        assertEquals("lib32.so", snap.entry(0).stringValue);
        assertEquals("DT_RELACOUNT", snap.entry(2).tagName);
        ElfDynamicEditor.PreparedPatch p =
                ElfDynamicEditor.setNumericValue(f32, snap, 2, 0xFFFFFFFFL);
        assertArrayEquals(new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF},
                p.replacement);
        expectFailure("32-bit limit", () ->
                ElfDynamicEditor.setNumericValue(f32, snap, 2, 0x100000000L));
        ElfDynamicEditor.PreparedPatch flags =
                ElfDynamicEditor.setNumericValue(f32, snap, 1, 0x1F);
        assertEquals(0x1F, flags.replacement[0] & 0xFF);
        expectFailure("32-bit flags limit", () ->
                ElfDynamicEditor.setNumericValue(f32, snap, 1, 0x20));
        ElfDynamicEditor.PreparedPatch r =
                ElfDynamicEditor.renameString(f32, snap, 0, "lib33.so");
        assertArrayEquals("lib33.so\0".getBytes(StandardCharsets.UTF_8), r.replacement);
    }

    @Test
    public void rejectsHighBitTagAliasingEditableTag() throws Exception {
        byte[] data = buildElf(false);
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        b.putLong(DYN_OFF + 3 * 16, 0x10000001EL);
        File file = writeTemp(data);
        ElfDynamicEditor.Snapshot snap = ElfDynamicEditor.inspect(file);
        assertEquals(0x10000001EL, snap.entry(3).tag);
        assertFalse(ElfDynamicEditor.isEditableNumericTag(snap.entry(3).tag));
        assertFalse(ElfDynamicEditor.isEditableTag(snap.entry(3).tag));
        expectFailure("high-bit alias", () ->
                ElfDynamicEditor.setNumericValue(file, snap, 3, 2));
    }

    @Test
    public void fallsBackToProgramHeadersAndStrtabWhenSectionsInvalid() throws Exception {
        byte[] data = buildElf(false);
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        b.putLong(32, 64L);
        b.putShort(54, (short) 56);
        b.putShort(56, (short) 2);
        int dynSize = 11 * 16;
        int p = 64;
        b.position(p);
        b.putInt(1).putInt(4).putLong(0).putLong(0x1000).putLong(0x1000)
                .putLong(0x500).putLong(0x500).putLong(0x1000);
        p += 56;
        b.position(p);
        b.putInt(2).putInt(6).putLong(DYN_OFF).putLong(0x1100).putLong(0x1100)
                .putLong(dynSize).putLong(dynSize).putLong(8);
        b.putLong(SH_OFF + 64 + 24, 0x20000000L);
        b.putLong(SH_OFF + 128 + 24, 0x20000000L);
        File file = writeTemp(data);
        ElfDynamicEditor.Snapshot snap = ElfDynamicEditor.inspect(file);
        assertEquals(DYN_OFF, snap.dynamicOffset);
        assertEquals(STR_OFF, snap.dynstrOffset);
        assertEquals(LIB_A, snap.entry(0).stringValue);
        assertEquals(SONAME, snap.entry(2).stringValue);
        ElfDynamicEditor.PreparedPatch patch =
                ElfDynamicEditor.renameString(file, snap, 0, "libfix.so");
        assertArrayEquals("libfix.so\0".getBytes(StandardCharsets.UTF_8), patch.replacement);
    }

    @Test
    public void realFixtureLibraryRenamePlanIsConsistent() throws Exception {
        File fixture = null;
        String[] candidates = {
                "/storage/emulated/0/libflutter.so",
                "app/src/main/jniLibs/arm64-v8a/libmp_zstd.so",
                "app/src/main/jniLibs/arm64-v8a/libc++_shared.so"
        };
        for (String candidate : candidates) {
            File f = new File(candidate);
            if (f.isFile() && f.canRead()) {
                fixture = f;
                break;
            }
        }
        if (fixture == null) return;
        ElfDynamicEditor.Snapshot snap = ElfDynamicEditor.inspect(fixture);
        List<ElfDynamicEditor.Entry> needed = snap.neededEntries();
        assertFalse(needed.isEmpty());
        ElfDynamicEditor.Entry first = needed.get(0);
        assertTrue(first.resolvedString);
        assertTrue(first.slotLength >= first.stringValue.length() + 1);
        if (first.stringValue.length() > 2) {
            String shorter = first.stringValue.substring(0, first.stringValue.length() - 1);
            ElfDynamicEditor.PreparedPatch p =
                    ElfDynamicEditor.renameString(fixture, snap, first.index, shorter);
            assertEquals(first.stringOffset, p.offset);
            assertEquals(shorter.length() + 1, p.replacement.length);
            assertEquals(0, p.replacement[p.replacement.length - 1]);
            byte[] current = Arrays.copyOfRange(
                    java.nio.file.Files.readAllBytes(fixture.toPath()),
                    (int) p.offset, (int) p.offset + p.original.length);
            assertArrayEquals(p.original, current);
        }
    }
}
