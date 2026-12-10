package io.github.abdurazaaqmohammed.util.security;

import java.security.GeneralSecurityException;

/**
 * Seals and opens vault bytes with an app-held key.
 *
 * <p>The production implementation is {@link AesGcmSecretCodec} over a key
 * from the Android Keystore (see {@link KeystoreSecretCodec}); tests use the
 * same codec with a plain JVM key. Splitting the codec from the vault keeps
 * the storage logic unit-testable without an Android runtime.
 */
public interface SecretCodec {

    /** Returns an ASCII-safe sealed representation of {@code plain}. */
    String seal(byte[] plain) throws GeneralSecurityException;

    /** Reverses {@link #seal}; throws when the input was modified. */
    byte[] open(String sealed) throws GeneralSecurityException;
}
