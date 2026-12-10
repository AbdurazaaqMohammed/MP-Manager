package io.github.abdurazaaqmohammed.util.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * AES-256-GCM codec. Output is {@code v1:base64(iv):base64(ciphertext+tag)},
 * with a fresh 12-byte IV per seal call and one fixed global associated-data
 * string for the whole sealed blob. The AAD is deliberately not per-field:
 * the vault is sealed as a single blob, so the AAD binds that blob to this
 * vault format/context rather than to any individual entry or field.
 *
 * <p>Pure JVM: the key comes from the caller, which lets the unit tests use a
 * generated key while production passes an Android Keystore key. GCM tags are
 * 128 bits; any modification fails {@link #open}.
 *
 * <p>Encryption initialises the cipher without a caller-supplied IV
 * ({@code cipher.init(ENCRYPT_MODE, key)}) and stores {@code cipher.getIV()}.
 * This mirrors {@code NetworkProfileStore} and is required on Android:
 * a Keystore key created with randomised encryption required rejects
 * caller-provided IVs, so supplying an IV here fails on every real device.
 * Decryption keeps using the stored IV via {@link GCMParameterSpec}.
 */
public final class AesGcmSecretCodec implements SecretCodec {

    private static final String PREFIX = "v1:";
    private static final byte[] AAD = "mp-credential-vault-v1".getBytes(StandardCharsets.UTF_8);
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey key;
    private final SecureRandom random;

    public AesGcmSecretCodec(SecretKey key) {
        this(key, new SecureRandom());
    }

    public AesGcmSecretCodec(SecretKey key, SecureRandom random) {
        if (key == null) throw new NullPointerException("key");
        this.key = key;
        this.random = Objects.requireNonNull(random, "random");
    }

    @Override
    public String seal(byte[] plain) throws GeneralSecurityException {
        if (plain == null) throw new NullPointerException("plain");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        // No caller-supplied IV: AndroidKeystore keys with randomised
        // encryption required reject one. The cipher generates a fresh IV,
        // which we persist alongside the ciphertext (see class javadoc).
        cipher.init(Cipher.ENCRYPT_MODE, key);
        cipher.updateAAD(AAD);
        byte[] sealed = cipher.doFinal(plain);
        byte[] iv = cipher.getIV();
        if (iv == null || iv.length != IV_BYTES) {
            throw new GeneralSecurityException("Cipher did not generate a valid IV");
        }
        Base64.Encoder encoder = Base64.getEncoder();
        return PREFIX + encoder.encodeToString(iv) + ":" + encoder.encodeToString(sealed);
    }

    @Override
    public byte[] open(String sealed) throws GeneralSecurityException {
        if (sealed == null || !sealed.startsWith(PREFIX)) {
            throw new GeneralSecurityException("Unsupported vault encoding");
        }
        String[] parts = sealed.substring(PREFIX.length()).split(":", -1);
        if (parts.length != 2) throw new GeneralSecurityException("Malformed vault payload");
        Base64.Decoder decoder = Base64.getDecoder();
        byte[] iv;
        byte[] body;
        try {
            iv = decoder.decode(parts[0]);
            body = decoder.decode(parts[1]);
        } catch (IllegalArgumentException e) {
            throw new GeneralSecurityException("Malformed vault payload", e);
        }
        if (iv.length != IV_BYTES || body.length < TAG_BITS / 8) {
            throw new GeneralSecurityException("Malformed vault payload");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(AAD);
        return cipher.doFinal(body);
    }
}
