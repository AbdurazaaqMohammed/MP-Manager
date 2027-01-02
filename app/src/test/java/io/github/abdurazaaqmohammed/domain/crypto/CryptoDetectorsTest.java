package io.github.abdurazaaqmohammed.domain.crypto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import io.github.abdu.domain.crypto.CryptoDetectors;

public class CryptoDetectorsTest {

    @Test
    public void detectTypeMatchesMagicHeaders() {
        assertTrue(CryptoDetectors.detectType(new byte[]{(byte) 0x89, 'P', 'N', 'G'}, "x").contains("PNG"));
        assertTrue(CryptoDetectors.detectType(new byte[]{0x1f, (byte) 0x8b}, "x").contains("GZIP"));
        assertEquals("APK (ZIP)",
                CryptoDetectors.detectType("PK\u0003\u0004".getBytes(StandardCharsets.ISO_8859_1), "x.apk"));
    }

    @Test
    public void entropySeparatesRandomFromText() {
        byte[] text = new byte[4096];
        for (int i = 0; i < text.length; i++) text[i] = (byte) ('a' + i % 26);
        byte[] random = new byte[4096];
        for (int i = 0; i < random.length; i++) random[i] = (byte) (i * 31 + 7);
        assertTrue(CryptoDetectors.entropy(random) > CryptoDetectors.entropy(text));
    }
}