package io.github.abdurazaaqmohammed.domain.editor.text;

import java.io.Closeable;
import java.io.IOException;

/**
 * Random-access, read-only view of a byte source with bounded memory use.
 *
 * <p>This is the common IO layer for large text and hex documents: callers ask
 * for the bytes they need instead of loading the whole file. Implementations
 * must not retain the whole source in memory. {@link ChannelPagedSource} adds
 * a small page cache over any {@link java.nio.channels.SeekableByteChannel},
 * which also covers SAF descriptors and the existing multi-part archive
 * channel.
 *
 * <p>{@link #read(long, byte[], int, int)} may return fewer bytes than
 * requested; callers that need a full range must loop. It returns {@code -1}
 * when {@code offset} is at or past {@link #size()}, and {@code 0} for a zero
 * length request.
 */
public interface PagedSource extends Closeable {

    /** Total size in bytes captured when the source was opened. */
    long size();

    /**
     * Reads up to {@code length} bytes starting at {@code offset} into
     * {@code target}.
     *
     * @return bytes copied, {@code -1} at end of source, or {@code 0} when
     *         {@code length} is zero
     */
    int read(long offset, byte[] target, int targetOffset, int length) throws IOException;
}
