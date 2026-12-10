package io.github.abdurazaaqmohammed.feature.diff;

import java.io.Closeable;
import java.io.IOException;

/**
 * Random-access byte source used by {@link HexDiffEngine} and the hex diff
 * viewer. Implementations must return the requested bytes without moving any
 * shared position, so several readers can work on one file.
 */
public interface HexSource extends Closeable {

    /** Total length in bytes. */
    long size();

    /**
     * Reads up to {@code length} bytes starting at {@code position}.
     *
     * @return number of bytes read, or {@code -1} when the position is at or
     *         past the end of the source
     */
    int read(long position, byte[] buffer, int length) throws IOException;
}
