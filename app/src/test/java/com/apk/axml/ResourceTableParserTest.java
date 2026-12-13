package com.apk.axml;

import com.apk.axml.serializableItems.ResEntry;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ResourceTableParserTest {

    private static void u8(ByteArrayOutputStream out, int value) {
        out.write(value & 0xFF);
    }

    private static void u16(ByteArrayOutputStream out, int value) {
        out.write(value & 0xFF);
        out.write((value >>> 8) & 0xFF);
    }

    private static void u32(ByteArrayOutputStream out, long value) {
        out.write((int) (value & 0xFF));
        out.write((int) ((value >>> 8) & 0xFF));
        out.write((int) ((value >>> 16) & 0xFF));
        out.write((int) ((value >>> 24) & 0xFF));
    }

    private static void utf16(ByteArrayOutputStream out, String value) {
        u16(out, value.length());
        for (int i = 0; i < value.length(); i++) u16(out, value.charAt(i));
        u16(out, 0);
    }

    /** @param overrides raw header fields; pass -1 for the valid value. */
    private static byte[] stringPool(String[] strings, int countOverride,
                                     int styleCountOverride, int stringsStartOverride) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int stringsStart = 28 + strings.length * 4;
        int[] offsets = new int[strings.length];
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        for (int i = 0; i < strings.length; i++) {
            offsets[i] = payload.size();
            utf16(payload, strings[i]);
        }
        int size = stringsStart + payload.size();
        u16(data, ResourceTableParser.RES_STRING_POOL_TYPE);
        u16(data, 28);
        u32(data, size);
        u32(data, countOverride >= 0 ? countOverride : strings.length);
        u32(data, styleCountOverride >= 0 ? styleCountOverride : 0);
        u32(data, 0); // flags: UTF-16
        u32(data, stringsStartOverride >= 0 ? stringsStartOverride : stringsStart);
        u32(data, 0); // stylesStart
        for (int offset : offsets) u32(data, offset);
        data.write(payload.toByteArray());
        return data.toByteArray();
    }

    private static byte[] typeChunk() throws IOException {
        // header(8) + id/res(4) + entryCount(4) + entriesStart(4)
        // + configSize(4) + config(8) + one offset(4) = 36; entry is 16 bytes.
        int entriesStart = 36;
        int size = entriesStart + 16;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        u16(out, ResourceTableParser.RES_TABLE_TYPE_TYPE);
        u16(out, entriesStart);
        u32(out, size);
        u8(out, 1); // typeId
        u8(out, 0); u8(out, 0); u8(out, 0);
        u32(out, 1); // entryCount
        u32(out, entriesStart);
        u32(out, 12); // configSize (8 bytes of config follow)
        for (int i = 0; i < 8; i++) u8(out, 0);
        u32(out, 0); // entry offset 0
        u16(out, 16); // entrySize
        u16(out, 0); // flags: simple entry
        u32(out, 1); // keyIndex -> second key string
        u16(out, 8); // Res_value size
        u8(out, 0);
        u8(out, 3); // value type: string (no global pool in this fixture)
        u32(out, 0);
        return out.toByteArray();
    }

    private static byte[] buildTable(byte[] keyPool) throws IOException {
        byte[] typePool = stringPool(new String[]{"string"}, -1, -1, -1);
        byte[] typeChunk = typeChunk();
        // Package header: chunk header(8) + id(4) + name(256 bytes)
        // + typeOffset/lastType/keyOffset/lastKey(16) + optional(4) = 288.
        int headerBytes = 288;
        int typeOffset = headerBytes;
        int keyOffset = headerBytes + typePool.length;
        int pkgSize = keyOffset + keyPool.length + typeChunk.length;

        ByteArrayOutputStream pkg = new ByteArrayOutputStream();
        u16(pkg, ResourceTableParser.RES_TABLE_PACKAGE_TYPE);
        u16(pkg, headerBytes);
        u32(pkg, pkgSize);
        u32(pkg, 0x7F000000L);
        String name = "com.example";
        for (int i = 0; i < 128; i++) u16(pkg, i < name.length() ? name.charAt(i) : 0);
        u32(pkg, typeOffset);
        u32(pkg, 0);
        u32(pkg, keyOffset);
        u32(pkg, 0);
        u32(pkg, 0); // optional aapt2 word the parser consumes
        pkg.write(typePool);
        pkg.write(keyPool);
        pkg.write(typeChunk);

        ByteArrayOutputStream table = new ByteArrayOutputStream();
        u16(table, ResourceTableParser.RES_TABLE_TYPE);
        u16(table, 8);
        u32(table, 12 + pkgSize);
        u32(table, 1); // packageCount
        table.write(pkg.toByteArray());
        return table.toByteArray();
    }

    private static byte[] validTable() throws IOException {
        return buildTable(stringPool(new String[]{"unused_key", "app_name"}, -1, -1, -1));
    }

    @Test
    public void entryNamesResolveInEagerAndLazyModes() throws Exception {
        byte[] table = validTable();

        List<ResEntry> eager = new ResourceTableParser(new ByteArrayInputStream(table)).parse();
        assertEquals(1, eager.size());
        assertEquals("@string/app_name", eager.get(0).getName());

        List<ResEntry> lazy = new ResourceTableParser(new ByteArrayInputStream(table), true).parse();
        assertEquals(1, lazy.size());
        assertEquals("@string/app_name", lazy.get(0).getName());
    }

    @Test
    public void lazyParserClampsHugeStringCountBoundedByChunk() throws Exception {
        byte[] table = buildTable(stringPool(
                new String[]{"unused_key", "app_name"}, Integer.MAX_VALUE, -1, -1));
        // NPVM-style inflated counts are clamped to the offset entries that
        // fit before stringsStart (allocation stays bounded by the chunk,
        // never by the untrusted count) instead of discarding the pool, so
        // the real entries still resolve.
        List<ResEntry> entries = new ResourceTableParser(new ByteArrayInputStream(table), true).parse();
        assertEquals(1, entries.size());
        assertEquals("@string/app_name", entries.get(0).getName());
    }

    @Test
    public void eagerParserRejectsHugeStyleCountBoundedByChunk() throws Exception {
        byte[] table = buildTable(stringPool(
                new String[]{"unused_key", "app_name"}, -1, Integer.MAX_VALUE, -1));
        List<ResEntry> entries = new ResourceTableParser(new ByteArrayInputStream(table)).parse();
        assertTrue(entries.isEmpty());
    }

    @Test
    public void parserRejectsStringsStartOutsideChunk() throws Exception {
        byte[] table = buildTable(stringPool(
                new String[]{"unused_key", "app_name"}, -1, -1, Integer.MAX_VALUE - 16));
        List<ResEntry> entries = new ResourceTableParser(new ByteArrayInputStream(table), true).parse();
        assertTrue(entries.isEmpty());
    }
}
