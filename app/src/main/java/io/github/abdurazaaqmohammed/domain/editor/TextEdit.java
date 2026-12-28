package io.github.abdurazaaqmohammed.domain.editor;

import java.util.Objects;

/**
 * One replacement in document text.
 * Pure data. The range [start, end) is exclusive at end; start == end means insert.
 */
public final class TextEdit {

    private final long start;
    private final long end;
    private final CharSequence replacement;

    private TextEdit(long start, long end, CharSequence replacement) {
        if (start < 0 || end < start) {
            throw new IllegalArgumentException("Invalid range: start=" + start + ", end=" + end);
        }
        this.start = start;
        this.end = end;
        this.replacement = Objects.requireNonNull(replacement, "replacement");
    }

    public static TextEdit replace(long start, long end, CharSequence replacement) {
        return new TextEdit(start, end, replacement);
    }

    public long start() {
        return start;
    }

    public long end() {
        return end;
    }

    public CharSequence replacement() {
        return replacement;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TextEdit)) return false;
        TextEdit other = (TextEdit) o;
        return start == other.start
                && end == other.end
                && replacement.toString().equals(other.replacement.toString());
    }

    @Override
    public int hashCode() {
        return Objects.hash(start, end, replacement.toString());
    }

    @Override
    public String toString() {
        return "TextEdit[" + start + ", " + end + ", '" + replacement + "']";
    }
}
