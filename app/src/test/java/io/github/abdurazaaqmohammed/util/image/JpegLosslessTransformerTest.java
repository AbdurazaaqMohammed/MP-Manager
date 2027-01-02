package io.github.abdurazaaqmohammed.util.image;

import org.junit.Test;

import java.util.Base64;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.util.image.JpegLosslessTransformer;

/** Verifies DCT-domain JPEG crop and transform round trips. */
public class JpegLosslessTransformerTest {

    private static final byte[] NORMAL = Base64.getDecoder().decode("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");
    private static final byte[] ODD = Base64.getDecoder().decode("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");
    private static final byte[] PROGRESSIVE = Base64.getDecoder().decode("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");

    private static int[] dimensions(byte[] data) throws Exception {
        int pos = 2;
        while (pos + 3 < data.length) {
            if ((data[pos] & 0xFF) != 0xFF) throw new Exception("bad marker");
            while ((data[pos] & 0xFF) == 0xFF) pos++;
            int marker = data[pos++] & 0xFF;
            if (marker == 0xD9 || marker == 0xDA) break;
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) continue;
            int len = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
            if (marker == 0xC0 || marker == 0xC1 || marker == 0xC2) {
                int h = ((data[pos + 3] & 0xFF) << 8) | (data[pos + 4] & 0xFF);
                int w = ((data[pos + 5] & 0xFF) << 8) | (data[pos + 6] & 0xFF);
                return new int[]{w, h};
            }
            pos += len;
        }
        throw new Exception("no SOF");
    }

    @Test
    public void supportsBaselineAndRejectsProgressive() {
        assertTrue(JpegLosslessTransformer.isSupported(NORMAL));
        assertFalse(JpegLosslessTransformer.isSupported(PROGRESSIVE));
    }

    @Test
    public void fullCropMatchesNormalizedOriginal() throws Exception {
        byte[] normalized = JpegLosslessTransformer.transform(
                JpegLosslessTransformer.transform(NORMAL, JpegLosslessTransformer.OP_FLIP_H),
                JpegLosslessTransformer.OP_FLIP_H);
        byte[] full = JpegLosslessTransformer.crop(NORMAL, 0, 0, 64, 64);
        assertArrayEquals(normalized, full);
    }

    @Test
    public void cropSetsExactDimensions() throws Exception {
        byte[] cropped = JpegLosslessTransformer.crop(NORMAL, 16, 16, 32, 32);
        int[] dims = dimensions(cropped);
        assertEquals(32, dims[0]);
        assertEquals(32, dims[1]);
        assertTrue(JpegLosslessTransformer.isSupported(cropped));
        // Top-left aligns down to the 16 px MCU grid; right/bottom stay exact.
        byte[] odd = JpegLosslessTransformer.crop(NORMAL, 13, 7, 40, 30);
        int[] oddDims = dimensions(odd);
        assertEquals(53, oddDims[0]);
        assertEquals(37, oddDims[1]);
    }

    @Test
    public void everyTransformIsItsOwnInverse() throws Exception {
        byte[] normalized = JpegLosslessTransformer.transform(
                JpegLosslessTransformer.transform(NORMAL, JpegLosslessTransformer.OP_FLIP_H),
                JpegLosslessTransformer.OP_FLIP_H);
        int[] ops = {
                JpegLosslessTransformer.OP_ROT_90,
                JpegLosslessTransformer.OP_ROT_270,
                JpegLosslessTransformer.OP_ROT_180,
                JpegLosslessTransformer.OP_FLIP_H,
                JpegLosslessTransformer.OP_FLIP_V,
                JpegLosslessTransformer.OP_TRANSPOSE,
                JpegLosslessTransformer.OP_TRANSVERSE
        };
        int[] inverse = {
                JpegLosslessTransformer.OP_ROT_270,
                JpegLosslessTransformer.OP_ROT_90,
                JpegLosslessTransformer.OP_ROT_180,
                JpegLosslessTransformer.OP_FLIP_H,
                JpegLosslessTransformer.OP_FLIP_V,
                JpegLosslessTransformer.OP_TRANSPOSE,
                JpegLosslessTransformer.OP_TRANSVERSE
        };
        for (int i = 0; i < ops.length; i++) {
            byte[] once = JpegLosslessTransformer.transform(NORMAL, ops[i]);
            assertTrue(JpegLosslessTransformer.isSupported(once));
            byte[] twice = JpegLosslessTransformer.transform(once, inverse[i]);
            assertArrayEquals("op " + ops[i], normalized, twice);
        }
    }

    @Test
    public void rotationSwapsDimensionsAndPadsPartialMcuEdges() throws Exception {
        byte[] rot90 = JpegLosslessTransformer.transform(NORMAL, JpegLosslessTransformer.OP_ROT_90);
        int[] dims = dimensions(rot90);
        assertEquals(64, dims[0]);
        assertEquals(64, dims[1]);

        // 68x52: the 16 px MCU grid pads 68 to 80 and 52 to 64.
        // Every image pixel stays in the result; the edge MCU becomes padding.
        byte[] odd = JpegLosslessTransformer.transform(ODD, JpegLosslessTransformer.OP_ROT_90);
        int[] oddDims = dimensions(odd);
        assertEquals(64, oddDims[0]);
        assertEquals(68, oddDims[1]);

        byte[] ccw = JpegLosslessTransformer.transform(ODD, JpegLosslessTransformer.OP_ROT_270);
        int[] ccwDims = dimensions(ccw);
        assertEquals(52, ccwDims[0]);
        assertEquals(80, ccwDims[1]);

        byte[] flipH = JpegLosslessTransformer.transform(ODD, JpegLosslessTransformer.OP_FLIP_H);
        int[] flipDims = dimensions(flipH);
        assertEquals(80, flipDims[0]);
        assertEquals(52, flipDims[1]);

        // Transpose keeps both dimensions exactly.
        byte[] transposed = JpegLosslessTransformer.transform(ODD, JpegLosslessTransformer.OP_TRANSPOSE);
        int[] tDims = dimensions(transposed);
        assertEquals(52, tDims[0]);
        assertEquals(68, tDims[1]);
    }
}
