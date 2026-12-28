package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.core.BraceFormatter;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class BraceFormatterTest {

    @Test
    public void reindentsNestedBlocks() {
        String raw = "class A {\nvoid f() {\nint x = 1;\n}\n}";
        String expected = "class A {\n    void f() {\n        int x = 1;\n    }\n}";
        assertEquals(expected, BraceFormatter.format(raw));
    }

    @Test
    public void closingBraceAlignsWithOpener() {
        String raw = "if (ok) {\nrun();\n}\nnext();";
        assertEquals("if (ok) {\n    run();\n}\nnext();", BraceFormatter.format(raw));
    }

    @Test
    public void bracesInStringsAndCharsAreIgnored() {
        String raw = "void f() {\nString s = \"}\";\nchar c = '{';\nif (s != null) {\ngo();\n}\n}";
        assertEquals("void f() {\n"
                + "    String s = \"}\";\n"
                + "    char c = '{';\n"
                + "    if (s != null) {\n"
                + "        go();\n"
                + "    }\n"
                + "}", BraceFormatter.format(raw));
    }

    @Test
    public void escapedQuotesDoNotCloseString() {
        String raw = "void f() {\nString s = \"a\\\"}\";\nrun();\n}";
        assertEquals("void f() {\n    String s = \"a\\\"}\";\n    run();\n}", BraceFormatter.format(raw));
    }

    @Test
    public void lineCommentsWithBracesAreIgnored() {
        String raw = "void f() {\n// } closes nothing\nrun();\n}";
        assertEquals("void f() {\n    // } closes nothing\n    run();\n}", BraceFormatter.format(raw));
    }

    @Test
    public void blockCommentsSpanLinesAndIgnoreBraces() {
        String raw = "void f() {\n/* {\n still comment }\n*/\nrun();\n}";
        assertEquals("void f() {\n"
                + "    /* {\n"
                + "    still comment }\n"
                + "    */\n"
                + "    run();\n"
                + "}", BraceFormatter.format(raw));
    }

    @Test
    public void templateLiteralsSpanLines() {
        String raw = "function f() {\nconst s = `{\n}`;\nreturn s;\n}";
        assertEquals("function f() {\n"
                + "    const s = `{\n"
                + "}`;\n"
                + "    return s;\n"
                + "}", BraceFormatter.format(raw));
    }

    @Test
    public void blankLinesStayBlankAndTrailingSpacesGo() {
        String raw = "a {   \n\n    b;   \n}";
        assertEquals("a {\n\n    b;\n}", BraceFormatter.format(raw));
    }

    @Test
    public void crlfInputIsNormalized() {
        String raw = "a {\r\nb;\r\n}\r\n";
        assertEquals("a {\n    b;\n}\n", BraceFormatter.format(raw));
    }

    @Test
    public void customIndentUnitIsUsed() {
        String raw = "a {\nb {\nc;\n}\n}";
        assertEquals("a {\n\tb {\n\t\tc;\n\t}\n}", BraceFormatter.format(raw, "\t"));
    }

    @Test
    public void blankUnitFallsBackToFourSpaces() {
        String raw = "a {\nb;\n}";
        assertEquals("a {\n    b;\n}", BraceFormatter.format(raw, ""));
    }

    @Test
    public void alreadyFormattedInputIsUnchanged() {
        String formatted = "a {\n    b {\n        c;\n    }\n}";
        assertEquals(formatted, BraceFormatter.format(formatted));
    }
}
