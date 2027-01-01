package io.github.abdurazaaqmohammed.domain.apk.endpoints;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Strict pure-Java reader for the global string pool of an APK's
 * {@code resources.arsc}. Supports both UTF-8 and UTF-16LE pools.
 */
public final class ArscStringPoolReader {

    private static final int RES_STRING_POOL_TYPE = 0x0001;
    private static final int RES_TABLE_TYPE = 0x0002;
    private static final int RES_TABLE_PACKAGE_TYPE = 0x0200;
    private static final int UTF8_FLAG = 0x00000100;

    private ArscStringPoolReader() {
    }

    public static List<String> read(byte[] data) throws IOException {
        if (data == null || data.length < 12) {
            throw new IOException("resources.arsc is too short");
        }
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int tableType = u16(buf, 0);
        int tableHeaderSize = u16(buf, 2);
        long tableSize = u32(buf, 4);
        if (tableType != RES_TABLE_TYPE) {
            throw new IOException("Not a resources.arsc table (type=0x"
                    + Integer.toHexString(tableType) + ")");
        }
        if (tableHeaderSize < 12 || tableSize < tableHeaderSize || tableSize > data.length) {
            throw new IOException("Invalid resources.arsc table header");
        }
        long pos = tableHeaderSize;
        while (pos + 8 <= tableSize) {
            int chunkType = u16(buf, (int) pos);
            int headerSize = u16(buf, (int) pos + 2);
            long chunkSize = u32(buf, (int) pos + 4);
            if (headerSize < 8 || chunkSize < headerSize || pos + chunkSize > tableSize) {
                throw new IOException("Malformed resources.arsc chunk at offset " + pos);
            }
            if (chunkType == RES_STRING_POOL_TYPE) {
                return parseStringPool(buf, (int) pos, headerSize, chunkSize);
            }
            if (chunkType == RES_TABLE_PACKAGE_TYPE) {
                throw new IOException("resources.arsc has no global string pool before package");
            }
            pos += chunkSize;
        }
        throw new IOException("resources.arsc has no global string pool");
    }

    private static List<String> parseStringPool(
            ByteBuffer buf, int chunkStart, int headerSize, long chunkSize) throws IOException {
        if (headerSize < 28) throw new IOException("String pool header is too small");
        int stringCount = checkedCount(u32(buf, chunkStart + 8), "stringCount");
        int styleCount = checkedCount(u32(buf, chunkStart + 12), "styleCount");
        long flags = u32(buf, chunkStart + 16);
        long stringsStart = u32(buf, chunkStart + 20);
        long stylesStart = u32(buf, chunkStart + 24);
        long chunkEnd = chunkStart + chunkSize;
        if (stringsStart < headerSize || stringsStart > chunkSize) {
            throw new IOException("Invalid string pool stringsStart");
        }
        if (stylesStart != 0 && (stylesStart < stringsStart || stylesStart > chunkSize)) {
            throw new IOException("Invalid string pool stylesStart");
        }
        long offsetTableStart = chunkStart + headerSize;
        long offsetTableEnd = offsetTableStart + ((long) stringCount + styleCount) * 4L;
        if (offsetTableStart + (long) stringCount * 4L > chunkEnd || offsetTableEnd > chunkEnd) {
            throw new IOException("String pool offset table exceeds chunk");
        }
        if (offsetTableEnd > chunkStart + stringsStart) {
            throw new IOException("String pool data overlaps the offset table");
        }
        long stringsAbsoluteStartLong = (long) chunkStart + stringsStart;
        long stringsEnd = stylesStart == 0 ? chunkEnd : chunkStart + stylesStart;
        if (stringsEnd > chunkEnd || stringsAbsoluteStartLong > stringsEnd
                || stringsAbsoluteStartLong > Integer.MAX_VALUE) {
            throw new IOException("Invalid string pool data range");
        }
        int stringsAbsoluteStart = (int) stringsAbsoluteStartLong;
        int stringsEndInt = (int) stringsEnd;
        boolean utf8 = (flags & UTF8_FLAG) != 0;

        List<String> result = new ArrayList<>(Math.min(stringCount, 4096));
        for (int i = 0; i < stringCount; i++) {
            long offsetValue = u32(buf, (int) (offsetTableStart + (long) i * 4L));
            if (offsetValue > Integer.MAX_VALUE) {
                throw new IOException("String offset is too large");
            }
            long startLong = (long) stringsAbsoluteStart + offsetValue;
            if (startLong < stringsAbsoluteStart || startLong >= stringsEndInt) {
                throw new IOException("String offset outside pool at index " + i);
            }
            int start = (int) startLong;
            String value = utf8
                    ? decodeUtf8(buf, start, stringsEndInt)
                    : decodeUtf16(buf, start, stringsEndInt);
            result.add(value);
        }
        return Collections.unmodifiableList(result);
    }

    private static String decodeUtf8(ByteBuffer buf, int start, int end) throws IOException {
        int pos = start;
        if (pos >= end) throw new IOException("Truncated UTF-8 string length");
        int first = buf.get(pos) & 0xff;
        if ((first & 0x80) == 0) {
            pos++;
        } else {
            if (pos + 1 >= end) throw new IOException("Truncated UTF-8 string length");
            pos += 2;
        }
        if (pos >= end) throw new IOException("Truncated UTF-8 byte length");
        int b0 = buf.get(pos) & 0xff;
        int byteLen;
        if ((b0 & 0x80) == 0) {
            byteLen = b0;
            pos++;
        } else {
            if (pos + 1 >= end) throw new IOException("Truncated UTF-8 byte length");
            byteLen = ((b0 & 0x7f) << 8) | (buf.get(pos + 1) & 0xff);
            pos += 2;
        }
        if ((long) pos + byteLen > end) throw new IOException("UTF-8 string exceeds pool data");
        return decodeStrict(buf, pos, byteLen, StandardCharsets.UTF_8);
    }

    private static String decodeUtf16(ByteBuffer buf, int start, int end) throws IOException {
        if (start + 2 > end) throw new IOException("Truncated UTF-16 length");
        int first = u16(buf, start);
        int pos = start + 2;
        long charLength = first;
        if ((first & 0x8000) != 0) {
            if (pos + 2 > end) throw new IOException("Truncated long UTF-16 length");
            charLength = ((long) (first & 0x7fff) << 16) | u16(buf, pos);
            pos += 2;
        }
        long byteLength = charLength * 2L;
        if (byteLength > Integer.MAX_VALUE || (long) pos + byteLength > end) {
            throw new IOException("UTF-16 string exceeds pool data");
        }
        return decodeStrict(buf, pos, (int) byteLength, StandardCharsets.UTF_16LE);
    }

    private static String decodeStrict(
            ByteBuffer buf, int offset, int length, java.nio.charset.Charset charset)
            throws IOException {
        CharsetDecoder decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        ByteBuffer slice = buf.duplicate();
        slice.position(offset);
        slice.limit(offset + length);
        try {
            return decoder.decode(slice).toString();
        } catch (CharacterCodingException e) {
            throw new IOException("Invalid string encoding in resources.arsc", e);
        }
    }

    private static int checkedCount(long value, String name) throws IOException {
        if (value > Integer.MAX_VALUE) throw new IOException(name + " is too large");
        return (int) value;
    }

    private static int u16(ByteBuffer buf, int offset) throws IOException {
        if (offset < 0 || offset + 2 > buf.limit()) throw new IOException("Truncated resources.arsc");
        return buf.getShort(offset) & 0xffff;
    }

    private static long u32(ByteBuffer buf, int offset) throws IOException {
        if (offset < 0 || offset + 4 > buf.limit()) throw new IOException("Truncated resources.arsc");
        return buf.getInt(offset) & 0xffffffffL;
    }
}
