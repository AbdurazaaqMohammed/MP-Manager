package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FontMetricsHelperTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private static byte[] buildMinimalSfnt(int version, int upm, short asc, short desc, short gap) {
        int headerSize = 12;
        int dirSize = 2 * 16;
        int headOff = headerSize + dirSize;
        int headLen = 54;
        int hheaOff = headOff + headLen;
        int hheaLen = 36;
        ByteBuffer buf = ByteBuffer.allocate(hheaOff + hheaLen).order(ByteOrder.BIG_ENDIAN);

        buf.putInt(version);
        buf.putShort((short) 2);
        buf.putShort((short) 32);
        buf.putShort((short) 1);
        buf.putShort((short) 0);

        // 'head' directory record
        buf.putInt(0x68656164);
        buf.putInt(0);
        buf.putInt(headOff);
        buf.putInt(headLen);

        // 'hhea' directory record
        buf.putInt(0x68686561);
        buf.putInt(0);
        buf.putInt(hheaOff);
        buf.putInt(hheaLen);

        buf.putShort(headOff + 18, (short) upm);
        buf.putShort(hheaOff + 4, asc);
        buf.putShort(hheaOff + 6, desc);
        buf.putShort(hheaOff + 8, gap);
        return buf.array();
    }

    @Test
    public void parsesTtfAndOtfMetricsAndFormats() throws Exception {
        File ttf = tempFolder.newFile("sample.ttf");
        Files.write(ttf.toPath(), buildMinimalSfnt(0x00010000, 1000, (short) 900, (short) -200, (short) 50));

        FontMetricsHelper.SfntInfo info = FontMetricsHelper.readSfntInfo(ttf);
        assertNotNull(info);
        assertEquals("TrueType (TTF)", info.format);
        assertEquals(2, info.tableCount);
        assertEquals(1000, info.unitsPerEm);
        assertEquals(900, info.hheaAscent);
        assertEquals(-200, info.hheaDescent);
        assertEquals(50, info.hheaLineGap);

        String formatted = FontMetricsHelper.formatPaintAndSfntMetrics(info, 20f, -24f, -18f, 6f, 8f, 0f);
        assertTrue(formatted.contains("Preview 20sp"));
        assertTrue(formatted.contains("1000 UPM"));
        assertTrue(formatted.contains("hhea(900 / -200 / gap 50)"));

        File otf = tempFolder.newFile("sample.otf");
        Files.write(otf.toPath(), buildMinimalSfnt(0x4F54544F, 2048, (short) 1800, (short) -400, (short) 0));
        FontMetricsHelper.SfntInfo otfInfo = FontMetricsHelper.readSfntInfo(otf);
        assertNotNull(otfInfo);
        assertEquals("OpenType CFF (OTF)", otfInfo.format);
        assertEquals(2048, otfInfo.unitsPerEm);
    }

    @Test
    public void returnsNullForInvalidFont() throws Exception {
        File junk = tempFolder.newFile("bad.ttf");
        Files.write(junk.toPath(), new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13});
        assertNull(FontMetricsHelper.readSfntInfo(junk));
        assertNull(FontMetricsHelper.readSfntInfo(null));
    }
}
