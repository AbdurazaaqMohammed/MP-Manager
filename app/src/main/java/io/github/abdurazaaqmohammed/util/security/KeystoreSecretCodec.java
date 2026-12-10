package io.github.abdurazaaqmohammed.util.security;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/**
 * Creates the vault codec with a non-exportable AES-256 key held by the
 * Android Keystore.
 *
 * <p>The key never leaves the Keystore; the vault file only contains GCM
 * output. The key is generated on first use with
 * {@link KeyProperties#PURPOSE_ENCRYPT} / {@link KeyProperties#PURPOSE_DECRYPT},
 * GCM block mode and no padding, which is the configuration Android supports
 * for Keystore-backed AES-GCM.
 *
 * <p>Randomised encryption stays required: {@link AesGcmSecretCodec#seal}
 * initialises encryption without a caller-supplied IV and stores the
 * cipher-generated IV, so this requirement is compatible with the codec
 * (a caller-provided IV would be rejected by the Keystore).
 */
public final class KeystoreSecretCodec {

    private KeystoreSecretCodec() {
    }

    /** Returns a codec backed by the Keystore key {@code alias}, creating it when absent. */
    public static SecretCodec create(String alias) throws GeneralSecurityException, IOException {
        if (alias == null || alias.isEmpty()) throw new IllegalArgumentException("alias required");
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey key;
        if (store.containsAlias(alias)) {
            key = (SecretKey) store.getKey(alias, null);
        } else {
            KeyGenerator generator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(alias,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build());
            key = generator.generateKey();
        }
        return new AesGcmSecretCodec(key);
    }
}
