package io.github.abdurazaaqmohammed.domain.apk.endpoints;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import io.github.abdu.domain.apk.endpoints.ArscStringPoolReader;

/** JVM fixture tests for the strict resources.arsc global string pool reader. */
public class ArscStringPoolReaderTest {

    private static final int TABLE_TYPE = 0x0002;
    private static final int STRING_POOL_TYPE = 0x0001;
    private static final int PACKAGE_TYPE = 0x0200;
    private static final int UTF8_FLAG = 0x00000100;
    private static final int TABLE_HEADER = 12;
    private static final int POOL_HEADER = 28;

    @Test
    public void readsUtf8PoolWithAsciiAndNonAscii() throws Exception {
        List<String> values = List.of(
                "https://api.example.com/v1/items",
                "你好, 世界",
                "😀 emoji",
                "");
        List<String> decoded = ArscStringPoolReader.read(
                table(pool(true, values.toArray(new String[0]))));
        assertEquals(values, decoded);
        assertThrows(UnsupportedOperationException.class, () -> decoded.add("x"));
    }

    @Test
    public void readsUtf16PoolWithSurrogatePairs() throws Exception {
        List<String> values = List.of(
                "https://nirnoi.com/somadhan/user",
                "API 端点",
                "😀 \uD83D\uDE00",
                "");
        assertEquals(values, ArscStringPoolReader.read(
                table(pool(false, values.toArray(new String[0])))));
    }

    @Test
    public void readsTwoByteLengthPrefixes() throws Exception {
        String longUtf8 = "a".repeat(150);
        String longUtf16 = "b".repeat(0x8000);
        assertEquals(List.of(longUtf8), ArscStringPoolReader.read(
                table(pool(true, longUtf8))));
        assertEquals(List.of(longUtf16), ArscStringPoolReader.read(
                table(pool(false, longUtf16))));
    }

    @Test
    public void readsEmptyPool() throws Exception {
        assertEquals(List.of(), ArscStringPoolReader.read(
                table(pool(true))));
        assertEquals(List.of(), ArscStringPoolReader.read(
                table(pool(false))));
    }

    @Test
    public void skipsUnknownChunksBeforeStringPool() throws Exception {
        byte[] unknown = new byte[8];
        putU16(unknown, 0, 0x7777);
        putU16(unknown, 2, 8);
        putU32(unknown, 4, 8);
        byte[] pool = pool(true, "/api/v1/users");
        byte[] body = concat(unknown, pool);
        assertEquals(List.of("/api/v1/users"), ArscStringPoolReader.read(
                tableChunks(body)));
    }

    @Test
    public void rejectsInvalidTableHeadersAndChunks() throws Exception {
        assertIo(null);
        assertIo(new byte[4]);
        byte[] valid = table(pool(true, "/api"));
        byte[] wrongType = valid.clone();
        putU16(wrongType, 0, 0x0003);
        assertIo(wrongType);
        byte[] shortHeader = valid.clone();
        putU16(shortHeader, 2, 8);
        assertIo(shortHeader);
        byte[] tooLong = valid.clone();
        putU32(tooLong, 4, valid.length + 1);
        assertIo(tooLong);
        byte[] noPool = tableChunks(new byte[0]);
        assertIo(noPool);
        byte[] badChunkSize = valid.clone();
        putU32(badChunkSize, TABLE_HEADER + 4, 4);
        assertIo(badChunkSize);
        byte[] chunkPastTable = valid.clone();
        putU32(chunkPastTable, TABLE_HEADER + 4, valid.length);
        assertIo(chunkPastTable);
    }

    @Test
    public void rejectsPackageBeforeGlobalPool() throws Exception {
        byte[] pkg = new byte[8];
        putU16(pkg, 0, PACKAGE_TYPE);
        putU16(pkg, 2, 8);
        putU32(pkg, 4, 8);
        assertIo(tableChunks(pkg));
    }

    @Test
    public void rejectsMalformedPoolHeadersAndRanges() throws Exception {
        byte[] valid = table(pool(true, "/api"));
        byte[] smallHeader = valid.clone();
        putU16(smallHeader, TABLE_HEADER + 2, 12);
        assertIo(smallHeader);

        byte[] stringsStartSmall = valid.clone();
        putU32(stringsStartSmall, TABLE_HEADER + 20, 20);
        assertIo(stringsStartSmall);

        byte[] stringsStartPastChunk = valid.clone();
        putU32(stringsStartPastChunk, TABLE_HEADER + 20, valid.length + 1);
        assertIo(stringsStartPastChunk);

        byte[] stylesStartSmall = valid.clone();
        putU32(stylesStartSmall, TABLE_HEADER + 24, 4);
        assertIo(stylesStartSmall);

        byte[] stylesStartPastChunk = valid.clone();
        putU32(stylesStartPastChunk, TABLE_HEADER + 24, valid.length);
        assertIo(stylesStartPastChunk);

        byte[] overlap = valid.clone();
        // One string offset table entry ends at offset 32; string data starts at 28.
        putU32(overlap, TABLE_HEADER + 20, POOL_HEADER);
        assertIo(overlap);

        byte[] hugeCount = valid.clone();
        putU32(hugeCount, TABLE_HEADER + 8, 0x7fffffff);
        assertIo(hugeCount);
    }

    @Test
    public void rejectsStringOffsetsOutsidePoolData() throws Exception {
        byte[] valid = table(pool(true, "/api"));
        byte[] pastEnd = valid.clone();
        putU32(pastEnd, TABLE_HEADER + POOL_HEADER, 0xfffffff0L);
        assertIo(pastEnd);

        byte[] atEnd = valid.clone();
        int chunkSize = (int) readU32(valid, TABLE_HEADER + 4);
        putU32(atEnd, TABLE_HEADER + POOL_HEADER, chunkSize);
        assertIo(atEnd);
    }

    @Test
    public void rejectsTruncatedUtf8Strings() throws Exception {
        // Missing byte-length prefix after the character-length prefix.
        assertIo(table(rawPool(true, 1, new byte[]{0x01})));
        // Declared two bytes, only one present.
        assertIo(table(rawPool(true, 1, new byte[]{0x01, 0x02, 'a'})));
        // High-bit character length prefix missing its second byte.
        assertIo(table(rawPool(true, 1, new byte[]{(byte) 0x80})));
        // High-bit byte length prefix missing its second byte.
        assertIo(table(rawPool(true, 1, new byte[]{0x01, (byte) 0x80})));
    }

    @Test
    public void rejectsInvalidUtf8Bytes() throws Exception {
        assertIo(table(rawPool(true, 1, new byte[]{0x01, 0x01, (byte) 0xff})));
        assertIo(table(rawPool(true, 1,
                new byte[]{0x01, 0x02, (byte) 0xc3, 0x28})));
    }

    @Test
    public void rejectsTruncatedAndInvalidUtf16Strings() throws Exception {
        // Odd one-byte length prefix.
        assertIo(table(rawPool(false, 1, new byte[]{0x01})));
        // Declares one code unit but has no data bytes.
        assertIo(table(rawPool(false, 1, new byte[]{0x01, 0x00})));
        // High-bit long length prefix missing its second word.
        assertIo(table(rawPool(false, 1, new byte[]{0x00, (byte) 0x80})));
        // Long length declares data that is not present.
        assertIo(table(rawPool(false, 1,
                new byte[]{0x00, (byte) 0x80, 0x02, 0x00, 0x41, 0x00})));
        // Unpaired high surrogate.
        assertIo(table(rawPool(false, 1,
                new byte[]{0x01, 0x00, 0x00, (byte) 0xD8})));
    }

    private static void assertIo(byte[] data) {
        assertThrows(IOException.class, () -> ArscStringPoolReader.read(data));
    }

    private static byte[] table(byte[] poolChunk) {
        return tableChunks(poolChunk);
    }

    private static byte[] tableChunks(byte[] chunks) {
        byte[] out = new byte[TABLE_HEADER + chunks.length];
        putU16(out, 0, TABLE_TYPE);
        putU16(out, 2, TABLE_HEADER);
        putU32(out, 4, out.length);
        putU32(out, 8, 0);
        System.arraycopy(chunks, 0, out, TABLE_HEADER, chunks.length);
        return out;
    }

    private static byte[] pool(boolean utf8, String... strings) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] offsets = new int[strings.length];
        for (int i = 0; i < strings.length; i++) {
            offsets[i] = data.size();
            if (utf8) writeUtf8(data, strings[i]);
            else writeUtf16(data, strings[i]);
        }
        byte[] stringData = data.toByteArray();
        int chunkSize = POOL_HEADER + strings.length * 4 + stringData.length;
        byte[] chunk = new byte[chunkSize];
        putU16(chunk, 0, STRING_POOL_TYPE);
        putU16(chunk, 2, POOL_HEADER);
        putU32(chunk, 4, chunkSize);
        putU32(chunk, 8, strings.length);
        putU32(chunk, 12, 0);
        putU32(chunk, 16, utf8 ? UTF8_FLAG : 0);
        putU32(chunk, 20, POOL_HEADER + strings.length * 4);
        putU32(chunk, 24, 0);
        for (int i = 0; i < offsets.length; i++) {
            putU32(chunk, POOL_HEADER + i * 4, offsets[i]);
        }
        System.arraycopy(stringData, 0, chunk, POOL_HEADER + strings.length * 4,
                stringData.length);
        return chunk;
    }

    private static byte[] rawPool(boolean utf8, int stringCount, byte[] data) {
        int chunkSize = POOL_HEADER + stringCount * 4 + data.length;
        byte[] chunk = new byte[chunkSize];
        putU16(chunk, 0, STRING_POOL_TYPE);
        putU16(chunk, 2, POOL_HEADER);
        putU32(chunk, 4, chunkSize);
        putU32(chunk, 8, stringCount);
        putU32(chunk, 12, 0);
        putU32(chunk, 16, utf8 ? UTF8_FLAG : 0);
        putU32(chunk, 20, POOL_HEADER + stringCount * 4);
        putU32(chunk, 24, 0);
        System.arraycopy(data, 0, chunk, POOL_HEADER + stringCount * 4, data.length);
        return chunk;
    }

    private static void writeUtf8(ByteArrayOutputStream out, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeLength(out, value.length());
        writeLength(out, bytes.length);
        out.writeBytes(bytes);
    }

    private static void writeLength(ByteArrayOutputStream out, int length) {
        if (length > 0x7f) {
            out.write(((length >> 8) & 0x7f) | 0x80);
            out.write(length & 0xff);
        } else {
            out.write(length);
        }
    }

    private static void writeUtf16(ByteArrayOutputStream out, String value) {
        int length = value.length();
        if (length > 0x7fff) {
            int first = 0x8000 | (length >>> 16);
            out.write(first & 0xff);
            out.write((first >>> 8) & 0xff);
            out.write(length & 0xff);
            out.write((length >>> 8) & 0xff);
        } else {
            out.write(length & 0xff);
            out.write((length >>> 8) & 0xff);
        }
        out.writeBytes(value.getBytes(StandardCharsets.UTF_16LE));
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] out = new byte[first.length + second.length];
        System.arraycopy(first, 0, out, 0, first.length);
        System.arraycopy(second, 0, out, first.length, second.length);
        return out;
    }

    private static void putU16(byte[] data, int offset, int value) {
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
                .putShort(offset, (short) value);
    }

    private static void putU32(byte[] data, int offset, long value) {
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(offset, (int) value);
    }

    private static long readU32(byte[] data, int offset) {
        return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
                .getInt(offset) & 0xffffffffL;
    }
}
