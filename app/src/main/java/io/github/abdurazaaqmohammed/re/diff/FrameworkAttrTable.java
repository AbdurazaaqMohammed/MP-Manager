package io.github.abdurazaaqmohammed.re.diff;

import android.util.Log;

import com.apk.axml.aXMLDecoder;
import com.apk.axml.aXMLUtils.AttrValueResolver;
import com.apk.axml.serializableItems.ResEntry;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads framework attribute names, enum values and resource names from a device
 * framework resource table without instantiating a full ARSCLib TableBlock.
 * AXML decoding needs these three things; it does not need the drawable, layout
 * or configuration payloads that make a full table exceed a 512 MB heap.
 *
 * <p>Resource names are stored in a compact int table indexed by type and entry
 * id and resolved on demand, so a 40 MB framework table uses only a few MB of
 * resident memory.
 */
public final class FrameworkAttrTable {

    private static final String TAG = "AxmlDiffPerf";
    private static final String FRAMEWORK_APK = "/system/framework/framework-res.apk";
    private static final int MAX_TABLE_BYTES = 64 * 1024 * 1024;
    private static final int MAX_TYPES = 256;
    private static final int MAX_ENTRIES = 65536;

    private static final int CHUNK_STRING_POOL = 0x0001;
    private static final int CHUNK_PACKAGE = 0x0200;
    private static final int CHUNK_TYPE_SPEC = 0x0202;
    private static final int CHUNK_TYPE = 0x0201;

    private static final int FLAG_UTF8 = 0x00000100;
    private static final int ENTRY_FLAG_COMPLEX = 0x0001;
    private static final int NO_ENTRY = 0xFFFFFFFF;

    private static volatile boolean installed;
    private static volatile int[][] resourceKeyIndex;
    private static volatile String[] resourceTypeNames;
    private static volatile String[] resourceKeyStrings;
    private static volatile Map<Integer, ResEntry> frameworkResources = Collections.emptyMap();

    private FrameworkAttrTable() {
    }

    /**
     * Installs framework attribute names, enum values and resource names into
     * the in-repo AXML decoder. Runs at most once per process. Any failure
     * leaves the built-in tables intact.
     */
    public static synchronized void installFromDevice() {
        if (installed) return;
        installed = true;
        File apk = new File(FRAMEWORK_APK);
        if (!apk.canRead()) {
            Log.d(TAG, "framework-res.apk not readable for attr table");
            return;
        }
        long started = android.os.SystemClock.elapsedRealtime();
        try (ZipFile zip = new ZipFile(apk)) {
            ZipEntry entry = zip.getEntry("resources.arsc");
            if (entry == null || entry.getSize() > MAX_TABLE_BYTES) return;
            byte[] table = readStream(zip.getInputStream(entry), (int) entry.getSize());
            Map<Integer, String> attrNames = new HashMap<>();
            Map<String, Map<String, Integer>> enums = new HashMap<>();
            parse(table, attrNames, enums);
            aXMLDecoder.registerFrameworkAttrs(attrNames);
            AttrValueResolver.registerEnums(enums);
            frameworkResources = new FrameworkResourceMap();
            Log.d(TAG, "framework attr table installed: attrs=" + attrNames.size()
                    + " enumAttrs=" + enums.size() + " in "
                    + (android.os.SystemClock.elapsedRealtime() - started) + "ms");
        } catch (Throwable error) {
            Log.e(TAG, "framework attr table load", error);
        }
    }

    /** Returns framework resource entries, resolved on demand. */
    public static Map<Integer, ResEntry> frameworkResources() {
        return frameworkResources;
    }

    private static byte[] readStream(InputStream in, int expected) throws IOException {
        if (expected < 0 || expected > MAX_TABLE_BYTES) {
            throw new IOException("Framework table too large");
        }
        byte[] table = new byte[expected];
        int offset = 0;
        while (offset < table.length) {
            int read = in.read(table, offset, table.length - offset);
            if (read < 0) {
                break;
            }
            offset += read;
        }
        if (offset != table.length) {
            throw new IOException("Unexpected framework table EOF: " + offset);
        }
        return table;
    }

    private static void parse(byte[] data,
                              Map<Integer, String> attrNames,
                              Map<String, Map<String, Integer>> enums) {
        if (data.length < 12) return;
        int tableHeaderSize = u16(data, 2);
        String[] tableStrings = null;
        int pos = tableHeaderSize;
        while (pos + 8 <= data.length) {
            int type = u16(data, pos);
            int chunkSize = u32(data, pos + 4);
            if (chunkSize < 8 || pos + chunkSize > data.length) break;
            if (type == CHUNK_STRING_POOL && tableStrings == null) {
                tableStrings = readStringPool(data, pos, chunkSize);
            }
            pos += chunkSize;
        }
        if (tableStrings == null) return;

        int[][] keyIndexByType = new int[MAX_TYPES][];
        String[] typeNames = new String[MAX_TYPES];
        String[][] keyStringsHolder = new String[1][];

        // First pass indexes resource names by type/entry id. The attr chunks
        // may reference those ids before their chunks appear in the table.
        scanPackages(data, tableStrings, keyIndexByType, typeNames, keyStringsHolder, null, null);

        resourceKeyIndex = keyIndexByType;
        resourceTypeNames = typeNames;
        resourceKeyStrings = keyStringsHolder[0];

        scanPackages(data, tableStrings, keyIndexByType, typeNames, keyStringsHolder, attrNames, enums);
    }

    private static void scanPackages(byte[] data, String[] tableStrings,
                                     int[][] keyIndexByType, String[] typeNames,
                                     String[][] keyStringsHolder,
                                     Map<Integer, String> attrNames,
                                     Map<String, Map<String, Integer>> enums) {
        int pos = u16(data, 2);
        while (pos + 8 <= data.length) {
            int type = u16(data, pos);
            int chunkSize = u32(data, pos + 4);
            if (chunkSize < 8 || pos + chunkSize > data.length) break;
            if (type == CHUNK_PACKAGE) {
                parsePackage(data, pos, chunkSize, tableStrings, keyIndexByType,
                        typeNames, keyStringsHolder, attrNames, enums);
            }
            pos += chunkSize;
        }
    }

    private static void parsePackage(byte[] data, int pos, int chunkSize,
                                     String[] tableStrings,
                                     int[][] keyIndexByType, String[] typeNames,
                                     String[][] keyStringsHolder,
                                     Map<Integer, String> attrNames,
                                     Map<String, Map<String, Integer>> enums) {
        if (chunkSize < 288) return;
        int pkgId = u32(data, pos + 264);
        if (pkgId == 0) {
            // Some vendor tables shift the package id into the name field.
            pkgId = u16(data, pos + 8);
        }
        int typeStringsOff = u32(data, pos + 268);
        int keyStringsOff = u32(data, pos + 276);
        String[] typeStrings = typeStringsOff > 0 ? readPoolAt(data, pos + typeStringsOff) : null;
        String[] keyStrings = keyStringsOff > 0 ? readPoolAt(data, pos + keyStringsOff) : null;
        if (typeStrings == null || keyStrings == null) return;
        keyStringsHolder[0] = keyStrings;

        int attrTypeId = -1;
        for (int i = 0; i < typeStrings.length; i++) {
            if ("attr".equals(typeStrings[i])) {
                attrTypeId = i + 1;
                break;
            }
        }
        if (attrNames == null && attrTypeId < 0) return;

        int q = pos + 288;
        int end = pos + chunkSize;
        int attrEntryCount = 0;
        while (q + 8 <= end) {
            int type = u16(data, q);
            int size = u32(data, q + 4);
            if (size < 8 || q + size > end) break;
            if (type == CHUNK_TYPE_SPEC && size >= 16 && attrNames != null) {
                if ((data[q + 8] & 0xFF) == attrTypeId) {
                    attrEntryCount = u32(data, q + 12);
                }
            } else if (type == CHUNK_TYPE && size >= 20) {
                int id = data[q + 8] & 0xFF;
                int entryCount = u32(data, q + 12);
                int entriesStart = u32(data, q + 16);
                if (attrNames == null) {
                    if (pkgId == 0x01 && id > 0 && id < MAX_TYPES && id <= typeStrings.length) {
                        typeNames[id] = typeStrings[id - 1];
                    }
                    indexEntries(data, q, size, entryCount, entriesStart,
                            pkgId == 0x01 ? keyIndexByType : null, id, keyStrings.length);
                } else if (id == attrTypeId) {
                    if (attrEntryCount > 0) entryCount = Math.min(entryCount, attrEntryCount);
                    if (entryCount > 0 && entryCount <= 200000
                            && entriesStart >= 20 && entriesStart <= size) {
                        parseAttrType(data, q, size, entryCount, entriesStart,
                                pkgId, attrTypeId, keyStrings, tableStrings,
                                keyIndexByType, attrNames, enums);
                    }
                }
            }
            q += size;
        }
    }

    private static void indexEntries(byte[] data, int chunkPos, int chunkSize,
                                     int entryCount, int entriesStart,
                                     int[][] keyIndexByType, int typeId, int keyStringsLen) {
        int offsetsLen = entryCount * 4;
        int headerSize = Math.max(20, entriesStart - offsetsLen);
        if (keyIndexByType == null || typeId <= 0 || typeId >= MAX_TYPES
                || entryCount <= 0 || entryCount > 200000
                || entriesStart < 20 || entriesStart > chunkSize
                || headerSize + offsetsLen > chunkSize) return;
        int entriesBase = chunkPos + entriesStart;
        int[] typeKeys = keyIndexByType[typeId];
        if (typeKeys == null) {
            typeKeys = new int[MAX_ENTRIES];
            keyIndexByType[typeId] = typeKeys;
        }
        for (int i = 0; i < entryCount && i < MAX_ENTRIES; i++) {
            int off = u32(data, chunkPos + headerSize + i * 4);
            if (off == NO_ENTRY) continue;
            int entryPos = entriesBase + off;
            if (entryPos + 8 > chunkPos + chunkSize) continue;
            int key = u32(data, entryPos + 4);
            if (key >= 0 && key < keyStringsLen) {
                typeKeys[i] = key + 1;
            }
        }
    }

    private static void parseAttrType(byte[] data, int chunkPos, int chunkSize,
                                      int entryCount, int entriesStart,
                                      int pkgId, int attrTypeId,
                                      String[] keyStrings, String[] tableStrings,
                                      int[][] keyIndexByType,
                                      Map<Integer, String> attrNames,
                                      Map<String, Map<String, Integer>> enums) {
        int offsetsLen = entryCount * 4;
        int headerSize = Math.max(20, entriesStart - offsetsLen);
        if (headerSize + offsetsLen > chunkSize) return;
        int entriesBase = chunkPos + entriesStart;
        for (int i = 0; i < entryCount; i++) {
            int off = u32(data, chunkPos + headerSize + i * 4);
            if (off == NO_ENTRY) continue;
            int entryPos = entriesBase + off;
            if (entryPos + 8 > chunkPos + chunkSize) continue;
            int entrySize = u16(data, entryPos);
            int flags = u16(data, entryPos + 2);
            int keyIndex = u32(data, entryPos + 4);
            if (keyIndex < 0 || keyIndex >= keyStrings.length) continue;
            String attrName = keyStrings[keyIndex];
            if (attrName == null || attrName.isEmpty()) continue;
            int attrId = (pkgId << 24) | (attrTypeId << 16) | i;
            attrNames.putIfAbsent(attrId, attrName);
            if ((flags & ENTRY_FLAG_COMPLEX) == 0 || entrySize < 16) continue;
            int mapCount = u32(data, entryPos + 12);
            if (mapCount <= 0 || mapCount > 4096) continue;
            int mapPos = entryPos + 16;
            if (mapPos + mapCount * 12 > chunkPos + chunkSize) continue;
            for (int m = 0; m < mapCount; m++) {
                int base = mapPos + m * 12;
                int nameRef = u32(data, base);
                int dataType = data[base + 7] & 0xFF;
                int value = u32(data, base + 8);
                if (dataType != 0x10 && dataType != 0x11) continue;
                String valueName = resolveStringName(nameRef, tableStrings, keyStrings, keyIndexByType);
                if (valueName == null || valueName.isEmpty()) continue;
                Map<String, Integer> values = enums.get(attrName);
                if (values == null) {
                    values = new HashMap<>();
                    enums.put(attrName, values);
                }
                values.putIfAbsent(valueName, value);
            }
        }
    }

    private static String resolveStringName(int nameRef, String[] tableStrings,
                                            String[] keyStrings, int[][] keyIndexByType) {
        if (nameRef >= 0x01000000) {
            int typeId = (nameRef >>> 16) & 0xFF;
            int entryId = nameRef & 0xFFFF;
            if (typeId <= 0 || typeId >= MAX_TYPES || keyIndexByType == null) return null;
            int[] typeKeys = keyIndexByType[typeId];
            if (typeKeys == null || entryId >= typeKeys.length) return null;
            int key = typeKeys[entryId] - 1;
            if (key < 0 || key >= keyStrings.length) return null;
            return keyStrings[key];
        }
        if (nameRef < 0 || nameRef >= tableStrings.length) return null;
        return tableStrings[nameRef];
    }

    private static ResEntry lookupFrameworkResource(int id) {
        int pkgId = (id >>> 24) & 0xFF;
        int typeId = (id >>> 16) & 0xFF;
        int entryId = id & 0xFFFF;
        if (pkgId != 0x01 || typeId <= 0 || typeId >= MAX_TYPES) return null;
        int[][] index = resourceKeyIndex;
        String[] typeNames = resourceTypeNames;
        String[] keys = resourceKeyStrings;
        if (index == null || typeNames == null || keys == null) return null;
        int[] typeKeys = index[typeId];
        if (typeKeys == null || entryId >= typeKeys.length) return null;
        int keyPlusOne = typeKeys[entryId];
        if (keyPlusOne == 0) return null;
        String typeName = typeNames[typeId];
        if (typeName == null) return null;
        return new FrameworkResEntry(id, "@android:" + typeName + "/", keys, keyPlusOne - 1);
    }

    private static final class FrameworkResEntry extends ResEntry {
        private final String prefix;
        private final String[] keys;
        private final int keyIndex;

        FrameworkResEntry(int id, String prefix, String[] keys, int keyIndex) {
            super(id, null, null);
            this.prefix = prefix;
            this.keys = keys;
            this.keyIndex = keyIndex;
        }

        @Override
        public String getName() {
            String key = keys[keyIndex];
            if (key == null || key.isEmpty()) return prefix + "entry" + (getResourceId() & 0xFFFF);
            return prefix + key;
        }
    }

    private static final class FrameworkResourceMap extends AbstractMap<Integer, ResEntry> {
        @Override
        public ResEntry get(Object key) {
            return key instanceof Integer id ? lookupFrameworkResource(id) : null;
        }

        @Override
        public Set<Entry<Integer, ResEntry>> entrySet() {
            return Collections.emptySet();
        }
    }

    private static String[] readPoolAt(byte[] data, int pos) {
        if (pos + 8 > data.length) return null;
        int size = u32(data, pos + 4);
        if (size < 20 || size > MAX_TABLE_BYTES || pos + size > data.length) return null;
        return readStringPool(data, pos, size);
    }

    private static String[] readStringPool(byte[] data, int pos, int size) {
        int headerSize = u16(data, pos + 2);
        int count = u32(data, pos + 8);
        int flags = u32(data, pos + 16);
        int stringsStart = u32(data, pos + 20);
        if (count < 0 || count > 1000000 || headerSize < 28 || stringsStart >= size) {
            return new String[0];
        }
        boolean utf8 = (flags & FLAG_UTF8) != 0;
        String[] out = new String[count];
        int offsetsStart = pos + headerSize;
        int poolStart = pos + stringsStart;
        for (int i = 0; i < count; i++) {
            int off = u32(data, offsetsStart + i * 4);
            if (off < 0 || poolStart + off >= pos + size) continue;
            out[i] = utf8 ? readUtf8(data, poolStart + off, pos + size)
                    : readUtf16(data, poolStart + off, pos + size);
        }
        return out;
    }

    private static String readUtf16(byte[] pool, int off, int limit) {
        int len = u16(pool, off);
        int start = off + 2;
        if ((len & 0x8000) != 0) {
            len = ((len & 0x7FFF) << 16) | u16(pool, off + 2);
            start = off + 4;
        }
        if (start + len * 2 > limit) return null;
        return new String(pool, start, len * 2, StandardCharsets.UTF_16LE);
    }

    private static String readUtf8(byte[] pool, int off, int limit) {
        int len = pool[off] & 0xFF;
        int start = off + 1;
        if ((len & 0x80) != 0) {
            len = ((len & 0x7F) << 8) | (pool[off + 1] & 0xFF);
            start = off + 2;
        }
        int byteLen = pool[start] & 0xFF;
        start++;
        if ((byteLen & 0x80) != 0) {
            byteLen = ((byteLen & 0x7F) << 8) | (pool[start] & 0xFF);
            start++;
        }
        if (start + byteLen > limit) return null;
        return new String(pool, start, byteLen, StandardCharsets.UTF_8);
    }

    private static int u16(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static int u32(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8)
                | ((b[off + 2] & 0xFF) << 16) | ((b[off + 3] & 0xFF) << 24);
    }
}
