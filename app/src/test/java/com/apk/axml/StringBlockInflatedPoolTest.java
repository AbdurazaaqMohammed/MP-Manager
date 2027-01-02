package com.apk.axml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.apk.axml.aXMLUtils.AXmlResourceParser;
import com.apk.axml.aXMLUtils.IntReader;
import com.apk.axml.aXMLUtils.StringBlock;
import com.apk.axml.aXMLUtils.StringPoolChunk;

import org.junit.Test;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import io.github.abdu.ui.main.MainActivity;

/**
 * NPVM-protected manifests inflate the string pool's declared stringCount
 * (1097 declared vs 203 real in the wild) while keeping the strings at the
 * declared stringsOffset, inject a bogus {@code android:tag} attribute with
 * an out-of-range string index on every element, and leave many attribute
 * names as the empty pool string, reachable only via the ResourceMap chunk.
 * These tests build such a file synthetically at test time (no fixture).
 */
public class StringBlockInflatedPoolTest {

    // Pool indices used by the synthetic document below.
    private static final int S_EMPTY = 0;
    private static final int S_MANIFEST = 1;
    private static final int S_ANDROID_PREFIX = 2;
    private static final int S_ANDROID_NS = 3;
    private static final int S_NAME = 4;
    private static final int S_TAG = 5;
    private static final int S_ACTIVITY = 10;

    private static final String[] STRINGS = {
            "",
            "manifest",
            "android",
            "http://schemas.android.com/apk/res/android",
            "name",
            "tag",
            "versionCode",
            "",
            "com.example.MainActivity",
            "should-not-appear",
            "activity",
    };

    private static final int INFLATED_COUNT = 1097;
    private static final int BOGUS_INDEX = 20375;
    private static final int TYPE_STRING = 3;
    private static final int TYPE_INT_DEC = 16;

    private static ByteBuffer le(int capacity) {
        return ByteBuffer.allocate(capacity).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static byte[] buildUtf16Pool(String[] strings, int declaredCount) {
        byte[][] encoded = new byte[strings.length][];
        int dataLength = 0;
        for (int i = 0; i < strings.length; i++) {
            byte[] body = strings[i].getBytes(StandardCharsets.UTF_16LE);
            ByteBuffer one = le(2 + body.length + 2);
            one.putShort((short) strings[i].length());
            one.put(body);
            one.putShort((short) 0);
            encoded[i] = one.array();
            dataLength += encoded[i].length;
        }
        int stringsOffset = 28 + strings.length * 4;
        int chunkSize = stringsOffset + dataLength;
        chunkSize += (4 - chunkSize % 4) % 4;

        ByteBuffer out = le(chunkSize);
        out.putInt((28 << 16) | 0x0001);
        out.putInt(chunkSize);
        out.putInt(declaredCount);
        out.putInt(0); // styleCount
        out.putInt(0); // flags: UTF-16
        out.putInt(stringsOffset);
        out.putInt(0); // stylesOffset
        int offset = 0;
        for (byte[] one : encoded) {
            out.putInt(offset);
            offset += one.length;
        }
        for (byte[] one : encoded) {
            out.put(one);
        }
        return out.array();
    }

    private static byte[] chunk(int type, int headerSize, byte[] body) {
        ByteBuffer out = le(8 + body.length);
        out.putInt((headerSize << 16) | type);
        out.putInt(8 + body.length);
        out.put(body);
        return out.array();
    }

    /** One 20-byte binary XML attribute: {ns, name, rawValue, type, data}. */
    private static void putAttr(ByteBuffer out, int ns, int name, int raw, int type, int data) {
        out.putInt(ns);
        out.putInt(name);
        out.putInt(raw);
        out.putShort((short) 8);
        out.put((byte) 0);
        out.put((byte) type);
        out.putInt(data);
    }

    private static byte[] startTag(int nameIndex, int[][] attrs) {
        return startTag(nameIndex, attrs, 20);
    }

    private static byte[] startTag(int nameIndex, int[][] attrs, int attrStride) {
        // NPVM wide-attribute chunks also carry trailing junk after the
        // last attribute, inside the declared chunk size.
        int trailing = attrStride > 20 ? 16 : 0;
        ByteBuffer out = le(36 + attrs.length * attrStride + trailing);
        out.putInt((16 << 16) | 0x0102);
        out.putInt(36 + attrs.length * attrStride + trailing);
        out.putInt(0);  // lineNumber
        out.putInt(-1); // comment
        out.putInt(-1); // namespace URI
        out.putInt(nameIndex);
        out.putShort((short) 20); // attributeStart
        out.putShort((short) attrStride); // attributeSize
        out.putShort((short) attrs.length);
        out.putShort((short) 0);  // id index
        out.putShort((short) 0);  // class index
        out.putShort((short) 0);  // style index
        for (int[] attr : attrs) {
            putAttr(out, attr[0], attr[1], attr[2], attr[3], attr[4]);
            for (int extra = 20; extra < attrStride; extra += 4) {
                out.putInt(0x0BADF00D);
            }
        }
        for (int t = 0; t < trailing; t += 4) {
            out.putInt(t == 0 ? 0x0001561E : 0);
        }
        return out.array();
    }

    private static byte[] endTag(int nameIndex) {
        ByteBuffer out = le(24);
        out.putInt((16 << 16) | 0x0103);
        out.putInt(24);
        out.putInt(0);
        out.putInt(-1);
        out.putInt(-1);
        out.putInt(nameIndex);
        return out.array();
    }

    private static byte[] buildAxml() {
        return buildAxml(20);
    }

    private static byte[] buildAxml(int attrStride) {
        // ResourceMap: pool index 0 (the empty name) is android:versionCode.
        ByteBuffer resourceIds = le(7 * 4);
        resourceIds.putInt(0x0101021B);
        for (int i = 1; i < 7; i++) {
            resourceIds.putInt(0);
        }
        ByteBuffer startNs = le(16);
        startNs.putInt(0);
        startNs.putInt(-1);
        startNs.putInt(S_ANDROID_PREFIX);
        startNs.putInt(S_ANDROID_NS);

        byte[][] parts = {
                buildUtf16Pool(STRINGS, INFLATED_COUNT),
                chunk(0x0180, 8, resourceIds.array()),
                chunk(0x0100, 16, startNs.array()),
                startTag(S_MANIFEST, new int[][]{
                        // Empty pool name, resolved via ResourceMap to versionCode.
                        {S_ANDROID_NS, S_EMPTY, -1, TYPE_INT_DEC, 42},
                        // Bogus injected attribute: string index far out of range.
                        {S_ANDROID_NS, S_TAG, BOGUS_INDEX, TYPE_STRING, BOGUS_INDEX},
                        // Empty pool name with no resource id: must be skipped.
                        {S_ANDROID_NS, 7, 9, TYPE_STRING, 9},
                }, attrStride),
                startTag(S_ACTIVITY, new int[][]{
                        {S_ANDROID_NS, S_NAME, 8, TYPE_STRING, 8},
                }, attrStride),
                endTag(S_ACTIVITY),
                endTag(S_MANIFEST),
        };
        int total = 8;
        for (byte[] part : parts) {
            total += part.length;
        }
        ByteBuffer out = le(total);
        out.putInt((8 << 16) | 0x0003);
        out.putInt(total);
        for (byte[] part : parts) {
            out.put(part);
        }
        return out.array();
    }

    @Test
    public void inflatedStringCountPoolDecodesRealStrings() throws Exception {
        StringBlock block = StringBlock.read(new IntReader(
                new ByteArrayInputStream(buildUtf16Pool(STRINGS, INFLATED_COUNT)), false));
        assertEquals("manifest", block.getString(S_MANIFEST));
        assertEquals("activity", block.getString(S_ACTIVITY));
        assertEquals("", block.getString(S_EMPTY));
        // Indices at/past the real count (but below the inflated declared
        // count, and far beyond it) resolve to null instead of garbage.
        assertNull(block.getString(STRINGS.length));
        assertNull(block.getString(BOGUS_INDEX));
        assertNull(block.getString(-1));
    }

    @Test
    public void honestStringCountPoolStillDecodes() throws Exception {
        StringBlock block = StringBlock.read(new IntReader(
                new ByteArrayInputStream(buildUtf16Pool(STRINGS, STRINGS.length)), false));
        assertEquals("manifest", block.getString(S_MANIFEST));
        assertEquals("should-not-appear", block.getString(9));
    }

    @Test
    public void decoderSkipsBogusTagAndResolvesEmptyNameViaResourceId() throws Exception {
        String out = new aXMLDecoder(new ByteArrayInputStream(buildAxml())).decodeAsString();
        assertTrue(out, out.contains("<manifest"));
        assertTrue(out, out.contains("android:versionCode=\"42\""));
        assertTrue(out, out.contains("com.example.MainActivity"));
        assertTrue(out, out.contains("<activity"));
        assertTrue(out, out.contains("</manifest>"));
        assertFalse(out, out.contains("android:tag"));
        assertFalse(out, out.contains("should-not-appear"));
    }

    private static byte[] buildAxmlWithBlankElement() {
        ByteBuffer resourceIds = le(7 * 4);
        resourceIds.putInt(0x0101021B);
        for (int i = 1; i < 7; i++) {
            resourceIds.putInt(0);
        }
        ByteBuffer startNs = le(16);
        startNs.putInt(0);
        startNs.putInt(-1);
        startNs.putInt(S_ANDROID_PREFIX);
        startNs.putInt(S_ANDROID_NS);

        byte[][] parts = {
                buildUtf16Pool(STRINGS, INFLATED_COUNT),
                chunk(0x0180, 8, resourceIds.array()),
                chunk(0x0100, 16, startNs.array()),
                startTag(S_MANIFEST, new int[][]{
                        {S_ANDROID_NS, S_EMPTY, -1, TYPE_INT_DEC, 42},
                }),
                // NPVM blanks this element's name to the empty pool string
                // (in the wild: the aapt-generated <permission> definition),
                // with a child nested inside it.
                startTag(S_EMPTY, new int[][]{
                        {S_ANDROID_NS, S_NAME, 9, TYPE_STRING, 9},
                }),
                startTag(S_ACTIVITY, new int[][]{
                        {S_ANDROID_NS, S_NAME, 8, TYPE_STRING, 8},
                }),
                endTag(S_ACTIVITY),
                endTag(S_EMPTY),
                endTag(S_MANIFEST),
        };
        int total = 8;
        for (byte[] part : parts) {
            total += part.length;
        }
        ByteBuffer out = le(total);
        out.putInt((8 << 16) | 0x0003);
        out.putInt(total);
        for (byte[] part : parts) {
            out.put(part);
        }
        return out.array();
    }

    @Test
    public void decoderSkipsBlankNamedElementSubtreeAndRoundTrips() throws Exception {
        // Regression: a blank-named element used to decode to
        // "< android:name=...>", which the encoder's pull parser rejects, so
        // every save of an NPVM manifest failed before writing a byte.
        String out = new aXMLDecoder(new ByteArrayInputStream(buildAxmlWithBlankElement())).decodeAsString();
        assertTrue(out, out.contains("android:versionCode=\"42\""));
        assertFalse(out, out.contains("< android:name"));
        assertFalse(out, out.contains("should-not-appear"));
        assertFalse(out, out.contains("com.example.MainActivity"));

        byte[] encoded = new aXMLEncoder().encodeString(
                out, null, null, StringPoolChunk.Encoding.UTF8);
        assertTrue(encoded.length > 0);
        String back = new aXMLDecoder(new ByteArrayInputStream(encoded)).decodeAsString();
        assertTrue(back, back.contains("android:versionCode=\"42\""));
        assertTrue(back, back.contains("<manifest"));
    }

    @Test
    public void roundTripRestoresAndroidAttrIdsWithoutContext() throws Exception {
        String out = new aXMLDecoder(new ByteArrayInputStream(buildAxml())).decodeAsString();
        byte[] encoded = new aXMLEncoder().encodeString(
                out, null, null, StringPoolChunk.Encoding.UTF8);
        AXmlResourceParser parser = new AXmlResourceParser();
        parser.open(new ByteArrayInputStream(encoded));
        while (parser.next() != XmlPullParser.START_TAG) {
            // advance to the root element
        }
        int versionCodeResId = -1;
        for (int i = 0; i < parser.getAttributeCount(); i++) {
            if ("versionCode".equals(parser.getAttributeName(i))) {
                versionCodeResId = parser.getAttributeNameResource(i);
            }
        }
        parser.close();
        assertEquals(0x0101021B, versionCodeResId);
    }

    @Test
    public void decoderHandlesWideAttributeStride() throws Exception {
        // NPVM manifests declare a 24-byte attribute stride with an extra
        // trailing int per attribute; the parser must stride by the declared
        // attributeSize instead of assuming 20 bytes.
        String out = new aXMLDecoder(new ByteArrayInputStream(buildAxml(24))).decodeAsString();
        assertTrue(out, out.contains("android:versionCode=\"42\""));
        assertTrue(out, out.contains("com.example.MainActivity"));
        assertFalse(out, out.contains("android:tag"));
    }
}
