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
import static org.junit.Assert.assertTrue;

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

        String formatted = FontMetricsHelper.formatPaintAndSfntMetrics(info, 20f, -22f, -18f, 5f, 7f, 1f);
        assertTrue(formatted.contains("1000 UPM"));
        assertTrue(formatted.contains("ascent: -18.0"));
    }

    @Test
    public void returnsNullForNonFontFile() throws Exception {
        File txt = tempFolder.newFile("bad.ttf");
        try (FileOutputStream fos = new FileOutputStream(txt)) {
            fos.write("not a font".getBytes());
        }
        assertNull(FontMetricsHelper.readSfntInfo(txt));
    }
}
