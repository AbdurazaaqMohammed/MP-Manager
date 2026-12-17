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

    @Test
    public void nonCommentLinesMustNotHaveCommentScope() throws Exception {
        File grammarFile = new File("src/main/assets/syntaxes/grammars/cpp.tmLanguage.json");
        if (!grammarFile.isFile()) {
            grammarFile = new File("app/src/main/assets/syntaxes/grammars/cpp.tmLanguage.json");
        }
        Registry registry = new Registry();
        IGrammar grammar = registry.addGrammar(IGrammarSource.fromFile(grammarFile));
        assertNotNull(grammar);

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
                boolean foundCommentScope = false;
                for (IToken token : res.getTokens()) {
                    for (String s : token.getScopes()) {
                        if (s.startsWith("comment.")) {
                            foundCommentScope = true;
                        }
                    }
                }
                assertTrue("Line " + (i + 1) + " ('" + line + "') got no comment scope",
                        foundCommentScope);
            }
        }
    }
}
