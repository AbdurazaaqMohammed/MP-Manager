package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.XmlBlockIndentRules;

public class XmlBlockIndentRulesTest {

    // --- isInlinedElement (original: ApkManifestEditor#isInlinedElement, lines 120-123) ---

    @Test
    public void isInlinedElementTrueWhenTagCarriesAssignment() {
        assertTrue(XmlBlockIndentRules.defaultInstance.isInlinedElement("name=\"x\"", "name"));
    }

    @Test
    public void isInlinedElementFalseForRowMarker() {
        assertFalse(XmlBlockIndentRules.defaultInstance.isInlinedElement("name=\"x\"", "=\""));
    }

    @Test
    public void isInlinedElementFalseForNullTag() {
        assertFalse(XmlBlockIndentRules.defaultInstance.isInlinedElement(null, "name"));
    }

    @Test
    public void isInlinedElementFalseForEmptyTag() {
        assertFalse(XmlBlockIndentRules.defaultInstance.isInlinedElement("", "name"));
    }

    @Test
    public void isInlinedElementTrueWithBlankPadding() {
        assertTrue(XmlBlockIndentRules.defaultInstance.isInlinedElement("   name=\"x\"   ", "name"));
    }

    @Test
    public void isInlinedElementTrueForNullMiddleTag() {
        assertTrue(XmlBlockIndentRules.defaultInstance.isInlinedElement("name=\"x\"", null));
    }

    // --- isSingleLineTag (original: ApkManifestEditor#isSingleLineTag, lines 163-168) ---

    @Test
    public void isSingleLineTagFalseForNullRaw() {
        assertFalse(XmlBlockIndentRules.defaultInstance.isSingleLineTag(null, "manifest"));
    }

    @Test
    public void isSingleLineTagFalseForEmptyRaw() {
        assertFalse(XmlBlockIndentRules.defaultInstance.isSingleLineTag("", "view"));
    }

    @Test
    public void isSingleLineTagFalseForRowMarker() {
        assertFalse(XmlBlockIndentRules.defaultInstance.isSingleLineTag("<view name=\"x\"/>", "=\""));
    }

    @Test
    public void isSingleLineTagTrueForInlinedAssignment() {
        assertTrue(XmlBlockIndentRules.defaultInstance.isSingleLineTag("<elem name=\"x\"/>", "elem"));
    }

    @Test
    public void isSingleLineTagTrueForSelfCloseSuffix() {
        assertTrue(XmlBlockIndentRules.defaultInstance.isSingleLineTag("<view/>", "view"));
    }

    @Test
    public void isSingleLineTagTrueForApplicationRow() {
        assertTrue(XmlBlockIndentRules.defaultInstance.isSingleLineTag("<application >", "application"));
    }

    @Test
    public void isSingleLineTagFalseForOpenRow() {
        assertFalse(XmlBlockIndentRules.defaultInstance.isSingleLineTag("<manifest", "manifest"));
    }

    @Test
    public void isSingleLineTagTrueWithBlankPadding() {
        assertTrue(XmlBlockIndentRules.defaultInstance.isSingleLineTag("   <view/>   ", "view"));
    }

    // --- indentPrefixOf (original: ApkManifestEditor#upsertApplicationAttr, lines 200-202) ---

    @Test
    public void indentPrefixOfReadsEightSpaceIndent() {
        assertEquals("        ", XmlBlockIndentRules.defaultInstance.indentPrefixOf("        name=\"v\""));
    }

    @Test
    public void indentPrefixOfReadsFourSpaceIndent() {
        assertEquals("    ", XmlBlockIndentRules.defaultInstance.indentPrefixOf("    name=\"v\""));
    }

    @Test
    public void indentPrefixOfYieldsEmptyWhenNoIndent() {
        assertEquals("", XmlBlockIndentRules.defaultInstance.indentPrefixOf("name=\"v\""));
    }

    @Test
    public void indentPrefixOfYieldsEmptyForEmptyInput() {
        assertEquals("", XmlBlockIndentRules.defaultInstance.indentPrefixOf(""));
    }

    @Test(expected = NullPointerException.class)
    public void indentPrefixOfThrowsForNullInput() {
        XmlBlockIndentRules.defaultInstance.indentPrefixOf(null);
    }

    @Test
    public void indentPrefixOfYieldsWholeStringWhenAllBlank() {
        assertEquals("    ", XmlBlockIndentRules.defaultInstance.indentPrefixOf("    "));
    }

    @Test
    public void indentPrefixOfReadsMixedBlankIndent() {
        assertEquals("\t  ", XmlBlockIndentRules.defaultInstance.indentPrefixOf("\t  x"));
    }
}
