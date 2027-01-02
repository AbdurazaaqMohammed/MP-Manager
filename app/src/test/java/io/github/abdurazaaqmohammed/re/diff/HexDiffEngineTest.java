package io.github.abdurazaaqmohammed.re.diff;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Random;

import io.github.abdu.re.diff.HexDiffEngine.Run;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;
import io.github.abdu.re.diff.FileHexSource;
import io.github.abdu.re.diff.HexDiffEngine;
import io.github.abdu.re.diff.HexSource;

public class HexDiffEngineTest {

    private static HexSource source(byte[] data) {
        return new HexSource() {
            @Override
            public long size() {
                return data.length;
            }

            @Override
            public int read(long position, byte[] buffer, int length) {
                if (position < 0 || position >= data.length) return -1;
                int count = (int) Math.min(length, data.length - position);
                System.arraycopy(data, (int) position, buffer, 0, count);
                return count;
            }

            @Override
            public void close() {
            }
        };
    }

    private static HexDiffEngine.Result compare(byte[] a, byte[] b) throws IOException {
        try (HexSource left = source(a); HexSource right = source(b)) {
            return HexDiffEngine.compare(left, right);
        }
    }

    /**
     * Runs must tile both inputs in order, equal runs must really be equal,
     * and one-sided runs must carry data on exactly one side.
     */
    private static void assertCovers(byte[] a, byte[] b, HexDiffEngine.Result result) {
        long aPosition = 0;
        long bPosition = 0;
        for (Run run : result.runs()) {
            assertEquals(aPosition, run.aStart);
            assertEquals(bPosition, run.bStart);
            switch (run.type) {
                case HexDiffEngine.TYPE_EQUAL: {
                    assertEquals(run.aLength, run.bLength);
                    for (long i = 0; i < run.aLength; i++) {
                        assertEquals(a[(int) (aPosition + i)], b[(int) (bPosition + i)]);
                    }
                    break;
                }
                case HexDiffEngine.TYPE_MODIFIED:
                    assertTrue(run.aLength > 0);
                    assertTrue(run.bLength > 0);
                    break;
                case HexDiffEngine.TYPE_INSERT:
                    assertEquals(0, run.aLength);
                    assertTrue(run.bLength > 0);
                    break;
                case HexDiffEngine.TYPE_DELETE:
                    assertTrue(run.aLength > 0);
                    assertEquals(0, run.bLength);
                    break;
                default:
                    throw new AssertionError("unknown run type " + run.type);
            }
            aPosition += run.aLength;
            bPosition += run.bLength;
        }
        assertEquals(a.length, aPosition);
        assertEquals(b.length, bPosition);
        assertEquals(a.length, result.leftSize());
        assertEquals(b.length, result.rightSize());
    }

    private static byte[] bytes(int length, long seed) {
        byte[] data = new byte[length];
        new Random(seed).nextBytes(data);
        return data;
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] result = new byte[first.length + second.length];
        System.arraycopy(first, 0, result, 0, first.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    private static byte[] slice(byte[] data, int from, int to) {
        byte[] result = new byte[to - from];
        System.arraycopy(data, from, result, 0, result.length);
        return result;
    }

    @Test
    public void identicalFilesProduceOneEqualRun() throws Exception {
        byte[] data = bytes(4096, 1);
        HexDiffEngine.Result result = compare(data, data.clone());
        assertTrue(result.identical());
        assertEquals(1, result.runs().size());
        assertEquals(HexDiffEngine.TYPE_EQUAL, result.runs().get(0).type);
        assertEquals(4096, result.runs().get(0).aLength);
        assertCovers(data, data, result);
    }

    @Test
    public void emptyFilesHaveNoRows() throws Exception {
        HexDiffEngine.Result result = compare(new byte[0], new byte[0]);
        assertTrue(result.identical());
        assertEquals(0, result.runs().size());
        assertEquals(0, result.rowCount());
    }

    @Test
    public void insertionIsAlignedAtItsOffset() throws Exception {
        byte[] base = bytes(4096, 2);
        byte[] inserted = bytes(37, 3);
        byte[] modified = concat(concat(slice(base, 0, 2000), inserted), slice(base, 2000, base.length));

        HexDiffEngine.Result result = compare(base, modified);
        assertCovers(base, modified, result);
        assertFalse(result.identical());
        assertEquals(1, result.changedRegions());
        assertEquals(37, result.insertedBytes());
        assertEquals(0, result.removedBytes());
        Run first = result.runs().get(0);
        assertEquals(HexDiffEngine.TYPE_EQUAL, first.type);
        assertEquals(2000, first.aLength);
        Run change = result.runs().get(1);
        assertEquals(HexDiffEngine.TYPE_INSERT, change.type);
        assertEquals(2000, change.bStart);
        assertEquals(37, change.bLength);
    }

    @Test
    public void deletionIsReportedAsLeftOnly() throws Exception {
        byte[] base = bytes(8192, 4);
        byte[] modified = concat(slice(base, 0, 3000), slice(base, 3123, base.length));
        HexDiffEngine.Result result = compare(base, modified);
        assertCovers(base, modified, result);
        assertEquals(1, result.changedRegions());
        assertEquals(123, result.removedBytes());
        assertEquals(0, result.insertedBytes());
        assertEquals(HexDiffEngine.TYPE_DELETE, result.runs().get(1).type);
    }

    @Test
    public void sameLengthReplacementIsOneModifiedRun() throws Exception {
        byte[] base = bytes(2048, 5);
        byte[] modified = base.clone();
        for (int i = 1000; i < 1064; i++) modified[i] = (byte) (modified[i] ^ 0x5A);

        HexDiffEngine.Result result = compare(base, modified);
        assertCovers(base, modified, result);
        assertEquals(1, result.changedRegions());
        Run change = result.runs().get(1);
        assertEquals(HexDiffEngine.TYPE_MODIFIED, change.type);
        assertEquals(64, change.aLength);
        assertEquals(64, change.bLength);
        assertEquals(64, result.changedBytes());
    }

    @Test
    public void differentLengthReplacementKeepsBothSidesCovered() throws Exception {
        byte[] base = bytes(3000, 6);
        byte[] replacement = bytes(120, 7);
        byte[] modified = concat(concat(slice(base, 0, 1500), replacement), slice(base, 1600, base.length));

        HexDiffEngine.Result result = compare(base, modified);
        assertCovers(base, modified, result);
        assertFalse(result.identical());
        assertTrue(result.changedRegions() >= 1);
    }

    @Test
    public void appendedBytesBecomeInsertRun() throws Exception {
        byte[] base = bytes(1024, 8);
        byte[] appended = bytes(19, 9);
        byte[] modified = concat(base, appended);

        HexDiffEngine.Result result = compare(base, modified);
        assertCovers(base, modified, result);
        assertEquals(2, result.runs().size());
        assertEquals(HexDiffEngine.TYPE_EQUAL, result.runs().get(0).type);
        Run insert = result.runs().get(1);
        assertEquals(HexDiffEngine.TYPE_INSERT, insert.type);
        assertEquals(19, insert.bLength);
        assertEquals(19, result.insertedBytes());
    }

    @Test
    public void singleInsertionOnLargeFileStaysCompact() throws Exception {
        byte[] base = bytes(256 * 1024, 10);
        byte[] inserted = bytes(40, 11);
        int at = 96 * 1024;
        byte[] modified = concat(concat(slice(base, 0, at), inserted), slice(base, at, base.length));

        HexDiffEngine.Result result = compare(base, modified);
        assertCovers(base, modified, result);
        assertTrue("regions=" + result.changedRegions(), result.changedRegions() <= 6);
        assertTrue("changed=" + result.changedBytes(), result.changedBytes() <= 300);
        assertEquals(40, result.insertedBytes());
    }

    @Test
    public void repeatedContentStillCoversBothFiles() throws Exception {
        byte[] base = new byte[64 * 1024];
        byte[] modified = base.clone();
        for (int i = 40000; i < 40128; i++) modified[i] = 0x7F;

        HexDiffEngine.Result result = compare(base, modified);
        assertCovers(base, modified, result);
        assertEquals(1, result.changedRegions());
    }

    @Test
    public void randomEditsAlwaysTileBothFiles() throws Exception {
        Random random = new Random(2026);
        for (int round = 0; round < 40; round++) {
            byte[] base = bytes(256 + random.nextInt(8192), round);
            byte[] edited = base.clone();
            int edits = 1 + random.nextInt(3);
            for (int e = 0; e < edits; e++) {
                int operation = random.nextInt(3);
                if (operation == 0 && edited.length > 4) {
                    int start = random.nextInt(edited.length - 1);
                    int length = 1 + random.nextInt(Math.min(48, edited.length - start - 1));
                    byte[] next = new byte[edited.length - length];
                    System.arraycopy(edited, 0, next, 0, start);
                    System.arraycopy(edited, start + length, next, start, edited.length - start - length);
                    edited = next;
                } else if (operation == 1) {
                    int start = edited.length == 0 ? 0 : random.nextInt(edited.length + 1);
                    int length = 1 + random.nextInt(48);
                    byte[] addition = new byte[length];
                    random.nextBytes(addition);
                    byte[] next = new byte[edited.length + length];
                    System.arraycopy(edited, 0, next, 0, start);
                    System.arraycopy(addition, 0, next, start, length);
                    System.arraycopy(edited, start, next, start + length, edited.length - start);
                    edited = next;
                } else if (edited.length > 0) {
                    int start = random.nextInt(edited.length);
                    int length = 1 + random.nextInt(Math.min(32, edited.length - start));
                    for (int i = 0; i < length; i++) {
                        edited[start + i] = (byte) random.nextInt(256);
                    }
                }
            }
            HexDiffEngine.Result result = compare(base, edited);
            assertCovers(base, edited, result);
            assertEquals(base.length == edited.length && java.util.Arrays.equals(base, edited),
                    result.identical());
        }
    }

    /** Source wrapper that cancels the shared control after N reads. */
    private static final class CancellingSource implements HexSource {
        private final byte[] data;
        private final TransferControl control;
        private final int[] sharedReads;
        private final int cancelAfterReads;

        CancellingSource(byte[] data, TransferControl control, int[] sharedReads, int cancelAfterReads) {
            this.data = data;
            this.control = control;
            this.sharedReads = sharedReads;
            this.cancelAfterReads = cancelAfterReads;
        }

        @Override
        public long size() {
            return data.length;
        }

        @Override
        public int read(long position, byte[] buffer, int length) {
            if (position < 0 || position >= data.length) return -1;
            int count = (int) Math.min(length, data.length - position);
            System.arraycopy(data, (int) position, buffer, 0, count);
            if (++sharedReads[0] >= cancelAfterReads) control.cancel();
            return count;
        }

        @Override
        public void close() {
        }
    }

    @Test
    public void preCancelledControlStopsComparisonImmediately() throws Exception {
        byte[] a = bytes(128 * 1024, 31);
        byte[] b = a.clone();
        b[0] = (byte) (b[0] ^ 0x5A);
        TransferControl control = new TransferControl();
        control.cancel();
        try (HexSource left = source(a); HexSource right = source(b)) {
            HexDiffEngine.compare(left, right, control);
            fail("cancelled comparison must not return a result");
        } catch (TransferCancelledException expected) {
            // Cancellation unwinds instead of producing a partial alignment.
        }
    }

    @Test
    public void cancellationDuringPrefixScanStopsComparison() throws Exception {
        byte[] a = bytes(1024 * 1024, 32);
        byte[] b = a.clone();
        b[b.length - 1] = (byte) (b[b.length - 1] ^ 0x5A);
        TransferControl control = new TransferControl();
        int[] reads = {0};
        // The prefix scan reads in 64 KiB blocks from both sides; cancelling
        // after a handful of reads must stop it well before the megabyte scan
        // completes.
        try (HexSource left = new CancellingSource(a, control, reads, 10);
             HexSource right = new CancellingSource(b, control, reads, 10)) {
            HexDiffEngine.compare(left, right, control);
            fail("cancelled comparison must not return a result");
        } catch (TransferCancelledException expected) {
            assertTrue(control.isCancelled());
        }
    }

    @Test
    public void manySmallInsertionsAcrossLargeFileStillTile() throws Exception {
        byte[] base = bytes(256 * 1024, 33);
        Random random = new Random(34);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int inserted = 0;
        int step = 8192;
        int insertBytes = 16;
        for (int at = 0; at < base.length; at += step) {
            int end = Math.min(base.length, at + step);
            out.write(base, at, end - at);
            byte[] chunk = new byte[insertBytes];
            random.nextBytes(chunk);
            out.write(chunk);
            inserted += insertBytes;
        }
        byte[] modified = out.toByteArray();
        HexDiffEngine.Result result = compare(base, modified);
        assertCovers(base, modified, result);
        assertEquals(inserted, result.insertedBytes());
    }

    @Test
    public void fileSourceReadsAcrossPageBoundaries() throws Exception {
        byte[] data = bytes(200_000, 12);
        File file = File.createTempFile("hex-source-test", ".bin");
        try {
            Files.write(file.toPath(), data);
            try (HexSource first = FileHexSource.open(file);
                 HexSource second = FileHexSource.open(file)) {
                assertEquals(data.length, first.size());
                int[] offsets = {0, 1, 65535, 65536, 65537, 131072, 199_999};
                for (int offset : offsets) {
                    assertEquals(data[offset] & 0xFF, readByte(first, offset));
                    assertEquals(data[offset] & 0xFF, readByte(second, offset));
                }
                assertEquals(-1, first.read(data.length, new byte[1], 1));
                byte[] block = new byte[1024];
                assertEquals(1024, first.read(65536, block, block.length));
                assertArrayEquals(slice(data, 65536, 65536 + 1024), block);
            }
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private static int readByte(HexSource source, long offset) throws IOException {
        byte[] one = new byte[1];
        return source.read(offset, one, 1) == 1 ? one[0] & 0xFF : -1;
    }
}
