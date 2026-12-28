package io.github.abdurazaaqmohammed.feature.editor;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.eclipse.tm4e.core.grammar.IGrammar;
import org.eclipse.tm4e.core.grammar.IStateStack;
import org.eclipse.tm4e.core.grammar.IToken;
import org.eclipse.tm4e.core.grammar.ITokenizeLineResult;
import org.eclipse.tm4e.core.registry.IGrammarSource;
import org.eclipse.tm4e.core.registry.Registry;
import org.junit.Test;

import java.io.File;
import java.util.List;

public class CppGrammarHighlightTest {

    private static IGrammar loadGrammar(String fileName) throws Exception {
        File grammarFile = new File("src/main/assets/syntaxes/grammars/" + fileName);
        if (!grammarFile.isFile()) {
            grammarFile = new File("app/src/main/assets/syntaxes/grammars/" + fileName);
        }
        Registry registry = new Registry();
        IGrammar grammar = registry.addGrammar(IGrammarSource.fromFile(grammarFile));
        assertNotNull(grammar);
        return grammar;
    }

    private static boolean hasScopePrefix(IToken token, String prefix) {
        for (String s : token.getScopes()) {
            if (s.startsWith(prefix)) return true;
        }
        return false;
    }

    private static boolean lineHasScopePrefix(IToken[] tokens, String prefix) {
        for (IToken token : tokens) {
            if (hasScopePrefix(token, prefix)) return true;
        }
        return false;
    }

    private static boolean tokenTextHasScopePrefix(String line, IToken[] tokens, String needle, String prefix) {
        int start = line.indexOf(needle);
        if (start < 0) return false;
        int end = start + needle.length();
        for (IToken token : tokens) {
            if (token.getEndIndex() > start && token.getStartIndex() < end && hasScopePrefix(token, prefix)) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void nonCommentLinesMustNotHaveCommentScope() throws Exception {
        IGrammar grammar = loadGrammar("cpp.tmLanguage.json");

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

        IStateStack state = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            ITokenizeLineResult<IToken[]> res = grammar.tokenizeLine(line + "\n", state, null);
            state = res.getRuleStack();
            boolean isCommentLine = line.trim().startsWith("//")
                    || line.trim().startsWith("/*")
                    || line.trim().startsWith("*")
                    || line.trim().endsWith("*/");
            if (!isCommentLine) {
                for (IToken token : res.getTokens()) {
                    List<String> scopes = token.getScopes();
                    for (String s : scopes) {
                        assertFalse("Line " + (i + 1) + " ('" + line + "') unexpectedly got comment scope: " + scopes,
                                s.startsWith("comment."));
                    }
                }
            } else {
                // Positive control: comment lines must get a comment scope.
                // This assertion prevents a vacuous pass if the grammar
                // silently drops every comment rule.
                assertTrue("Line " + (i + 1) + " ('" + line + "') got no comment scope",
                        lineHasScopePrefix(res.getTokens(), "comment."));
            }
        }
    }

    @Test
    public void unclosedStringsMustNotBleedAndSpecialStringsMustHighlight() throws Exception {
        IGrammar grammar = loadGrammar("cpp.tmLanguage.json");

        String[] lines = new String[] {
                "#define LOGI(fmt, ...) printf(\"[INFO] \" fmt \"\\n\", ##__VA_ARGS__)",
                "const char* raw1 = R\"(raw with \"quotes\" and \\backslash)\";",
                "const char* raw2 = R\"delim(raw \"delim\" (ok) )delim\";",
                "const char* multi = \"part one \\",
                "part two\";",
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

        IStateStack state = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            ITokenizeLineResult<IToken[]> res = grammar.tokenizeLine(line + "\n", state, null);
            state = res.getRuleStack();
            IToken[] tokens = res.getTokens();
            switch (i) {
                case 0 -> assertTrue("#define string literal missing string scope",
                        tokenTextHasScopePrefix(line, tokens, "[INFO]", "string."));
                case 1 -> assertTrue("R\"(...)\" missing raw string scope",
                        tokenTextHasScopePrefix(line, tokens, "raw with", "string.quoted.double.raw"));
                case 2 -> assertTrue("R\"delim(...)delim\" missing raw string scope",
                        tokenTextHasScopePrefix(line, tokens, "raw \"delim\"", "string.quoted.double.raw"));
                case 4 -> assertTrue("Backslash-continued string lost string scope on line 2",
                        tokenTextHasScopePrefix(line, tokens, "part two", "string."));
                case 5 -> assertFalse("Backslash-continued string bled past closing quote",
                        lineHasScopePrefix(tokens, "string."));
                case 7 -> {
                    assertTrue("Comment after unclosed quote lost comment scope",
                            lineHasScopePrefix(tokens, "comment."));
                    assertFalse("Unclosed double-quote bled into comment line",
                            lineHasScopePrefix(tokens, "string."));
                }
                case 8, 9, 11, 14 -> assertFalse("Unclosed quote bled into line " + (i + 1) + ": " + line,
                        lineHasScopePrefix(tokens, "string."));
                case 10 -> {
                    assertFalse("LOGI identifier got string scope",
                            tokenTextHasScopePrefix(line, tokens, "LOGI", "string."));
                    assertFalse("Injected was misclassified as a string suffix keyword",
                            tokenTextHasScopePrefix(line, tokens, "Injected", "keyword.other.suffix"));
                    assertTrue("Injected message missing string scope",
                            tokenTextHasScopePrefix(line, tokens, "Injected", "string."));
                }
                default -> { }
            }
        }
    }

    @Test
    public void cGrammarCommentsUnclosedStringsAndStaticAssert() throws Exception {
        IGrammar grammar = loadGrammar("c.tmLanguage.json");

        String[] lines = new String[] {
                "/// doc comment",
                "int afterDoc = 1;",
                "// regular comment",
                "int afterComment = 2;",
                "_Static_assert(1, \"msg\");",
                "const char* broken = \"unclosed",
                "int afterBroken = 3;"
        };

        IStateStack state = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            ITokenizeLineResult<IToken[]> res = grammar.tokenizeLine(line + "\n", state, null);
            state = res.getRuleStack();
            IToken[] tokens = res.getTokens();
            switch (i) {
                case 0, 2 -> assertTrue("C comment line missing comment scope: " + line,
                        lineHasScopePrefix(tokens, "comment."));
                case 1, 3 -> assertFalse("C comment bled into line: " + line,
                        lineHasScopePrefix(tokens, "comment."));
                case 4 -> assertTrue("_Static_assert message missing string scope",
                        tokenTextHasScopePrefix(line, tokens, "msg", "string."));
                case 6 -> assertFalse("Unclosed C string bled into next line",
                        lineHasScopePrefix(tokens, "string."));
                default -> { }
            }
        }
    }

    @Test
    public void leanCppGrammarHighlightsCoreConstructsAndEmptyBlockComment() throws Exception {
        IGrammar grammar = loadGrammar("cpp.tmLanguage.json");

        String[] lines = new String[] {
                "#include <iostream>",
                "/**/ int afterEmptyBlock = 0x1000;",
                "class MyClass { int n = 1'000'000; float f = .5f; };",
                "std::string s = u8\"hi\";",
                "pthread_t t;",
                "auto ok = []() { return nullptr; };"
        };

        IStateStack state = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            ITokenizeLineResult<IToken[]> res = grammar.tokenizeLine(line + "\n", state, null);
            state = res.getRuleStack();
            IToken[] tokens = res.getTokens();
            switch (i) {
                case 0 -> {
                    assertTrue("#include directive missing scope",
                            tokenTextHasScopePrefix(line, tokens, "#include", "keyword.control.directive"));
                    assertTrue("#include header missing string scope",
                            tokenTextHasScopePrefix(line, tokens, "<iostream>", "string.quoted.other.lt-gt.include"));
                }
                case 1 -> {
                    assertFalse("Empty /**/ comment bled into following code",
                            tokenTextHasScopePrefix(line, tokens, "afterEmptyBlock", "comment."));
                    assertTrue("Hex number missing numeric scope",
                            tokenTextHasScopePrefix(line, tokens, "0x1000", "constant.numeric"));
                }
                case 2 -> {
                    assertTrue("class keyword missing storage scope",
                            tokenTextHasScopePrefix(line, tokens, "class", "storage.type"));
                    assertTrue("MyClass missing type scope",
                            tokenTextHasScopePrefix(line, tokens, "MyClass", "entity.name.type"));
                    assertTrue("Digit separator number broke numeric scope",
                            tokenTextHasScopePrefix(line, tokens, "1'000'000", "constant.numeric"));
                    assertFalse("Digit separator opened char literal",
                            lineHasScopePrefix(tokens, "string."));
                    assertTrue("Leading-dot float missing numeric scope",
                            tokenTextHasScopePrefix(line, tokens, ".5f", "constant.numeric"));
                }
                case 3 -> {
                    assertTrue("std namespace missing type scope",
                            tokenTextHasScopePrefix(line, tokens, "std", "entity.name.type"));
                    assertTrue("u8 string missing string scope",
                            tokenTextHasScopePrefix(line, tokens, "hi", "string."));
                }
                case 4 -> assertTrue("pthread_t missing primitive support type scope",
                        tokenTextHasScopePrefix(line, tokens, "pthread_t", "support.type.primitive"));
                case 5 -> {
                    assertTrue("return missing control keyword scope",
                            tokenTextHasScopePrefix(line, tokens, "return", "keyword.control"));
                    assertTrue("nullptr missing constant.language scope",
                            tokenTextHasScopePrefix(line, tokens, "nullptr", "constant.language"));
                }
                default -> { }
            }
        }
    }

    @Test
    public void rawStringDelimitersWithRegexMetacharsMustNotBleed() throws Exception {
        IGrammar grammar = loadGrammar("cpp.tmLanguage.json");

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
            ITokenizeLineResult<IToken[]> line1 = grammar.tokenizeLine(sample + "\n", null, null);
            assertTrue("Raw string missing string scope in: " + sample,
                    tokenTextHasScopePrefix(sample, line1.getTokens(), "hello", "string.quoted.double.raw"));
            ITokenizeLineResult<IToken[]> line2 = grammar.tokenizeLine("void afterRaw() {}\n", line1.getRuleStack(), null);
            assertFalse("Raw string delimiter bled into next function after: " + sample,
                    lineHasScopePrefix(line2.getTokens(), "string."));
        }

        // Multi-line raw string with regex metacharacter delimiter
        String[] multi = new String[] {
                "auto rm = R\"foo-bar(",
                "line1",
                ")foo-bar\";",
                "void afterMultiRaw() {}"
        };
        IStateStack state = null;
        for (int i = 0; i < multi.length; i++) {
            ITokenizeLineResult<IToken[]> res = grammar.tokenizeLine(multi[i] + "\n", state, null);
            state = res.getRuleStack();
            if (i == 1) {
                assertTrue("Multi-line raw string body missing raw string scope",
                        tokenTextHasScopePrefix(multi[i], res.getTokens(), "line1", "string.quoted.double.raw"));
            } else if (i == 3) {
                assertFalse("Multi-line raw string with '-' delimiter bled into next function",
                        lineHasScopePrefix(res.getTokens(), "string."));
            }
        }
    }
}
