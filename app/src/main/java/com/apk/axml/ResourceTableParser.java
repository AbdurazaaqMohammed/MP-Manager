package com.apk.axml;

import android.os.Build;

import androidx.annotation.RequiresApi;

import com.apk.axml.serializableItems.ResEntry;
import com.apk.axml.aXMLUtils.Utils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/*
 * Created by APK Explorer & Editor <apkeditor@protonmail.com> on Sept. 06, 2025
 */
public class ResourceTableParser {

    public static final int RES_STRING_POOL_TYPE = 0x0001;
    public static final int RES_TABLE_TYPE = 0x0002;
    public static final int RES_TABLE_PACKAGE_TYPE = 0x0200;
    public static final int RES_TABLE_TYPE_TYPE = 0x0201;
    public static final int RES_TABLE_TYPE_SPEC_TYPE = 0x0202;
    public static final int UTF8_FLAG = 1 << 8;

    private final byte[] data;
    /**
     * Lazy mode is for callers that only need resource names, such as the
     * binary XML diff. It skips the global value pool entirely and decodes
     * type/key strings on demand instead of materialising every pool string.
     */
    private final boolean lazy;

    public ResourceTableParser(InputStream resStream) throws IOException {
        this(resStream, false);
    }

    public ResourceTableParser(InputStream resStream, boolean lazy) throws IOException {
        this.data = Utils.toByteArray(resStream);
        this.lazy = lazy;
    }

    public List<ResEntry> parse() {
        LE le = new LE(data);
        List<ResEntry> out = new ArrayList<>();

        // Read RES_TABLE header
        ChunkHeader tableHeader = ChunkHeader.read(le);
        if (tableHeader.type != RES_TABLE_TYPE) {
            throw new IllegalStateException("Not a RES_TABLE file");
        }

        le.u32(); // packageCount - we don't use it, but must consume it
        int tableChunkEnd = tableHeader.start + tableHeader.size;

        StringPool globalPool = null;

        while (le.pos < tableChunkEnd) {
            ChunkHeader hdr = ChunkHeader.peek(le);
            try {
                if (hdr.type == RES_STRING_POOL_TYPE) {
                    if (lazy) {
                        // Attribute references keep their @type/name spelling;
                        // resolving the values would parse tens of thousands of
                        // strings the caller never reads.
                        ChunkHeader.skip(le);
                        globalPool = null;
                    } else {
                        globalPool = StringPool.read(le);
                    }
                } else if (hdr.type == RES_TABLE_PACKAGE_TYPE) {
                    parsePackage(le, out, globalPool);
                } else {
                    ChunkHeader.skip(le);
                }
            } catch (IllegalStateException ex) {
                // Malformed chunk — skip it if possible, otherwise bail out
                int skipTo = hdr.start + hdr.size;
                if (skipTo > le.a.length) break;
                le.seek(skipTo);
            }
        }
        return out;
    }


    private void parsePackage(LE le, List<ResEntry> out, StringPool globalPool) {
        ChunkHeader pkgHdr = ChunkHeader.read(le);
        int pkgStart = pkgHdr.start, pkgEnd = pkgHdr.start + pkgHdr.size;

        int packageId = le.u32();
        String packageName = sanitizePackage(le.utf16FixedLengthString(256));
        int typeStringsOffset = le.u32();
        le.u32(); // lastPublicType
        int keyStringsOffset = le.u32();
        le.u32(); // lastPublicKey
        if (le.pos + 4 <= pkgEnd && le.hasRemaining(4)) le.u32(); // optional aapt2

        int save = le.pos;

        StringPool typePool = null, keyPool = null;
        if (typeStringsOffset != 0) {
            int p = pkgStart + typeStringsOffset;
            if (p >= pkgStart && p < pkgEnd) {
                le.seek(p);
                typePool = lazy ? StringPool.readLazy(le) : StringPool.read(le);
            }
        }
        if (keyStringsOffset != 0) {
            int p = pkgStart + keyStringsOffset;
            if (p >= pkgStart && p < pkgEnd) {
                le.seek(p);
                keyPool = lazy ? StringPool.readLazy(le) : StringPool.read(le);
            }
        }

        // Sub-chunks start after the declared package header, which newer
        // aapt2/NPVM-repacked packages extend past the 288 fixed fields
        // read above (316 in NP Manager.apk); resuming at `save` there
        // misreads header-extension words as a chunk and loses the package.
        le.seek(Math.min(Math.max(save, pkgStart + pkgHdr.headerSize), pkgEnd));

        while (le.pos < pkgEnd) {
            if (le.pos + 8 > pkgEnd) break;
            ChunkHeader hdr = ChunkHeader.peek(le);
            if (hdr.start < pkgStart || hdr.start + hdr.size > pkgEnd) break;

            if (hdr.type == RES_TABLE_TYPE_SPEC_TYPE) {
                ChunkHeader.skip(le);
            } else if (hdr.type == RES_TABLE_TYPE_TYPE) {
                parseTypeChunk(le, packageId, packageName, typePool, keyPool, globalPool, out);
            } else {
                ChunkHeader.skip(le);
            }
        }

        le.seek(pkgEnd);
    }

    private void parseTypeChunk(LE le, int packageId, @SuppressWarnings("unused") String _packageName,
                                StringPool typePool, StringPool keyPool,
                                StringPool globalPool,
                                List<ResEntry> out) {

        ChunkHeader typeHdr = ChunkHeader.read(le);
        if (typeHdr.type != RES_TABLE_TYPE_TYPE) {
            le.seek(typeHdr.start + typeHdr.size);
            return;
        }

        final int typeChunkStart = typeHdr.start;
        final int typeChunkEnd = typeHdr.start + typeHdr.size;

        // Basic header
        int typeId = le.u8(); le.skip(3);
        int entryCount = le.u32();
        int entriesStart = le.u32();

        // entriesStart must point inside chunk (at or after header)
        if (entriesStart < typeHdr.headerSize || typeChunkStart + entriesStart > typeChunkEnd) {
            le.seek(typeHdr.start + typeHdr.size);
            return;
        }

        int configSize = le.u32();
        byte[] configData = le.bytes(configSize - 4);

        // Check if configData represents "default"
        boolean hasLocale = false;
        if (configSize >= 8) { // config struct at least this big
            byte lang0 = configData[2];
            byte lang1 = configData[3];
            byte country0 = configData[4];
            byte country1 = configData[5];
            if (lang0 != 0 || lang1 != 0 || country0 != 0 || country1 != 0) {
                hasLocale = true;
            }
        }

        if (hasLocale) {
            // skip chunks that have an explicit locale
            le.seek(typeHdr.start + typeHdr.size);
            return;
        }

        // Offsets array must fit; clamp entryCount if necessary
        int offsetsStartPos = le.pos;
        long maxOffsetsBytes = (long)typeChunkEnd - (long)offsetsStartPos;
        long neededOffsetsBytes = (long)entryCount * 4L;
        if (neededOffsetsBytes > maxOffsetsBytes) {
            entryCount = (int)Math.max(0, maxOffsetsBytes / 4L);
        }

        int[] entryOffsets = new int[entryCount];
        for (int i = 0; i < entryCount; i++) entryOffsets[i] = le.s32();

        String typeName = (typePool != null && (typeId - 1) >= 0 && (typeId - 1) < typePool.size())
                ? typePool.get(typeId - 1)
                : String.format(Locale.getDefault(), "type%d", typeId);

        final int MIN_ENTRY_HEADER = 8;

        for (int entryIndex = 0; entryIndex < entryCount; entryIndex++) {
            int rel = entryOffsets[entryIndex];
            if (rel == -1) continue;

            long entryPosL = (long) typeChunkStart + (long) entriesStart + (long) rel;
            if (entryPosL < typeChunkStart || entryPosL > Integer.MAX_VALUE) continue;
            int entryPos = (int) entryPosL;

            if (entryPos < typeChunkStart || entryPos + MIN_ENTRY_HEADER > typeChunkEnd) continue;

            int savePos = le.pos;
            le.seek(entryPos);

            // Validate we can read the header
            if (!le.hasRemaining(2 + 2 + 4)) { le.seek(savePos); continue; }

            int entrySize = le.u16();
            int flags = le.u16();
            int keyIndex = le.u32();

            if (entrySize < MIN_ENTRY_HEADER || entryPos + entrySize > typeChunkEnd) { le.seek(savePos); continue; }

            int resId = ((packageId & 0xFF) << 24) | ((typeId & 0xFF) << 16) | (entryIndex & 0xFFFF);

            String value = null;

            // Simple entry: Res_value immediately after header
            if ((flags & 0x0001) == 0) {
                // Res_value is: u16 size, u8 res0, u8 type, u32 data
                if (le.hasRemaining(2 + 1 + 1 + 4)) {
                    le.skip(2); // valueSize (we don't need it)
                    le.skip(1); // res0
                    int valueType = le.u8();
                    int valueData = le.u32();
                    if (valueType == 3 && globalPool != null && valueData >= 0 && valueData < globalPool.size()) {
                        value = globalPool.get(valueData);
                    }
                }
            } else {
                // Complex (map) entry. We don't fully parse maps here; skip them safely.
                // The entrySize includes header + map entries. We've already validated entryPos+entrySize <= chunk end.
                // So just leave value = null and continue.
            }

            if (lazy) {
                out.add(new LazyResEntry(resId, typeName, keyPool, keyIndex, entryIndex, value));
            } else {
                String name = (keyPool != null && keyIndex >= 0 && keyIndex < keyPool.size())
                        ? keyPool.get(keyIndex)
                        : "entry" + entryIndex;
                out.add(new ResEntry(resId, "@" + typeName + "/" + name, value));
            }

            le.seek(savePos);
        }

        le.seek(typeHdr.start + typeHdr.size);
    }

    private static String sanitizePackage(String pkg) {
        if (pkg == null) return "app";
        int nul = pkg.indexOf('\0');
        String s = (nul >= 0) ? pkg.substring(0, nul) : pkg;
        s = s.trim();
        return s.isEmpty() ? "app" : s;
    }

    private static final class ChunkHeader {
        final int type, headerSize, size, start;
        private ChunkHeader(int type,int headerSize,int size,int start) {
            this.type = type;
            this.headerSize = headerSize;
            this.size = size;
            this.start = start;
        }
        static ChunkHeader read(LE le){
            int start = le.pos;
            int type = le.u16();
            int headerSize = le.u16();
            int size = le.u32();
            // ensure header lies within buffer and declared size is sane
            if (size <= 0 || headerSize < 8) throw new IllegalStateException("Bad chunk header");
            // start + size must not overflow int before the bounds check runs.
            if ((long) start + (long) size > le.a.length) {
                throw new IllegalStateException("Chunk extends past end of data");
            }
            le.requireAbsolute(start, size);
            return new ChunkHeader(type, headerSize, size, start);
        }
        static ChunkHeader peek(LE le) {
            int save=le.pos;
            ChunkHeader h=read(le);
            le.seek(save);
            return h;
        }
        static void skip(LE le) {
            ChunkHeader h=read(le);
            le.seek(h.start+h.size);
        }
    }

    private static final class StringPool {
        private final List<String> strings;
        private final int[] offsets;
        private final int base;
        private final int end;
        private final boolean utf8;
        private final byte[] data;
        private final String[] lazyCache;

        private StringPool(List<String> strings) {
            this.strings = strings;
            this.offsets = null;
            this.base = 0;
            this.end = 0;
            this.utf8 = false;
            this.data = null;
            this.lazyCache = null;
        }

        private StringPool(byte[] data, int[] offsets, int base, int end, boolean utf8) {
            this.strings = null;
            this.offsets = offsets;
            this.base = base;
            this.end = end;
            this.utf8 = utf8;
            this.data = data;
            this.lazyCache = new String[offsets.length];
        }

        int size() {
            return strings != null ? strings.size() : offsets.length;
        }

        String get(int index) {
            if (strings != null) {
                return index >= 0 && index < strings.size() ? strings.get(index) : "";
            }
            if (index < 0 || index >= offsets.length) return "";
            String cached = lazyCache[index];
            if (cached != null) return cached;
            long off = (long) base + (offsets[index] & 0xFFFFFFFFL);
            if (off < base || off >= end) return "";
            LE le = new LE(data);
            le.seek((int) off);
            String value;
            try {
                value = utf8 ? readUtf8(le) : readUtf16(le);
            } catch (IllegalStateException e) {
                value = "";
            }
            lazyCache[index] = value;
            return value;
        }

        /**
         * Validates a string-pool header against the actual chunk before any
         * array is sized from the (untrusted) counts. The counts are unsigned
         * 32-bit values in the file, so they are widened before arithmetic,
         * and the effective counts derived from stringsStart, safe to allocate
         * with. Returns {effectiveStringCount, effectiveStyleCount}.
         */
        private static int[] validatePoolHeader(ChunkHeader hdr, LE le,
                                              int rawStringCount, int rawStyleCount, int rawStringsStart) {
            long stringCount = rawStringCount & 0xFFFFFFFFL;
            long styleCount = rawStyleCount & 0xFFFFFFFFL;
            long stringsStart = rawStringsStart & 0xFFFFFFFFL;
            long headerBytes = (long) le.pos - (long) hdr.start;
            if (headerBytes > hdr.size) {
                throw new IllegalStateException("String pool header exceeds chunk size");
            }
            if (stringsStart < headerBytes || stringsStart < hdr.headerSize) {
                throw new IllegalStateException("String pool stringsStart inside header");
            }
            if (stringsStart > hdr.size) {
                throw new IllegalStateException("String pool stringsStart exceeds chunk size");
            }
            // NPVM-style protectors inflate stringCount while keeping the real
            // strings at stringsStart: clamp the count to the offset entries
            // that actually fit between the header and stringsStart instead
            // of rejecting the whole pool, which previously made every
            // package in such an .arsc vanish. The allocation stays bounded
            // by the chunk (availEntries), never by the untrusted count. A
            // style table that alone cannot fit before stringsStart is
            // truly impossible and still rejected.
            long availEntries = (stringsStart - headerBytes) / 4;
            if (styleCount > availEntries) {
                throw new IllegalStateException("String pool style offsets exceed chunk size");
            }
            long effectiveStrings = Math.min(stringCount, availEntries - styleCount);
            long effectiveStyles = Math.min(styleCount, availEntries - effectiveStrings);
            return new int[] {(int) effectiveStrings, (int) effectiveStyles};
        }

        static StringPool read(LE le) {
            ChunkHeader hdr = ChunkHeader.read(le);
            if (hdr.type != RES_STRING_POOL_TYPE) throw new IllegalStateException("Expected STRING_POOL");
            int rawStringCount = le.u32(), rawStyleCount = le.u32(), flags = le.u32();
            int stringsStart = le.u32(); le.u32(); // stylesStart (unused) - consume
            boolean utf8 = (flags & UTF8_FLAG) != 0;

            int[] effective = validatePoolHeader(hdr, le, rawStringCount, rawStyleCount, stringsStart);
            int stringCount = effective[0];
            int styleCount = effective[1];

            int[] stringOffsets = new int[stringCount];
            for (int i = 0; i < stringCount; i++) stringOffsets[i] = le.u32();
            for (int i = 0; i < styleCount; i++) le.u32();

            long base = (long) hdr.start + (stringsStart & 0xFFFFFFFFL);
            long chunkEnd = (long) hdr.start + (long) hdr.size;
            List<String> out = new ArrayList<>(stringCount);
            for (int i = 0; i < stringCount; i++) {
                long off = (long) base + (stringOffsets[i] & 0xFFFFFFFFL);
                if (off < hdr.start || off >= chunkEnd) {
                    out.add("");
                    continue;
                }
                int save = le.pos;
                le.seek((int) off);
                String s = utf8 ? readUtf8(le) : readUtf16(le);
                out.add(s);
                le.seek(save);
            }
            le.seek(hdr.start + hdr.size);
            return new StringPool(out);
        }

        static StringPool readLazy(LE le) {
            ChunkHeader hdr = ChunkHeader.read(le);
            if (hdr.type != RES_STRING_POOL_TYPE) throw new IllegalStateException("Expected STRING_POOL");
            int rawStringCount = le.u32(), rawStyleCount = le.u32(), flags = le.u32();
            int stringsStart = le.u32(); le.u32(); // stylesStart (unused)
            boolean utf8 = (flags & UTF8_FLAG) != 0;

            int[] effective = validatePoolHeader(hdr, le, rawStringCount, rawStyleCount, stringsStart);
            int stringCount = effective[0];
            int styleCount = effective[1];

            int[] stringOffsets = new int[stringCount];
            for (int i = 0; i < stringCount; i++) stringOffsets[i] = le.u32();
            for (int i = 0; i < styleCount; i++) le.u32();

            le.seek(hdr.start + hdr.size);
            long baseL = (long) hdr.start + (stringsStart & 0xFFFFFFFFL);
            int base = baseL > (long) hdr.start + hdr.size
                    ? hdr.start + hdr.size : (int) baseL;
            return new StringPool(le.a, stringOffsets, base,
                    hdr.start + hdr.size, utf8);
        }
        private static String readUtf8(LE le) {
            int _utf16len = readLength8Safe(le); // length in utf16 chars (not always used)
            int utf8len = readLength8Safe(le);
            if (!le.hasRemaining(utf8len + 1)) return "";
            byte[] b = le.bytes(utf8len);
            le.u8(); // trailing 0
            return new String(b, StandardCharsets.UTF_8);
        }
        private static int readLength8Safe(LE le) {
            int a = le.u8();
            if ((a & 0x80) == 0) return a;
            return ((a & 0x7F) << 8) | le.u8();
        }
        private static String readUtf16(LE le) {
            int u16len = readLength16Safe(le);
            if (!le.hasRemaining(u16len * 2 + 2)) return "";
            byte[] b = le.bytes(u16len * 2);
            le.u16(); // trailing 0
            return new String(b, StandardCharsets.UTF_16LE);
        }
        private static int readLength16Safe(LE le) {
            int a = le.u16();
            if ((a & 0x8000) == 0) return a;
            int b = le.u16();
            return ((a & 0x7FFF) << 16) | b;
        }
    }

    /**
     * Resource entry whose display name (and therefore the key string lookup)
     * is deferred until a decoder actually asks for it. A manifest references
     * a small fraction of a package's resources, so walking a whole ARSC only
     * decodes the handful of key names that end up in the output.
     */
    private static final class LazyResEntry extends ResEntry {
        private final String typeName;
        private final StringPool keyPool;
        private final int keyIndex;
        private final int entryIndex;
        private String resolvedName;

        LazyResEntry(int resourceId, String typeName, StringPool keyPool, int keyIndex,
                     int entryIndex, String value) {
            super(resourceId, null, value);
            this.typeName = typeName;
            this.keyPool = keyPool;
            this.keyIndex = keyIndex;
            this.entryIndex = entryIndex;
        }

        @Override
        public String getName() {
            String result = resolvedName;
            if (result == null) {
                String key = keyPool != null ? keyPool.get(keyIndex) : "";
                if (key.isEmpty()) key = "entry" + entryIndex;
                result = "@" + typeName + "/" + key;
                resolvedName = result;
            }
            return result;
        }
    }

    private static final class LE {
        final byte[] a; int pos;

        LE(byte[] a) {
            this.a = a; this.pos = 0;
        }

        private void require(int n) {
            if (n < 0 || pos + n > a.length) throw new IllegalStateException("Require failed: need=" + n + " pos=" + pos + " len=" + a.length);
        }

        private void requireAbsolute(int p,int n) {
            if (p < 0 || n < 0 || p + n > a.length) throw new IllegalStateException("RequireAbsolute failed: p=" + p + " need=" + n + " len=" + a.length);
        }

        boolean hasRemaining(int n) {
            return n >= 0 && pos + n <= a.length;
        }

        void seek(int p) {
            requireAbsolute(p,0); pos = p;
        }

        void skip(int n) {
            require(n); pos += n;
        }

        int u8() {
            require(1); return a[pos++] & 0xFF;
        }

        int u16() {
            require(2); int v = (a[pos] & 0xFF) | ((a[pos+1] & 0xFF) << 8); pos += 2; return v;
        }

        int s32() {
            return u32();
        }

        int u32() {
            require(4); long v = (a[pos] & 0xFFL) | ((a[pos+1] & 0xFFL) << 8) | ((a[pos+2] & 0xFFL) << 16) | ((a[pos+3] & 0xFFL) << 24); pos += 4; return (int) v;
        }

        @RequiresApi(api = Build.VERSION_CODES.GINGERBREAD)
        byte[] bytes(int len) {
            require(len); byte[] b = Arrays.copyOfRange(a, pos, pos + len); pos += len; return b;
        }

        String utf16FixedLengthString(int byteLen) {
            // be forgiving if truncated
            if (byteLen < 0) byteLen = 0;
            if (!hasRemaining(byteLen)) byteLen = Math.max(0, a.length - pos);
            int end = pos + byteLen;
            StringBuilder sb = new StringBuilder();
            while (pos + 1 < end) {
                int ch = u16();
                if (ch == 0) break;
                sb.append((char) ch);
            }
            pos = end;
            return sb.toString();
        }
    }

}
