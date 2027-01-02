package io.github.abdurazaaqmohammed.util.diff;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;

import io.github.abdu.domain.editor.text.ChannelPagedSource;
import io.github.abdu.domain.editor.text.PagedSource;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.util.diff.ByteRangeDiffer;
import io.github.abdu.util.diff.DiffDelta;
import io.github.abdu.util.diff.DiffKind;

public class ByteRangeDifferTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void identicalFilesHaveNoDeltas() throws Exception {
        byte[] bytes = pattern(200_000);
        assertEquals(java.util.Collections.emptyList(),
                compare(bytes, bytes.clone(), 4096));
    }

    @Test
    public void singleChangedByteIsReported() throws Exception {
        byte[] left = pattern(1000);
        byte[] right = left.clone();
        right[500] = (byte) (right[500] + 1);
        List<DiffDelta> deltas = compare(left, right, 64);
        assertEquals(1, deltas.size());
        assertEquals(new DiffDelta(DiffKind.CHANGE, 500, 501, 500, 501), deltas.get(0));
    }

    @Test
    public void separateRunsStaySeparate() throws Exception {
        byte[] left = pattern(1000);
        byte[] right = left.clone();
        for (int i = 10; i < 13; i++) right[i]++;
        for (int i = 20; i < 21; i++) right[i]++;
        List<DiffDelta> deltas = compare(left, right, 8);
        assertEquals(Arrays.asList(
                new DiffDelta(DiffKind.CHANGE, 10, 13, 10, 13),
                new DiffDelta(DiffKind.CHANGE, 20, 21, 20, 21)), deltas);
    }

    @Test
    public void runCrossingWindowBoundaryStaysOneDelta() throws Exception {
        byte[] left = pattern(200);
        byte[] right = left.clone();
        for (int i = 30; i < 70; i++) right[i]++;
        List<DiffDelta> deltas = compare(left, right, 32);
        assertEquals(1, deltas.size());
        assertEquals(new DiffDelta(DiffKind.CHANGE, 30, 70, 30, 70), deltas.get(0));
    }

    @Test
    public void trailingLeftBytesAreDelete() throws Exception {
        byte[] left = pattern(300);
        byte[] right = Arrays.copyOf(left, 250);
        List<DiffDelta> deltas = compare(left, right, 64);
        assertEquals(1, deltas.size());
        assertEquals(new DiffDelta(DiffKind.DELETE, 250, 300, 250, 250), deltas.get(0));
    }

    @Test
    public void trailingRightBytesAreInsert() throws Exception {
        byte[] left = pattern(250);
        byte[] right = pattern(300);
        List<DiffDelta> deltas = compare(left, right, 64);
        assertEquals(1, deltas.size());
        assertEquals(new DiffDelta(DiffKind.INSERT, 250, 250, 250, 300), deltas.get(0));
    }

    @Test
    public void emptyAgainstContentIsOneInsert() throws Exception {
        List<DiffDelta> deltas = compare(new byte[0], pattern(5), 4);
        assertEquals(1, deltas.size());
        assertEquals(new DiffDelta(DiffKind.INSERT, 0, 0, 0, 5), deltas.get(0));
    }

    @Test
    public void changedTailKeepsChangeKind() throws Exception {
        byte[] left = pattern(200);
        byte[] right = Arrays.copyOf(left, 260);
        System.arraycopy(pattern(60), 0, right, 200, 60);
        List<DiffDelta> deltas = compare(left, right, 32);
        // Bytes 200..260 exist only on the right, so the block is an insert,
        // even though it is larger than one window.
        assertEquals(1, deltas.size());
        assertEquals(DiffKind.INSERT, deltas.get(0).kind);
        assertEquals(200, deltas.get(0).oldStart);
        assertEquals(260, deltas.get(0).newEnd);
    }

    @Test
    public void manySparseChangesAcrossLargeFile() throws Exception {
        byte[] left = pattern(2 * 1024 * 1024);
        byte[] right = left.clone();
        int expected = 0;
        for (int offset = 1000; offset < right.length; offset += 100_000) {
            right[offset]++;
            expected++;
        }
        List<DiffDelta> deltas = compare(left, right, 8192);
        assertEquals(expected, deltas.size());
        for (int i = 1; i < deltas.size(); i++) {
            assertTrue(deltas.get(i).oldStart >= deltas.get(i - 1).oldEnd);
            assertTrue(deltas.get(i).newStart >= deltas.get(i - 1).newEnd);
        }
    }

    @Test
    public void negativeSourceSizeRejected() throws Exception {
        PagedSource negative = new PagedSource() {
            @Override
            public long size() {
                return -1;
            }

            @Override
            public int read(long offset, byte[] target, int targetOffset, int length) {
                return -1;
            }

            @Override
            public void close() {
            }
        };
        try {
            new ByteRangeDiffer(negative, negative).compare();
            fail("expected rejection");
        } catch (IOException expected) {
            // expected
        }
    }

    private List<DiffDelta> compare(byte[] left, byte[] right, int window) throws Exception {
        File leftFile = write(left);
        File rightFile = write(right);
        try (FileChannel leftChannel = FileChannel.open(leftFile.toPath(), StandardOpenOption.READ);
             FileChannel rightChannel = FileChannel.open(rightFile.toPath(), StandardOpenOption.READ);
             ChannelPagedSource leftSource = new ChannelPagedSource(leftChannel, 128, 2);
             ChannelPagedSource rightSource = new ChannelPagedSource(rightChannel, 128, 2)) {
            return new ByteRangeDiffer(leftSource, rightSource, window).compare();
        }
    }

    private static byte[] pattern(int length) {
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) bytes[i] = (byte) (i * 17 + 3);
        return bytes;
    }

    private File write(byte[] bytes) throws IOException {
        File file = folder.newFile();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
        return file;
    }
}
