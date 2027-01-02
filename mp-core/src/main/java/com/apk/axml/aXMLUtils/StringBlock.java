package com.apk.axml.aXMLUtils;

import android.os.Build;

import androidx.annotation.RequiresApi;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

public class StringBlock {

    int[] m_styleOffsets;
    private int[] m_stringOffsets;
    private byte[] m_strings;
    private boolean m_isUTF8;
    private static final int CHUNK_TYPE = 0x001C0001;
    private static final int UTF8_FLAG = 0x00000100;

    public static StringBlock read(IntReader reader) throws IOException {
        int typeWord = reader.readInt();
        if (typeWord != CHUNK_TYPE) {
            throw new IOException(
                    "Expected chunk of type 0x" + Integer.toHexString(CHUNK_TYPE) +
                            ", read 0x" + Integer.toHexString(typeWord) + ".");
        }
        // The high half of the type word is the chunk's declared header size
        // (28 for a string pool). NPVM-style protectors inflate the declared
        // stringCount (e.g. 1097 for 203 real strings) while keeping the
        // strings at the declared stringsOffset, so trusting stringCount
        // sequentially reads the string bytes as offsets and every lookup
        // returns garbage or crashes. Derive the real count from the space
        // between the header/offset tables and stringsOffset instead.
        long headerSize = (typeWord >>> 16) & 0xFFFFL;
        if (headerSize < 28) {
            headerSize = 28;
        }
        int chunkSize = reader.readInt();
        int stringCount = reader.readInt();
        int styleOffsetCount = reader.readInt();
        int flags = reader.readInt();
        int stringsOffset = reader.readInt();
        int stylesOffset = reader.readInt();

        long declaredStrings = stringCount & 0xFFFFFFFFL;
        long declaredStyles = styleOffsetCount & 0xFFFFFFFFL;
        long stringsOffsetU = stringsOffset & 0xFFFFFFFFL;
        long chunkSizeU = chunkSize & 0xFFFFFFFFL;
        long stylesOffsetU = stylesOffset & 0xFFFFFFFFL;

        long effectiveCount = 0;
        long effectiveStyles = 0;
        if (stringsOffsetU >= headerSize) {
            long availEntries = (stringsOffsetU - headerSize) / 4;
            if (chunkSizeU >= headerSize) {
                availEntries = Math.min(availEntries, (chunkSizeU - headerSize) / 4);
            }
            effectiveCount = Math.min(declaredStrings, Math.max(0, availEntries - declaredStyles));
            effectiveStyles = Math.min(declaredStyles, availEntries - effectiveCount);
        }

        StringBlock block = new StringBlock();
        block.m_isUTF8 = (flags & UTF8_FLAG) != 0;
        block.m_stringOffsets = reader.readIntArray((int) effectiveCount);
        if (effectiveStyles != 0) {
            block.m_styleOffsets = reader.readIntArray((int) effectiveStyles);
        }
        // Seek to the declared strings start: bytes consumed in this chunk so
        // far are the 28 header bytes just read plus the offset tables. Any
        // gap (inflated count padding, a larger header, alignment) is skipped
        // rather than mistaken for string data.
        long consumed = 28 + (effectiveCount + effectiveStyles) * 4;
        long position = consumed;
        if (stringsOffsetU > consumed) {
            long skip = stringsOffsetU - consumed;
            reader.skip((int) Math.min(skip, Integer.MAX_VALUE));
            position = stringsOffsetU;
        }
        {
            long stringsEnd = stylesOffset == 0 ? chunkSizeU : stylesOffsetU;
            if (chunkSizeU != 0) {
                stringsEnd = Math.min(stringsEnd, chunkSizeU);
            }
            long size = (stringsOffsetU >= headerSize && stringsOffsetU <= chunkSizeU)
                    ? stringsEnd - stringsOffsetU : 0;
            if (size < 0) {
                size = 0;
            }
            block.m_strings = new byte[(int) Math.min(size, Integer.MAX_VALUE)];
            if (block.m_strings.length > 0) {
                reader.readFully(block.m_strings);
                position += block.m_strings.length;
            }
        }
        if (stylesOffset != 0 && chunkSizeU > position) {
            // Style bytes follow the strings; consume them so the stream is
            // positioned at the next chunk (previously they overwrote the
            // string bytes entirely).
            long skip = chunkSizeU - position;
            reader.skip((int) Math.min(skip, Integer.MAX_VALUE));
        }

        return block;
    }

    public boolean isUtf8() {
        return m_isUTF8;
    }

    public String getString(int index) {
        if (index < 0 || m_stringOffsets == null || index >= m_stringOffsets.length
                || m_strings == null) {
            return null;
        }
        int offset = m_stringOffsets[index];
        if (offset < 0 || offset >= m_strings.length) {
            return null;
        }
        int length;
        int[] val;
        if (m_isUTF8) {
            val = getUtf8(m_strings, offset);
            if (val == null) {
                return null;
            }
            offset = val[0];
        } else {
            val = getUtf16(m_strings, offset);
            if (val == null) {
                return null;
            }
            offset += val[0];
        }
        length = val[1];
        if (length < 0 || offset < 0 || (long) offset + length > m_strings.length) {
            return null;
        }
        return decodeString(offset, length);
    }

    @RequiresApi(api = Build.VERSION_CODES.KITKAT)
    private String decodeString(int offset, int length) {
        try {
            return (m_isUTF8 ? StandardCharsets.UTF_8.newDecoder() : StandardCharsets.UTF_16LE.newDecoder()).decode(
                    ByteBuffer.wrap(m_strings, offset, length)).toString();
        } catch (CharacterCodingException | RuntimeException e) {
            return null;
        }
    }

    private static int getShort(byte[] array, int offset) {
        return (array[offset + 1] & 0xff) << 8 | array[offset] & 0xff;
    }

    private static int[] getUtf8(byte[] array, int offset) {
        if (offset < 0 || offset >= array.length) {
            return null;
        }
        int val = array[offset];
        int length;
        if ((val & 0x80) != 0) {
            offset += 2;
        } else {
            offset += 1;
        }
        if (offset >= array.length) {
            return null;
        }
        val = array[offset];
        if ((val & 0x80) != 0) {
            offset += 2;
        } else {
            offset += 1;
        }
        if (offset < 0 || offset > array.length) {
            return null;
        }
        length = 0;
        while (offset + length < array.length && array[offset + length] != 0) {
            length++;
        }
        if (offset + length >= array.length) {
            // No NUL terminator inside the pool: truncated/corrupt entry.
            return null;
        }
        return new int[] {
                offset,
                length
        };
    }

    private static int[] getUtf16(byte[] array, int offset) {
        if (offset < 0 || offset + 2 > array.length) {
            return null;
        }
        int val = (array[offset + 1] & 0xff) << 8 | array[offset] & 0xff;
        if ((val & 0x8000) != 0) {
            if (offset + 4 > array.length) {
                return null;
            }
            int heigh = (array[offset + 3] & 0xFF) << 8;
            int low = (array[offset + 2] & 0xFF);
            long chars = (((long) (val & 0x7FFF)) << 16) | (heigh + low);
            if (chars > Integer.MAX_VALUE / 2) {
                return null;
            }
            return new int[]{4, (int) (chars * 2)};
        }
        return new int[] {
                2, val * 2
        };
    }

    public int find(String string) {
        if (string == null || m_stringOffsets == null || m_strings == null) {
            return -1;
        }
        for (int i=0; i!=m_stringOffsets.length; ++i) {
            int offset = m_stringOffsets[i];
            if (offset < 0 || offset + 2 > m_strings.length) {
                continue;
            }
            int length = getShort(m_strings, offset);
            int headerLength = 2;
            if ((length & 0x8000) != 0) {
                if (offset + 4 > m_strings.length) {
                    continue;
                }
                length = ((length & 0x7FFF) << 16) | getShort(m_strings, offset + 2);
                headerLength = 4;
            }
            if (length != string.length()) {
                continue;
            }
            int dataOffset = offset + headerLength;
            if (dataOffset < 0 || (long) dataOffset + (long) length * 2 > m_strings.length) {
                continue;
            }
            int j = 0;
            for (;j !=length; ++j) {
                if (string.charAt(j) != getShort(m_strings, dataOffset + j * 2)) {
                    break;
                }
            }
            if (j == length) {
                return i;
            }
        }
        return -1;
    }

    private StringBlock() {
    }

}
