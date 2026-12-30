package io.github.abdurazaaqmohammed.feature.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxScanner;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpec;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpecParser;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxStyle;

public class CppGrammarHighlightTest {
    private final FastSyntaxScanner scanner = new FastSyntaxScanner();

    private static FastSyntaxSpec loadSpec(String fileName) throws Exception {
        File specFile = new File("src/main/assets/fast_syntaxes/" + fileName);
        if (!specFile.isFile()) {
            specFile = new File("app/src/main/assets/fast_syntaxes/" + fileName);
        }
        FastSyntaxSpec spec = FastSyntaxSpecParser.parse(Files.readString(specFile.toPath(), StandardCharsets.UTF_8));
        assertNotNull(spec);
        return spec;
    }

    private List<int[]> scan(FastSyntaxSpec spec, String line, int inState, int[] outState) {
        List<int[]> spans = new ArrayList<>();
        outState[0] = scanner.scanLine(spec, line, inState, 1024,
                (col, styleId, flags) -> spans.add(new int[]{col, styleId}));
        return spans;
    }

    private static boolean lineHasStyle(List<int[]> spans, int styleId) {
        for (int[] sp : spans) {
            if (sp[1] == styleId) return true;
        }
        return false;
    }

    private static int styleAt(String line, List<int[]> spans, String needle) {
        int idx = line.indexOf(needle);
        assertTrue("Needle missing in line: " + needle, idx >= 0);
        int active = FastSyntaxStyle.DEFAULT;
        for (int[] sp : spans) {
            if (sp[0] <= idx) active = sp[1];
            else break;
        }
        return active;
    }

    @Test
    public void nonCommentLinesMustNotHaveCommentScope() throws Exception {
        FastSyntaxSpec cpp = loadSpec("cpp.json");
        String[] lines = new String[] {
                "#include <iostream>",
                "/// doc comment",
                "int afterDocComment = 1;",
                "//! bang doc comment",
                "int afterBangDocComment = 2;",
                "// regular comment",
                "int afterRegularComment = 3;",
                "/** block doc",
                " * middle",
                " */",
                "int afterBlockDoc = 4;",
                "/* block",
                "   middle */",
                "int afterBlock = 5;",
                "#if 0",
                "int insideIfZero = 6;",
                "#endif",
                "int afterEndif = 7;",
                "#ifdef FOO",
                "std::string s = \"hello\";",
                "#endif",
                "int main() {",
                "    return 0;",
                "}"
        };

        int[] state = {FastSyntaxScanner.STATE_NORMAL};
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            List<int[]> spans = scan(cpp, line, state[0], state);
            boolean isCommentLine = line.trim().startsWith("//")
                    || line.trim().startsWith("/*")
                    || line.trim().startsWith("*")
                    || line.trim().endsWith("*/");
            if (!isCommentLine) {
                assertFalse("Line " + (i + 1) + " ('" + line + "') unexpectedly got COMMENT style",
                        lineHasStyle(spans, FastSyntaxStyle.COMMENT));
            } else {
                assertTrue("Line " + (i + 1) + " ('" + line + "') got no COMMENT style",
                        lineHasStyle(spans, FastSyntaxStyle.COMMENT));
            }
        }
    }

    @Test
    public void unclosedStringsMustNotBleedAndSpecialStringsMustHighlight() throws Exception {
        FastSyntaxSpec cpp = loadSpec("cpp.json");
        String[] lines = new String[] {
                "#define LOGI(fmt, ...) printf(\"[INFO] \" fmt \"\\n\", ##__VA_ARGS__)",
                "const char* raw1 = R\"(raw with \"quotes\" and \\backslash)\";",
                "const char* raw2 = R\"delim(raw \"delim\" (ok) )delim\";",
                "const char* multi = \"part one \\",
                "part two \\",
                "part three\";",
                "int afterMulti = 1;",
                "const char* broken = \"unclosed string here",
                "// comment after unclosed quote",
                "__attribute__((constructor))",
                "static void auto_start() {",
                "    LOGI(\"Injected, starting dumper...\");",
                "    pthread_t t;",
                "}",
                "const char brokenChar = 'x",
                "int afterBrokenChar = 2;"
        };

        int[] state = {FastSyntaxScanner.STATE_NORMAL};
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            List<int[]> spans = scan(cpp, line, state[0], state);
            switch (i) {
                case 0 -> assertEquals("#define string literal missing STRING style",
                        FastSyntaxStyle.STRING, styleAt(line, spans, "[INFO]"));
                case 1 -> assertEquals("R\"(...)\" missing STRING style",
                        FastSyntaxStyle.STRING, styleAt(line, spans, "raw with"));
                case 2 -> assertEquals("R\"delim(...)delim\" missing STRING style",
                        FastSyntaxStyle.STRING, styleAt(line, spans, "raw \"delim\""));
                case 4 -> assertEquals("Backslash-continued string lost STRING style on line 2",
                        FastSyntaxStyle.STRING, styleAt(line, spans, "part two"));
                case 5 -> assertEquals("Backslash-continued string lost STRING style on line 3",
                        FastSyntaxStyle.STRING, styleAt(line, spans, "part three"));
                case 6 -> assertFalse("Backslash-continued string bled past closing quote",
                        lineHasStyle(spans, FastSyntaxStyle.STRING));
                case 8 -> {
                    assertTrue("Comment after unclosed quote lost COMMENT style",
                            lineHasStyle(spans, FastSyntaxStyle.COMMENT));
                    assertFalse("Unclosed double-quote bled into comment line",
                            lineHasStyle(spans, FastSyntaxStyle.STRING));
                }
                case 9, 10, 12, 15 -> assertFalse("Unclosed quote bled into line " + (i + 1) + ": " + line,
                        lineHasStyle(spans, FastSyntaxStyle.STRING));
                case 11 -> {
                    assertTrue("LOGI identifier got STRING style",
                            styleAt(line, spans, "LOGI") != FastSyntaxStyle.STRING);
                    assertEquals("Injected message missing STRING style",
                            FastSyntaxStyle.STRING, styleAt(line, spans, "Injected"));
                }
                default -> { }
            }
        }
    }

    @Test
    public void cGrammarCommentsUnclosedStringsAndStaticAssert() throws Exception {
        FastSyntaxSpec c = loadSpec("c.json");
        String[] lines = new String[] {
                "/// doc comment",
                "int afterDoc = 1;",
                "// regular comment",
                "int afterComment = 2;",
                "_Static_assert(1, \"msg\");",
                "const char* broken = \"unclosed",
                "int afterBroken = 3;"
        };

        int[] state = {FastSyntaxScanner.STATE_NORMAL};
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            List<int[]> spans = scan(c, line, state[0], state);
            switch (i) {
                case 0, 2 -> assertTrue("C comment line missing COMMENT style: " + line,
                        lineHasStyle(spans, FastSyntaxStyle.COMMENT));
                case 1, 3 -> assertFalse("C comment bled into line: " + line,
                        lineHasStyle(spans, FastSyntaxStyle.COMMENT));
                case 4 -> assertEquals("_Static_assert message missing STRING style",
                        FastSyntaxStyle.STRING, styleAt(line, spans, "msg"));
                case 6 -> assertFalse("Unclosed C string bled into next line",
                        lineHasStyle(spans, FastSyntaxStyle.STRING));
                default -> { }
            }
        }
    }

    @Test
    public void leanCppGrammarHighlightsCoreConstructsAndEmptyBlockComment() throws Exception {
        FastSyntaxSpec cpp = loadSpec("cpp.json");
        String[] lines = new String[] {
                "#include <iostream>",
                "/**/ int afterEmptyBlock = 0x1000;",
                "class MyClass { int n = 1'000'000; float f = .5f; };",
                "std::string s = u8\"hi\";",
                "pthread_t t;",
                "auto ok = []() { return nullptr; };"
        };

        int[] state = {FastSyntaxScanner.STATE_NORMAL};
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            List<int[]> spans = scan(cpp, line, state[0], state);
            switch (i) {
                case 0 -> {
                    assertEquals("#include directive missing META style",
                            FastSyntaxStyle.META, styleAt(line, spans, "#include"));
                    assertEquals("#include header missing STRING style",
                            FastSyntaxStyle.STRING, styleAt(line, spans, "<iostream>"));
                }
                case 1 -> {
                    assertTrue("Empty /**/ comment bled into following code",
                            styleAt(line, spans, "afterEmptyBlock") != FastSyntaxStyle.COMMENT);
                    assertEquals("Hex number missing NUMBER style",
                            FastSyntaxStyle.NUMBER, styleAt(line, spans, "0x1000"));
                }
                case 2 -> {
                    assertEquals("class keyword missing KEYWORD style",
                            FastSyntaxStyle.KEYWORD, styleAt(line, spans, "class"));
                    assertEquals("MyClass missing TYPE style",
                            FastSyntaxStyle.TYPE, styleAt(line, spans, "MyClass"));
                    assertEquals("Digit separator number broke NUMBER style",
                            FastSyntaxStyle.NUMBER, styleAt(line, spans, "1'000'000"));
                    assertFalse("Digit separator opened char literal",
                            lineHasStyle(spans, FastSyntaxStyle.STRING));
                    assertEquals("Leading-dot float missing NUMBER style",
                            FastSyntaxStyle.NUMBER, styleAt(line, spans, ".5f"));
                }
                case 3 -> {
                    assertEquals("u8 string missing STRING style",
                            FastSyntaxStyle.STRING, styleAt(line, spans, "hi"));
                }
                case 4 -> assertEquals("pthread_t missing TYPE style",
                        FastSyntaxStyle.TYPE, styleAt(line, spans, "pthread_t"));
                case 5 -> {
                    assertEquals("return missing KEYWORD style",
                            FastSyntaxStyle.KEYWORD, styleAt(line, spans, "return"));
                    assertEquals("nullptr missing CONSTANT style",
                            FastSyntaxStyle.CONSTANT, styleAt(line, spans, "nullptr"));
                }
                default -> { }
            }
        }
    }

    @Test
    public void interleavedRawStringsKeepTheirOwnDelimiters() throws Exception {
        FastSyntaxSpec cpp = loadSpec("cpp.json");
        int[] states = new int[64];
        int[] out = new int[1];
        for (int i = 0; i < states.length; i++) {
            scan(cpp, "R\"tag" + i + "(", FastSyntaxScanner.STATE_NORMAL, out);
            assertTrue(out[0] != FastSyntaxScanner.STATE_NORMAL);
            states[i] = out[0];
        }
        for (int i = 0; i < states.length; i++) {
            scan(cpp, ")tag" + ((i + 1) % states.length) + "\"", states[i], out);
            assertEquals(states[i], out[0]);
            scan(cpp, ")tag" + i + "\";", states[i], out);
            assertEquals(FastSyntaxScanner.STATE_NORMAL, out[0]);
            scan(cpp, "R\"tag" + i + "(", FastSyntaxScanner.STATE_NORMAL, out);
            assertEquals(states[i], out[0]);
        }
    }

    @Test
    public void rawStringDelimitersWithRegexMetacharsMustNotBleed() throws Exception {
        FastSyntaxSpec cpp = loadSpec("cpp.json");
        String[] samples = new String[] {
                "auto r1 = R\"foo-bar(hello)foo-bar\";",
                "auto r2 = R\"***(hello)***\";",
                "auto r3 = R\".+(hello).+\";",
                "auto r4 = R\"[a](hello)[a]\";",
                "auto r5 = R\"$(hello)$\";",
                "auto r6 = R\"#(hello)#\";",
                "auto r7 = R\"delim(hello)delim\";",
                "auto r8 = R\"(hello)\";"
        };

        for (String sample : samples) {
            int[] st1 = {FastSyntaxScanner.STATE_NORMAL};
            List<int[]> line1 = scan(cpp, sample, FastSyntaxScanner.STATE_NORMAL, st1);
            assertEquals("Raw string missing STRING style in: " + sample,
                    FastSyntaxStyle.STRING, styleAt(sample, line1, "hello"));
            int[] st2 = {st1[0]};
            List<int[]> line2 = scan(cpp, "void afterRaw() {}", st1[0], st2);
            assertFalse("Raw string delimiter bled into next function after: " + sample,
                    lineHasStyle(line2, FastSyntaxStyle.STRING));
        }

        String[] multi = new String[] {
                "auto rm = R\"foo-bar(",
                "line1",
                ")foo-bar\";",
                "void afterMultiRaw() {}"
        };
        int[] state = {FastSyntaxScanner.STATE_NORMAL};
        for (int i = 0; i < multi.length; i++) {
            List<int[]> spans = scan(cpp, multi[i], state[0], state);
            if (i == 1) {
                assertEquals("Multi-line raw string body missing STRING style",
                        FastSyntaxStyle.STRING, styleAt(multi[i], spans, "line1"));
            } else if (i == 3) {
                assertFalse("Multi-line raw string with '-' delimiter bled into next function",
                        lineHasStyle(spans, FastSyntaxStyle.STRING));
            }
        }
    }
}
