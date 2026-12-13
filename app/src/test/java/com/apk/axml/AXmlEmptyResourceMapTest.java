package com.apk.axml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.apk.axml.aXMLUtils.AXmlResourceParser;

import org.junit.Test;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Obfuscated manifests often come back with an empty or damaged resource id
 * table. The editor has to decode them from the string pool instead of failing
 * the whole file, because there is nothing else to recover the attribute names
 * from.
 */
public class AXmlEmptyResourceMapTest {

    private static final int AXML_FILE = 0x00080003;
    private static final int STRING_POOL = 0x001C0001;
    private static final int RESOURCE_MAP = 0x00080180;
    private static final int START_TAG = 0x00100102;
    private static final int END_TAG = 0x00100103;

    private static final String[] POOL = {
            "manifest", "package", "com.example.obfuscated"
    };

    @Test
    public void zeroSizeResourceMapDecodes() throws Exception {
        String text = decode(manifest(resourceMap(0)));
        assertTrue(text.contains("<manifest"));
        assertTrue(text.contains("package=\"com.example.obfuscated\""));
    }

    @Test
    public void shortResourceMapSizeDecodes() throws Exception {
        // 4 bytes cannot hold a chunk header, let alone an id; older builds
        // aborted here with "Invalid resource ids size (4)".
        String text = decode(manifest(resourceMap(4)));
        assertTrue(text.contains("package=\"com.example.obfuscated\""));
    }

    @Test
    public void omittedResourceMapDecodes() throws Exception {
        String text = decode(manifest(null));
        assertTrue(text.contains("package=\"com.example.obfuscated\""));
    }

    @Test
    public void truncatedResourceMapDoesNotThrow() throws Exception {
        // Declares four ids but the file ends after the first one.
        byte[] truncated = concat(fileHeader(0), stringPool(POOL),
                rawInt(RESOURCE_MAP), rawInt(24), rawInt(0x7F010001));
        String text = decode(truncated);
        // The document ends at the broken table, but it must not throw.
        assertTrue(text.startsWith("<?xml"));
        assertFalse(text.contains("package="));
    }

    @Test
    public void validResourceMapStillMapsAttributeName() throws Exception {
        byte[] axml = manifest(resourceMap(20, 0, 0x7F010001, 0));
        AXmlResourceParser parser = new AXmlResourceParser();
        parser.open(new ByteArrayInputStream(axml));
        while (parser.next() != XmlPullParser.START_TAG) {
            // advance to the root element
        }
        assertEquals(0x7F010001, parser.getAttributeNameResource(0));
        parser.close();

        String text = decode(axml);
        assertTrue(text.contains("package=\"com.example.obfuscated\""));
    }

    @Test
    public void emptyResourceMapReportsNoAttributeId() throws Exception {
        byte[] axml = manifest(resourceMap(0));
        AXmlResourceParser parser = new AXmlResourceParser();
        parser.open(new ByteArrayInputStream(axml));
        while (parser.next() != XmlPullParser.START_TAG) {
            // advance to the root element
        }
        assertEquals(0, parser.getAttributeNameResource(0));
        parser.close();
    }

    @Test
    public void mapLongerThanStringPoolStillDecodes() throws Exception {
        // Protected manifests can carry more ids than the pool has strings;
        // Android ignores the extras, the parser has to do the same.
        byte[] axml = manifest(resourceMap(24, 0, 0x7F010001, 0x7F010002, 0x7F010003));
        String text = decode(axml);
        assertTrue(text.contains("package=\"com.example.obfuscated\""));

        AXmlResourceParser parser = new AXmlResourceParser();
        parser.open(new ByteArrayInputStream(axml));
        while (parser.next() != XmlPullParser.START_TAG) {
            // advance to the root element
        }
        assertEquals(0x7F010001, parser.getAttributeNameResource(0));
        parser.close();
    }

    private static String decode(byte[] axml) throws Exception {
        return new aXMLDecoder(new ByteArrayInputStream(axml)).decodeAsString();
    }

    // --- minimal AXML writer ------------------------------------------------

    private static byte[] manifest(byte[] resourceMap) {
        byte[] pool = stringPool(POOL);
        byte[] start = startTag();
        byte[] end = endTag();
        byte[] body = concat(pool, resourceMap, start, end);
        return concat(fileHeader(body.length), body);
    }

    private static byte[] fileHeader(int totalSize) {
        return concat(rawInt(AXML_FILE), rawInt(totalSize));
    }

    private static byte[] resourceMap(int declaredSize, int... ids) {
        return concat(rawInt(RESOURCE_MAP), rawInt(declaredSize), ints(ids));
    }

    private static byte[] stringPool(String[] strings) {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] offsets = new int[strings.length];
        for (int i = 0; i < strings.length; i++) {
            offsets[i] = data.size();
            byte[] utf16 = strings[i].getBytes(StandardCharsets.UTF_16LE);
            data.write(utf16.length / 2 & 0xFF);
            data.write(utf16.length / 2 >>> 8);
            data.write(utf16, 0, utf16.length);
            data.write(0);
            data.write(0);
        }
        int stringsStart = 28 + offsets.length * 4;
        return concat(
                rawInt(STRING_POOL),
                rawInt(stringsStart + data.size()),
                rawInt(strings.length),
                rawInt(0),
                rawInt(0),
                rawInt(stringsStart),
                rawInt(0),
                ints(offsets),
                data.toByteArray());
    }

    private static byte[] startTag() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeInt(out, START_TAG);
        writeInt(out, 56);
        writeInt(out, 1);
        writeInt(out, -1);
        writeInt(out, -1);
        writeInt(out, 0);
        writeShort(out, 20);
        writeShort(out, 20);
        writeShort(out, 1);
        writeShort(out, 0);
        writeShort(out, 0);
        writeShort(out, 0);
        writeInt(out, -1);
        writeInt(out, 1);
        writeInt(out, 2);
        writeShort(out, 8);
        out.write(0);
        out.write(3);
        writeInt(out, 2);
        return out.toByteArray();
    }

    private static byte[] endTag() {
        return concat(
                rawInt(END_TAG),
                rawInt(24),
                rawInt(1),
                rawInt(-1),
                rawInt(-1),
                rawInt(0));
    }

    private static byte[] ints(int[] values) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int value : values) writeInt(out, value);
        return out.toByteArray();
    }

    private static byte[] rawInt(int value) {
        return ints(new int[]{value});
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write(value & 0xFF);
        out.write(value >>> 8 & 0xFF);
        out.write(value >>> 16 & 0xFF);
        out.write(value >>> 24 & 0xFF);
    }

    private static void writeShort(ByteArrayOutputStream out, int value) {
        out.write(value & 0xFF);
        out.write(value >>> 8 & 0xFF);
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            if (part != null) out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }
}
