package io.github.abdu.domain.editor.text;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.FileChannel;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import io.github.abdu.util.io.MultiFileSeekableByteChannel;
import io.github.abdu.domain.editor.text.ChannelPagedSource;
import io.github.abdu.domain.editor.text.PagedSource;

public class ChannelPagedSourceTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void readsRangesAcrossPages() throws Exception {
        byte[] pattern = pattern(200_000);
        File file = write(pattern);
        try (FileChannel channel = FileChannel.open(file.toPath(), StandardOpenOption.READ);
             ChannelPagedSource source = new ChannelPagedSource(channel, 4096, 4)) {
            assertEquals(pattern.length, source.size());
            assertRange(pattern, source, 0, 10);
            assertRange(pattern, source, 4090, 20);
            assertRange(pattern, source, pattern.length - 1, 10);
            assertEquals(-1, source.read(pattern.length, new byte[4], 0, 4));
            assertEquals(0, source.read(100, new byte[4], 0, 0));

            byte[] all = new byte[pattern.length];
            int offset = 0;
            while (offset < all.length) {
                int n = source.read(offset, all, offset, Math.min(777, all.length - offset));
                assertTrue("read must make progress", n > 0);
                offset += n;
            }
            assertArrayEquals(pattern, all);
        }
    }

    @Test
    public void pageCacheStaysBoundedAndReusesPages() throws Exception {
        File file = write(pattern(10_000));
        try (FileChannel channel = FileChannel.open(file.toPath(), StandardOpenOption.READ);
             ChannelPagedSource source = new ChannelPagedSource(channel, 1024, 2)) {
            byte[] one = new byte[1];
            for (int page = 0; page < 6; page++) {
                assertEquals(1, source.read(page * 1024L, one, 0, 1));
            }
            assertEquals(2, source.cachedPageCount());

            // Touching an old page must not grow the cache beyond the limit.
            assertEquals(1, source.read(0, one, 0, 1));
            assertEquals(2, source.cachedPageCount());
        }
    }

    @Test
    public void rejectsBadArguments() throws Exception {
        File file = write(pattern(100));
        try (FileChannel channel = FileChannel.open(file.toPath(), StandardOpenOption.READ);
             ChannelPagedSource source = new ChannelPagedSource(channel, 16, 2)) {
            assertBadArgument(() -> source.read(-1, new byte[4], 0, 4));
            assertBadArgument(() -> source.read(101, new byte[4], 0, 4));
            assertBadArgument(() -> source.read(0, new byte[4], -1, 4));
            assertBadArgument(() -> source.read(0, new byte[4], 5, 1));
            assertBadArgument(() -> source.read(0, new byte[4], 0, -1));
            assertBadArgument(() -> source.read(0, new byte[4], 2, 3));
        }
    }

    @Test
    public void closeIsIdempotentAndRejectsReads() throws Exception {
        File file = write(pattern(10));
        FileChannel channel = FileChannel.open(file.toPath(), StandardOpenOption.READ);
        ChannelPagedSource source = new ChannelPagedSource(channel, 4, 2);
        source.close();
        source.close();
        try {
            source.read(0, new byte[1], 0, 1);
            fail("read after close should fail");
        } catch (ClosedChannelException expected) {
            // expected
        }
    }

    @Test
    public void readsAcrossSplitFileChannel() throws Exception {
        byte[] first = pattern(500);
        byte[] second = pattern(700);
        for (int i = 0; i < second.length; i++) second[i] = (byte) (second[i] + 11);
        File a = write(first);
        File b = write(second);
        try (MultiFileSeekableByteChannel channel =
                     new MultiFileSeekableByteChannel(Arrays.asList(a, b));
             ChannelPagedSource source = new ChannelPagedSource(channel, 64, 3)) {
            assertEquals(1200, source.size());
            byte[] all = new byte[1200];
            int offset = 0;
            while (offset < all.length) {
                int n = source.read(offset, all, offset, Math.min(97, all.length - offset));
                assertTrue(n > 0);
                offset += n;
            }
            byte[] expected = new byte[1200];
            System.arraycopy(first, 0, expected, 0, first.length);
            System.arraycopy(second, 0, expected, first.length, second.length);
            assertArrayEquals(expected, all);
        }
    }

    private static void assertRange(byte[] pattern, PagedSource source, long offset, int length)
            throws Exception {
        byte[] actual = new byte[length];
        int n = source.read(offset, actual, 0, length);
        int expected = (int) Math.min((long) length, pattern.length - offset);
        assertEquals(expected, n);
        byte[] want = new byte[expected];
        System.arraycopy(pattern, (int) offset, want, 0, expected);
        assertArrayEquals(want, Arrays.copyOf(actual, expected));
    }

    private static void assertBadArgument(ThrowingRunnable action) {
        try {
            action.run();
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException | IndexOutOfBoundsException expected) {
            // expected
        } catch (Exception other) {
            throw new AssertionError("unexpected exception", other);
        }
    }

    private static byte[] pattern(int length) {
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) bytes[i] = (byte) (i * 31 + 7);
        return bytes;
    }

    private File write(byte[] bytes) throws IOException {
        File file = folder.newFile();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
        return file;
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
