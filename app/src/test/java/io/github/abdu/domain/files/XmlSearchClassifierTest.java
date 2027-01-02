package io.github.abdu.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.abdu.domain.files.XmlSearchOptions.XmlSearchType;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import io.github.abdu.domain.files.PlainXmlSearchScanner;
import io.github.abdu.domain.files.XmlSearchOptions;

/**
 * Pure-Java unit tests for categorized XML search scanning and TransferControl cancellation.
 */
public class XmlSearchClassifierTest {

    private static final String SAMPLE_XML =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                    + "<LinearLayout android:background=\"#FF112233\"\n"
                    + "    android:text=\"Save Settings\"\n"
                    + "    android:id=\"@7F080042\"\n"
                    + "    android:maxLines=\"3\"\n"
                    + "    android:minWidth=\"0x00000010\" />\n"
                    + "<TextView android:textColor=\"#CCAA00\">Hello World</TextView>\n";

    @Test
    public void plainXmlStringModeFindsAttributeAndElementStringsOnly() {
        List<ContentHit> hits = new ArrayList<>();
        XmlSearchOptions opts = new XmlSearchOptions(XmlSearchType.STRING, true, false, false, false);
        PlainXmlSearchScanner.searchPlainXml(SAMPLE_XML, new File("layout.xml"), "layout.xml",
                "save settings", opts, null, hits, 500);
        assertEquals(1, hits.size());
        assertTrue(hits.get(0).snippet().contains("Save Settings"));

        hits.clear();
        PlainXmlSearchScanner.searchPlainXml(SAMPLE_XML, new File("layout.xml"), "layout.xml",
                "hello", opts, null, hits, 500);
        assertEquals(1, hits.size());
        assertTrue(hits.get(0).snippet().contains("Hello World"));

        // Color hex should not match in STRING mode
        hits.clear();
        PlainXmlSearchScanner.searchPlainXml(SAMPLE_XML, new File("layout.xml"), "layout.xml",
                "#ff112233", opts, null, hits, 500);
        assertEquals(0, hits.size());
    }

    @Test
    public void plainXmlColorAndIntegerAndResourceIdModesIsolateTargets() {
        List<ContentHit> colorHits = new ArrayList<>();
        PlainXmlSearchScanner.searchPlainXml(SAMPLE_XML, new File("layout.xml"), "layout.xml",
                "ccaa00", new XmlSearchOptions(XmlSearchType.COLOR, true, false, false, false),
                null, colorHits, 500);
        assertEquals(1, colorHits.size());
        assertTrue(colorHits.get(0).snippet().contains("#CCAA00"));

        List<ContentHit> intHits = new ArrayList<>();
        PlainXmlSearchScanner.searchPlainXml(SAMPLE_XML, new File("layout.xml"), "layout.xml",
                "3", new XmlSearchOptions(XmlSearchType.INTEGER, true, false, false, false),
                null, intHits, 500);
        assertEquals(1, intHits.size());
        assertTrue(intHits.get(0).snippet().contains("maxLines=\"3\""));

        List<ContentHit> resHits = new ArrayList<>();
        PlainXmlSearchScanner.searchPlainXml(SAMPLE_XML, new File("layout.xml"), "layout.xml",
                "0x7f080042", new XmlSearchOptions(XmlSearchType.RESOURCE_ID, true, false, false, false),
                null, resHits, 500);
        assertEquals(1, resHits.size());
        assertTrue(resHits.get(0).snippet().contains("@7F080042"));
    }

    @Test
    public void matchCaseAndRegexWorkInPlainXml() {
        List<ContentHit> caseMiss = new ArrayList<>();
        PlainXmlSearchScanner.searchPlainXml(SAMPLE_XML, new File("layout.xml"), "layout.xml",
                "save settings", new XmlSearchOptions(XmlSearchType.STRING, true, false, true, false),
                null, caseMiss, 500);
        assertEquals(0, caseMiss.size());

        List<ContentHit> regexHits = new ArrayList<>();
        Pattern p = Pattern.compile("^#CC[0-9A-F]{4}$");
        PlainXmlSearchScanner.searchPlainXml(SAMPLE_XML, new File("layout.xml"), "layout.xml",
                p.pattern(), new XmlSearchOptions(XmlSearchType.COLOR, true, false, true, true),
                p, regexHits, 500);
        assertEquals(1, regexHits.size());
    }

    @Test
    public void parseOptionalResourceIdParsesHexVariants() {
        assertEquals(Integer.valueOf(0x7F080042), PlainXmlSearchScanner.parseOptionalResourceId("0x7f080042"));
        assertEquals(Integer.valueOf(0x7F080042), PlainXmlSearchScanner.parseOptionalResourceId("@7F080042"));
        assertEquals(Integer.valueOf(0x7F080042), PlainXmlSearchScanner.parseOptionalResourceId("?7f080042"));
        assertEquals(Integer.valueOf(0x7F080042), PlainXmlSearchScanner.parseOptionalResourceId("7f080042"));
        assertNull(PlainXmlSearchScanner.parseOptionalResourceId("app_name"));
    }

    @Test
    public void detectsBinaryXmlHeader() {
        byte[] fakeBinary = new byte[]{0x03, 0x00, 0x08, 0x00, 0x01, 0x02};
        assertTrue(PlainXmlSearchScanner.isBinaryXml(fakeBinary));
        assertFalse(PlainXmlSearchScanner.isBinaryXml("plain".getBytes()));
    }

    @Test
    public void transferControlCancellationThrowsAtCheckpoint() {
        TransferControl control = new TransferControl();
        control.checkpoint();
        control.cancel();
        assertTrue(control.isCancelled());
        boolean threw = false;
        try {
            control.checkpoint();
        } catch (TransferCancelledException expected) {
            threw = true;
        }
        assertTrue(threw);
        assertNotNull(XmlSearchOptions.defaults(true, false, false));
    }
}
