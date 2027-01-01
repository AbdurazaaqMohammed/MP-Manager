package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Read access to document text.
 * Offsets are global UTF-16 code unit offsets. No full-String copy is required.
 */
public interface TextBuffer {

    /** Returns the text length in UTF-16 code units. */
    long length();

    /**
     * Returns the text between start (inclusive) and end (exclusive).
     * Throws IndexOutOfBoundsException when the range is not within the text.
     */
    CharSequence region(long start, long end);
}
