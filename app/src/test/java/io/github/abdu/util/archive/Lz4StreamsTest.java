package io.github.abdu.util.archive;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import io.github.abdu.util.archive.Lz4Streams;

public class Lz4StreamsTest {

    private static byte[] readAll(byte[] encoded) throws IOException {
        try (InputStream in = Lz4Streams.open(new ByteArrayInputStream(encoded))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[37];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    private static void writeLe32(ByteArrayOutputStream out, int value) {
        out.write(value & 0xFF);
        out.write((value >>> 8) & 0xFF);
        out.write((value >>> 16) & 0xFF);
        out.write((value >>> 24) & 0xFF);
    }

    private static byte[] standardFrame(byte[] content, boolean contentSize,
                                        boolean contentChecksum, boolean blockChecksum) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeLe32(out, Lz4Streams.FRAME_MAGIC);
        ByteArrayOutputStream descriptor = new ByteArrayOutputStream();
        int flg = 0x40 | 0x20;
        if (contentSize) flg |= 0x08;
        if (contentChecksum) flg |= 0x04;
        if (blockChecksum) flg |= 0x10;
        descriptor.write(flg);
        descriptor.write(0x40);
        if (contentSize) {
            long len = content.length;
            for (int i = 0; i < 8; i++) descriptor.write((int) (len >>> (8 * i)));
        }
        byte[] hdr = descriptor.toByteArray();
        out.write(hdr, 0, hdr.length);
        int hc = Lz4Streams.XxHash32.hash(hdr, 0, hdr.length, 0);
        out.write((hc >>> 8) & 0xFF);
        if (content.length > 0) {
            int blockLen = content.length | 0x80000000;
            writeLe32(out, blockLen);
            out.write(content, 0, content.length);
            if (blockChecksum) {
                int bc = Lz4Streams.XxHash32.hash(content, 0, content.length, 0);
                writeLe32(out, bc);
            }
        }
        writeLe32(out, 0);
        if (contentChecksum) {
            int cc = Lz4Streams.XxHash32.hash(content, 0, content.length, 0);
            writeLe32(out, cc);
        }
        return out.toByteArray();
    }

    private static byte[] legacyLiteralBlock(byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeLe32(out, Lz4Streams.LEGACY_MAGIC);
        ByteArrayOutputStream block = new ByteArrayOutputStream();
        int len = content.length;
        if (len < 15) {
            block.write(len << 4);
        } else {
            block.write(0xF0);
            int rest = len - 15;
            while (rest >= 255) {
                block.write(255);
                rest -= 255;
            }
            block.write(rest);
        }
        block.write(content, 0, content.length);
        byte[] b = block.toByteArray();
        writeLe32(out, b.length);
        out.write(b, 0, b.length);
        return out.toByteArray();
    }

    @Test
    public void decodesStandardUncompressedFrameWithChecksums() throws Exception {
        byte[] content = "hello lz4 streaming test! 0123456789".getBytes(StandardCharsets.UTF_8);
        byte[] frame = standardFrame(content, true, true, true);
        assertArrayEquals(content, readAll(frame));
    }

    @Test
    public void decodesSingleByteReads() throws Exception {
        byte[] content = "byte-at-a-time".getBytes(StandardCharsets.UTF_8);
        byte[] frame = standardFrame(content, false, true, false);
        try (InputStream in = Lz4Streams.open(new ByteArrayInputStream(frame))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            int b;
            while ((b = in.read()) != -1) out.write(b);
            assertArrayEquals(content, out.toByteArray());
        }
    }

    @Test
    public void decodesConcatenatedFramesAndSkippableFrame() throws Exception {
        byte[] one = "first-frame".getBytes(StandardCharsets.UTF_8);
        byte[] two = "second-frame-payload".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        all.write(standardFrame(one, false, true, false));
        writeLe32(all, 0x184D2A53);
        writeLe32(all, 4);
        all.write(new byte[]{9, 8, 7, 6});
        all.write(legacyLiteralBlock(two));
        assertArrayEquals(concat(one, two), readAll(all.toByteArray()));
    }

    @Test
    public void decodesLegacyLiteralOnlyBlock() throws Exception {
        byte[] content = "legacy-block-data".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(content, readAll(legacyLiteralBlock(content)));
    }

    @Test
    public void decodesEmptyFrame() throws Exception {
        byte[] frame = standardFrame(new byte[0], true, true, false);
        assertEquals(0, readAll(frame).length);
    }

    @Test
    public void rejectsCorruptHeaderChecksum() {
        byte[] content = "checked".getBytes(StandardCharsets.UTF_8);
        byte[] frame = standardFrame(content, false, true, false);
        frame[6] ^= 0x01;
        try {
            readAll(frame);
            fail("expected IOException");
        } catch (IOException expected) {
            assertTrue(expected.getMessage() != null);
        }
    }

    @Test
    public void rejectsBadContentChecksum() {
        byte[] content = "checked content".getBytes(StandardCharsets.UTF_8);
        byte[] frame = standardFrame(content, false, true, false);
        frame[frame.length - 5] ^= 0x01;
        try {
            readAll(frame);
            fail("expected IOException");
        } catch (IOException expected) {
            // Expected.
        }
    }

    @Test
    public void rejectsTruncatedBlock() {
        byte[] content = "truncated data".getBytes(StandardCharsets.UTF_8);
        byte[] frame = standardFrame(content, false, false, false);
        byte[] cut = Arrays.copyOf(frame, frame.length - 5);
        try {
            readAll(cut);
            fail("expected IOException");
        } catch (IOException expected) {
            // Expected.
        }
    }

    @Test
    public void rejectsUnknownFrameVersion() {
        byte[] frame = new byte[]{0x04, 0x22, 0x4D, 0x18, 0x00, 0x40, 0x00, 0, 0, 0, 0};
        try {
            readAll(frame);
            fail("expected IOException");
        } catch (IOException expected) {
            // Expected.
        }
    }

    @Test
    public void magicDetectionCoversFramesLegacyAndSkippable() {
        assertTrue(Lz4Streams.isLz4Magic(Lz4Streams.FRAME_MAGIC));
        assertTrue(Lz4Streams.isLz4Magic(Lz4Streams.LEGACY_MAGIC));
        assertTrue(Lz4Streams.isLz4Magic(0x184D2A50));
        assertTrue(Lz4Streams.isLz4Magic(0x184D2A5F));
        assertFalse(Lz4Streams.isLz4Magic(0x184D2A60));
        assertFalse(Lz4Streams.isLz4Magic(0));
    }

    private static byte[] hex(String value) {
        byte[] out = new byte[value.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    @Test
    public void decodesRealFrameWithDependentCompressedBlocksAndChecksums() throws Exception {
        // Produced by lz4 1.9.4: -BD -B4 -BX --content-size on two 64 KiB blocks.
        // The second block starts with a 200-byte match into the previous block.
        byte[] frame = hex(""
                + "04224d185c40000002000000000073cf0100001f000100ffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffff24f0b9e13b032e112a32b579080f08b1f7ed4c2e5d3a07f97f"
                + "21ee232d178a209af6b5887f66e8092402aa49f2c1551b27fe53266e490db138489ce814d58d"
                + "145a8b4f994fed15c5b2fdaeeff317f157e1e0978c3f5fd5df3d34f8c08262b03750894fa5e4"
                + "2428ca6d189213702ca29ceb218325da6733cb63eb78b869d759689a1eb44efff1aa47431854"
                + "4a23a657001f2c4b6f14ddc8a66ac38f9bd8a34d2f858ed2cc8d3ac08c6d98cb1ab2e177fb54"
                + "c29d0125f5ca98dbf55fcdf45090bdb16956eaf20eef350dbbf3c9e0e5360f0100000fc800b5"
                + "1f000100ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff1f5000000000"
                + "0053b62e080000000083cb8da4");
        byte[] tail = hex(""
                + "e13b032e112a32b579080f08b1f7ed4c2e5d3a07f97f21ee232d178a209af6b5887f66e80924"
                + "02aa49f2c1551b27fe53266e490db138489ce814d58d145a8b4f994fed15c5b2fdaeeff317f1"
                + "57e1e0978c3f5fd5df3d34f8c08262b03750894fa5e42428ca6d189213702ca29ceb218325da"
                + "6733cb63eb78b869d759689a1eb44efff1aa474318544a23a657001f2c4b6f14ddc8a66ac38f"
                + "9bd8a34d2f858ed2cc8d3ac08c6d98cb1ab2e177fb54c29d0125f5ca98dbf55fcdf45090bdb1"
                + "6956eaf20eef350dbbf3");
        byte[] decoded = readAll(frame);
        assertEquals(131072, decoded.length);
        for (int i = 0; i < 65536 - tail.length; i++) assertEquals(0, decoded[i]);
        for (int i = 0; i < tail.length; i++) {
            assertEquals(tail[i], decoded[65536 - tail.length + i]);
            assertEquals(tail[i], decoded[65536 + i]);
        }
        for (int i = 65536 + tail.length; i < decoded.length; i++) assertEquals(0, decoded[i]);
    }

    @Test
    public void decodesRealLegacyBlockWithCompressedMatches() throws Exception {
        // lz4 -l output for 40 copies of a 36-byte ASCII pattern.
        byte[] legacy = hex(""
                + "02214c1834000000ff156c65676163792d6c7a342d636f6d707265737365642d6d617463682d"
                + "7061747465726e2d2400ffffffffff69507465726e2d");
        ByteArrayOutputStream expected = new ByteArrayOutputStream();
        for (int i = 0; i < 40; i++) {
            expected.write("legacy-lz4-compressed-match-pattern-".getBytes(StandardCharsets.US_ASCII));
        }
        assertArrayEquals(expected.toByteArray(), readAll(legacy));
    }

    @Test
    public void rejectsMalformedBlockOffsetsAndLengths() {
        byte[][] bad = {
                {(byte) 0x10, 0x41, 0x00, 0x00},          // match offset 0
                {(byte) 0x10, 0x41, 0x02, 0x00},          // offset beyond history
                {(byte) 0x50, 0x41, 0x42},                 // literal overrun
                {(byte) 0xF0, 0x00},                       // missing literal length
                {(byte) 0x10, 0x41}
        };
        for (int i = 0; i < bad.length; i++) {
            try {
                Lz4Streams.decompressBlock(bad[i], 0, bad[i].length, 64 * 1024, null, 0);
                if (i == bad.length - 1) {
                    // A final literal-only token is valid after the literal bytes.
                    assertArrayEquals(new byte[]{0x41}, Lz4Streams.decompressBlock(
                            bad[i], 0, bad[i].length, 64 * 1024, null, 0));
                } else {
                    fail("expected IOException for bad block " + i);
                }
            } catch (IOException expected) {
                if (i == bad.length - 1) fail("final literal sequence should decode");
            }
        }
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }
}
