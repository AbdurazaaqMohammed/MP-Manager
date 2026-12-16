package com.apk.axml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import com.apk.axml.aXMLUtils.AXmlResourceParser;
import com.apk.axml.aXMLUtils.StringPoolChunk;
import com.apk.axml.serializableItems.ResEntry;

import org.junit.Test;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.List;

/**
 * Saving an edited manifest has to restore attribute resource ids from the
 * resource table of the APK being edited. The editor runs inside a different
 * package, so resolving names against its own resources gives 0 and would
 * strip the ids of every custom attribute.
 */
public class AXmlAttributeIdRoundTripTest {

    private static final String APP_URI = "http://schemas.android.com/apk/res/com.example.app";
    private static final int CUSTOM_ATTR_ID = 0x7F010001;

    @Test
    public void encodedManifestKeepsAttributeIdFromResourceTable() throws Exception {
        byte[] axml = encode(
                "<manifest xmlns:app=\"" + APP_URI + "\" package=\"com.example.app\""
                        + " app:customAttr=\"hello\"/>",
                Collections.singletonList(new ResEntry(CUSTOM_ATTR_ID, "@attr/customAttr", "")));

        AXmlResourceParser parser = open(axml);
        assertEquals(2, parser.getAttributeCount());

        int index = indexOf(parser, "customAttr");
        assertEquals(CUSTOM_ATTR_ID, parser.getAttributeNameResource(index));
        assertEquals("hello", parser.getAttributeValue(index));
        parser.close();
    }

    @Test
    public void unresolvedAttributeDoesNotDropLaterIds() throws Exception {
        // app:unknown comes after the resolvable attribute in the string
        // pool; the id map must still keep the first one in place.
        byte[] axml = encode(
                "<manifest xmlns:app=\"" + APP_URI + "\" package=\"com.example.app\""
                        + " app:customAttr=\"hello\" app:unknownAttr=\"x\"/>",
                Collections.singletonList(new ResEntry(CUSTOM_ATTR_ID, "@attr/customAttr", "")));

        AXmlResourceParser parser = open(axml);
        assertEquals(CUSTOM_ATTR_ID, parser.getAttributeNameResource(indexOf(parser, "customAttr")));
        assertEquals(0, parser.getAttributeNameResource(indexOf(parser, "unknownAttr")));
        parser.close();
    }

    @Test
    public void stringTypedManifestAttributesDoNotDegradeToNumbers() throws Exception {
        byte[] axml = encode(
                "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\""
                        + " package=\"com.example.plus\""
                        + " android:versionCode=\"30257\""
                        + " android:versionName=\"20.0\""
                        + " android:compileSdkVersion=\"37\""
                        + " android:compileSdkVersionCodename=\"17\""
                        + " platformBuildVersionName=\"17\"/>",
                null);

        AXmlResourceParser parser = open(axml);
        int vnIdx = indexOf(parser, "versionName");
        int codenameIdx = indexOf(parser, "compileSdkVersionCodename");
        int pbvnIdx = indexOf(parser, "platformBuildVersionName");
        int vcIdx = indexOf(parser, "versionCode");

        assertEquals(0x03, parser.getAttributeValueType(vnIdx));
        assertEquals("20.0", parser.getAttributeValue(vnIdx));
        assertEquals(0x03, parser.getAttributeValueType(codenameIdx));
        assertEquals("17", parser.getAttributeValue(codenameIdx));
        assertEquals(0x03, parser.getAttributeValueType(pbvnIdx));
        assertEquals("17", parser.getAttributeValue(pbvnIdx));
        assertEquals(0x10, parser.getAttributeValueType(vcIdx));
        assertEquals(30257, parser.getAttributeValueData(vcIdx));
        parser.close();
    }

    private static byte[] encode(String xml, List<ResEntry> entries) throws Exception {
        return new aXMLEncoder().encodeString(xml, null, entries, StringPoolChunk.Encoding.UTF8);
    }

    private static AXmlResourceParser open(byte[] axml) throws Exception {
        AXmlResourceParser parser = new AXmlResourceParser();
        parser.open(new ByteArrayInputStream(axml));
        while (parser.next() != XmlPullParser.START_TAG) {
            // advance to the root element
        }
        return parser;
    }

    private static int indexOf(AXmlResourceParser parser, String name) {
        for (int i = 0; i < parser.getAttributeCount(); i++) {
            if (name.equals(parser.getAttributeName(i))) return i;
        }
        assertNotNull("attribute " + name + " missing", null);
        return -1;
    }
}
