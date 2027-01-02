package io.github.abdu.domain.crypto;

/** Summary of extracting a zip archive to a target folder. */
public interface CryptoExtractResult {
    boolean success();

    int extractedCount();

    String errorMessage();
}
