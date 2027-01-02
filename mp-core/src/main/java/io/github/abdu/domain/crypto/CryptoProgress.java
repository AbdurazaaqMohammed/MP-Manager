package io.github.abdu.domain.crypto;

/** Progress callback for scan, decrypt and archive extraction operations. */
public interface CryptoProgress {
    void onProgress(String message, int done, int total);
}
