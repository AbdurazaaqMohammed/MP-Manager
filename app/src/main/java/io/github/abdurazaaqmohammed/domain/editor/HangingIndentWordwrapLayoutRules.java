package io.github.abdurazaaqmohammed.domain.editor;

public final class HangingIndentWordwrapLayoutRules {
    public static final HangingIndentWordwrapLayoutRules defaultInstance = new HangingIndentWordwrapLayoutRules();

    private HangingIndentWordwrapLayoutRules() {}

    public boolean isComplexBreakChar(char ch) {
        if ((ch >= 0x0590 && ch <= 0x109F)
                || (ch >= 0x1100 && ch <= 0x11FF)
                || (ch >= 0x1780 && ch <= 0x1B7F)
                || ch == 0x200C || ch == 0x200D
                || ch >= 0xD800) {
            return true;
        }
        int type = Character.getType(ch);
        return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    public boolean isBreakableWordChar(char c) {
        return (c >= 'a' && c <= 'z')
                || (c >= 'A' && c <= 'Z')
                || (c >= '0' && c <= '9')
                || c == '_';
    }
}
