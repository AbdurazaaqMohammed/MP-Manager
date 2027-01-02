package io.github.abdurazaaqmohammed.domain.crypto;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import io.github.abdu.domain.crypto.CryptoCiphers;

public class CryptoCiphersTest {

    @Test
    public void roundTrip() {
        byte[] plain = "round trip payload".getBytes(StandardCharsets.UTF_8);
        byte[] key = new byte[]{0x5A, 0x37};
        assertTrue(Arrays.equals(CryptoCiphers.xor(CryptoCiphers.xor(plain, key), key), plain));
    }
}