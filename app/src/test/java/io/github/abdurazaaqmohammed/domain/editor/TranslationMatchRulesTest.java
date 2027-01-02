package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Test;
import org.junit.Assert;
import io.github.abdu.domain.editor.TranslationMatchRules;

public class TranslationMatchRulesTest {

    // -- isJsonMode (TranslationModeActivity L173-175) --

    @Test
    public void isJsonModeNullIsFalse() {
        Assert.assertFalse("null path must yield false",
                TranslationMatchRules.defaultInstance.isJsonMode(null));
    }

    @Test
    public void isJsonModeEmptyIsFalse() {
        Assert.assertFalse("empty path must yield false",
                TranslationMatchRules.defaultInstance.isJsonMode(""));
    }

    @Test
    public void isJsonModePathIsTrue() {
        Assert.assertTrue("non-empty path must yield true",
                TranslationMatchRules.defaultInstance.isJsonMode("strings.json"));
    }

    @Test
    public void isJsonModePaddedPathIsTrue() {
        Assert.assertTrue("path with leading and trailing spaces is non-empty",
                TranslationMatchRules.defaultInstance.isJsonMode(" strings.json "));
    }

    // -- isArscMode (TranslationModeActivity L177-179) --

    @Test
    public void isArscModeNullIsFalse() {
        Assert.assertFalse("null path must yield false",
                TranslationMatchRules.defaultInstance.isArscMode(null));
    }

    @Test
    public void isArscModeEmptyIsFalse() {
        Assert.assertFalse("empty path must yield false",
                TranslationMatchRules.defaultInstance.isArscMode(""));
    }

    @Test
    public void isArscModePathIsTrue() {
        Assert.assertTrue("non-empty path must yield true",
                TranslationMatchRules.defaultInstance.isArscMode("resources.arsc"));
    }

    @Test
    public void isArscModeSpacesIsTrue() {
        Assert.assertTrue("the original check does not trim, so spaces count as text",
                TranslationMatchRules.defaultInstance.isArscMode("  "));
    }

    // -- hasMatch (TranslationModeActivity L1119) --

    @Test
    public void hasMatchNullIsFalse() {
        Assert.assertFalse("null lookup result must yield false",
                TranslationMatchRules.defaultInstance.hasMatch(null));
    }

    @Test
    public void hasMatchEmptyIsFalse() {
        Assert.assertFalse("empty lookup result must yield false",
                TranslationMatchRules.defaultInstance.hasMatch(""));
    }

    @Test
    public void hasMatchValueIsTrue() {
        Assert.assertTrue("non-empty lookup result must yield true",
                TranslationMatchRules.defaultInstance.hasMatch("Hello"));
    }

    @Test
    public void hasMatchTabIsTrue() {
        Assert.assertTrue("a tab is text, so the check must yield true",
                TranslationMatchRules.defaultInstance.hasMatch("\t"));
    }

    // -- hasText (TranslationModeActivity L2191) --

    @Test(expected = NullPointerException.class)
    public void hasTextNullThrows() {
        TranslationMatchRules.defaultInstance.hasText(null);
    }

    @Test
    public void hasTextEmptyIsFalse() {
        Assert.assertFalse("empty query must yield false",
                TranslationMatchRules.defaultInstance.hasText(""));
    }

    @Test
    public void hasTextSpacesIsFalse() {
        Assert.assertFalse("trim removes all spaces, so the query must yield false",
                TranslationMatchRules.defaultInstance.hasText("   "));
    }

    @Test
    public void hasTextPaddedIsTrue() {
        Assert.assertTrue("trim keeps the inner word, so the query must yield true",
                TranslationMatchRules.defaultInstance.hasText(" a "));
    }

    @Test
    public void hasTextWordIsTrue() {
        Assert.assertTrue("a word must yield true",
                TranslationMatchRules.defaultInstance.hasText("a"));
    }

    // -- sameText (TranslationModeActivity L2364-2365) --

    @Test
    public void sameTextCaseSensitiveMatch() {
        Assert.assertTrue("identical texts must match under the case rule",
                TranslationMatchRules.defaultInstance.sameText("abc", "abc", true));
    }

    @Test
    public void sameTextCaseSensitiveMismatch() {
        Assert.assertFalse("differing case must not match when matchCase is true",
                TranslationMatchRules.defaultInstance.sameText("abc", "ABC", true));
    }

    @Test
    public void sameTextCaseInsensitiveMatch() {
        Assert.assertTrue("differing case must match when matchCase is false",
                TranslationMatchRules.defaultInstance.sameText("abc", "ABC", false));
    }

    @Test
    public void sameTextCaseInsensitiveMismatch() {
        Assert.assertFalse("differing texts must not match when matchCase is false",
                TranslationMatchRules.defaultInstance.sameText("abc", "abd", false));
    }

    @Test
    public void sameTextNullFindIsFalse() {
        Assert.assertFalse("equals(null) must yield false",
                TranslationMatchRules.defaultInstance.sameText("abc", null, true));
    }

    @Test
    public void sameTextDoesNotTrim() {
        Assert.assertFalse("the original check does not trim, so padding must not match",
                TranslationMatchRules.defaultInstance.sameText(" abc", "abc", true));
    }

    @Test(expected = NullPointerException.class)
    public void sameTextNullCurrentThrows() {
        TranslationMatchRules.defaultInstance.sameText(null, "abc", true);
    }
}
