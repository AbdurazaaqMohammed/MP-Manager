package io.github.abdurazaaqmohammed.re.translation;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import io.github.abdu.re.translation.XmlTranslationEngine;

public class XmlTranslationEngineTest {

    @Test
    public void extractsStringsArraysAndPluralsAndSkipsNonTranslatable() {
        String xml = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\r\n"
                + "<resources>\r\n"
                + "    <!-- <string name=\"commented\">Ignore me</string> -->\r\n"
                + "    <string name=\"app_name\">My App</string>\r\n"
                + "    <string name=\"pkg\" translatable=\"false\">com.example.app</string>\r\n"
                + "    <string name=\"empty\" />\r\n"
                + "    <string name=\"blank\">   </string>\r\n"
                + "    <string-array name=\"items\">\r\n"
                + "        <item>First</item>\r\n"
                + "        <item translatable=\"false\">Skip item</item>\r\n"
                + "        <item>Second</item>\r\n"
                + "    </string-array>\r\n"
                + "    <string-array name=\"tech\" translatable=\"false\">\r\n"
                + "        <item>Never translate</item>\r\n"
                + "    </string-array>\r\n"
                + "    <plurals name=\"files\">\r\n"
                + "        <item quantity=\"one\">%d file</item>\r\n"
                + "        <item quantity=\"other\">%d files</item>\r\n"
                + "    </plurals>\r\n"
                + "    <string name=\"repeat\">My App</string>\r\n"
                + "</resources>\r\n";

        XmlTranslationEngine.Document doc = XmlTranslationEngine.parse(xml);
        assertEquals(
                Arrays.asList("My App", "First", "Second", "%d file", "%d files"),
                doc.getUniqueStrings());

        Map<String, String> changes = new LinkedHashMap<>();
        changes.put("My App", "تطبيقي");
        changes.put("First", "الأول");
        changes.put("%d file", "ملف واحد (%d)");

        XmlTranslationEngine.ApplyResult result = doc.applyTranslations(changes);
        assertEquals(4, result.replacedOccurrences);
        String expected = xml
                .replace("<string name=\"app_name\">My App</string>",
                        "<string name=\"app_name\">تطبيقي</string>")
                .replace("<string name=\"repeat\">My App</string>",
                        "<string name=\"repeat\">تطبيقي</string>")
                .replace("<item>First</item>", "<item>الأول</item>")
                .replace("<item quantity=\"one\">%d file</item>",
                        "<item quantity=\"one\">ملف واحد (%d)</item>");
        assertEquals(expected, result.xmlText);
    }

    @Test
    public void preservesEntitiesCdataAndInlineMarkup() {
        String xml = "<resources>\n"
                + "    <string name=\"ent\">Save &amp; Exit &lt;now&gt; &#x2192; &quot;ok&quot; &apos;yes&apos;</string>\n"
                + "    <string name=\"cd\"><![CDATA[Hello <b>world</b>]]></string>\n"
                + "    <string name=\"rich\">Open <xliff:g id=\"name\">%1$s</xliff:g> <b>now</b></string>\n"
                + "</resources>";

        XmlTranslationEngine.Document doc = XmlTranslationEngine.parse(xml);
        assertEquals(Arrays.asList(
                "Save & Exit <now> → \"ok\" 'yes'",
                "Hello <b>world</b>",
                "Open <xliff:g id=\"name\">%1$s</xliff:g> <b>now</b>"),
                doc.getUniqueStrings());

        Map<String, String> changes = new LinkedHashMap<>();
        changes.put("Save & Exit <now> → \"ok\" 'yes'", "A & B <C>");
        changes.put("Hello <b>world</b>", "Hi ]]> there");
        changes.put("Open <xliff:g id=\"name\">%1$s</xliff:g> <b>now</b>",
                "افتح <xliff:g id=\"name\">%1$s</xliff:g> <b>الآن</b>");

        XmlTranslationEngine.ApplyResult result = doc.applyTranslations(changes);
        assertEquals(3, result.replacedOccurrences);
        assertEquals("<resources>\n"
                + "    <string name=\"ent\">A &amp; B &lt;C&gt;</string>\n"
                + "    <string name=\"cd\"><![CDATA[Hi ]]]]><![CDATA[> there]]></string>\n"
                + "    <string name=\"rich\">افتح <xliff:g id=\"name\">%1$s</xliff:g> <b>الآن</b></string>\n"
                + "</resources>", result.xmlText);
    }

    @Test
    public void handlesEmptyMapByteForByteAndQuotesInAttributes() {
        String xml = "\uFEFF<resources><string name=\"a\" desc=\"x > y\">Hello</string></resources>";
        XmlTranslationEngine.Document doc = XmlTranslationEngine.parse(xml);
        assertEquals(Collections.singletonList("Hello"), doc.getUniqueStrings());
        XmlTranslationEngine.ApplyResult result = doc.applyTranslations(Collections.emptyMap());
        assertEquals(0, result.replacedOccurrences);
        assertEquals(xml, result.xmlText);
    }

    @Test
    public void rejectsMalformedXml() {
        for (String bad : new String[]{
                "",
                "   ",
                "<resources><string name=\"a\">Hi</resources>",
                "<resources><!-- unclosed",
                "<resources><string name=\"a\">Hi</string>"
        }) {
            try {
                XmlTranslationEngine.parse(bad);
                fail("Expected IllegalArgumentException for: " + bad);
            } catch (IllegalArgumentException expected) {
                // ok
            }
        }
    }
}
