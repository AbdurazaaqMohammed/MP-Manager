package io.github.abdurazaaqmohammed.domain.network.common;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;

/**
 * Cancellation-aware stream copy. Moved verbatim from
 * feature/files/network/WebDavClient.java:311-318 (NET3 row 5).
 */
public final class RemoteStreams {
    public static void copy(InputStream source, OutputStream destination) throws IOException {
        byte[] buffer = new byte[65536];
        int n;
        while ((n = source.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Transfer cancelled");
            destination.write(buffer, 0, n);
        }
    }
}