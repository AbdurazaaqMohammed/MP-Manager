package io.github.abdurazaaqmohammed.privilege.adb;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.util.ArrayDeque;

/** A bounded in-memory pipe that does not care which threads use it. */
final class ByteQueueStream extends InputStream {
    private final ArrayDeque<byte[]> chunks = new ArrayDeque<>();
    private final int capacity;
    private final boolean dropWhenFull;
    private int size;
    private int head;
    private boolean ended;
    private boolean closed;

    ByteQueueStream(int capacity, boolean dropWhenFull) {
        this.capacity = capacity;
        this.dropWhenFull = dropWhenFull;
    }

    synchronized void put(byte[] data) throws InterruptedIOException {
        while (!closed && size >= capacity) {
            if (dropWhenFull) return;
            await();
        }
        if (closed || data.length == 0) return;
        chunks.add(data);
        size += data.length;
        notifyAll();
    }

    synchronized void end() {
        ended = true;
        notifyAll();
    }

    @Override
    public synchronized int read(byte[] out, int offset, int length) throws IOException {
        if (length == 0) return 0;
        while (chunks.isEmpty()) {
            if (closed) throw new IOException("Stream closed");
            if (ended) return -1;
            await();
        }
        byte[] chunk = chunks.peek();
        int count = Math.min(length, chunk.length - head);
        System.arraycopy(chunk, head, out, offset, count);
        head += count;
        size -= count;
        if (head == chunk.length) {
            chunks.poll();
            head = 0;
        }
        notifyAll();
        return count;
    }

    @Override
    public int read() throws IOException {
        byte[] one = new byte[1];
        return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
    }

    @Override
    public synchronized int available() {
        return size;
    }

    @Override
    public synchronized void close() {
        closed = true;
        chunks.clear();
        size = 0;
        notifyAll();
    }

    private void await() throws InterruptedIOException {
        try {
            wait();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        }
    }
}
