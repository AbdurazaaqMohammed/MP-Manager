package io.github.abdurazaaqmohammed.util.archive;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import io.github.abdu.util.archive.ArchiveUtil;

public class BackupHeaderLineTest {

    @Test
    public void normalLinesStillRead() throws Exception {
        ByteArrayInputStream in = new ByteArrayInputStream(
                "ANDROID BACKUP\r\n5\n".getBytes(StandardCharsets.US_ASCII));
        assertEquals("ANDROID BACKUP", ArchiveUtil.readAsciiLine(in));
        assertEquals("5", ArchiveUtil.readAsciiLine(in));
        assertNull(ArchiveUtil.readAsciiLine(in));
    }

    @Test
    public void unterminatedLineCapsesInsteadOfGrowingForever() throws Exception {
        byte[] payload = new byte[64 * 1024];
        java.util.Arrays.fill(payload, (byte) 'x');
        ByteArrayInputStream in = new ByteArrayInputStream(payload);
        try {
            ArchiveUtil.readAsciiLine(in);
            fail("expected IOException on an unterminated header line");
        } catch (IOException expected) {
        }
    }
}
