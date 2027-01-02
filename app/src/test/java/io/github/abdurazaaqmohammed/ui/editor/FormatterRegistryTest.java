package io.github.abdurazaaqmohammed.ui.editor;

import org.junit.Test;

import java.util.function.UnaryOperator;

import io.github.abdu.ui.editor.core.BraceFormatter;
import io.github.abdu.ui.editor.core.CodeFormatter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.ui.editor.FormatterRegistry;

public class FormatterRegistryTest {

    @Test
    public void knownScopesResolve() {
        assertNotNull(FormatterRegistry.forScope("source.smali"));
        assertNotNull(FormatterRegistry.forScope("source.json"));
        assertNotNull(FormatterRegistry.forScope("source.java"));
        assertNotNull(FormatterRegistry.forScope("source.python"));
        assertNotNull(FormatterRegistry.forScope("source.lua"));
        assertNotNull(FormatterRegistry.forScope("source.js"));
        assertNotNull(FormatterRegistry.forScope("source.ts"));
        assertNotNull(FormatterRegistry.forScope("source.css"));
        assertNotNull(FormatterRegistry.forScope("source.c"));
        assertNotNull(FormatterRegistry.forScope("source.rust"));
        assertNotNull(FormatterRegistry.forScope("text.xml"));
        assertNotNull(FormatterRegistry.forScope("text.html.basic"));
        assertTrue(FormatterRegistry.supports("source.java"));
    }

    @Test
    public void unknownScopesReturnNull() {
        assertNull(FormatterRegistry.forScope(null));
        assertFalse(FormatterRegistry.supports("text.plain"));
    }

    @Test
    public void javaScopeReindents() {
        UnaryOperator<String> formatter = FormatterRegistry.forScope("source.java");
        String raw = "class A {\nvoid f() {\nint x = 1;\n}\n}";
        assertEquals(""
                + "class A {\n"
                + "    void f() {\n"
                + "        int x = 1;\n"
                + "    }\n"
                + "}", formatter.apply(raw));
    }

    @Test
    public void jsonScopeDoesNotLeakIntoJsScope() {
        // "source.json" contains "source.js"; exact matching must keep them apart.
        assertFalse(CodeFormatter.isBraceLanguage(null, "source.json"));
        assertTrue(CodeFormatter.isBraceLanguage(null, "source.js"));
        assertFalse(CodeFormatter.isBraceLanguage("config.json", null));
        assertTrue(CodeFormatter.isBraceLanguage("Main.java", null));
    }

    @Test
    public void formatRoutesBraceFilesAndKeepsJsonSemantics() throws Exception {
        String java = "class A {\nint x;\n}";
        assertEquals("class A {\n  int x;\n}", CodeFormatter.format(java, "A.java", "text.plain"));
        assertEquals("class A {\n  int x;\n}", CodeFormatter.format(java, "A.java", "source.java", "  "));

        String json = "{\"a\":1}";
        assertEquals("{\n  \"a\": 1\n}", CodeFormatter.format(json, "a.json", "source.json"));
    }

    @Test
    public void codeFormatterBracePathIsIdempotent() throws Exception {
        String java = "class A {\n    void f() {\n        int x = 1;\n    }\n}";
        assertEquals(java, CodeFormatter.format(java, "A.java", null, "    "));
    }

    @Test
    public void braceFormatterKeepsUnbalancedInputIntact() {
        String broken = "}\nclass A {";
        assertEquals(broken, BraceFormatter.format(broken));
    }
}
