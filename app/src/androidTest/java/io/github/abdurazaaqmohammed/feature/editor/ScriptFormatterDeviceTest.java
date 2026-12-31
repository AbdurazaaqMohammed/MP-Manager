package io.github.abdurazaaqmohammed.feature.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpec;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpecParser;
import io.github.abdurazaaqmohammed.ui.editor.FormatterRegistry;

/**
 * Device proof for the Python/Lua formatter slice: the Lua fast syntax spec is
 * packaged in the APK, parses cleanly from assets, and the formatter runs under ART.
 */
public class ScriptFormatterDeviceTest {

    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private String readAsset(String path) throws IOException {
        try (InputStream in = context().getAssets().open(path)) {
            byte[] buffer = new byte[8192];
            StringBuilder out = new StringBuilder();
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
            return out.toString();
        }
    }

    @Test
    public void exportBuiltInLuaInBothFormats() throws Exception {
        String json = BuiltInSyntaxes.exportBuiltIn(context(), "source.lua", "Lua", false);
        org.json.JSONObject grammar = new org.json.JSONObject(json);
        assertEquals("source.lua", grammar.getString("scopeName"));
        assertTrue(grammar.getJSONArray("patterns").length() > 0);
        String mtsx = BuiltInSyntaxes.exportBuiltIn(context(), "source.lua", "Lua", true);
        assertTrue(mtsx.contains("function"));
    }

    @Test
    public void luaLanguageIsPackagedWithFastSpec() throws Exception {
        FastSyntaxSpec lua = FastSyntaxSpecParser.parse(readAsset("fast_syntaxes/lua.json"));
        assertNotNull(lua);
        assertEquals("source.lua", lua.scopeName);
        assertEquals("lua", lua.mode);
        assertTrue(lua.luaLongBrackets);
        assertTrue(!lua.keywords.isEmpty());
    }

    @Test
    public void formattersRunOnDevice() {
        assertEquals("if x:\n    pass",
                ScriptIndentFormatter.formatPython("if x:\npass"));
        assertEquals("function f()\n    return 1\nend",
                ScriptIndentFormatter.formatLua("function f()\nreturn 1\nend"));
        assertEquals("local s = [[\nkeep\n]]\nprint(s)",
                ScriptIndentFormatter.formatLua("local s = [[\nkeep\n]]\nprint(s)"));
    }

    @Test
    public void pythonDocstringsAndColumnZeroContinuationsSurviveOnDevice() {
        String raw = ""
                + "def values():\n"
                + "  \"\"\"\n"
                + "  documentation  \n"
                + "  \"\"\"\n"
                + "  items = [\n"
                + "'first' # keep comment  \n"
                + "\"second\"\n"
                + "]\n"
                + "  return items";
        String expected = ""
                + "def values():\n"
                + "    \"\"\"\n"
                + "  documentation  \n"
                + "  \"\"\"\n"
                + "    items = [\n"
                + "        'first' # keep comment  \n"
                + "        \"second\"\n"
                + "        ]\n"
                + "    return items";
        String formatted = ScriptIndentFormatter.formatPython(raw);
        assertEquals(expected, formatted);
        assertEquals(formatted, ScriptIndentFormatter.formatPython(formatted));
    }

    @Test
    public void luaLiteralLinesAndKeywordBoundariesSurviveOnDevice() {
        String raw = ""
                + "function values()\n"
                + "if[[end then]]then\n"
                + "local items = {\n"
                + "'first' ..\n"
                + "\"second\", -- keep comment  \n"
                + "[=[opening  \n"
                + "  literal end then  \n"
                + "]=]\n"
                + "}\n"
                + "return items\n"
                + "end\n"
                + "end";
        String expected = ""
                + "function values()\n"
                + "    if[[end then]]then\n"
                + "        local items = {\n"
                + "            'first' ..\n"
                + "            \"second\", -- keep comment  \n"
                + "            [=[opening  \n"
                + "  literal end then  \n"
                + "]=]\n"
                + "            }\n"
                + "        return items\n"
                + "    end\n"
                + "end";
        String formatted = ScriptIndentFormatter.formatLua(raw);
        assertEquals(expected, formatted);
        assertEquals(formatted, ScriptIndentFormatter.formatLua(formatted));
    }

    @Test
    public void registryRoutesLuaScopeOnDevice() {
        assertNotNull(FormatterRegistry.forScope("source.lua"));
        assertEquals("repeat\n    x = 1\nuntil x",
                FormatterRegistry.forScope("source.lua").apply("repeat\nx = 1\nuntil x"));
    }
}
