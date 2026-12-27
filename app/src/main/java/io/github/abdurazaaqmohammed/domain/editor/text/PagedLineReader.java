package io.github.abdurazaaqmohammed.domain.editor.text;

import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

/**
 * Sequential UTF-8 line reader over a {@link PagedSource}.
 *
 * <p>Only one input buffer plus the current line are held in memory, so very
 * large files can be walked without loading them. Line text excludes the
 * terminator and a trailing {@code \r}; {@link Line#byteLength} still counts
 * the terminator, which lets callers seek back to the same line. A final line
 * without a newline is returned; a trailing newline does not create an extra
 * empty line.
 *
 * <p>Lines longer than {@code maxLineBytes} are reported as an error instead
 * of silently truncating or growing without limit. The default cap is
 * {@value #DEFAULT_MAX_LINE_BYTES} bytes.
 */
public final class PagedLineReader implements Closeable {

    public static final int DEFAULT_BUFFER_SIZE = 32 * 1024;
    public static final int DEFAULT_MAX_LINE_BYTES = 4 * 1024 * 1024;

    private final PagedSource source;
    private final int bufferSize;
    private final int maxLineBytes;
    private final byte[] buffer;

    private byte[] line;
    private int lineLength;
    private long position;
    private int bufferOffset;
    private int bufferLength;
    private boolean eof;
    private long lineNumber;
    private boolean closed;

    public PagedLineReader(PagedSource source) {
        this(source, DEFAULT_BUFFER_SIZE, DEFAULT_MAX_LINE_BYTES);
    }

    public PagedLineReader(PagedSource source, int bufferSize, int maxLineBytes) {
        this.source = Objects.requireNonNull(source, "source");
        if (bufferSize <= 0) throw new IllegalArgumentException("bufferSize must be positive");
        if (maxLineBytes <= 0) throw new IllegalArgumentException("maxLineBytes must be positive");
        this.bufferSize = bufferSize;
        this.maxLineBytes = maxLineBytes;
        this.buffer = new byte[bufferSize];
        this.line = new byte[Math.min(256, maxLineBytes)];
    }

    /** One source line and its location in the byte stream. */
    public static final class Line {
        /** 1-based line number in the current read/seek sequence. */
        public final long number;
        public final long byteOffset;
        /** Bytes consumed by this line, including {@code \n} and any {@code \r}. */
        public final long byteLength;
        public final String text;

        private Line(long number, long byteOffset, long byteLength, String text) {
            this.number = number;
            this.byteOffset = byteOffset;
            this.byteLength = byteLength;
            this.text = text;
        }
    }

    /** Returns the next line, or {@code null} at end of source. */
    public Line next() throws IOException {
        ensureOpen();
        long start = position;
        while (true) {
            if (bufferOffset >= bufferLength) {
                if (eof) return finishOrNull(start);
                fill();
                continue;
            }
            int scan = bufferOffset;
            while (scan < bufferLength && buffer[scan] != '\n') scan++;
            int chunk = scan - bufferOffset;
            if (chunk > 0) {
                append(chunk);
                position += chunk;
                bufferOffset = scan;
            }
            if (scan < bufferLength) {
                bufferOffset++;
                position++;
                return finishLine(start);
            }
            // Buffer ended without a newline; refill and continue the line.
        }
    }

    /** Skips up to {@code count} lines; returns how many were skipped. */
    public long skipLines(long count) throws IOException {
        if (count < 0) throw new IllegalArgumentException("count must not be negative");
        long skipped = 0;
        while (skipped < count && next() != null) skipped++;
        return skipped;
    }

    /** Resets the reader to a byte offset; the next line is numbered 1. */
    public void seek(long byteOffset) throws IOException {
        seek(byteOffset, 0);
    }

    /**
     * Resets the reader to a byte offset and a previously returned line number.
     * The next line is numbered {@code lineNumber + 1}.
     */
    public void seek(long byteOffset, long lineNumber) throws IOException {
        ensureOpen();
        if (byteOffset < 0 || byteOffset > source.size()) {
            throw new IllegalArgumentException("Offset " + byteOffset
                    + " outside 0.." + source.size());
        }
        if (lineNumber < 0) throw new IllegalArgumentException("lineNumber must not be negative");
        position = byteOffset;
        bufferOffset = 0;
        bufferLength = 0;
        eof = false;
        lineLength = 0;
        this.lineNumber = lineNumber;
    }

    /** Next byte that {@link #next()} will read. */
    public long position() {
        return position;
    }

    /** Last returned line number; 0 before the first line. */
    public long lineNumber() {
        return lineNumber;
    }

    private void fill() throws IOException {
        int total = 0;
        while (total < bufferSize) {
            int n = source.read(position + total, buffer, total, bufferSize - total);
            if (n <= 0) {
                eof = true;
                break;
            }
            total += n;
        }
        bufferOffset = 0;
        bufferLength = total;
    }

    private void append(int count) throws IOException {
        if (count > maxLineBytes - lineLength) {
            throw new IOException("Line " + (lineNumber + 1) + " at byte " + position
                    + " exceeds " + maxLineBytes + " bytes");
        }
        ensureCapacity(lineLength + count);
        System.arraycopy(buffer, bufferOffset, line, lineLength, count);
        lineLength += count;
    }

    private void ensureCapacity(int needed) {
        if (needed <= line.length) return;
        int grown = line.length;
        while (grown < needed) {
            grown = (int) Math.min((long) maxLineBytes, (long) grown * 2);
        }
        line = Arrays.copyOf(line, grown);
    }

    private Line finishOrNull(long start) {
        return lineLength == 0 ? null : finishLine(start);
    }

    private Line finishLine(long start) {
        int textLength = lineLength;
        if (textLength > 0 && line[textLength - 1] == '\r') textLength--;
        String text = new String(line, 0, textLength, StandardCharsets.UTF_8);
        Line result = new Line(lineNumber + 1, start, position - start, text);
        lineNumber++;
        lineLength = 0;
        return result;
    }

    @Override
    public void close() throws IOException {
        if (closed) return;
        closed = true;
        source.close();
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("Reader is closed");
    }
}
