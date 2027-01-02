package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Test;
import org.junit.Assert;
import io.github.abdu.domain.editor.TranslationMatchRules;

public class TranslationMatchRulesBehaviorTest {

    // -- hasText whitespace patterns (L2191) --

    @Test
    public void hasTextAllWhitespaceReturnsFalse() {
        Assert.assertFalse("tab and newline characters trim to empty",
                TranslationMatchRules.defaultInstance.hasText("\t\n\r  "));
    }

    @Test
    public void hasTextNonWhitespaceAfterTrimReturnsTrue() {
        Assert.assertTrue("whitespace surrounding text trims to the word",
                TranslationMatchRules.defaultInstance.hasText("  hello  "));
    }

    // -- hasMatch boundary with whitespace --

    @Test
    public void hasMatchWhitespaceIsTrue() {
        Assert.assertTrue("whitespace is non-empty text so it matches",
                TranslationMatchRules.defaultInstance.hasMatch(" "));
    }

    // -- sameText case boundary --

    @Test
    public void sameTextEmptyStringsMatch() {
        Assert.assertTrue("two empty strings match regardless of case flag",
                TranslationMatchRules.defaultInstance.sameText("", "", true));
    }

    // -- isJsonMode / isArscMode boundary consistency --

    @Test
    public void isJsonModeNullAndEmptyBothFalse() {
        Assert.assertFalse("null json path is false",
                TranslationMatchRules.defaultInstance.isJsonMode(null));
        Assert.assertFalse("empty json path is false",
                TranslationMatchRules.defaultInstance.isJsonMode(""));
    }
}
