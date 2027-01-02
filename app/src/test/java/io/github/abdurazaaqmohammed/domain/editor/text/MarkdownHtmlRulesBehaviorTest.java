package io.github.abdurazaaqmohammed.domain.editor.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.text.MarkdownHtmlRules;

public class MarkdownHtmlRulesBehaviorTest {
    private final MarkdownHtmlRules r = MarkdownHtmlRules.defaultInstance;

    @Test
    public void findMatchingBracket_countsNestedPairsAndSkipsEscapedBrackets() {
        // Nested pairs close at the outer bracket.
        assertEquals(4, r.findMatchingBracket("[abc]", 0));
        assertEquals(6, r.findMatchingBracket("[a[b]c]", 0));
        // An escaped bracket does not change depth.
        assertEquals(3, r.findMatchingBracket("[\\]]", 0));
        // An open bracket without a closer has no match.
        assertEquals(-1, r.findMatchingBracket("[abc", 0));
        // An index past the closer drives depth negative and never matches.
        assertEquals(-1, r.findMatchingBracket("[a]", 2));
        assertEquals(-1, r.findMatchingBracket("", 0));
    }

    @Test
    public void stripLinkTitle_keepsTargetWhenAngleOrQuotedTitleWrapsIt() {
        // Angle brackets wrap a destination.
        assertEquals("http://x.com", r.stripLinkTitle("<http://x.com>"));
        assertEquals("http://x.com", r.stripLinkTitle("<  http://x.com  >"));
        assertEquals("x", r.stripLinkTitle("<x>"));
        // Double and single quotes wrap a title after the target.
        assertEquals("/path", r.stripLinkTitle("/path \"My Title\""));
        assertEquals("target", r.stripLinkTitle("target 'Alt'"));
        // A bare pair stays as-is because length is not above 2.
        assertEquals("<>", r.stripLinkTitle("<>"));
        // Mixed quote marks do not form a title pair.
        assertEquals("/path \"mixed't'", r.stripLinkTitle("/path \"mixed't'"));
        // A bare target has no title to strip.
        assertEquals("/plain", r.stripLinkTitle("/plain"));
        assertEquals("", r.stripLinkTitle(""));
    }

    @Test
    public void isSetextUnderline_acceptsOnlyUniformEqualsOrDashRuns() {
        assertTrue(r.isSetextUnderline("=="));
        assertTrue(r.isSetextUnderline("---"));
        assertTrue(r.isSetextUnderline("===="));
        assertTrue(r.isSetextUnderline(" == "));
        // A trimmed run of length 1 is not an underline.
        assertFalse(r.isSetextUnderline(" =  "));
        assertFalse(r.isSetextUnderline("-"));
        assertFalse(r.isSetextUnderline(""));
        // Mixed characters break the uniform run.
        assertFalse(r.isSetextUnderline("=-="));
        assertFalse(r.isSetextUnderline("= ="));
        assertFalse(r.isSetextUnderline("_x_"));
    }

    @Test
    public void stripBlockquotePrefix_removesMarkerAndOneFollowingSpace() {
        assertEquals("quote", r.stripBlockquotePrefix(">quote"));
        assertEquals("quote", r.stripBlockquotePrefix("> quote"));
        assertEquals("quote", r.stripBlockquotePrefix("  > quote"));
        // The scanner skips at most 3 leading spaces.
        assertEquals("quote", r.stripBlockquotePrefix("   >quote"));
        // Four spaces leave one space before the marker.
        assertEquals(" >quote", r.stripBlockquotePrefix("    >quote"));
        // A second marker stays in the body.
        assertEquals(">", r.stripBlockquotePrefix(">>"));
        // A bare marker leaves an empty body.
        assertEquals("", r.stripBlockquotePrefix(">"));
        // A tab is not a leading space.
        assertEquals("\t>quote", r.stripBlockquotePrefix("\t>quote"));
        assertEquals("no marker", r.stripBlockquotePrefix("no marker"));
    }

    @Test
    public void hasScheme_needsColonBeforeAnySlashOrQuestionMark() {
        assertTrue(r.hasScheme("http://x"));
        assertTrue(r.hasScheme("mailto:a@b"));
        assertTrue(r.hasScheme("a:"));
        // A colon at index 0 names no scheme.
        assertFalse(r.hasScheme(":a"));
        assertFalse(r.hasScheme("no colon"));
        assertFalse(r.hasScheme(""));
        // A slash or question mark before the colon means a path, not a scheme.
        assertFalse(r.hasScheme("/path:80"));
        assertFalse(r.hasScheme("a?b:c"));
        assertTrue(r.hasScheme("http://x?y=1"));
    }
}
