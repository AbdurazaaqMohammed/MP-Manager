package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.util.regex.PatternSyntaxException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(JUnit4.class)
public class FindReplaceRulesTest {

    private final FindReplaceRules rules = FindReplaceRules.defaultInstance;

    // ── isEmptyQuery ──────────────────────────────────────────────

    @Test
    public void isEmptyQuery_null() {
        assertTrue(rules.isEmptyQuery(null));
    }

    @Test
    public void isEmptyQuery_emptyString() {
        assertTrue(rules.isEmptyQuery(""));
    }

    @Test
    public void isEmptyQuery_whitespaceOnly() {
        assertTrue(rules.isEmptyQuery("   \t\n"));
    }

    @Test
    public void isEmptyQuery_nonEmptyString() {
        assertFalse(rules.isEmptyQuery("hello"));
    }

    @Test
    public void isEmptyQuery_singleChar() {
        assertFalse(rules.isEmptyQuery("x"));
    }

    // ── isValidRegex ──────────────────────────────────────────────

    @Test
    public void isValidRegex_validSimple() {
        assertTrue(rules.isValidRegex("abc"));
    }

    @Test
    public void isValidRegex_validGrouping() {
        assertTrue(rules.isValidRegex("(foo|bar)"));
    }

    @Test
    public void isValidRegex_validQuantifiers() {
        assertTrue(rules.isValidRegex("[a-z]+"));
    }

    @Test
    public void isValidRegex_null() {
        assertTrue(rules.isValidRegex(null));
    }

    @Test
    public void isValidRegex_invalidUnclosedGroup() {
        assertFalse(rules.isValidRegex("(abc"));
    }

    @Test
    public void isValidRegex_invalidUnclosedBracket() {
        assertFalse(rules.isValidRegex("[abc"));
    }

    @Test
    public void isValidRegex_invalidTrailingBackslash() {
        assertFalse(rules.isValidRegex("\\"));
    }

    // ── countMatches ──────────────────────────────────────────────

    @Test
    public void countMatches_literalExact() {
        assertEquals(3, rules.countMatches("abc abc abc", "abc", false, false));
    }

    @Test
    public void countMatches_caseSensitive() {
        assertEquals(1, rules.countMatches("Abc abc ABC", "abc", false, false));
    }

    @Test
    public void countMatches_caseInsensitive() {
        assertEquals(3, rules.countMatches("Abc abc ABC", "abc", false, true));
    }

    @Test
    public void countMatches_regexQuantifier() {
        assertEquals(2, rules.countMatches("aaa aa a", "a{2,}", true, false));
    }

    @Test
    public void countMatches_regexWordBoundary() {
        assertEquals(1, rules.countMatches("cat concatenate", "\\bcat\\b", true, false));
    }

    @Test
    public void countMatches_noMatches() {
        assertEquals(0, rules.countMatches("hello world", "xyz", false, false));
    }

    @Test
    public void countMatches_nullText() {
        assertEquals(0, rules.countMatches(null, "x", false, false));
    }

    @Test
    public void countMatches_nullQuery() {
        assertEquals(0, rules.countMatches("hello", null, false, false));
    }

    @Test
    public void countMatches_emptyQuery() {
        assertEquals(0, rules.countMatches("hello", "", false, false));
    }

    @Test
    public void countMatches_whitespaceQuery() {
        assertEquals(0, rules.countMatches("hello", "  ", false, false));
    }

    @Test
    public void countMatches_invalidRegexReturnsZero() {
        assertEquals(0, rules.countMatches("abc", "[", true, false));
    }

    @Test
    public void countMatches_multilineRegex() {
        assertEquals(2, rules.countMatches("foo\nbar\nbaz", "^ba", true, false));
    }

    // ── performReplaceAll ─────────────────────────────────────────

    @Test
    public void performReplaceAll_literalReplace() throws Exception {
        assertEquals("xyz xyz xyz",
                rules.performReplaceAll("abc abc abc", "abc", "xyz", false, false));
    }

    @Test
    public void performReplaceAll_literalNoMatch() throws Exception {
        assertEquals("hello world",
                rules.performReplaceAll("hello world", "xyz", "abc", false, false));
    }

    @Test
    public void performReplaceAll_caseInsensitive() throws Exception {
        assertEquals("XYZ XYZ",
                rules.performReplaceAll("abc ABC", "abc", "XYZ", false, true));
    }

    @Test
    public void performReplaceAll_regexReplace() throws Exception {
        assertEquals("111 111",
                rules.performReplaceAll("aaa bbb", "\\w", "1", true, false));
    }

    @Test
    public void performReplaceAll_nullReplacement() throws Exception {
        assertEquals("ac",
                rules.performReplaceAll("abc", "b", null, false, false));
    }

    @Test
    public void performReplaceAll_nullText() throws Exception {
        assertEquals("",
                rules.performReplaceAll(null, "abc", "xyz", false, false));
    }

    @Test
    public void performReplaceAll_emptyQueryReturnsOriginal() throws Exception {
        assertEquals("hello",
                rules.performReplaceAll("hello", "", "xyz", false, false));
    }

    @Test(expected = PatternSyntaxException.class)
    public void performReplaceAll_invalidRegexThrows() throws Exception {
        rules.performReplaceAll("abc", "[", "x", true, false);
    }

    @Test
    public void performReplaceAll_specialCharsInText() throws Exception {
        assertEquals("$$$ $",
                rules.performReplaceAll("### #", "#", "$", false, false));
    }

    @Test
    public void performReplaceAll_multilineReplacement() throws Exception {
        assertEquals("line1\nXYZ\nline3",
                rules.performReplaceAll("line1\nABC\nline3", "ABC", "XYZ", false, false));
    }
}
