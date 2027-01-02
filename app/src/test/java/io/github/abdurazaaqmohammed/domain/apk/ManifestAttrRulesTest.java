package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;
import io.github.abdu.domain.apk.ManifestAttrRules;

public class ManifestAttrRulesTest {

    // --- appendDisabled (original: ApkManifestEditor#appendDisabled, line 1993) ---

    @Test
    public void appendDisabledNullThrowsNullPointer() {
        try {
            ManifestAttrRules.defaultInstance.appendDisabled(null);
            fail("Expected NullPointerException for null input");
        } catch (NullPointerException expected) {
            // The verbatim copy keeps the original null failure.
        }
    }

    @Test
    public void appendDisabledInsertsMarkerBeforeEquals() {
        assertEquals("foo_disabled=",
                ManifestAttrRules.defaultInstance.appendDisabled("foo="));
    }

    @Test
    public void appendDisabledAppendsWhenEqualsIsFirstChar() {
        // middleTag "=\"" has '=' at index 0, so the append branch runs.
        assertEquals("=\"_disabled",
                ManifestAttrRules.defaultInstance.appendDisabled("=\""));
    }

    @Test
    public void appendDisabledKeepsEmptyAndBlankInput() {
        assertEquals("", ManifestAttrRules.defaultInstance.appendDisabled(""));
        assertEquals("   ", ManifestAttrRules.defaultInstance.appendDisabled("   "));
    }

    @Test
    public void appendDisabledHandlesQuotesAndNewlines() {
        assertEquals("a\"_disabled=",
                ManifestAttrRules.defaultInstance.appendDisabled("a\"="));
        assertEquals("foo\n_disabled=",
                ManifestAttrRules.defaultInstance.appendDisabled("foo\n="));
        assertEquals("foo_disabled=\n",
                ManifestAttrRules.defaultInstance.appendDisabled("foo=\n"));
    }

    // --- toBitmapPath (original: ApkManifestEditor#toBitmapPath, line 867) ---

    @Test
    public void toBitmapPathNullThrowsNullPointer() {
        try {
            ManifestAttrRules.defaultInstance.toBitmapPath(null);
            fail("Expected NullPointerException for null input");
        } catch (NullPointerException expected) {
            // The verbatim copy keeps the original null failure.
        }
    }

    @Test
    public void toBitmapPathReplacesXmlExtension() {
        assertEquals("res/drawable/icon.png",
                ManifestAttrRules.defaultInstance.toBitmapPath("res/drawable/icon.xml"));
    }

    @Test
    public void toBitmapPathHandlesShortAndEmptyInputs() {
        assertEquals(".png", ManifestAttrRules.defaultInstance.toBitmapPath(".xml"));
        assertEquals("x.png", ManifestAttrRules.defaultInstance.toBitmapPath("x.xml"));
        try {
            ManifestAttrRules.defaultInstance.toBitmapPath("");
            fail("Expected StringIndexOutOfBoundsException for empty input");
        } catch (StringIndexOutOfBoundsException expected) {
            // substring(0, -4) fails, same as the original method.
        }
    }

    @Test
    public void toBitmapPathHandlesQuotesAndNewlines() {
        assertEquals("a\"b.png",
                ManifestAttrRules.defaultInstance.toBitmapPath("a\"b.xml"));
        assertEquals("icon\n.png",
                ManifestAttrRules.defaultInstance.toBitmapPath("icon\n.xml"));
    }

    // --- isIconImageExt (original: ApkManifestEditor#isIconImageExt, line 1089) ---

    @Test
    public void isIconImageExtRejectsNullAndEmpty() {
        assertFalse(ManifestAttrRules.defaultInstance.isIconImageExt(null));
        assertFalse(ManifestAttrRules.defaultInstance.isIconImageExt(""));
    }

    @Test
    public void isIconImageExtAcceptsKnownFormats() {
        assertTrue(ManifestAttrRules.defaultInstance.isIconImageExt("png"));
        assertTrue(ManifestAttrRules.defaultInstance.isIconImageExt("webp"));
        assertTrue(ManifestAttrRules.defaultInstance.isIconImageExt("jpg"));
        assertTrue(ManifestAttrRules.defaultInstance.isIconImageExt("jpeg"));
    }

    @Test
    public void isIconImageExtIsCaseSensitive() {
        assertFalse(ManifestAttrRules.defaultInstance.isIconImageExt("PNG"));
        assertFalse(ManifestAttrRules.defaultInstance.isIconImageExt("Png"));
        assertFalse(ManifestAttrRules.defaultInstance.isIconImageExt("xml"));
    }

    @Test
    public void isIconImageExtRejectsDecoratedValues() {
        assertFalse(ManifestAttrRules.defaultInstance.isIconImageExt("png "));
        assertFalse(ManifestAttrRules.defaultInstance.isIconImageExt("\"png\""));
        assertFalse(ManifestAttrRules.defaultInstance.isIconImageExt("png\n"));
        assertFalse(ManifestAttrRules.defaultInstance.isIconImageExt("png.xml"));
    }
}
