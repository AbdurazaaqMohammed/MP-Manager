package io.github.abdurazaaqmohammed.domain.crypto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import io.github.abdu.domain.crypto.CryptoBytes;

public class CryptoBytesTest {

    @Test
    public void baseNameReturnsLastSegment() {
        assertEquals("file.txt", CryptoBytes.baseName("/a/b/file.txt"));
        assertEquals("", CryptoBytes.baseName(null));
    }

    @Test
    public void formatSizeShowsKilobytes() {
        assertEquals("2.0 KB", CryptoBytes.formatSize(2048));
    }

    @Test
    public void readLimitedCapsReturnedBytes() throws IOException {
        byte[] data = new byte[100];
        byte[] out = CryptoBytes.readLimited(new ByteArrayInputStream(data), 10);
        assertEquals(10, out.length);
    }

    @Test
    public void readFileRejectsOversizeFile() throws IOException {
        File big = File.createTempFile("crypto1d", ".bin");
        try {
            RandomAccessFile raf = new RandomAccessFile(big, "rw");
            raf.setLength((long) CryptoBytes.MAX_DECRYPT_BYTES + 1);
            raf.close();
            try {
                CryptoBytes.readFile(big);
                fail("Expected IOException for oversize file");
            } catch (IOException expected) {
                assertTrue(expected.getMessage().contains("larger"));
            }
        } finally {
            big.delete();
        }
    }
}
