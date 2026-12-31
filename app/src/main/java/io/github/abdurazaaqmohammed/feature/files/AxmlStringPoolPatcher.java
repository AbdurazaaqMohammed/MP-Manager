package io.github.abdurazaaqmohammed.feature.files;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.domain.files.AxmlReplaceMode;
import io.github.abdurazaaqmohammed.domain.files.AxmlValueParseRules;
import io.github.abdurazaaqmohammed.util.io.BatchTextReplaceEngine;

/**
 * In-place editor for Android binary XML. Instead of decoding a document to
 * text and re-encoding it (seconds per file on large resource tables), this
 * rebuilds only the string-pool chunk and patches typed attribute payloads.
 * Every other byte of the document is preserved.
 *
 * <p>The string pool is re-encoded rather than byte-padded, so replacements
 * may change length. Chunk sizes and the document size are updated and the
 * rest of the chunk sequence is shifted intact. Resource entries, element
 * trees and style spans are never re-serialized, so the result stays
 * structurally identical to the input.
 */
public final class AxmlStringPoolPatcher {

    private static final int CHUNK_STRING_POOL = 0x0001;
    private static final int CHUNK_XML = 0x0003;
    private static final int CHUNK_START_ELEMENT = 0x0102;
    private static final int FLAG_UTF8 = 0x00000100;
    private static final int TYPE_REFERENCE = 0x01;
    private static final int TYPE_ATTRIBUTE = 0x02;
    private static final int TYPE_COLOR_MIN = 0x1c;
    private static final int TYPE_COLOR_MAX = 0x1f;
    static final int MAX_DOC_BYTES = 16 * 1024 * 1024;

    private AxmlStringPoolPatcher() {
    }

    public record Result(byte[] bytes, int replacements) {
        public boolean changed() {
            return replacements > 0;
        }
    }

    public static boolean isBinary(byte[] doc) {
        return doc != null && doc.length >= 8
                && u16(doc, 0) == CHUNK_XML && u16(doc, 2) >= 8;
    }

    /**
     * @return patched document, or null when the input is not a binary XML or
     * the pool cannot be parsed safely
     */
    public static Result replace(byte[] doc, AxmlReplaceMode mode,
            String find, String replacement, boolean regex, boolean matchCase) {
        if (!isBinary(doc) || doc.length > MAX_DOC_BYTES) return null;
        int pool = findStringPool(doc);
        if (pool < 0) return null;

        int poolSize = u32(doc, pool + 4);
        int headerSize = u16(doc, pool + 2);
        int stringCount = u32(doc, pool + 8);
        int styleCount = u32(doc, pool + 12);
        int flags = u32(doc, pool + 16);
        int stringsStart = u32(doc, pool + 20);
        int stylesStart = u32(doc, pool + 24);
        if (headerSize < 28 || stringCount < 0 || pool + poolSize > doc.length
                || headerSize + (long) stringCount * 4 + (long) styleCount * 4 > poolSize) {
            return null;
        }
        boolean utf8 = (flags & FLAG_UTF8) != 0;

        int offsetsBase = pool + headerSize;
        int[] offsets = new int[stringCount];
        for (int i = 0; i < stringCount; i++) offsets[i] = u32(doc, offsetsBase + i * 4);

        int dataEnd = (stylesStart > 0 && stylesStart <= poolSize ? stylesStart : poolSize)
                - stringsStart;
        if (dataEnd < 0) return null;
        // Boundaries must be the distinct offsets: a repeated offset is a
        // second index into the same inline entry, so the next boundary for
        // it is the next distinct offset, never the duplicate itself.
        TreeSet<Integer> distinctOffsets = new TreeSet<>();
        for (int offset : offsets) distinctOffsets.add(offset);
        List<Integer> boundaries = new ArrayList<>(distinctOffsets);

        Pattern pattern = null;
        String normFind = null;
        if (regex) {
            try {
                pattern = BatchTextReplaceEngine.buildPattern(find, true, matchCase);
            } catch (Exception e) {
                return null;
            }
        } else {
            normFind = matchCase ? find : find.toLowerCase(Locale.ROOT);
        }
        long targetId = mode == AxmlReplaceMode.RES_ID
                ? valueOrZero(AxmlValueParseRules.parseResourceId(find)) : -1;
        Integer targetColor = mode == AxmlReplaceMode.COLOR
                ? AxmlValueParseRules.parseColor(find) : null;

        List<byte[]> entries = new ArrayList<>(stringCount);
        // Duplicate offsets are indices into one inline entry. Parse and
        // transform each distinct offset once; every index sharing it reuses
        // the same entry bytes (verbatim when untouched), so duplicates can
        // neither truncate each other nor diverge.
        Map<Integer, byte[]> entryByOffset = new LinkedHashMap<>();
        int replacements = 0;
        for (int i = 0; i < stringCount; i++) {
            byte[] shared = entryByOffset.get(offsets[i]);
            if (shared != null) {
                entries.add(shared);
                continue;
            }
            byte[] entry;
            int relativeEnd = nextBoundary(boundaries, offsets[i], dataEnd);
            if (relativeEnd <= offsets[i]) {
                entry = new byte[0];
                entryByOffset.put(offsets[i], entry);
                entries.add(entry);
                continue;
            }
            int start = stringsStart + offsets[i];
            int end = stringsStart + relativeEnd;
            if (start < 0 || end > poolSize) {
                entry = new byte[0];
                entryByOffset.put(offsets[i], entry);
                entries.add(entry);
                continue;
            }
            String value;
            try {
                value = utf8 ? decodeUtf8(doc, pool + start, pool + end)
                        : decodeUtf16(doc, pool + start, pool + end);
            } catch (Exception e) {
                return null;
            }
            String replaced = replaceString(value, mode, find, replacement, matchCase,
                    pattern, normFind, targetId, targetColor);
            if (replaced != null && !replaced.equals(value)) {
                replacements++;
                entry = utf8 ? encodeUtf8(replaced) : encodeUtf16(replaced);
            } else {
                // Reuse the original bytes verbatim so untouched strings keep
                // their exact encoding, including non-MUTF-8 edge cases.
                entry = new byte[end - start];
                System.arraycopy(doc, pool + start, entry, 0, entry.length);
            }
            entryByOffset.put(offsets[i], entry);
            entries.add(entry);
        }

        byte[] newPool = buildPool(doc, pool, headerSize, stringCount, styleCount,
                flags, stringsStart, stylesStart, poolSize, entries, utf8);
        if (newPool == null) return null;

        int delta = newPool.length - poolSize;
        byte[] out = new byte[doc.length + delta];
        System.arraycopy(doc, 0, out, 0, pool);
        System.arraycopy(newPool, 0, out, pool, newPool.length);
        System.arraycopy(doc, pool + poolSize, out, pool + newPool.length,
                doc.length - pool - poolSize);
        writeU32(out, 4, out.length);
        replacements += patchTypedAttributes(out, mode, targetId, targetColor, replacement);

        if (replacements == 0) return new Result(doc, 0);
        return new Result(out, replacements);
    }

    // ------------------------------------------------------------- transforms

    private static String replaceString(String value, AxmlReplaceMode mode,
            String find, String replacement, boolean matchCase, Pattern pattern,
            String normFind, long targetId, Integer targetColor) {
        switch (mode) {
            case TEXT:
                return replaceText(value, find, replacement, matchCase, pattern, normFind);
            case STRING:
                return matchesWhole(value, find, matchCase, pattern, normFind)
                        ? replacement : null;
            case RES_ID: {
                Long id = AxmlValueParseRules.parseResourceId(value);
                if (id != null && id == targetId) {
                    String prefix = value.trim().startsWith("?") ? "?"
                            : value.trim().startsWith("@") ? "@" : "";
                    return prefix + replacement.trim().replace("@", "").replace("?", "");
                }
                return null;
            }
            case COLOR: {
                Integer color = AxmlValueParseRules.parseColor(value);
                if (color != null && color.equals(targetColor)) return replacement;
                return null;
            }
            default:
                return null;
        }
    }

    private static String replaceText(String value, String find, String replacement,
            boolean matchCase, Pattern pattern, String normFind) {
        if (pattern != null) {
            Matcher m = pattern.matcher(value);
            if (!m.find()) return null;
            String replaced = pattern.matcher(value).replaceAll(replacement);
            return replaced.equals(value) ? null : replaced;
        }
        if (matchCase) {
            if (!value.contains(find)) return null;
            return value.replace(find, replacement);
        }
        String lower = value.toLowerCase(Locale.ROOT);
        int at = lower.indexOf(normFind);
        if (at < 0) return null;
        StringBuilder out = new StringBuilder(value.length());
        int cursor = 0;
        while (at >= 0) {
            out.append(value, cursor, at).append(replacement);
            cursor = at + find.length();
            at = lower.indexOf(normFind, cursor);
        }
        out.append(value, cursor, value.length());
        return out.toString();
    }

    private static boolean matchesWhole(String value, String find, boolean matchCase,
            Pattern pattern, String normFind) {
        if (pattern != null) return pattern.matcher(value).matches();
        return matchCase ? value.equals(find) : value.equalsIgnoreCase(find);
    }

    // ---------------------------------------------------------- typed values

    private static int patchTypedAttributes(byte[] doc, AxmlReplaceMode mode,
            long targetId, Integer targetColor, String replacementText) {
        if (mode != AxmlReplaceMode.RES_ID && mode != AxmlReplaceMode.COLOR) {
            return 0;
        }
        int limit = Math.min(u32(doc, 4), doc.length);
        int replaced = 0;
        int pos = 8;
        while (pos + 8 <= limit) {
            int type = u16(doc, pos);
            int size = u32(doc, pos + 4);
            if (size < 8 || pos + size > limit) break;
            if (type == CHUNK_START_ELEMENT) {
                int attrStart = u16(doc, pos + 24);
                int attrSize = u16(doc, pos + 26);
                int attrCount = u16(doc, pos + 28);
                if (attrSize >= 20) {
                    int base = pos + 16 + attrStart;
                    for (int i = 0; i < attrCount; i++) {
                        int off = base + i * attrSize;
                        if (off + 20 > pos + size) break;
                        int dataType = doc[off + 15] & 0xff;
                        int data = u32(doc, off + 16);
                        if (mode == AxmlReplaceMode.RES_ID) {
                            boolean ref = dataType == TYPE_REFERENCE || dataType == TYPE_ATTRIBUTE;
                            if (!ref || (data & 0xffffffffL) != targetId) continue;
                            writeU32(doc, off + 16,
                                    (int) valueOrZero(AxmlValueParseRules.parseResourceId(replacementText)));
                            replaced++;
                        } else {
                            if (dataType < TYPE_COLOR_MIN || dataType > TYPE_COLOR_MAX) continue;
                            if (data != (targetColor == null ? 0 : targetColor)) continue;
                            Integer next = AxmlValueParseRules.parseColor(replacementText);
                            if (next == null) continue;
                            writeU32(doc, off + 16, next);
                            doc[off + 15] = (byte) TYPE_COLOR_MIN;
                            replaced++;
                        }
                    }
                }
            }
            pos += size;
        }
        return replaced;
    }

    // ------------------------------------------------------------- pool build

    private static byte[] buildPool(byte[] doc, int pool, int headerSize, int stringCount,
            int styleCount, int flags, int stringsStart, int stylesStart, int poolSize,
            List<byte[]> entries, boolean utf8) {
        int offsetTable = headerSize + (stringCount + styleCount) * 4;
        int[] newOffsets = new int[stringCount];
        // Indices that shared one source entry (same byte[] instance from
        // replace()) keep sharing one inline entry in the rebuilt pool.
        Map<byte[], Integer> offsetByEntry = new IdentityHashMap<>();
        int dataLength = 0;
        for (int i = 0; i < stringCount; i++) {
            Integer known = offsetByEntry.get(entries.get(i));
            if (known != null) {
                newOffsets[i] = known;
            } else {
                newOffsets[i] = dataLength;
                offsetByEntry.put(entries.get(i), dataLength);
                dataLength += entries.get(i).length;
            }
        }
        int newStylesStart = 0;
        byte[] styleData = null;
        if (styleCount > 0 && stylesStart > 0 && stylesStart <= poolSize) {
            styleData = new byte[poolSize - stylesStart];
            System.arraycopy(doc, pool + stylesStart, styleData, 0, styleData.length);
            newStylesStart = offsetTable + dataLength;
        }
        long total = offsetTable + (long) dataLength + (styleData != null ? styleData.length : 0);
        int padded = (int) ((total + 3) & ~3L);
        if (padded <= 0 || padded > MAX_DOC_BYTES * 2) return null;

        byte[] poolBytes = new byte[padded];
        System.arraycopy(doc, pool, poolBytes, 0, headerSize);
        writeU32(poolBytes, 4, padded);
        writeU32(poolBytes, 8, stringCount);
        writeU32(poolBytes, 12, styleCount);
        writeU32(poolBytes, 16, flags);
        writeU32(poolBytes, 20, offsetTable);
        writeU32(poolBytes, 24, newStylesStart);
        int cursor = headerSize;
        for (int i = 0; i < stringCount; i++) {
            writeU32(poolBytes, cursor, newOffsets[i]);
            cursor += 4;
        }
        for (int i = 0; i < styleCount; i++) {
            if (stylesStart <= 0 || stylesStart + 4 * i + 4 > poolSize) return null;
            writeU32(poolBytes, cursor, u32(doc, pool + headerSize + stringCount * 4 + i * 4));
            cursor += 4;
        }
        int dataAt = offsetTable;
        Map<byte[], Boolean> written = new IdentityHashMap<>();
        for (byte[] entry : entries) {
            if (written.put(entry, Boolean.TRUE) != null) continue;
            System.arraycopy(entry, 0, poolBytes, dataAt, entry.length);
            dataAt += entry.length;
        }
        if (styleData != null) {
            // Style offsets are relative to stylesStart, so the original table
            // stays valid as long as the style block itself is unchanged.
            System.arraycopy(styleData, 0, poolBytes, newStylesStart, styleData.length);
        }
        return poolBytes;
    }

    // -------------------------------------------------------------- encoding

    private static String decodeUtf8(byte[] data, int from, int to) {
        int pos = from;
        int len = data[pos++] & 0xff;
        if ((len & 0x80) != 0) len = ((len & 0x7f) << 8) | (data[pos++] & 0xff);
        int byteLen = data[pos++] & 0xff;
        if ((byteLen & 0x80) != 0) byteLen = ((byteLen & 0x7f) << 8) | (data[pos++] & 0xff);
        if (byteLen < 0 || pos + byteLen > to) throw new IllegalArgumentException("bad utf8 pool entry");
        StringBuilder sb = new StringBuilder(byteLen);
        int end = pos + byteLen;
        while (pos < end) {
            int a = data[pos++] & 0xff;
            if (a < 0x80) {
                sb.append((char) a);
            } else if ((a & 0xe0) == 0xc0) {
                int b = data[pos++] & 0xff;
                sb.append((char) (((a & 0x1f) << 6) | (b & 0x3f)));
            } else if ((a & 0xf0) == 0xe0) {
                int b = data[pos++] & 0xff;
                int c = data[pos++] & 0xff;
                sb.append((char) (((a & 0x0f) << 12) | ((b & 0x3f) << 6) | (c & 0x3f)));
            } else {
                throw new IllegalArgumentException("bad utf8 lead byte");
            }
        }
        return sb.toString();
    }

    private static String decodeUtf16(byte[] data, int from, int to) {
        // Android UTF-16 pool lengths >= 0x8000 use two units: the first
        // carries flag 0x8000 plus the high bits, the second the low bits.
        int first = u16(data, from);
        int len;
        int pos;
        if ((first & 0x8000) != 0) {
            if (from + 4 > to) throw new IllegalArgumentException("bad utf16 pool entry");
            len = ((first & 0x7fff) << 16) | u16(data, from + 2);
            pos = from + 4;
        } else {
            len = first;
            pos = from + 2;
        }
        if (len < 0 || pos + (long) len * 2 > to) {
            len = Math.max(0, (to - pos) / 2);
        }
        char[] chars = new char[len];
        for (int i = 0; i < len; i++) {
            chars[i] = (char) u16(data, pos);
            pos += 2;
        }
        return new String(chars);
    }

    /** Android stores modified UTF-8: surrogate pairs are encoded as two 3-byte units. */
    private static byte[] encodeUtf8(String value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(value.length() * 3 + 4);
        int byteLen = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 0x01 && c <= 0x7f) {
                out.write(c);
                byteLen++;
            } else if (c <= 0x7ff) {
                out.write(0xc0 | (c >> 6));
                out.write(0x80 | (c & 0x3f));
                byteLen += 2;
            } else {
                out.write(0xe0 | (c >> 12));
                out.write(0x80 | ((c >> 6) & 0x3f));
                out.write(0x80 | (c & 0x3f));
                byteLen += 3;
            }
        }
        if (value.length() > 0x7fff || byteLen > 0x7fff) {
            throw new IllegalArgumentException("string too long for utf8 pool");
        }
        byte[] data = out.toByteArray();
        ByteArrayOutputStream entry = new ByteArrayOutputStream(data.length + 6);
        writeLength(entry, value.length());
        writeLength(entry, byteLen);
        entry.write(data, 0, data.length);
        entry.write(0);
        return entry.toByteArray();
    }

    private static byte[] encodeUtf16(String value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(value.length() * 2 + 4);
        writeLength16(out, value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            out.write(c & 0xff);
            out.write((c >> 8) & 0xff);
        }
        out.write(0);
        out.write(0);
        return out.toByteArray();
    }

    private static void writeLength(ByteArrayOutputStream out, int len) {
        if (len < 0x80) {
            out.write(len);
        } else {
            out.write(0x80 | (len >> 8));
            out.write(len & 0xff);
        }
    }

    private static void writeLength16(ByteArrayOutputStream out, int len) {
        if (len >= 0x8000) {
            int high = 0x8000 | (len >> 16);
            out.write(high & 0xff);
            out.write((high >> 8) & 0xff);
        }
        out.write(len & 0xff);
        out.write((len >> 8) & 0xff);
    }

    // ---------------------------------------------------------------- helpers

    private static int findStringPool(byte[] doc) {
        int pos = 8;
        int limit = Math.min(doc.length, u32(doc, 4));
        while (pos + 8 <= limit) {
            int type = u16(doc, pos);
            if (type == CHUNK_STRING_POOL) return pos;
            int size = u32(doc, pos + 4);
            if (size < 8) return -1;
            pos += size;
        }
        return -1;
    }

    private static int nextBoundary(List<Integer> sorted, int offset, int dataEnd) {
        int idx = java.util.Collections.binarySearch(sorted, offset);
        if (idx < 0) idx = -idx - 1;
        if (idx + 1 < sorted.size()) return sorted.get(idx + 1);
        return dataEnd;
    }

    private static long valueOrZero(Long value) {
        return value == null ? -1 : value;
    }

    private static int u16(byte[] d, int off) {
        return (d[off] & 0xff) | (d[off + 1] & 0xff) << 8;
    }

    private static int u32(byte[] d, int off) {
        return (d[off] & 0xff) | (d[off + 1] & 0xff) << 8
                | (d[off + 2] & 0xff) << 16 | (d[off + 3] & 0xff) << 24;
    }

    private static void writeU32(byte[] d, int off, int value) {
        d[off] = (byte) value;
        d[off + 1] = (byte) (value >> 8);
        d[off + 2] = (byte) (value >> 16);
        d[off + 3] = (byte) (value >> 24);
    }
}
