package io.github.abdurazaaqmohammed.feature.editor;

import org.junit.Test;

import java.util.function.UnaryOperator;

import io.github.abdu.ui.editor.FormatterRegistry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import io.github.abdu.feature.editor.ScriptIndentFormatter;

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
        assertPythonFormat(expected, raw);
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
    public void pythonMatchCasesKeepFollowingReturnInsideFunction() {
        String raw = ""
                + "def f(value):\n"
                + "  match value:\n"
                + "    case 1:\n"
                + "      return 'one'\n"
                + "    case _:\n"
                + "      return 'other'\n"
                + "  return 'after'\n";
        String expected = ""
                + "def f(value):\n"
                + "    match value:\n"
                + "        case 1:\n"
                + "            return 'one'\n"
                + "        case _:\n"
                + "            return 'other'\n"
                + "    return 'after'\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonMatchCasesKeepFollowingStatementInsideIf() {
        String raw = ""
                + "if ready:\n"
                + "  match value:\n"
                + "    case 1:\n"
                + "      action()\n"
                + "    case _:\n"
                + "      fallback()\n"
                + "  after()\n"
                + "done()\n";
        String expected = ""
                + "if ready:\n"
                + "    match value:\n"
                + "        case 1:\n"
                + "            action()\n"
                + "        case _:\n"
                + "            fallback()\n"
                + "    after()\n"
                + "done()\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonNestedMatchCasesKeepEnclosingSuites() {
        String raw = ""
                + "def f(value):\n"
                + "  match value:\n"
                + "    case [first, *rest]:\n"
                + "      match first:\n"
                + "        case 1:\n"
                + "          return rest\n"
                + "        case _:\n"
                + "          return []\n"
                + "    case _:\n"
                + "      return None\n"
                + "  after()\n";
        String expected = ""
                + "def f(value):\n"
                + "    match value:\n"
                + "        case [first, *rest]:\n"
                + "            match first:\n"
                + "                case 1:\n"
                + "                    return rest\n"
                + "                case _:\n"
                + "                    return []\n"
                + "        case _:\n"
                + "            return None\n"
                + "    after()\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonModuleMatchCasesDedentFollowingStatement() {
        String raw = ""
                + "match value:\n"
                + "  case 1:\n"
                + "    result = 'one'\n"
                + "  case _:\n"
                + "    result = 'other'\n"
                + "after()\n";
        String expected = ""
                + "match value:\n"
                + "    case 1:\n"
                + "        result = 'one'\n"
                + "    case _:\n"
                + "        result = 'other'\n"
                + "after()\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonInlineMatchCasesKeepEnclosingFunction() {
        String raw = ""
                + "def f(value):\n"
                + "  match value:\n"
                + "    case 1: return 'one'\n"
                + "    case _: return 'other'\n"
                + "  return 'after'\n";
        String expected = ""
                + "def f(value):\n"
                + "    match value:\n"
                + "        case 1: return 'one'\n"
                + "        case _: return 'other'\n"
                + "    return 'after'\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonMatchGuardContinuationKeepsEnclosingSuites() {
        String raw = ""
                + "def f(value):\n"
                + "  match value:\n"
                + "    case [first, *rest] if (\n"
                + "first > 0\n"
                + "):\n"
                + "      return rest\n"
                + "    case _:\n"
                + "      return []\n"
                + "  after()\n";
        String expected = ""
                + "def f(value):\n"
                + "    match value:\n"
                + "        case [first, *rest] if (\n"
                + "            first > 0\n"
                + "            ):\n"
                + "            return rest\n"
                + "        case _:\n"
                + "            return []\n"
                + "    after()\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonFormfeedIndentationReturnsWholeBufferUnchanged() {
        String raw = "def f():\n  if ready:\n    action()\n\f  after()\n";
        assertPythonFormat(raw, raw);
    }

    @Test
    public void pythonTabIndentationReturnsWholeBufferUnchanged() {
        String raw = "def f():\n\tif ready:\n\t\taction()\n\tafter()\n";
        assertPythonFormat(raw, raw);
    }

    @Test
    public void pythonMixedTabStopsReturnWholeBufferUnchanged() {
        String raw = ""
                + "def f():\n"
                + "       \t       \tif ready:\n"
                + "\t                action()\n"
                + "       \t       \tafter()\n";
        assertPythonFormat(raw, raw);
    }

    @Test
    public void pythonInlineIfThenBlockElseKeepsEnclosingFunction() {
        String raw = ""
                + "def f(a):\n"
                + "  if a: action()\n"
                + "  else:\n"
                + "    fallback()\n"
                + "  after()\n";
        String expected = ""
                + "def f(a):\n"
                + "    if a: action()\n"
                + "    else:\n"
                + "        fallback()\n"
                + "    after()\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonInlineIfThenBlockElifKeepsEnclosingFunction() {
        String raw = ""
                + "def f(a):\n"
                + "  if a == 1: action()\n"
                + "  elif a == 2:\n"
                + "    fallback()\n"
                + "  after()\n";
        String expected = ""
                + "def f(a):\n"
                + "    if a == 1: action()\n"
                + "    elif a == 2:\n"
                + "        fallback()\n"
                + "    after()\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonInlineTryThenBlockExceptKeepsEnclosingFunction() {
        String raw = ""
                + "def f():\n"
                + "  try: action()\n"
                + "  except ValueError:\n"
                + "    recover()\n"
                + "  after()\n";
        String expected = ""
                + "def f():\n"
                + "    try: action()\n"
                + "    except ValueError:\n"
                + "        recover()\n"
                + "    after()\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonInlineTryThenBlockFinallyKeepsEnclosingFunction() {
        String raw = ""
                + "def f():\n"
                + "  try: action()\n"
                + "  finally:\n"
                + "    cleanup()\n"
                + "  after()\n";
        String expected = ""
                + "def f():\n"
                + "    try: action()\n"
                + "    finally:\n"
                + "        cleanup()\n"
                + "    after()\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonInlineCaseThenBlockCaseKeepsMatchSuite() {
        String raw = ""
                + "def f(value):\n"
                + "  match value:\n"
                + "    case 1: action()\n"
                + "    case _:\n"
                + "      fallback()\n"
                + "  after()\n";
        String expected = ""
                + "def f(value):\n"
                + "    match value:\n"
                + "        case 1: action()\n"
                + "        case _:\n"
                + "            fallback()\n"
                + "    after()\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonMatchThenOuterElseKeepsEnclosingSuites() {
        String raw = ""
                + "def f(value):\n"
                + "  if ready:\n"
                + "    match value:\n"
                + "      case 1:\n"
                + "        action()\n"
                + "      case _:\n"
                + "        fallback()\n"
                + "  else:\n"
                + "    outer_fallback()\n"
                + "  after()\n";
        String expected = ""
                + "def f(value):\n"
                + "    if ready:\n"
                + "        match value:\n"
                + "            case 1:\n"
                + "                action()\n"
                + "            case _:\n"
                + "                fallback()\n"
                + "    else:\n"
                + "        outer_fallback()\n"
                + "    after()\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonMatchThenOuterExceptKeepsEnclosingSuites() {
        String raw = ""
                + "def f(value):\n"
                + "  try:\n"
                + "    match value:\n"
                + "      case 1:\n"
                + "        action()\n"
                + "      case _:\n"
                + "        fallback()\n"
                + "  except ValueError:\n"
                + "    recover()\n"
                + "  after()\n";
        String expected = ""
                + "def f(value):\n"
                + "    try:\n"
                + "        match value:\n"
                + "            case 1:\n"
                + "                action()\n"
                + "            case _:\n"
                + "                fallback()\n"
                + "    except ValueError:\n"
                + "        recover()\n"
                + "    after()\n";
        assertPythonFormat(expected, raw);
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
    public void pythonStringOnlyListLinesAndCommentsKeepTheirBytes() {
        String raw = ""
                + "def values():\n"
                + "  items = [\n"
                + "'first' # keep this comment  \n"
                + "\"second\"\n"
                + "'third',  # quotes, brackets: ] and keywords: else  \n"
                + "]\n"
                + "  return items";
        String expected = ""
                + "def values():\n"
                + "    items = [\n"
                + "        'first' # keep this comment  \n"
                + "        \"second\"\n"
                + "        'third',  # quotes, brackets: ] and keywords: else  \n"
                + "        ]\n"
                + "    return items";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonOneLineDocstringsAreRetained() {
        String raw = ""
                + "\"\"\"Module documentation.\"\"\" # module note  \n"
                + "def f():\n"
                + "  '''Return a value: # not a comment.'''  # function note  \n"
                + "  return 1\n";
        String expected = ""
                + "\"\"\"Module documentation.\"\"\" # module note  \n"
                + "def f():\n"
                + "    '''Return a value: # not a comment.'''  # function note  \n"
                + "    return 1\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonMultilineDocstringsRetainOpeningAndContentBytes() {
        String raw = ""
                + "def f():\n"
                + "  \"\"\"Opening content has trailing spaces  \n"
                + "\tcontent # keep [ ] :  \n"
                + "  \"\"\"  # closing note  \n"
                + "  return 1";
        String expected = ""
                + "def f():\n"
                + "    \"\"\"Opening content has trailing spaces  \n"
                + "\tcontent # keep [ ] :  \n"
                + "  \"\"\"  # closing note  \n"
                + "    return 1";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonDelimiterOnlyDocstringLinesAreRetained() {
        String raw = "def f():\n  \"\"\"\n  documentation\n  \"\"\"\n  return 1";
        String expected = "def f():\n    \"\"\"\n  documentation\n  \"\"\"\n    return 1";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonEscapedTripleQuotesDoNotEndMultilineLiteral() {
        String raw = ""
                + "def f():\n"
                + "  text = \"\"\"opening \\\"\"\" still in the string  \n"
                + "# literal contents with ] and else:  \n"
                + "\\\"\"\" still content  \n"
                + "\"\"\"\n"
                + "  return text";
        String expected = ""
                + "def f():\n"
                + "    text = \"\"\"opening \\\"\"\" still in the string  \n"
                + "# literal contents with ] and else:  \n"
                + "\\\"\"\" still content  \n"
                + "\"\"\"\n"
                + "    return text";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonMultilineLiteralHeaderKeepsItsOpeningBlockIndent() {
        String raw = ""
                + "def f():\n"
                + "  if \"\"\"condition  \n"
                + "\"\"\":\n"
                + "    return True\n"
                + "  return False";
        String expected = ""
                + "def f():\n"
                + "    if \"\"\"condition  \n"
                + "\"\"\":\n"
                + "        return True\n"
                + "    return False";
        assertPythonFormat(expected, raw);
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
    public void pythonColumnZeroNestedContinuationsKeepEnclosingBlocks() {
        String raw = ""
                + "def f():\n"
                + "  if ready:\n"
                + "    items = [\n"
                + "# keep comment in continuation  \n"
                + "(\n"
                + "'first',\n"
                + "),\n"
                + "[\n"
                + "'second'\n"
                + "]\n"
                + "]\n"
                + "    consume(items)\n"
                + "  return None\n"
                + "done()";
        String expected = ""
                + "def f():\n"
                + "    if ready:\n"
                + "        items = [\n"
                + "            # keep comment in continuation  \n"
                + "            (\n"
                + "            'first',\n"
                + "            ),\n"
                + "            [\n"
                + "            'second'\n"
                + "            ]\n"
                + "            ]\n"
                + "        consume(items)\n"
                + "    return None\n"
                + "done()";
        assertPythonFormat(expected, raw);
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
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonColumnZeroBackslashContinuationKeepsEnclosingBlock() {
        String raw = ""
                + "def f():\n"
                + "  value = 1 + \\\n"
                + "2\n"
                + "  return value";
        String expected = ""
                + "def f():\n"
                + "    value = 1 + \\\n"
                + "        2\n"
                + "    return value";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonCrLfAndCommentBytesArePreserved() {
        String raw = "def f():\r\n  # note  \r\n  value = 1 + \\\r\n2\r\n  return value\r\n";
        String expected = "def f():\r\n    # note  \r\n    value = 1 + \\\r\n        2\r\n    return value\r\n";
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonLiteralAtEndOfInlineSuiteDoesNotOpenAnotherBlock() {
        String raw = "def f():\n  if ready: 'a value'\n  return 1";
        String expected = "def f():\n    if ready: 'a value'\n    return 1";
        assertPythonFormat(expected, raw);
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
        assertPythonFormat(expected, raw);
    }

    @Test
    public void pythonMalformedInputIsReturnedUnchanged() {
        String broken = "x = (1\n2";
        assertEquals(broken, ScriptIndentFormatter.formatPython(broken));
        String strayClose = "x = 1)\n";
        assertEquals(strayClose, ScriptIndentFormatter.formatPython(strayClose));
        String unclosedString = "def f():\n  return 'unfinished";
        assertPythonFormat(unclosedString, unclosedString);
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
    public void luaStringOnlyTableLinesAndCommentsKeepTheirBytes() {
        String raw = ""
                + "function values()\n"
                + "local items = {\n"
                + "'first' ..\n"
                + "\"second\" -- keep comment bytes  \n"
                + "}\n"
                + "-- block comment text  \n"
                + "return items\n"
                + "end";
        String expected = ""
                + "function values()\n"
                + "    local items = {\n"
                + "        'first' ..\n"
                + "        \"second\" -- keep comment bytes  \n"
                + "        }\n"
                + "    -- block comment text  \n"
                + "    return items\n"
                + "end";
        assertLuaFormat(expected, raw);
    }

    @Test
    public void luaLongStringTableLinesKeepOpeningAndContentBytes() {
        String raw = ""
                + "function values()\n"
                + "local items = {\n"
                + "[=[opening has trailing spaces  \n"
                + "\tend then do -- literal text  \n"
                + "]=] -- closing note  \n"
                + "}\n"
                + "return items\n"
                + "end";
        String expected = ""
                + "function values()\n"
                + "    local items = {\n"
                + "        [=[opening has trailing spaces  \n"
                + "\tend then do -- literal text  \n"
                + "]=] -- closing note  \n"
                + "        }\n"
                + "    return items\n"
                + "end";
        assertLuaFormat(expected, raw);
    }

    @Test
    public void luaBlockClosersAfterMultilineLiteralsKeepTheirBytes() {
        String raw = ""
                + "function f()\n"
                + "if ready then\n"
                + "return [=[opening  \n"
                + "  content  \n"
                + "]=] end end -- closing note  \n"
                + "print('done')";
        String expected = ""
                + "function f()\n"
                + "    if ready then\n"
                + "        return [=[opening  \n"
                + "  content  \n"
                + "]=] end end -- closing note  \n"
                + "print('done')";
        assertLuaFormat(expected, raw);
    }

    @Test
    public void luaQuotedAndLongStringsSeparateAdjacentKeywords() {
        String raw = ""
                + "if'end then do'then\n"
                + "print('ok')\n"
                + "elseif'else end'then\n"
                + "print('next')\n"
                + "else print('fallback') end\n"
                + "if[[repeat until end]]then\n"
                + "print('ok')\n"
                + "end";
        String expected = ""
                + "if'end then do'then\n"
                + "    print('ok')\n"
                + "elseif'else end'then\n"
                + "    print('next')\n"
                + "else print('fallback') end\n"
                + "if[[repeat until end]]then\n"
                + "    print('ok')\n"
                + "end";
        assertLuaFormat(expected, raw);
    }

    @Test
    public void luaInlineLongCommentsSeparateKeywordsAndKeepBytes() {
        String raw = ""
                + "function f()\n"
                + "if true then--[=[ignore end until]=]print('ready') -- header note  \n"
                + "--[=[comment end then]=]  \n"
                + "return 'end' -- body note  \n"
                + "end\n"
                + "end";
        String expected = ""
                + "function f()\n"
                + "    if true then--[=[ignore end until]=]print('ready') -- header note  \n"
                + "        --[=[comment end then]=]  \n"
                + "        return 'end' -- body note  \n"
                + "    end\n"
                + "end";
        assertLuaFormat(expected, raw);
    }

    @Test
    public void luaMalformedInputIsReturnedUnchanged() {
        String broken = "end\nprint(1)";
        assertEquals(broken, ScriptIndentFormatter.formatLua(broken));
        String open = "function f()\nprint(1)";
        assertEquals(open, ScriptIndentFormatter.formatLua(open));
        String unclosedString = "function f()\nreturn 'unfinished\nend";
        assertLuaFormat(unclosedString, unclosedString);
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

    private static void assertPythonFormat(String expected, String raw) {
        String formatted = ScriptIndentFormatter.formatPython(raw);
        assertEquals(expected, formatted);
        assertEquals(formatted, ScriptIndentFormatter.formatPython(formatted));
    }

    private static void assertLuaFormat(String expected, String raw) {
        String formatted = ScriptIndentFormatter.formatLua(raw);
        assertEquals(expected, formatted);
        assertEquals(formatted, ScriptIndentFormatter.formatLua(formatted));
    }
}
