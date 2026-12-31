package io.github.abdurazaaqmohammed.domain.editor;

public final class HangingIndentWordwrapLayoutRules {
    public static final HangingIndentWordwrapLayoutRules defaultInstance = new HangingIndentWordwrapLayoutRules();

    private HangingIndentWordwrapLayoutRules() {}

    public static final int ROW_DIRECTION_MIN_COLUMNS = 16_384;

    public boolean needsRowDirections(int columns, int runs) {
        return columns >= ROW_DIRECTION_MIN_COLUMNS && runs >= 256;
    }

    public boolean isComplexBreakChar(char ch) {
        if ((ch >= 0x0590 && ch <= 0x109F)
                || (ch >= 0x1100 && ch <= 0x11FF)
                || (ch >= 0x1780 && ch <= 0x1B7F)
                || ch == 0x200C || ch == 0x200D
                || (ch >= 0xD800 && ch <= 0xDFFF)) {
            return true;
        }
        int type = Character.getType(ch);
        return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    /** True for BMP CJK Unified Ideographs sharing a uniform advance width. */
    public boolean isCjkIdeograph(char ch) {
        return ch >= 0x4E00 && ch <= 0x9FFF;
    }

    /** True for fullwidth ASCII/punctuation glyphs sharing a uniform advance width. */
    public boolean isFullwidthUniformChar(char ch) {
        return (ch >= 0x3000 && ch <= 0x3029) || (ch >= 0xFF01 && ch <= 0xFF60);
    }

    public boolean isBreakableWordChar(char c) {
        return (c >= 'a' && c <= 'z')
                || (c >= 'A' && c <= 'Z')
                || (c >= '0' && c <= '9')
                || c == '_';
    }
}
