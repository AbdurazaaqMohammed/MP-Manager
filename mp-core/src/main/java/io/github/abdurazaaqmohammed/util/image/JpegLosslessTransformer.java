package io.github.abdurazaaqmohammed.util.image;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pure-Java lossless JPEG transform for baseline sequential files.
 *
 * <p>This class crops and rotates JPEG images in the DCT domain. It does not
 * decode pixels and does not re-encode them. Quantized DCT coefficients stay
 * bit-exact. A crop or a 90-degree rotation keeps the original quality. It
 * does not need a native jpegtran binary.</p>
 *
 * <p>Supported files are 8-bit baseline or extended sequential Huffman JPEGs
 * with one interleaved scan. Progressive JPEGs are not supported.</p>
 */
public final class JpegLosslessTransformer {

    public static final int OP_ROT_90 = 0;
    public static final int OP_ROT_270 = 1;
    public static final int OP_FLIP_H = 2;
    public static final int OP_FLIP_V = 3;
    public static final int OP_CROP = 4;
    public static final int OP_ROT_180 = 5;
    public static final int OP_TRANSPOSE = 6;
    public static final int OP_TRANSVERSE = 7;

    /** Zigzag index to natural (row-major) coefficient index. */
    private static final int[] ZIGZAG = {
            0, 1, 8, 16, 9, 2, 3, 10,
            17, 24, 32, 25, 18, 11, 4, 5,
            12, 19, 26, 33, 40, 48, 41, 34,
            27, 20, 13, 6, 7, 14, 21, 28,
            35, 42, 49, 56, 57, 50, 43, 36,
            29, 22, 15, 23, 30, 37, 44, 51,
            58, 59, 52, 45, 38, 31, 39, 46,
            53, 60, 61, 54, 47, 55, 62, 63
    };

    // Standard JPEG Annex K Huffman tables.
    private static final int[] STD_DC_BITS = {
            0, 0, 1, 5, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0
    };
    private static final int[] STD_DC_VALS = {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11
    };
    private static final int[] STD_AC_BITS = {
            0, 0, 2, 1, 3, 3, 2, 4, 3, 5, 5, 4, 4, 0, 0, 1, 0x7d
    };
    private static final int[] STD_AC_VALS = {
            0x01, 0x02, 0x03, 0x00, 0x04, 0x11, 0x05, 0x12,
            0x21, 0x31, 0x41, 0x06, 0x13, 0x51, 0x61, 0x07,
            0x22, 0x71, 0x14, 0x32, 0x81, 0x91, 0xa1, 0x08,
            0x23, 0x42, 0xb1, 0xc1, 0x15, 0x52, 0xd1, 0xf0,
            0x24, 0x33, 0x62, 0x72, 0x82, 0x09, 0x0a, 0x16,
            0x17, 0x18, 0x19, 0x1a, 0x25, 0x26, 0x27, 0x28,
            0x29, 0x2a, 0x34, 0x35, 0x36, 0x37, 0x38, 0x39,
            0x3a, 0x43, 0x44, 0x45, 0x46, 0x47, 0x48, 0x49,
            0x4a, 0x53, 0x54, 0x55, 0x56, 0x57, 0x58, 0x59,
            0x5a, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69,
            0x6a, 0x73, 0x74, 0x75, 0x76, 0x77, 0x78, 0x79,
            0x7a, 0x83, 0x84, 0x85, 0x86, 0x87, 0x88, 0x89,
            0x8a, 0x92, 0x93, 0x94, 0x95, 0x96, 0x97, 0x98,
            0x99, 0x9a, 0xa2, 0xa3, 0xa4, 0xa5, 0xa6, 0xa7,
            0xa8, 0xa9, 0xaa, 0xb2, 0xb3, 0xb4, 0xb5, 0xb6,
            0xb7, 0xb8, 0xb9, 0xba, 0xc2, 0xc3, 0xc4, 0xc5,
            0xc6, 0xc7, 0xc8, 0xc9, 0xca, 0xd2, 0xd3, 0xd4,
            0xd5, 0xd6, 0xd7, 0xd8, 0xd9, 0xda, 0xe1, 0xe2,
            0xe3, 0xe4, 0xe5, 0xe6, 0xe7, 0xe8, 0xe9, 0xea,
            0xf1, 0xf2, 0xf3, 0xf4, 0xf5, 0xf6, 0xf7, 0xf8,
            0xf9, 0xfa
    };

    private JpegLosslessTransformer() {
    }

    public static boolean isSupported(File file) {
        try {
            return isSupported(readFully(file));
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isSupported(byte[] data) {
        try {
            parse(data);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void crop(File src, File dst, int x, int y, int w, int h) throws IOException {
        byte[] out = crop(readFully(src), x, y, w, h);
        writeFully(dst, out);
    }

    public static void transform(File src, File dst, int op) throws IOException {
        byte[] out = transform(readFully(src), op);
        writeFully(dst, out);
    }

    public static byte[] crop(byte[] data, int x, int y, int w, int h) throws IOException {
        if (w <= 0 || h <= 0) throw new IOException("Invalid crop size");
        Jpeg jpeg = parse(data);
        Decoded decoded = decode(jpeg);
        int mcuW = 8 * jpeg.maxH;
        int mcuH = 8 * jpeg.maxV;
        int startX = Math.max(0, Math.min(jpeg.width - 1, x));
        int startY = Math.max(0, Math.min(jpeg.height - 1, y));
        startX -= startX % mcuW;
        startY -= startY % mcuH;
        int right = Math.min(jpeg.width, Math.max(startX + 1, x + w));
        int bottom = Math.min(jpeg.height, Math.max(startY + 1, y + h));
        int newWidth = right - startX;
        int newHeight = bottom - startY;
        if (newWidth <= 0 || newHeight <= 0) throw new IOException("Invalid crop bounds");
        int nx = (newWidth + mcuW - 1) / mcuW;
        int ny = (newHeight + mcuH - 1) / mcuH;
        int mcuX = startX / mcuW;
        int mcuY = startY / mcuH;

        Component[] comps = new Component[jpeg.comps.length];
        for (int i = 0; i < comps.length; i++) {
            Component old = jpeg.comps[i];
            Component c = old.copyMeta();
            c.bxCount = nx * c.h;
            c.byCount = ny * c.v;
            c.blocks = new short[c.bxCount * c.byCount * 64];
            int srcX = mcuX * old.h;
            int srcY = mcuY * old.v;
            int copyW = c.bxCount;
            int copyH = c.byCount;
            for (int by = 0; by < copyH; by++) {
                int srcOff = ((srcY + by) * old.bxCount + srcX) * 64;
                int dstOff = (by * c.bxCount) * 64;
                System.arraycopy(old.blocks, srcOff, c.blocks, dstOff, copyW * 64);
            }
            comps[i] = c;
        }
        return encode(jpeg, comps, newWidth, newHeight, false, decoded.scanOrder);
    }

    public static byte[] transform(byte[] data, int op) throws IOException {
        if (op == OP_CROP) throw new IOException("Use crop() for OP_CROP");
        if (op < 0 || op > 7) throw new IOException("Unknown operation");
        Jpeg jpeg = parse(data);
        Decoded decoded = decode(jpeg);
        int mcuW = 8 * jpeg.maxH;
        int mcuH = 8 * jpeg.maxV;
        int mcusX = (jpeg.width + mcuW - 1) / mcuW;
        int mcusY = (jpeg.height + mcuH - 1) / mcuH;
        int padWidth = mcusX * mcuW;
        int padHeight = mcusY * mcuH;

        // A reversed block axis keeps the partial MCU as padding at the new
        // edge. The output grows to that edge, so no image pixel is lost.
        boolean transpose = op == OP_ROT_90 || op == OP_ROT_270
                || op == OP_TRANSPOSE || op == OP_TRANSVERSE;
        int newWidth;
        int newHeight;
        switch (op) {
            case OP_FLIP_H:
                newWidth = padWidth;
                newHeight = jpeg.height;
                break;
            case OP_FLIP_V:
                newWidth = jpeg.width;
                newHeight = padHeight;
                break;
            case OP_ROT_180:
                newWidth = padWidth;
                newHeight = padHeight;
                break;
            case OP_ROT_90:
                newWidth = padHeight;
                newHeight = jpeg.width;
                break;
            case OP_ROT_270:
                newWidth = jpeg.height;
                newHeight = padWidth;
                break;
            case OP_TRANSPOSE:
                newWidth = jpeg.height;
                newHeight = jpeg.width;
                break;
            default: // OP_TRANSVERSE
                newWidth = padHeight;
                newHeight = padWidth;
                break;
        }

        Component[] comps = new Component[jpeg.comps.length];
        for (int i = 0; i < comps.length; i++) {
            Component old = jpeg.comps[i];
            Component c = old.copyMeta();
            if (transpose) {
                c.h = old.v;
                c.v = old.h;
                c.bxCount = old.byCount;
                c.byCount = old.bxCount;
            } else {
                c.bxCount = old.bxCount;
                c.byCount = old.byCount;
            }
            c.blocks = new short[old.blocks.length];
            for (int by = 0; by < old.byCount; by++) {
                for (int bx = 0; bx < old.bxCount; bx++) {
                    int nx;
                    int ny;
                    switch (op) {
                        case OP_FLIP_H:
                            nx = old.bxCount - 1 - bx;
                            ny = by;
                            break;
                        case OP_FLIP_V:
                            nx = bx;
                            ny = old.byCount - 1 - by;
                            break;
                        case OP_ROT_180:
                            nx = old.bxCount - 1 - bx;
                            ny = old.byCount - 1 - by;
                            break;
                        case OP_ROT_90:
                            nx = old.byCount - 1 - by;
                            ny = bx;
                            break;
                        case OP_ROT_270:
                            nx = by;
                            ny = old.bxCount - 1 - bx;
                            break;
                        case OP_TRANSPOSE:
                            nx = by;
                            ny = bx;
                            break;
                        default: // OP_TRANSVERSE
                            nx = old.byCount - 1 - by;
                            ny = old.bxCount - 1 - bx;
                            break;
                    }
                    int srcOff = (by * old.bxCount + bx) * 64;
                    int dstOff = (ny * c.bxCount + nx) * 64;
                    transformBlock(old.blocks, srcOff, c.blocks, dstOff, op);
                }
            }
            comps[i] = c;
        }
        return encode(jpeg, comps, newWidth, newHeight, transpose, decoded.scanOrder);
    }

    private static void transformBlock(short[] src, int srcOff, short[] dst, int dstOff, int op) {
        for (int v = 0; v < 8; v++) {
            for (int u = 0; u < 8; u++) {
                int dstIdx = v * 8 + u;
                int value;
                switch (op) {
                    case OP_FLIP_H:
                        value = src[srcOff + dstIdx];
                        if ((u & 1) != 0) value = -value;
                        break;
                    case OP_FLIP_V:
                        value = src[srcOff + dstIdx];
                        if ((v & 1) != 0) value = -value;
                        break;
                    case OP_ROT_180:
                        value = src[srcOff + dstIdx];
                        if (((u + v) & 1) != 0) value = -value;
                        break;
                    case OP_ROT_90:
                        value = src[srcOff + u * 8 + v];
                        if ((u & 1) != 0) value = -value;
                        break;
                    case OP_ROT_270:
                        value = src[srcOff + u * 8 + v];
                        if ((v & 1) != 0) value = -value;
                        break;
                    case OP_TRANSPOSE:
                        value = src[srcOff + u * 8 + v];
                        break;
                    default: // OP_TRANSVERSE
                        value = src[srcOff + u * 8 + v];
                        if (((u + v) & 1) != 0) value = -value;
                        break;
                }
                dst[dstOff + dstIdx] = (short) value;
            }
        }
    }

    // ---------------------------------------------------------------------
    // Parsing
    // ---------------------------------------------------------------------

    private static final class Component {
        int id;
        int h;
        int v;
        int tq;
        int td;
        int ta;
        int bxCount;
        int byCount;
        short[] blocks;
        HuffTable dcTable;
        HuffTable acTable;

        Component copyMeta() {
            Component c = new Component();
            c.id = id;
            c.h = h;
            c.v = v;
            c.tq = tq;
            c.td = td;
            c.ta = ta;
            return c;
        }
    }

    private static final class Jpeg {
        int width;
        int height;
        int precision;
        int maxH;
        int maxV;
        int restartInterval;
        int entropyStart;
        byte[] data;
        Component[] comps;
        Map<Integer, int[]> quantTables = new TreeMap<>();
        Map<Integer, Integer> quantPrecision = new TreeMap<>();
        List<byte[]> preserved = new ArrayList<>();
    }

    private static final class Decoded {
        int[] scanOrder;
    }

    private static final class HuffTable {
        final int[] minCode = new int[17];
        final int[] maxCode = new int[17];
        final int[] valPtr = new int[17];
        final int[] values;

        HuffTable(int[] bits, int[] vals) {
            values = vals;
            int code = 0;
            int k = 0;
            for (int len = 1; len <= 16; len++) {
                if (bits[len] == 0) {
                    maxCode[len] = -1;
                } else {
                    valPtr[len] = k;
                    minCode[len] = code;
                    code += bits[len] - 1;
                    maxCode[len] = code;
                    code++;
                    k += bits[len];
                }
                code <<= 1;
            }
        }

        int decode(BitReader reader) throws IOException {
            int code = 0;
            for (int len = 1; len <= 16; len++) {
                code = (code << 1) | reader.readBit();
                if (maxCode[len] >= 0 && code <= maxCode[len]) {
                    int idx = valPtr[len] + code - minCode[len];
                    if (idx < 0 || idx >= values.length) break;
                    return values[idx] & 0xFF;
                }
            }
            throw new IOException("Invalid Huffman code");
        }
    }

    private static final class HuffEncoder {
        final int[] codes = new int[256];
        final int[] lengths = new int[256];

        HuffEncoder(int[] bits, int[] vals) {
            int code = 0;
            int k = 0;
            for (int len = 1; len <= 16; len++) {
                for (int i = 0; i < bits[len]; i++) {
                    int symbol = vals[k++] & 0xFF;
                    codes[symbol] = code;
                    lengths[symbol] = len;
                    code++;
                }
                code <<= 1;
            }
        }

        void write(BitWriter writer, int symbol) throws IOException {
            int len = lengths[symbol];
            if (len == 0) throw new IOException("Huffman symbol not in table: " + symbol);
            writer.writeBits(codes[symbol], len);
        }
    }

    private static Jpeg parse(byte[] data) throws IOException {
        if (data.length < 4 || (data[0] & 0xFF) != 0xFF || (data[1] & 0xFF) != 0xD8) {
            throw new IOException("Not a JPEG file");
        }
        Jpeg jpeg = new Jpeg();
        jpeg.data = data;
        Map<Integer, HuffTable> dcTables = new LinkedHashMap<>();
        Map<Integer, HuffTable> acTables = new LinkedHashMap<>();
        int pos = 2;
        boolean sawSos = false;
        while (pos + 1 < data.length) {
            if ((data[pos] & 0xFF) != 0xFF) throw new IOException("Bad JPEG marker at " + pos);
            while (pos < data.length && (data[pos] & 0xFF) == 0xFF) pos++;
            if (pos >= data.length) break;
            int marker = data[pos++] & 0xFF;
            if (marker == 0xD9) break;
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) continue;
            if (pos + 2 > data.length) throw new IOException("Truncated JPEG segment");
            int len = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
            if (len < 2 || pos + len > data.length) throw new IOException("Bad JPEG segment length");
            int payloadStart = pos + 2;
            int payloadEnd = pos + len;
            int segmentStart = pos - 2; // marker bytes
            switch (marker) {
                case 0xE0: case 0xE1: case 0xE2: case 0xE3:
                case 0xE4: case 0xE5: case 0xE6: case 0xE7:
                case 0xE8: case 0xE9: case 0xEA: case 0xEB:
                case 0xEC: case 0xED: case 0xEE: case 0xEF:
                case 0xFE:
                    jpeg.preserved.add(Arrays.copyOfRange(data, segmentStart, payloadEnd));
                    break;
                case 0xDB:
                    parseDqt(data, payloadStart, payloadEnd, jpeg);
                    break;
                case 0xC4:
                    parseDht(data, payloadStart, payloadEnd, dcTables, acTables);
                    break;
                case 0xC0:
                case 0xC1:
                    parseSof(data, payloadStart, payloadEnd, jpeg);
                    break;
                case 0xDD:
                    if (payloadEnd - payloadStart < 2) throw new IOException("Bad DRI");
                    jpeg.restartInterval = ((data[payloadStart] & 0xFF) << 8)
                            | (data[payloadStart + 1] & 0xFF);
                    break;
                case 0xDA:
                    if (jpeg.comps == null) throw new IOException("Missing SOF");
                    jpeg.comps = parseSos(data, payloadStart, payloadEnd, jpeg, dcTables, acTables);
                    pos = payloadEnd;
                    sawSos = true;
                    break;
                default:
                    if (marker >= 0xC2 && marker <= 0xCF) {
                        throw new IOException("Unsupported JPEG coding process");
                    }
                    break;
            }
            if (sawSos) break;
            pos = payloadEnd;
        }
        if (!sawSos || jpeg.comps == null || jpeg.width <= 0 || jpeg.height <= 0) {
            throw new IOException("Incomplete JPEG file");
        }
        jpeg.entropyStart = pos;
        return jpeg;
    }

    private static void parseDqt(byte[] data, int start, int end, Jpeg jpeg) throws IOException {
        int p = start;
        while (p < end) {
            if (p + 1 > end) throw new IOException("Truncated DQT");
            int pqTq = data[p++] & 0xFF;
            int pq = pqTq >> 4;
            int tq = pqTq & 0x0F;
            if (pq != 0 && pq != 1) throw new IOException("Bad DQT precision");
            int[] table = new int[64];
            for (int k = 0; k < 64; k++) {
                int value;
                if (pq == 0) {
                    if (p >= end) throw new IOException("Truncated DQT");
                    value = data[p++] & 0xFF;
                } else {
                    if (p + 1 >= end) throw new IOException("Truncated DQT");
                    value = ((data[p] & 0xFF) << 8) | (data[p + 1] & 0xFF);
                    p += 2;
                }
                table[ZIGZAG[k]] = value;
            }
            jpeg.quantTables.put(tq, table);
            jpeg.quantPrecision.put(tq, pq);
        }
    }

    private static void parseDht(byte[] data, int start, int end,
                                 Map<Integer, HuffTable> dc, Map<Integer, HuffTable> ac) throws IOException {
        int p = start;
        while (p < end) {
            if (p + 1 > end) throw new IOException("Truncated DHT");
            int tcTh = data[p++] & 0xFF;
            int tc = tcTh >> 4;
            int th = tcTh & 0x0F;
            if (tc > 1) throw new IOException("Bad DHT class");
            int[] bits = new int[17];
            int total = 0;
            for (int i = 1; i <= 16; i++) {
                if (p >= end) throw new IOException("Truncated DHT");
                bits[i] = data[p++] & 0xFF;
                total += bits[i];
            }
            if (p + total > end) throw new IOException("Truncated DHT values");
            int[] vals = new int[total];
            for (int i = 0; i < total; i++) vals[i] = data[p++] & 0xFF;
            HuffTable table = new HuffTable(bits, vals);
            if (tc == 0) dc.put(th, table);
            else ac.put(th, table);
        }
    }

    private static void parseSof(byte[] data, int start, int end, Jpeg jpeg) throws IOException {
        if (end - start < 6) throw new IOException("Truncated SOF");
        int precision = data[start] & 0xFF;
        if (precision != 8) throw new IOException("Unsupported sample precision");
        int height = ((data[start + 1] & 0xFF) << 8) | (data[start + 2] & 0xFF);
        int width = ((data[start + 3] & 0xFF) << 8) | (data[start + 4] & 0xFF);
        int count = data[start + 5] & 0xFF;
        if (count <= 0 || end - start < 6 + count * 3) throw new IOException("Bad SOF component count");
        if (width <= 0 || height <= 0) throw new IOException("Bad image size");
        Component[] comps = new Component[count];
        int maxH = 1;
        int maxV = 1;
        for (int i = 0; i < count; i++) {
            int p = start + 6 + i * 3;
            Component c = new Component();
            c.id = data[p] & 0xFF;
            int hv = data[p + 1] & 0xFF;
            c.h = hv >> 4;
            c.v = hv & 0x0F;
            c.tq = data[p + 2] & 0xFF;
            if (c.h < 1 || c.h > 4 || c.v < 1 || c.v > 4) throw new IOException("Bad sampling factor");
            if (c.h > maxH) maxH = c.h;
            if (c.v > maxV) maxV = c.v;
            comps[i] = c;
        }
        jpeg.width = width;
        jpeg.height = height;
        jpeg.precision = precision;
        jpeg.maxH = maxH;
        jpeg.maxV = maxV;
        jpeg.comps = comps;
    }

    private static Component[] parseSos(byte[] data, int start, int end, Jpeg jpeg,
                                        Map<Integer, HuffTable> dc, Map<Integer, HuffTable> ac) throws IOException {
        int ns = data[start] & 0xFF;
        if (ns <= 0 || end - start < 1 + ns * 2 + 3) throw new IOException("Bad SOS");
        if (ns != jpeg.comps.length) throw new IOException("Non-interleaved scan is not supported");
        int ss = data[start + 1 + ns * 2] & 0xFF;
        int se = data[start + 2 + ns * 2] & 0xFF;
        int ahAl = data[start + 3 + ns * 2] & 0xFF;
        if (ss != 0 || se != 63 || ahAl != 0) throw new IOException("Progressive scan is not supported");
        Component[] comps = jpeg.comps;
        for (int i = 0; i < ns; i++) {
            int p = start + 1 + i * 2;
            int id = data[p] & 0xFF;
            int tdTa = data[p + 1] & 0xFF;
            Component target = null;
            for (Component c : comps) {
                if (c.id == id) {
                    target = c;
                    break;
                }
            }
            if (target == null) throw new IOException("Unknown scan component");
            target.td = tdTa >> 4;
            target.ta = tdTa & 0x0F;
            if (!dc.containsKey(target.td) || !ac.containsKey(target.ta)) {
                throw new IOException("Missing Huffman table");
            }
        }
        // Attach the decode tables through temporary fields on the components.
        for (Component c : comps) {
            c.dcTable = dc.get(c.td);
            c.acTable = ac.get(c.ta);
        }
        return comps;
    }

    private static Decoded decode(Jpeg jpeg) throws IOException {
        int mcuW = 8 * jpeg.maxH;
        int mcuH = 8 * jpeg.maxV;
        int mcusX = (jpeg.width + mcuW - 1) / mcuW;
        int mcusY = (jpeg.height + mcuH - 1) / mcuH;
        Component[] comps = jpeg.comps;
        for (Component c : comps) {
            c.bxCount = mcusX * c.h;
            c.byCount = mcusY * c.v;
            c.blocks = new short[c.bxCount * c.byCount * 64];
        }
        BitReader reader = new BitReader(jpeg.data, jpeg.entropyStart);
        int[] dcPred = new int[comps.length];
        int totalMcus = mcusX * mcusY;
        for (int mcu = 0; mcu < totalMcus; mcu++) {
            if (jpeg.restartInterval > 0 && mcu > 0 && mcu % jpeg.restartInterval == 0) {
                reader.alignToByte();
                reader.skipRestart();
                Arrays.fill(dcPred, 0);
            }
            int mcuX = mcu % mcusX;
            int mcuY = mcu / mcusX;
            for (int ci = 0; ci < comps.length; ci++) {
                Component c = comps[ci];
                for (int v = 0; v < c.v; v++) {
                    for (int u = 0; u < c.h; u++) {
                        int bx = mcuX * c.h + u;
                        int by = mcuY * c.v + v;
                        int off = (by * c.bxCount + bx) * 64;
                        dcPred[ci] = decodeBlock(reader, c, c.blocks, off, dcPred[ci]);
                    }
                }
            }
        }
        Decoded decoded = new Decoded();
        decoded.scanOrder = new int[comps.length];
        for (int i = 0; i < comps.length; i++) decoded.scanOrder[i] = i;
        return decoded;
    }

    private static int decodeBlock(BitReader reader, Component c, short[] out, int off, int dcPred) throws IOException {
        int dcSize = c.dcTable.decode(reader);
        if (dcSize > 11) throw new IOException("Bad DC size");
        int diff = dcSize == 0 ? 0 : receiveExtend(reader, dcSize);
        dcPred += diff;
        out[off] = (short) dcPred;
        int k = 1;
        while (k < 64) {
            int rs = c.acTable.decode(reader);
            int run = rs >> 4;
            int size = rs & 0x0F;
            if (size == 0) {
                if (run == 15) {
                    k += 16;
                    continue;
                }
                break;
            }
            k += run;
            if (k >= 64) throw new IOException("Bad AC run");
            int value = receiveExtend(reader, size);
            out[off + ZIGZAG[k]] = (short) value;
            k++;
        }
        return dcPred;
    }

    private static int receiveExtend(BitReader reader, int size) throws IOException {
        if (size == 0) return 0;
        int v = reader.readBits(size);
        if (v < (1 << (size - 1))) v -= (1 << size) - 1;
        return v;
    }

    // ---------------------------------------------------------------------
    // Encoding
    // ---------------------------------------------------------------------

    private static byte[] encode(Jpeg jpeg, Component[] comps, int width, int height,
                                 boolean transposeQuant, int[] scanOrder) throws IOException {
        int maxH = 1;
        int maxV = 1;
        for (Component c : comps) {
            if (c.h > maxH) maxH = c.h;
            if (c.v > maxV) maxV = c.v;
        }
        int mcuW = 8 * maxH;
        int mcuH = 8 * maxV;
        int mcusX = (width + mcuW - 1) / mcuW;
        int mcusY = (height + mcuH - 1) / mcuH;

        ByteArrayOutputStream out = new ByteArrayOutputStream(jpeg.data.length);
        out.write(0xFF);
        out.write(0xD8);
        for (byte[] segment : jpeg.preserved) out.write(segment);

        // Quantization tables.
        for (Map.Entry<Integer, int[]> entry : jpeg.quantTables.entrySet()) {
            int id = entry.getKey();
            int[] natural = entry.getValue();
            int[] output = natural;
            if (transposeQuant) {
                output = new int[64];
                for (int v = 0; v < 8; v++) {
                    for (int u = 0; u < 8; u++) {
                        output[v * 8 + u] = natural[u * 8 + v];
                    }
                }
            }
            int pq = jpeg.quantPrecision.getOrDefault(id, 0);
            int len = 2 + 1 + 64 * (pq == 0 ? 1 : 2);
            writeMarker(out, 0xDB);
            writeU16(out, len);
            out.write((pq << 4) | id);
            for (int k = 0; k < 64; k++) {
                int value = output[ZIGZAG[k]];
                if (pq == 0) {
                    out.write(value & 0xFF);
                } else {
                    out.write((value >> 8) & 0xFF);
                    out.write(value & 0xFF);
                }
            }
        }

        // Frame header.
        writeMarker(out, 0xC0);
        writeU16(out, 8 + comps.length * 3);
        out.write(8);
        writeU16(out, height);
        writeU16(out, width);
        out.write(comps.length);
        for (Component c : comps) {
            out.write(c.id);
            out.write((c.h << 4) | c.v);
            out.write(c.tq);
        }

        // Standard Huffman tables for every used table id.
        HuffEncoder[] dcEnc = new HuffEncoder[4];
        HuffEncoder[] acEnc = new HuffEncoder[4];
        for (Component c : comps) {
            if (dcEnc[c.td] == null) dcEnc[c.td] = new HuffEncoder(STD_DC_BITS, STD_DC_VALS);
            if (acEnc[c.ta] == null) acEnc[c.ta] = new HuffEncoder(STD_AC_BITS, STD_AC_VALS);
        }
        for (int id = 0; id < 4; id++) {
            if (dcEnc[id] != null) writeDht(out, 0, id, STD_DC_BITS, STD_DC_VALS);
            if (acEnc[id] != null) writeDht(out, 1, id, STD_AC_BITS, STD_AC_VALS);
        }

        // Scan header.
        writeMarker(out, 0xDA);
        writeU16(out, 6 + comps.length * 2);
        out.write(comps.length);
        for (Component c : comps) {
            out.write(c.id);
            out.write((c.td << 4) | c.ta);
        }
        out.write(0);
        out.write(63);
        out.write(0);

        BitWriter writer = new BitWriter(out);
        int[] dcPred = new int[comps.length];
        int totalMcus = mcusX * mcusY;
        for (int mcu = 0; mcu < totalMcus; mcu++) {
            int mcuX = mcu % mcusX;
            int mcuY = mcu / mcusX;
            for (int ci = 0; ci < comps.length; ci++) {
                Component c = comps[ci];
                for (int v = 0; v < c.v; v++) {
                    for (int u = 0; u < c.h; u++) {
                        int bx = mcuX * c.h + u;
                        int by = mcuY * c.v + v;
                        int off = (by * c.bxCount + bx) * 64;
                        dcPred[ci] = encodeBlock(writer, c, c.blocks, off, dcPred[ci], dcEnc[c.td], acEnc[c.ta]);
                    }
                }
            }
        }
        writer.finish();
        out.write(0xFF);
        out.write(0xD9);
        return out.toByteArray();
    }

    private static int encodeBlock(BitWriter writer, Component c, short[] block, int off,
                                   int dcPred, HuffEncoder dcTable, HuffEncoder acTable) throws IOException {
        int dc = block[off];
        int diff = dc - dcPred;
        int cat = category(diff);
        dcTable.write(writer, cat);
        if (cat > 0) writer.writeBits(amplitudeBits(diff, cat), cat);
        int run = 0;
        for (int k = 1; k < 64; k++) {
            int value = block[off + ZIGZAG[k]];
            if (value == 0) {
                run++;
                continue;
            }
            while (run > 15) {
                acTable.write(writer, 0xF0);
                run -= 16;
            }
            int size = category(value);
            if (size > 10) throw new IOException("AC coefficient out of range");
            acTable.write(writer, (run << 4) | size);
            writer.writeBits(amplitudeBits(value, size), size);
            run = 0;
        }
        if (run > 0) acTable.write(writer, 0x00);
        return dc;
    }

    private static int category(int value) {
        int abs = value < 0 ? -value : value;
        int cat = 0;
        while (abs != 0) {
            abs >>= 1;
            cat++;
        }
        return cat;
    }

    private static int amplitudeBits(int value, int cat) {
        if (value >= 0) return value;
        return value + (1 << cat) - 1;
    }

    private static void writeDht(ByteArrayOutputStream out, int tc, int id, int[] bits, int[] vals) {
        writeMarker(out, 0xC4);
        writeU16(out, 2 + 1 + 16 + vals.length);
        out.write((tc << 4) | id);
        for (int i = 1; i <= 16; i++) out.write(bits[i]);
        for (int v : vals) out.write(v & 0xFF);
    }

    private static void writeMarker(ByteArrayOutputStream out, int marker) {
        out.write(0xFF);
        out.write(marker);
    }

    private static void writeU16(ByteArrayOutputStream out, int value) {
        out.write((value >> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    private static final class BitReader {
        private final byte[] data;
        private int pos;
        private int currentByte;
        private int bitsLeft;

        BitReader(byte[] data, int start) {
            this.data = data;
            this.pos = start;
        }

        int readBit() throws IOException {
            if (bitsLeft == 0) {
                currentByte = readDataByte();
                bitsLeft = 8;
            }
            bitsLeft--;
            return (currentByte >> bitsLeft) & 1;
        }

        int readBits(int count) throws IOException {
            int value = 0;
            for (int i = 0; i < count; i++) {
                value = (value << 1) | readBit();
            }
            return value;
        }

        private int readDataByte() throws IOException {
            if (pos >= data.length) throw new IOException("Truncated scan data");
            int b = data[pos++] & 0xFF;
            if (b == 0xFF) {
                if (pos >= data.length) throw new IOException("Truncated scan data");
                int next = data[pos++] & 0xFF;
                if (next == 0x00) return 0xFF;
                throw new IOException("Unexpected marker in scan data");
            }
            return b;
        }

        void alignToByte() {
            bitsLeft = 0;
        }

        void skipRestart() throws IOException {
            if (pos >= data.length || (data[pos] & 0xFF) != 0xFF) {
                throw new IOException("Missing restart marker");
            }
            while (pos < data.length && (data[pos] & 0xFF) == 0xFF) pos++;
            if (pos >= data.length) throw new IOException("Truncated restart marker");
            int marker = data[pos++] & 0xFF;
            if (marker < 0xD0 || marker > 0xD7) throw new IOException("Missing restart marker");
        }
    }

    private static final class BitWriter {
        private final ByteArrayOutputStream out;
        private int bitBuf;
        private int bitCount;

        BitWriter(ByteArrayOutputStream out) {
            this.out = out;
        }

        void writeBits(int value, int count) {
            for (int i = count - 1; i >= 0; i--) {
                bitBuf = (bitBuf << 1) | ((value >> i) & 1);
                bitCount++;
                if (bitCount == 8) {
                    out.write(bitBuf & 0xFF);
                    if ((bitBuf & 0xFF) == 0xFF) out.write(0x00);
                    bitBuf = 0;
                    bitCount = 0;
                }
            }
        }

        void finish() {
            if (bitCount > 0) {
                int pad = 8 - bitCount;
                bitBuf = (bitBuf << pad) | ((1 << pad) - 1);
                out.write(bitBuf & 0xFF);
                if ((bitBuf & 0xFF) == 0xFF) out.write(0x00);
                bitBuf = 0;
                bitCount = 0;
            }
        }
    }

    private static byte[] readFully(File file) throws IOException {
        try (InputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    private static void writeFully(File file, byte[] data) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(data);
        }
    }
}
