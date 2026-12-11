package io.github.abdurazaaqmohammed.feature.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.eclipse.tm4e.languageconfiguration.internal.model.LanguageConfiguration;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Device proof for the Python/Lua formatter slice: the Lua grammar/config are
 * actually packaged in the APK, TM4E can load the config from assets, and the
 * formatter runs under ART.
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
    public void luaLanguageIsPackagedWithGrammarAndConfig() throws Exception {
        JsonObject root = JsonParser.parseString(readAsset("languages.json")).getAsJsonObject();
        JsonArray languages = root.getAsJsonArray("languages");
        JsonObject lua = null;
        for (int i = 0; i < languages.size(); i++) {
            JsonObject entry = languages.get(i).getAsJsonObject();
            if ("source.lua".equals(entry.get("scopeName").getAsString())) lua = entry;
        }
        assertNotNull("source.lua missing from languages.json", lua);

        String grammarPath = lua.get("grammar").getAsString();
        JsonObject grammar = JsonParser.parseString(readAsset(grammarPath)).getAsJsonObject();
        assertEquals("source.lua", grammar.get("scopeName").getAsString());
        assertTrue(grammar.has("patterns"));

        String configPath = lua.get("languageConfiguration").getAsString();
        try (InputStreamReader reader = new InputStreamReader(
                context().getAssets().open(configPath), StandardCharsets.UTF_8)) {
            LanguageConfiguration config = LanguageConfiguration.load(reader);
            assertNotNull(config);
            assertNotNull(config.getIndentationRules());
        }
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
    public void registryRoutesLuaScopeOnDevice() {
        assertNotNull(FormatterRegistry.forScope("source.lua"));
        assertEquals("repeat\n    x = 1\nuntil x",
                FormatterRegistry.forScope("source.lua").apply("repeat\nx = 1\nuntil x"));
    }
}
