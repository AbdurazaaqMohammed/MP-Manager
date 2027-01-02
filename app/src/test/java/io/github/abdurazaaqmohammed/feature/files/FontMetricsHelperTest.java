package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import io.github.abdu.feature.files.FontMetricsHelper;

public class FontMetricsHelperTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void parsesMinimalTrueTypeHeadAndHheaTables() throws Exception {
        File ttf = tempFolder.newFile("demo.ttf");
        // 12-byte offset table + 2*16-byte directory + 20-byte 'head' + 10-byte 'hhea' = 74 bytes
        ByteBuffer bb = ByteBuffer.allocate(74).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(0x00010000); // TTF
        bb.putShort((short) 2);
        bb.putShort((short) 32);
        bb.putShort((short) 1);
        bb.putShort((short) 0);

        // 'head' at offset 44, length 20
        bb.putInt(0x68656164);
        bb.putInt(0);
        bb.putInt(44);
        bb.putInt(20);

        // 'hhea' at offset 64, length 10
        bb.putInt(0x68686561);
        bb.putInt(0);
        bb.putInt(64);
        bb.putInt(10);

        // head: unitsPerEm = 1000 at +18
        bb.position(44 + 18);
        bb.putShort((short) 1000);

        // hhea: ascent=800, descent=-200, lineGap=50 at +4
        bb.position(64 + 4);
        bb.putShort((short) 800);
        bb.putShort((short) -200);
        bb.putShort((short) 50);

        try (FileOutputStream fos = new FileOutputStream(ttf)) {
            fos.write(bb.array());
        }

        FontMetricsHelper.SfntInfo info = FontMetricsHelper.readSfntInfo(ttf);
        assertNotNull(info);
        assertEquals("TrueType (TTF)", info.format);
        assertEquals(2, info.tableCount);
        assertEquals(1000, info.unitsPerEm);
        assertEquals(800, info.hheaAscent);
        assertEquals(-200, info.hheaDescent);
        assertEquals(50, info.hheaLineGap);
    }

    @Test
    public void parsesOpenTypeCffAndTrueSfntVersions() throws Exception {
        FontMetricsHelper.SfntInfo otf = FontMetricsHelper.readSfntInfo(
                writeSyntheticFont("demo.otf", 0x4F54544F /* OTTO */, 2048, 1638, -410, 0, false));
        assertNotNull(otf);
        assertEquals("OpenType CFF (OTF)", otf.format);
        assertEquals(2, otf.tableCount);
        assertEquals(2048, otf.unitsPerEm);
        assertEquals(1638, otf.hheaAscent);
        assertEquals(-410, otf.hheaDescent);
        assertEquals(0, otf.hheaLineGap);

        FontMetricsHelper.SfntInfo trueType = FontMetricsHelper.readSfntInfo(
                writeSyntheticFont("demo-true.ttf", 0x74727565 /* true */, 1000, 800, -200, 50, false));
        assertNotNull(trueType);
        assertEquals("TrueType (TTF)", trueType.format);
        assertEquals(1000, trueType.unitsPerEm);
    }

    @Test
    public void truncatedTableDirectoriesLeaveMetricsAtZero() throws Exception {
        // Directory claims head/hhea far beyond EOF: format/tableCount still parse,
        // but out-of-file tables must be ignored rather than read.
        FontMetricsHelper.SfntInfo info = FontMetricsHelper.readSfntInfo(
                writeSyntheticFont("truncated.ttf", 0x00010000, 1000, 800, -200, 50, true));
        assertNotNull(info);
        assertEquals("TrueType (TTF)", info.format);
        assertEquals(2, info.tableCount);
        assertEquals(0, info.unitsPerEm);
        assertEquals(0, info.hheaAscent);
        assertEquals(0, info.hheaDescent);
        assertEquals(0, info.hheaLineGap);
    }

    @Test
    public void returnsNullForUnknownSfntVersion() throws Exception {
        File bad = tempFolder.newFile("unknown.ttf");
        ByteBuffer bb = ByteBuffer.allocate(12).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(0x12345678);
        bb.putShort((short) 0);
        bb.putShort((short) 0);
        bb.putShort((short) 0);
        bb.putShort((short) 0);
        try (FileOutputStream fos = new FileOutputStream(bad)) {
            fos.write(bb.array());
        }
        assertNull(FontMetricsHelper.readSfntInfo(bad));
    }

    @Test
    public void returnsNullForNullMissingAndDirectoryInputs() throws Exception {
        assertNull(FontMetricsHelper.readSfntInfo(null));
        assertNull(FontMetricsHelper.readSfntInfo(new File(tempFolder.getRoot(), "missing.ttf")));
        assertNull(FontMetricsHelper.readSfntInfo(tempFolder.getRoot()));
    }

    @Test
    public void returnsNullForNonFontFile() throws Exception {
        File txt = tempFolder.newFile("bad.ttf");
        try (FileOutputStream fos = new FileOutputStream(txt)) {
            fos.write("not a font".getBytes());
        }
        assertNull(FontMetricsHelper.readSfntInfo(txt));
    }

    private File writeSyntheticFont(String name, int sfntVersion, int unitsPerEm,
                                    int ascent, int descent, int lineGap,
                                    boolean truncateTables) throws Exception {
        File font = tempFolder.newFile(name);
        ByteBuffer bb = ByteBuffer.allocate(74).order(ByteOrder.BIG_ENDIAN);
        bb.putInt(sfntVersion);
        bb.putShort((short) 2);
        bb.putShort((short) 32);
        bb.putShort((short) 1);
        bb.putShort((short) 0);

        // 'head' directory entry at offset 12, table at 44 (or far beyond EOF when truncated).
        bb.putInt(0x68656164); // head
        bb.putInt(0);
        bb.putInt(truncateTables ? 4096 : 44);
        bb.putInt(20);

        // 'hhea' directory entry at offset 28, table at 64 (or far beyond EOF when truncated).
        bb.putInt(0x68686561); // hhea
        bb.putInt(0);
        bb.putInt(truncateTables ? 8192 : 64);
        bb.putInt(10);

        if (!truncateTables) {
            bb.position(44 + 18);
            bb.putShort((short) unitsPerEm);
            bb.position(64 + 4);
            bb.putShort((short) ascent);
            bb.putShort((short) descent);
            bb.putShort((short) lineGap);
        }

        try (FileOutputStream fos = new FileOutputStream(font)) {
            fos.write(bb.array());
        }
        return font;
    }
}
