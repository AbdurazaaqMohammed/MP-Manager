package io.github.abdurazaaqmohammed.domain.editor.text;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.editor.text.TextCharsetRules;

/**
 * Tests for TextCharsetRules.
 * Assertions verified against the implementation by hand.
 */
public class TextCharsetRulesTest {

    // isValidCharset (TextEditorActivity.java lines 1812-1820)

    @Test
    public void isValidCharsetNullYieldsFalse() {
        assertFalse(TextCharsetRules.defaultInstance.isValidCharset(null));
    }

    @Test
    public void isValidCharsetEmptyYieldsFalse() {
        assertFalse(TextCharsetRules.defaultInstance.isValidCharset(""));
    }

    @Test
    public void isValidCharsetInvalidNameYieldsFalse() {
        assertFalse(TextCharsetRules.defaultInstance.isValidCharset("not-a-charset"));
    }

    @Test
    public void isValidCharsetUtf8YieldsTrue() {
        assertTrue(TextCharsetRules.defaultInstance.isValidCharset("UTF-8"));
    }

    @Test
    public void isValidCharsetIso88591YieldsTrue() {
        assertTrue(TextCharsetRules.defaultInstance.isValidCharset("ISO-8859-1"));
    }

    // fallbackCharset (TextEditorActivity.java lines 1812-1820, line 136)

    @Test
    public void fallbackCharsetNullYieldsDefault() {
        assertEquals("UTF-8", TextCharsetRules.defaultInstance.fallbackCharset(null));
    }

    @Test
    public void fallbackCharsetEmptyYieldsDefault() {
        assertEquals("UTF-8", TextCharsetRules.defaultInstance.fallbackCharset(""));
    }

    @Test
    public void fallbackCharsetInvalidNameYieldsDefault() {
        assertEquals("UTF-8", TextCharsetRules.defaultInstance.fallbackCharset("not-a-charset"));
    }

    @Test
    public void fallbackCharsetValidNamePassesThrough() {
        assertEquals("ISO-8859-1", TextCharsetRules.defaultInstance.fallbackCharset("ISO-8859-1"));
    }

    @Test
    public void fallbackCharsetUtf8YieldsUtf8() {
        assertEquals("UTF-8", TextCharsetRules.defaultInstance.fallbackCharset("UTF-8"));
    }

    // normalizeCharset (TextEditorActivity.java line 489)

    @Test
    public void normalizeCharsetNullYieldsNull() {
        assertNull(TextCharsetRules.defaultInstance.normalizeCharset(null));
    }

    @Test
    public void normalizeCharsetEmptyYieldsNull() {
        assertNull(TextCharsetRules.defaultInstance.normalizeCharset(""));
    }

    @Test
    public void normalizeCharsetValidNamePassesThrough() {
        assertEquals("UTF-8", TextCharsetRules.defaultInstance.normalizeCharset("UTF-8"));
    }

    @Test
    public void normalizeCharsetOtherValuePassesThrough() {
        assertEquals("not-a-charset", TextCharsetRules.defaultInstance.normalizeCharset("not-a-charset"));
    }
}
