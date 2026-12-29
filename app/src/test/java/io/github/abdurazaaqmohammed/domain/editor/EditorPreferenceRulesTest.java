package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Test;
import org.junit.Assert;

/**
 * JUnit-4 tests for {@link EditorPreferenceRules}.
 * Every public method has at least 4 test cases including boundary values.
 */
public class EditorPreferenceRulesTest {

    private final EditorPreferenceRules rules = EditorPreferenceRules.defaultInstance;

    // ── parseLineSpacing ──────────────────────────────────────────

    @Test
    public void parseLineSpacing_validValue() {
        Assert.assertEquals(1.1f, rules.parseLineSpacing("1.1", 1.0f), 0.001f);
    }

    @Test
    public void parseLineSpacing_nullInput() {
        Assert.assertEquals(1.0f, rules.parseLineSpacing(null, 1.0f), 0.001f);
    }

    @Test
    public void parseLineSpacing_belowMinimum() {
        Assert.assertEquals(1.0f, rules.parseLineSpacing("0.05", 1.0f), 0.001f);
    }

    @Test
    public void parseLineSpacing_aboveMaximum() {
        Assert.assertEquals(1.0f, rules.parseLineSpacing("3.5", 1.0f), 0.001f);
    }

    @Test
    public void parseLineSpacing_nonNumeric() {
        Assert.assertEquals(1.0f, rules.parseLineSpacing("abc", 1.0f), 0.001f);
    }

    @Test
    public void parseLineSpacing_boundaryExactValues() {
        Assert.assertEquals(0.1f, rules.parseLineSpacing("0.1", 2.0f), 0.001f);
        Assert.assertEquals(3.0f, rules.parseLineSpacing("3.0", 2.0f), 0.001f);
    }

    // ── parseBoolean ──────────────────────────────────────────────

    @Test
    public void parseBoolean_trueCases() {
        Assert.assertTrue(rules.parseBoolean("true", false));
        Assert.assertTrue(rules.parseBoolean("True", false));
        Assert.assertTrue(rules.parseBoolean("TRUE", false));
        Assert.assertTrue(rules.parseBoolean("1", false));
        Assert.assertTrue(rules.parseBoolean("yes", false));
    }

    @Test
    public void parseBoolean_falseCases() {
        Assert.assertFalse(rules.parseBoolean("false", true));
        Assert.assertFalse(rules.parseBoolean("0", true));
        Assert.assertFalse(rules.parseBoolean("no", true));
    }

    @Test
    public void parseBoolean_nullInput() {
        Assert.assertFalse(rules.parseBoolean(null, false));
        Assert.assertTrue(rules.parseBoolean(null, true));
    }

    @Test
    public void parseBoolean_emptyAndGarbage() {
        Assert.assertFalse(rules.parseBoolean("", false));
        Assert.assertTrue(rules.parseBoolean("   ", true));
        Assert.assertFalse(rules.parseBoolean("maybe", false));
    }

    // ── parseTabSize ──────────────────────────────────────────────

    @Test
    public void parseTabSize_validValues() {
        Assert.assertEquals(2, rules.parseTabSize("2", 4));
        Assert.assertEquals(8, rules.parseTabSize("8", 4));
    }

    @Test
    public void parseTabSize_belowMinimum() {
        Assert.assertEquals(4, rules.parseTabSize("0", 4));
        Assert.assertEquals(4, rules.parseTabSize("-1", 4));
    }

    @Test
    public void parseTabSize_aboveMaximum() {
        Assert.assertEquals(4, rules.parseTabSize("17", 4));
    }

    @Test
    public void parseTabSize_boundaryExactValues() {
        Assert.assertEquals(1, rules.parseTabSize("1", 2));
        Assert.assertEquals(16, rules.parseTabSize("16", 2));
    }

    @Test
    public void parseTabSize_nullAndNonNumeric() {
        Assert.assertEquals(4, rules.parseTabSize(null, 4));
        Assert.assertEquals(4, rules.parseTabSize("abc", 4));
    }

    // ── computeDeleteMultiSpaces ──────────────────────────────────

    @Test
    public void computeDeleteMultiSpaces_useSpacesTrue() {
        Assert.assertEquals(4, rules.computeDeleteMultiSpaces(4, true));
        Assert.assertEquals(8, rules.computeDeleteMultiSpaces(8, true));
    }

    @Test
    public void computeDeleteMultiSpaces_useSpacesFalse() {
        Assert.assertEquals(1, rules.computeDeleteMultiSpaces(4, false));
        Assert.assertEquals(1, rules.computeDeleteMultiSpaces(16, false));
    }

    @Test
    public void computeDeleteMultiSpaces_zeroTabSize() {
        Assert.assertEquals(1, rules.computeDeleteMultiSpaces(0, false));
        Assert.assertEquals(0, rules.computeDeleteMultiSpaces(0, true));
    }

    // ── clampStickyScrollMaxLines ─────────────────────────────────

    @Test
    public void clampStickyScrollMaxLines_zero() {
        Assert.assertEquals(3, rules.clampStickyScrollMaxLines(0));
    }

    @Test
    public void clampStickyScrollMaxLines_negative() {
        Assert.assertEquals(3, rules.clampStickyScrollMaxLines(-5));
    }

    @Test
    public void clampStickyScrollMaxLines_positive() {
        Assert.assertEquals(3, rules.clampStickyScrollMaxLines(3));
        Assert.assertEquals(5, rules.clampStickyScrollMaxLines(5));
    }

    @Test
    public void clampStickyScrollMaxLines_maxInt() {
        Assert.assertEquals(Integer.MAX_VALUE, rules.clampStickyScrollMaxLines(Integer.MAX_VALUE));
    }

    // ── computeWhitespaceFlags ────────────────────────────────────

    @Test
    public void computeWhitespaceFlags_showBlankFalse() {
        Assert.assertEquals(0, rules.computeWhitespaceFlags(false, true));
        Assert.assertEquals(0, rules.computeWhitespaceFlags(false, false));
    }

    @Test
    public void computeWhitespaceFlags_showBlankTrue() {
        int withHide = rules.computeWhitespaceFlags(true, true);
        int withoutHide = rules.computeWhitespaceFlags(true, false);

        // both should have LEADING and TRAILING
        Assert.assertTrue((withHide & 0x01) != 0);
        Assert.assertTrue((withHide & 0x02) != 0);
        Assert.assertTrue((withoutHide & 0x01) != 0);
        Assert.assertTrue((withoutHide & 0x02) != 0);
    }

    @Test
    public void computeWhitespaceFlags_innerFlagPresent() {
        int withHide = rules.computeWhitespaceFlags(true, true);
        int withoutHide = rules.computeWhitespaceFlags(true, false);

        Assert.assertFalse((withHide & 0x04) != 0);  // no INNER when hiding
        Assert.assertTrue((withoutHide & 0x04) != 0); // INNER present otherwise
    }

    @Test
    public void computeWhitespaceFlags_lineSeparatorPresent() {
        int withHide = rules.computeWhitespaceFlags(true, true);
        int withoutHide = rules.computeWhitespaceFlags(true, false);

        Assert.assertTrue((withHide & 0x10) != 0);
        Assert.assertTrue((withoutHide & 0x10) != 0);
    }

    // ── constants ─────────────────────────────────────────────────

    @Test
    public void defaultLineSpacing() {
        Assert.assertEquals(1.1f, rules.defaultLineSpacing(), 0.001f);
    }

    @Test
    public void defaultTabSize() {
        Assert.assertEquals(4, rules.defaultTabSize());
    }

    @Test
    public void defaultStickyScrollMaxLines() {
        Assert.assertEquals(3, rules.defaultStickyScrollMaxLines());
    }

    @Test
    public void defaultDeleteMultiSpacesWhenNoSpaces() {
        Assert.assertEquals(1, rules.defaultDeleteMultiSpacesWhenNoSpaces());
    }
}
