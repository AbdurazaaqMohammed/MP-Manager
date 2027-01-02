package io.github.abdurazaaqmohammed.re.apk;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.zip.Adler32;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.re.apk.DexRepairEngine;

public class DexRepairEngineTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private File buildValidMinimalDex(String name) throws Exception {
        // Minimal 0x70-byte header + 8-item map_list (4 + 8 * 12 = 100 bytes)
        int headerSize = 0x70;
        int mapOff = headerSize;
        int mapItems = 8;
        int totalLen = headerSize + 4 + mapItems * 12;

        byte[] data = new byte[totalLen];
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);

        // Magic "dex\n035\0"
        byte[] magic = new byte[]{'d', 'e', 'x', '\n', '0', '3', '5', 0};
        System.arraycopy(magic, 0, data, 0, 8);
        buf.putInt(32, totalLen);
        buf.putInt(36, headerSize);
        buf.putInt(40, 0x12345678);
        buf.putInt(52, mapOff);
        buf.putInt(56, 1); // string_ids_size
        buf.putInt(60, headerSize);

        // Minimal map_list with TYPE_STRING_ID_ITEM and TYPE_MAP_LIST
        buf.putInt(mapOff, mapItems);
        int item0 = mapOff + 4;
        buf.putShort(item0, (short) 0x0001);
        buf.putInt(item0 + 4, 1);
        buf.putInt(item0 + 8, headerSize);

        int item1 = item0 + 12;
        buf.putShort(item1, (short) 0x1000);
        buf.putInt(item1 + 4, 1);
        buf.putInt(item1 + 8, mapOff);

        // Compute SHA-1 and Adler-32
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        sha1.update(data, 32, totalLen - 32);
        System.arraycopy(sha1.digest(), 0, data, 12, 20);

        Adler32 adler = new Adler32();
        adler.update(data, 12, totalLen - 12);
        buf.putInt(8, (int) adler.getValue());

        File dex = tempFolder.newFile(name);
        Files.write(dex.toPath(), data);
        return dex;
    }

    @Test
    public void returnsFalseForAlreadyValidDex() throws Exception {
        File dex = buildValidMinimalDex("valid.dex");
        byte[] before = Files.readAllBytes(dex.toPath());
        assertFalse(DexRepairEngine.repairHeader(dex));
        assertArrayEquals(before, Files.readAllBytes(dex.toPath()));
    }

    @Test
    public void repairsCorruptedSha1SignatureEvenWithValidMagicAndSize() throws Exception {
        File dex = buildValidMinimalDex("bad_sig.dex");
        byte[] expected = Files.readAllBytes(dex.toPath());

        try (RandomAccessFile raf = new RandomAccessFile(dex, "rw")) {
            raf.seek(12);
            raf.write(new byte[20]); // zero out SHA-1
        }

        assertTrue(DexRepairEngine.repairHeader(dex));
        assertArrayEquals(expected, Files.readAllBytes(dex.toPath()));
        assertFalse(DexRepairEngine.repairHeader(dex));
    }

    @Test
    public void repairsCorruptedAdlerChecksumEvenWithValidMagicSizeAndSig() throws Exception {
        File dex = buildValidMinimalDex("bad_adler.dex");
        byte[] expected = Files.readAllBytes(dex.toPath());

        try (RandomAccessFile raf = new RandomAccessFile(dex, "rw")) {
            raf.seek(8);
            raf.writeInt(0xDEADBEEF);
        }

        assertTrue(DexRepairEngine.repairHeader(dex));
        assertArrayEquals(expected, Files.readAllBytes(dex.toPath()));
        assertFalse(DexRepairEngine.repairHeader(dex));
    }

    @Test
    public void reconstructsZeroedHeaderFromMapList() throws Exception {
        File dex = buildValidMinimalDex("zeroed_header.dex");
        try (RandomAccessFile raf = new RandomAccessFile(dex, "rw")) {
            raf.seek(0);
            raf.write(new byte[40]); // wipe magic, checksum, signature, fileSize
        }

        assertTrue(DexRepairEngine.repairHeader(dex));
        byte[] repaired = Files.readAllBytes(dex.toPath());
        assertEquals('d', repaired[0]);
        assertEquals('e', repaired[1]);
        assertEquals('x', repaired[2]);
        assertFalse(DexRepairEngine.repairHeader(dex));
    }

    @Test
    public void ignoresTrailingBytesOutsideTheDeclaredDexSize() throws Exception {
        File dex = buildValidMinimalDex("trailing.dex");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(dex, true)) {
            out.write(new byte[]{0x01, 0x02, 0x03, 0x04});
        }
        byte[] withTrailing = Files.readAllBytes(dex.toPath());

        assertFalse(DexRepairEngine.repairHeader(dex));
        assertArrayEquals(withTrailing, Files.readAllBytes(dex.toPath()));
    }

    @Test
    public void repairsChecksumsOverDeclaredSizeWhenTrailingBytesExist() throws Exception {
        File dex = buildValidMinimalDex("bad_sig_trailing.dex");
        byte[] expected = Files.readAllBytes(dex.toPath());
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(dex, true)) {
            out.write(new byte[]{0x7f, 0x7f});
        }
        try (RandomAccessFile raf = new RandomAccessFile(dex, "rw")) {
            raf.seek(12);
            raf.write(new byte[20]);
        }

        assertTrue(DexRepairEngine.repairHeader(dex));
        byte[] repaired = Files.readAllBytes(dex.toPath());
        assertArrayEquals(expected, java.util.Arrays.copyOf(repaired, expected.length));
        assertEquals(0x7f, repaired[expected.length] & 0xff);
        assertEquals(0x7f, repaired[expected.length + 1] & 0xff);
        assertFalse(DexRepairEngine.repairHeader(dex));
    }

    @Test
    public void repairsFileSizeSmallerThanTheDexHeader() throws Exception {
        File dex = buildValidMinimalDex("small_size.dex");
        try (RandomAccessFile raf = new RandomAccessFile(dex, "rw")) {
            raf.seek(32);
            raf.writeInt(0x20);
        }

        assertTrue(DexRepairEngine.repairHeader(dex));
        assertEquals(dex.length(), readInt(dex, 32));
        assertFalse(DexRepairEngine.repairHeader(dex));
    }

    private static int readInt(File file, int offset) throws Exception {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            raf.seek(offset);
            return Integer.reverseBytes(raf.readInt());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void throwsForTooSmallOrMissingDexFile() throws Exception {
        File tiny = tempFolder.newFile("tiny.dex");
        Files.write(tiny.toPath(), new byte[16]);
        DexRepairEngine.repairHeader(tiny);
    }
}
