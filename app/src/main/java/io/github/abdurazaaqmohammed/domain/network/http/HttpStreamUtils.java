package io.github.abdurazaaqmohammed.domain.network.http;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Stream copy helpers extracted verbatim from
 * feature/httpserv/FileHttpServer.java:879-915 (buffer size from :58).
 */
public final class HttpStreamUtils {
    private static final int COPY_BUFFER_BYTES = 64 * 1024;

    private HttpStreamUtils() {}

    /** Parsed from feature/httpserv/FileHttpServer.java:879-889. */
    public static void skipFully(InputStream input, long bytes) throws IOException {
        long remaining = bytes;
        while (remaining > 0) {
            long skipped = input.skip(remaining);
            if (skipped <= 0) {
                if (input.read() == -1) throw new IOException("Unexpected end of file");
                skipped = 1;
            }
            remaining -= skipped;
        }
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:891-902. */
    public static void copyLimited(InputStream input, OutputStream output, long bytes)
            throws IOException {
        byte[] buffer = new byte[COPY_BUFFER_BYTES];
        long remaining = bytes;
        while (remaining > 0) {
            int requested = (int) Math.min(buffer.length, remaining);
            int read = input.read(buffer, 0, requested);
            if (read == -1) throw new IOException("Unexpected end of file");
            output.write(buffer, 0, read);
            remaining -= read;
        }
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:904-915. */
    public static void copyRequired(InputStream input, OutputStream output, long bytes)
            throws IOException {
        byte[] buffer = new byte[COPY_BUFFER_BYTES];
        long remaining = bytes;
        while (remaining > 0) {
            int requested = (int) Math.min(buffer.length, remaining);
            int read = input.read(buffer, 0, requested);
            if (read == -1) throw new EOFException("Body ended before Content-Length");
            output.write(buffer, 0, read);
            remaining -= read;
        }
    }
}