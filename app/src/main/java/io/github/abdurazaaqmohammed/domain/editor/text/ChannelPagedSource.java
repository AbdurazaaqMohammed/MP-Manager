package io.github.abdurazaaqmohammed.domain.editor.text;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.SeekableByteChannel;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * {@link PagedSource} over a seekable channel, with a small LRU page cache.
 *
 * <p>The channel is read in fixed pages ({@value #DEFAULT_PAGE_SIZE} bytes by
 * default) and only the most recently used pages stay in memory
 * ({@value #DEFAULT_CACHE_PAGES} by default). A 64 MiB file therefore costs
 * 512 KiB of cache, not 64 MiB. The source works with plain files, SAF
 * descriptors exposed as channels, and {@link MultiFileSeekableByteChannel}
 * for split archives.
 *
 * <p>The channel size is captured once. Later file growth is not visible, and
 * shrinking the file below the captured size makes reads fail rather than
 * returning stale bytes.
 */
public final class ChannelPagedSource implements PagedSource {

    public static final int DEFAULT_PAGE_SIZE = 64 * 1024;
    public static final int DEFAULT_CACHE_PAGES = 8;

    private final SeekableByteChannel channel;
    private final long size;
    private final int pageSize;
    private final int cachePageLimit;
    private final LinkedHashMap<Long, Page> pages;

    private boolean closed;

    public ChannelPagedSource(SeekableByteChannel channel) throws IOException {
        this(channel, DEFAULT_PAGE_SIZE, DEFAULT_CACHE_PAGES);
    }

    public ChannelPagedSource(SeekableByteChannel channel, int pageSize, int cachePages)
            throws IOException {
        if (pageSize <= 0) throw new IllegalArgumentException("pageSize must be positive");
        if (cachePages <= 0) throw new IllegalArgumentException("cachePages must be positive");
        this.channel = Objects.requireNonNull(channel, "channel");
        this.pageSize = pageSize;
        this.size = channel.size();
        this.cachePageLimit = cachePages;
        this.pages = new LinkedHashMap<Long, Page>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, Page> eldest) {
                return size() > ChannelPagedSource.this.cachePageLimit;
            }
        };
    }

    @Override
    public long size() {
        return size;
    }

    @Override
    public synchronized int read(long offset, byte[] target, int targetOffset, int length)
            throws IOException {
        Objects.requireNonNull(target, "target");
        ensureOpen();
        if (offset < 0 || offset > size) {
            throw new IllegalArgumentException("Offset " + offset + " outside 0.." + size);
        }
        if (targetOffset < 0 || targetOffset > target.length) {
            throw new IndexOutOfBoundsException("targetOffset " + targetOffset
                    + " outside 0.." + target.length);
        }
        if (length < 0 || length > target.length - targetOffset) {
            throw new IndexOutOfBoundsException("length " + length
                    + " does not fit target from " + targetOffset);
        }
        if (length == 0) return 0;
        if (offset == size) return -1;

        int remaining = (int) Math.min((long) length, size - offset);
        int copied = 0;
        while (copied < remaining) {
            long position = offset + copied;
            long pageIndex = position / pageSize;
            int pageOffset = (int) (position % pageSize);
            Page page = page(pageIndex);
            int chunk = Math.min(remaining - copied, page.length() - pageOffset);
            if (chunk <= 0) {
                throw new IOException("Source ended at " + position + " before " + size);
            }
            System.arraycopy(page.bytes, pageOffset, target, targetOffset + copied, chunk);
            copied += chunk;
        }
        return copied;
    }

    private Page page(long index) throws IOException {
        Page cached = pages.get(index);
        if (cached != null) return cached;

        long start = index * pageSize;
        int expected = (int) Math.min((long) pageSize, size - start);
        if (expected <= 0) throw new IOException("Page " + index + " outside source");

        byte[] bytes = new byte[expected];
        channel.position(start);
        int read = 0;
        while (read < expected) {
            int n = channel.read(ByteBuffer.wrap(bytes, read, expected - read));
            if (n <= 0) break;
            read += n;
        }
        if (read == 0) throw new IOException("Source ended at " + start + " before " + size);
        if (read < expected) bytes = Arrays.copyOf(bytes, read);

        Page page = new Page(bytes);
        pages.put(index, page);
        return page;
    }

    /** Visible for tests: number of pages currently held in memory. */
    int cachedPageCount() {
        return pages.size();
    }

    @Override
    public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        pages.clear();
        channel.close();
    }

    private void ensureOpen() throws ClosedChannelException {
        if (closed) throw new ClosedChannelException();
    }

    private static final class Page {
        final byte[] bytes;

        Page(byte[] bytes) {
            this.bytes = bytes;
        }

        int length() {
            return bytes.length;
        }
    }
}
