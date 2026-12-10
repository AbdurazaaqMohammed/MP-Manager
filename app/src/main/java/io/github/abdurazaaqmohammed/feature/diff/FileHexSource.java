package io.github.abdurazaaqmohammed.feature.diff;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.StandardOpenOption;

/** {@link HexSource} over a {@link FileChannel}. Positional reads only. */
public final class FileHexSource implements HexSource {

    private final FileChannel channel;
    private final long size;

    public FileHexSource(FileChannel channel, long size) {
        this.channel = channel;
        this.size = size;
    }

    public static FileHexSource open(File file) throws IOException {
        FileChannel channel = FileChannel.open(file.toPath(), StandardOpenOption.READ);
        return new FileHexSource(channel, channel.size());
    }

    public FileChannel channel() {
        return channel;
    }

    @Override
    public long size() {
        return size;
    }

    @Override
    public int read(long position, byte[] buffer, int length) throws IOException {
        if (position < 0 || position >= size || length <= 0) return -1;
        int want = (int) Math.min(length, size - position);
        ByteBuffer target = ByteBuffer.wrap(buffer, 0, want);
        int total = 0;
        while (target.hasRemaining()) {
            int n = channel.read(target, position + total);
            if (n <= 0) break;
            total += n;
        }
        return total == 0 ? -1 : total;
    }

    @Override
    public void close() throws IOException {
        channel.close();
    }
}
