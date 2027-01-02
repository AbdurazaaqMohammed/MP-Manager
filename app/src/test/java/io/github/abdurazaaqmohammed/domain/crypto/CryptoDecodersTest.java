package io.github.abdurazaaqmohammed.domain.crypto;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import io.github.abdu.domain.crypto.CryptoDecoders;

public class CryptoDecodersTest {

    @Test
    public void passwordKeyRemainsUtf8NotBase64() {
        byte[] key = CryptoDecoders.parseKey("password");
        assertEquals(8, key.length);
        assertEquals("password", new String(key, StandardCharsets.UTF_8));
    }
}