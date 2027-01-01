package io.github.abdurazaaqmohammed.domain.editor.text;

import java.nio.charset.Charset;

/**
 * Charset rules for text tabs.
 * Logic moved from TextEditorActivity.java.
 */
public class TextCharsetRules {

    public static final TextCharsetRules defaultInstance = new TextCharsetRules();

    /** Default charset. Matches TextEditorActivity.java line 136. */
    public static final String DEFAULT_CHARSET = "UTF-8";

    /**
     * Validate a charset name with Charset.forName.
     * Moved from TextEditorActivity.java lines 1812-1820.
     * Null or empty input yields false.
     */
    public boolean isValidCharset(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        try {
            Charset.forName(name);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Fall back to the default charset for a null, empty, or invalid name.
     * Moved from TextEditorActivity.java lines 1812-1820.
     * A valid name passes through unchanged.
     */
    public String fallbackCharset(String name) {
        if (name == null || name.isEmpty()) {
            return DEFAULT_CHARSET;
        }
        if (isValidCharset(name)) {
            return name;
        }
        return DEFAULT_CHARSET;
    }

    /**
     * Null or empty input yields null.
     * Moved from TextEditorActivity.java line 489.
     * Other values pass through unchanged.
     */
    public String normalizeCharset(String name) {
        return name != null && !name.isEmpty() ? name : null;
    }
}
