package io.github.abdurazaaqmohammed.feature.epub;

import java.io.File;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

final class EpubIo {
    private EpubIo() {}

    static String readUtf8(File file, long maxBytes) throws IOException {
        if (file.length() > maxBytes) throw new IOException("EPUB chapter exceeds the safety limit");
        StringBuilder text = new StringBuilder();
        // A single Reader retains incomplete UTF-8 sequences between byte-buffer reads.
        try (Reader reader = new InputStreamReader(
                limited(new FileInputStream(file), maxBytes), StandardCharsets.UTF_8)) {
            char[] buffer = new char[8192];
            int n;
            while ((n = reader.read(buffer)) != -1) text.append(buffer, 0, n);
        }
        return text.toString();
    }

    static InputStream limited(InputStream in, long maxBytes) {
        return new FilterInputStream(in) {
            private long remaining = maxBytes;

            @Override public int read() throws IOException {
                int value = in.read();
                if (value != -1) consume(1);
                return value;
            }

            @Override public int read(byte[] buffer, int offset, int length) throws IOException {
                if (length == 0) return 0;
                // Probe one extra byte to distinguish exact-limit EOF from an oversized stream.
                int n = in.read(buffer, offset, (int) Math.min(length, remaining + 1));
                if (n > 0) consume(n);
                return n;
            }

            @Override public long skip(long count) throws IOException {
                long n = in.skip(Math.min(count, remaining + 1));
                consume(n);
                return n;
            }

            private void consume(long count) throws IOException {
                if (count > remaining) throw new IOException("EPUB data exceeds the safety limit");
                remaining -= count;
            }
        };
    }
}
