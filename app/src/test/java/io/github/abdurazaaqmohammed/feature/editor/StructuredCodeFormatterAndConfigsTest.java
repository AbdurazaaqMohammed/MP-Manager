package io.github.abdurazaaqmohammed.feature.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpec;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpecParser;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackEditorColors;

public class StructuredCodeFormatterAndConfigsTest {

    private static File resolveAssetsDir() {
        File direct = new File("app/src/main/assets");
        if (direct.isDirectory()) return direct;
        File moduleRelative = new File("src/main/assets");
        if (moduleRelative.isDirectory()) return moduleRelative;
        throw new IllegalStateException("Cannot locate app/src/main/assets from " + new File(".").getAbsolutePath());
    }

    @Test
    public void formatJsonPreservesKeyOrderEscapesAndEmptyContainers() {
        String raw = "{\"z\":\"{a:[1,2]}\",\"b\":{\"empty\":{},\"arr\":[],\"nested\":[1,2,3]},\"n\":1.00}\n";
        String expected = ""
                + "{\n"
                + "    \"z\": \"{a:[1,2]}\",\n"
                + "    \"b\": {\n"
                + "        \"empty\": {},\n"
                + "        \"arr\": [],\n"
                + "        \"nested\": [\n"
                + "            1,\n"
                + "            2,\n"
                + "            3\n"
                + "        ]\n"
                + "    },\n"
                + "    \"n\": 1.00\n"
                + "}\n";

        String formatted = StructuredCodeFormatter.formatJson(raw);
        assertEquals(expected, formatted);
        assertEquals(expected, StructuredCodeFormatter.formatJson(formatted));
    }

    @Test
    public void formatJsonLeavesBrokenInputAndWhitespaceUnchanged() {
        assertEquals("{\"unclosed\": [1, 2", StructuredCodeFormatter.formatJson("{\"unclosed\": [1, 2"));
        assertEquals("   ", StructuredCodeFormatter.formatJson("   "));
        assertEquals("", StructuredCodeFormatter.formatJson(""));
    }

    @Test
    public void deriveIndentGuideColorProducesVisibleActiveAndPassiveShades() {
        int darkGuide = ThemePackEditorColors.deriveIndentGuideColor(0xFF000000, 0xFFE0E0E0, false);
        int darkActive = ThemePackEditorColors.deriveIndentGuideColor(0xFF000000, 0xFFE0E0E0, true);
        assertNotEquals(0, darkGuide);
        assertNotEquals(0xFF000000, darkGuide);
        assertTrue((darkActive & 0xFF) > (darkGuide & 0xFF));

        int lightGuide = ThemePackEditorColors.deriveIndentGuideColor(0xFFFFFFFF, 0xFF000000, false);
        int lightActive = ThemePackEditorColors.deriveIndentGuideColor(0xFFFFFFFF, 0xFF000000, true);
        assertNotEquals(0xFFFFFFFF, lightGuide);
        assertTrue((lightActive & 0xFF) < (lightGuide & 0xFF));
    }

    @Test
    public void allFastSyntaxSpecsAreLoadableWithRequiredMetadata() throws Exception {
        File dir = new File(resolveAssetsDir(), "fast_syntaxes");
        assertTrue("Missing fast_syntaxes directory: " + dir, dir.isDirectory());
        File[] files = dir.listFiles((d, name) -> name.endsWith(".json"));
        assertNotNull(files);
        assertEquals(15, files.length);

        for (File file : files) {
            String raw = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            FastSyntaxSpec spec = FastSyntaxSpecParser.parse(raw);
            assertNotNull("Failed to parse spec: " + file.getName(), spec);
            assertFalse("Missing name in " + file.getName(), spec.name.isEmpty());
            assertFalse("Missing scopeName in " + file.getName(), spec.scopeName.isEmpty());
            assertFalse("Missing mode in " + file.getName(), spec.mode.isEmpty());
        }
    }

    @Test
    public void builtinThemesIncludeNonEmptyIndentGuideColors() throws Exception {
        File assets = resolveAssetsDir();
        for (String theme : new String[]{"themes/dark.json", "themes/light.json"}) {
            String raw = Files.readString(new File(assets, theme).toPath());
            com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(raw).getAsJsonObject();
            com.google.gson.JsonObject colors = obj.getAsJsonObject("colors");
            assertNotNull("Missing colors block in " + theme, colors);
            assertFalse(colors.get("editorIndentGuide.background").getAsString().isEmpty());
            assertFalse(colors.get("editorIndentGuide.activeBackground").getAsString().isEmpty());
        }
    }

    @Test
    public void wrappedIndentGuideGeometryAndContrastBehaveAsExpected() throws Exception {
        assertTrue(io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.isBlockVisible(5, 18, 10, 25));
        assertTrue(io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.isBlockVisible(2, 40, 10, 25));
        assertFalse(io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.isBlockVisible(1, 9, 10, 25));
        assertFalse(io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.isBlockVisible(26, 30, 10, 25));

        assertEquals(0, io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.clampIndex(-3, 0, 10));
        assertEquals(10, io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.clampIndex(99, 0, 10));
        assertEquals(0, io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.clampIndex(5, 0, -1));

        assertEquals(0xCC5A5A5A,
                io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.softenWrappedGuideColor(0xFF5A5A5A));
        assertEquals(0x403399FF,
                io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.softenWrappedGuideColor(0x403399FF));

        assertEquals(0f, io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.resolveGuideTop(40f, 100), 0.01f);
        assertEquals(80f, io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.resolveGuideTop(180f, 100), 0.01f);
        assertEquals(500f, io.github.abdurazaaqmohammed.ui.editor.core.IndentGuideGeometry.resolveGuideBottom(700f, 100, 500), 0.01f);

        int darkGuide = ThemePackEditorColors.deriveIndentGuideColor(0xFF000000, 0xFFE0E0E0, false);
        assertTrue("Dark surface guide channel should be >= 0x45 for AMOLED legibility", (darkGuide & 0xFF) >= 0x45);

        File smaliSpecFile = new File(resolveAssetsDir(), "fast_syntaxes/smali.json");
        FastSyntaxSpec smaliSpec = FastSyntaxSpecParser.parse(
                Files.readString(smaliSpecFile.toPath(), StandardCharsets.UTF_8));
        assertTrue(smaliSpec.lineComments.length > 0);
        assertEquals("#", smaliSpec.lineComments[0]);
    }
}
