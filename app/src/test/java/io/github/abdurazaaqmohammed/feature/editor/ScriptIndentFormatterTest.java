package io.github.abdurazaaqmohammed.feature.editor;

import org.junit.Test;

import java.util.function.UnaryOperator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class ScriptIndentFormatterTest {

    @Test
    public void pythonBlocksReindentFromScratch() {
        String raw = ""
                + "def greet(name):\n"
                + "print(\"hi\", name)\n"
                + "if name:\n"
                + "return name\n"
                + "else:\n"
                + "return \"guest\"";
        String expected = ""
                + "def greet(name):\n"
                + "    print(\"hi\", name)\n"
                + "    if name:\n"
                + "        return name\n"
                + "    else:\n"
                + "        return \"guest\"";
        assertEquals(expected, ScriptIndentFormatter.formatPython(raw));
    }

    @Test
    public void pythonSourceDedentsAreKept() {
        String raw = ""
                + "def f():\n"
                + "    if x:\n"
                + "        a()\n"
                + "    b()\n"
                + "c()";
        assertEquals(raw, ScriptIndentFormatter.formatPython(raw));
    }

    @Test
    public void pythonTripleQuotedContentIsUntouched() {
        String raw = ""
                + "def f():\n"
                + "    text = \"\"\"\n"
                + "raw line\n"
                + "  keep me\n"
                + "\"\"\"\n"
                + "    return text";
        assertEquals(raw, ScriptIndentFormatter.formatPython(raw));
    }

    @Test
    public void pythonContinuationLinesGetOneExtraLevel() {
        String raw = ""
                + "x = foo(\n"
                + "1,\n"
                + "2)";
        String expected = ""
                + "x = foo(\n"
                + "    1,\n"
                + "    2)";
        assertEquals(expected, ScriptIndentFormatter.formatPython(raw));
    }

    @Test
    public void pythonBackslashContinuationIsHonored() {
        String raw = ""
                + "if a and \\\n"
                + "b:\n"
                + "pass";
        String expected = ""
                + "if a and \\\n"
                + "    b:\n"
                + "    pass";
        assertEquals(expected, ScriptIndentFormatter.formatPython(raw));
    }

    @Test
    public void pythonCommentsKeepBlockIndent() {
        String raw = ""
                + "def f():\n"
                + "# note\n"
                + "pass";
        String expected = ""
                + "def f():\n"
                + "    # note\n"
                + "    pass";
        assertEquals(expected, ScriptIndentFormatter.formatPython(raw));
    }

    @Test
    public void pythonMalformedInputIsReturnedUnchanged() {
        String broken = "x = (1\n2";
        assertEquals(broken, ScriptIndentFormatter.formatPython(broken));
        String strayClose = "x = 1)\n";
        assertEquals(strayClose, ScriptIndentFormatter.formatPython(strayClose));
    }

    @Test
    public void luaKeywordBlocksReindent() {
        String raw = ""
                + "function f()\n"
                + "if x then\n"
                + "print(1)\n"
                + "else\n"
                + "print(2)\n"
                + "end\n"
                + "end";
        String expected = ""
                + "function f()\n"
                + "    if x then\n"
                + "        print(1)\n"
                + "    else\n"
                + "        print(2)\n"
                + "    end\n"
                + "end";
        assertEquals(expected, ScriptIndentFormatter.formatLua(raw));
    }

    @Test
    public void luaRepeatAndUntilBalance() {
        String raw = ""
                + "repeat\n"
                + "x = x + 1\n"
                + "until x > 10";
        String expected = ""
                + "repeat\n"
                + "    x = x + 1\n"
                + "until x > 10";
        assertEquals(expected, ScriptIndentFormatter.formatLua(raw));
    }

    @Test
    public void luaLongStringsAndCommentsAreUntouched() {
        String raw = ""
                + "local s = [[\n"
                + "keep\n"
                + "  me\n"
                + "]]\n"
                + "--[[\n"
                + "note\n"
                + "]]\n"
                + "function g()\n"
                + "end";
        assertEquals(raw, ScriptIndentFormatter.formatLua(raw));
    }

    @Test
    public void luaMalformedInputIsReturnedUnchanged() {
        String broken = "end\nprint(1)";
        assertEquals(broken, ScriptIndentFormatter.formatLua(broken));
        String open = "function f()\nprint(1)";
        assertEquals(open, ScriptIndentFormatter.formatLua(open));
    }

    @Test
    public void formattersAreIdempotent() {
        String python = ""
                + "class A:\n"
                + "def f(self):\n"
                + "return 1";
        String once = ScriptIndentFormatter.formatPython(python);
        assertEquals(once, ScriptIndentFormatter.formatPython(once));

        String lua = "function f()\nreturn 1\nend";
        String luaOnce = ScriptIndentFormatter.formatLua(lua);
        assertEquals(luaOnce, ScriptIndentFormatter.formatLua(luaOnce));
    }

    @Test
    public void registryRoutesPythonAndLua() {
        UnaryOperator<String> py = FormatterRegistry.forScope("source.python");
        UnaryOperator<String> lua = FormatterRegistry.forScope("source.lua");
        assertNotNull(py);
        assertNotNull(lua);
        assertEquals("if x:\n    pass", py.apply("if x:\npass"));
        assertEquals("function f()\n    return 1\nend",
                lua.apply("function f()\nreturn 1\nend"));
    }
}
