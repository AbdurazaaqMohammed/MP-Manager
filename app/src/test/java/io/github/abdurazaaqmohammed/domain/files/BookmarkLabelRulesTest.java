package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * JUnit 4 tests for {@link BookmarkLabelRules}.
 * Each method has >= 4 cases including null and empty-string boundaries.
 * Total >= 12 @Test methods.
 */
public class BookmarkLabelRulesTest {

    private final BookmarkLabelRules rules = BookmarkLabelRules.defaultInstance;

    // ===== labelOrDefault =====

    @Test
    public void labelOrDefault_nonNullNonEmpty_returnsLabel() {
        assertEquals("My Book", rules.labelOrDefault("My Book", "fallback"));
    }

    @Test
    public void labelOrDefault_nullLabel_returnsFallback() {
        assertEquals("fallback", rules.labelOrDefault(null, "fallback"));
    }

    @Test
    public void labelOrDefault_emptyLabel_returnsFallback() {
        assertEquals("fallback", rules.labelOrDefault("", "fallback"));
    }

    @Test
    public void labelOrDefault_bothNull_returnsEmpty() {
        assertEquals("", rules.labelOrDefault(null, null));
    }

    // ===== normalizeDisplayPath =====

    @Test
    public void normalizeDisplayPath_forwardSlashes_unchanged() {
        assertEquals("/a/b/c", rules.normalizeDisplayPath("/a/b/c"));
    }

    @Test
    public void normalizeDisplayPath_backslashes_replaced() {
        assertEquals("/a/b/c", rules.normalizeDisplayPath("\\a\\b\\c"));
    }

    @Test
    public void normalizeDisplayPath_null_returnsEmpty() {
        assertEquals("", rules.normalizeDisplayPath(null));
    }

    @Test
    public void normalizeDisplayPath_whitespace_only_returnsEmpty() {
        assertEquals("", rules.normalizeDisplayPath("   "));
    }

    @Test
    public void normalizeDisplayPath_leadingTrailingTrimmed() {
        assertEquals("/a/b", rules.normalizeDisplayPath("  /a/b  "));
    }

    // ===== sanitizeBookmarkLabel =====

    @Test
    public void sanitizeBookmarkLabel_normalString_unchanged() {
        assertEquals("My Book", rules.sanitizeBookmarkLabel("My Book"));
    }

    @Test
    public void sanitizeBookmarkLabel_slash_replaced() {
        assertEquals("My_Book", rules.sanitizeBookmarkLabel("My/Book"));
    }

    @Test
    public void sanitizeBookmarkLabel_colon_replaced() {
        assertEquals("My_Book", rules.sanitizeBookmarkLabel("My:Book"));
    }

    @Test
    public void sanitizeBookmarkLabel_null_returnsEmpty() {
        assertEquals("", rules.sanitizeBookmarkLabel(null));
    }

    @Test
    public void sanitizeBookmarkLabel_whitespace_trimmed() {
        assertEquals("My", rules.sanitizeBookmarkLabel("  My  "));
    }

    // ===== normalizeGroupName =====

    @Test
    public void normalizeGroupName_normal_returnsTrimmed() {
        assertEquals("Design", rules.normalizeGroupName("Design"));
    }

    @Test
    public void normalizeGroupName_null_returnsEmpty() {
        assertEquals("", rules.normalizeGroupName(null));
    }

    @Test
    public void normalizeGroupName_whitespaceOnly_returnsEmpty() {
        assertEquals("", rules.normalizeGroupName("   "));
    }

    @Test
    public void normalizeGroupName_leadingTrailingTrimmed() {
        assertEquals("Design", rules.normalizeGroupName("  Design  "));
    }
}
