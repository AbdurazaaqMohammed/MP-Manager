package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Immutable point-in-time view of one document.
 * Business rules read text only through this interface.
 */
public interface DocumentSnapshot {

    /** Returns the document revision when the snapshot was taken. */
    long revision();

    /** Returns the text length in UTF-16 code units. */
    long length();

    /**
     * Returns the text between start (inclusive) and end (exclusive).
     * Throws IndexOutOfBoundsException when the range is not within the text.
     */
    CharSequence region(long start, long end);
}
