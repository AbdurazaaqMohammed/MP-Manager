package io.github.abdurazaaqmohammed.feature.editor;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.editor.XmlEditorModePolicy;

public class XmlEditorModePolicyTest {

    @Test
    public void matchesAndroidResourceXmlWithHeaderAndComments() {
        String head = "\uFEFF<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<!-- exported strings -->\n"
                + "<resources>\n"
                + "    <string name=\"app_name\">App</string>\n"
                + "</resources>";
        assertTrue(XmlEditorModePolicy.isTranslatableXml(
                false, false, "text.xml", "strings_export_91.xml", null, head));
        assertTrue(XmlEditorModePolicy.isTranslatableXml(
                false, false, null, "STRINGS.XML (root)", null, head));
        assertTrue(XmlEditorModePolicy.isTranslatableXml(
                false, false, null, "document", null, head));
    }

    @Test
    public void rejectsSmaliAxmlManifestAndLayouts() {
        String resourcesHead = "<resources><string name=\"a\">b</string></resources>";
        assertFalse(XmlEditorModePolicy.isTranslatableXml(
                true, false, "text.xml", "strings.xml", null, resourcesHead));
        assertFalse(XmlEditorModePolicy.isTranslatableXml(
                false, true, "text.xml", "strings.xml", null, resourcesHead));
        assertFalse(XmlEditorModePolicy.isTranslatableXml(
                false, false, "text.xml", "AndroidManifest.xml", null, resourcesHead));
        assertFalse(XmlEditorModePolicy.isTranslatableXml(
                false, false, "text.xml", "activity_main.xml", null,
                "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"/>"));
        assertFalse(XmlEditorModePolicy.isTranslatableXml(
                false, false, "text.xml", "pom.xml", null, "<project></project>"));
    }
}
