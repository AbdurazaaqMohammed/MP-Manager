package io.github.abdu.domain.crypto;

/** Outcome of one decrypt or decode attempt. */
public interface CryptoResult {
    boolean success();

    boolean uncertain();

    boolean needsKey();

    String method();

    String message();

    String outputType();

    byte[] data();

    String text();
}
