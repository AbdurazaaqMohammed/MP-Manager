package io.github.abdurazaaqmohammed.util.security;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.util.security.AesGcmSecretCodec;

public class AesGcmSecretCodecTest {

    @Test
    public void roundTripsUtf8() throws Exception {
        AesGcmSecretCodec codec = codec();
        String text = "archive-password-\u00e9\u20ac\ud83d\ude00";
        String sealed = codec.seal(text.getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(text.getBytes(StandardCharsets.UTF_8),
                codec.open(sealed));
    }

    @Test
    public void roundTripsEmptyPayload() throws Exception {
        AesGcmSecretCodec codec = codec();
        assertArrayEquals(new byte[0], codec.open(codec.seal(new byte[0])));
    }

    @Test
    public void samePlaintextSealsDifferently() throws Exception {
        AesGcmSecretCodec codec = codec();
        String first = codec.seal("same".getBytes(StandardCharsets.UTF_8));
        String second = codec.seal("same".getBytes(StandardCharsets.UTF_8));
        assertNotEquals(first, second);
        assertTrue(first.startsWith("v1:"));
        // Cipher-generated IV (no caller-supplied IV, for Keystore keys):
        // 12-byte IVs, distinct per seal.
        String firstIv = first.split(":", -1)[1];
        String secondIv = second.split(":", -1)[1];
        assertNotEquals(firstIv, secondIv);
        assertEquals(12, java.util.Base64.getDecoder().decode(firstIv).length);
    }

    @Test
    public void wrongKeyFails() throws Exception {
        AesGcmSecretCodec sealing = codec();
        AesGcmSecretCodec opening = codec();
        String sealed = sealing.seal("secret".getBytes(StandardCharsets.UTF_8));
        try {
            opening.open(sealed);
            fail("wrong key must not open");
        } catch (GeneralSecurityException expected) {
            // expected
        }
    }

    @Test
    public void tamperedPayloadFails() throws Exception {
        AesGcmSecretCodec codec = codec();
        String sealed = codec.seal("secret".getBytes(StandardCharsets.UTF_8));
        char last = sealed.charAt(sealed.length() - 1);
        String tampered = sealed.substring(0, sealed.length() - 1)
                + (last == 'A' ? 'B' : 'A');
        try {
            codec.open(tampered);
            fail("tampered payload must not open");
        } catch (GeneralSecurityException expected) {
            // expected
        }
    }

    @Test
    public void malformedInputRejected() throws Exception {
        AesGcmSecretCodec codec = codec();
        for (String bad : new String[]{"", "secret", "v2:AAAA:BBBB", "v1:!!:BBBB",
                "v1:AAAA", "v1:AAAA:BBBB:CCCC"}) {
            try {
                codec.open(bad);
                fail("must reject " + bad);
            } catch (GeneralSecurityException expected) {
                // expected
            }
        }
    }

    @Test
    public void nullRandomRejected() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        try {
            new AesGcmSecretCodec(generator.generateKey(), null);
            fail("null random must be rejected");
        } catch (NullPointerException expected) {
            // expected
        }
    }

    @Test
    public void nullPlaintextRejected() throws Exception {
        AesGcmSecretCodec codec = codec();
        try {
            codec.seal(null);
            fail("null must be rejected");
        } catch (NullPointerException expected) {
            // expected
        }
    }

    private static AesGcmSecretCodec codec() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        SecretKey key = generator.generateKey();
        assertEquals("AES", key.getAlgorithm());
        assertFalse(key.getEncoded().length == 0);
        return new AesGcmSecretCodec(key);
    }
}
