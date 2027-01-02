package io.github.abdurazaaqmohammed.domain.editor.text;

import static org.junit.Assert.assertEquals;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Map;
import io.github.abdu.domain.editor.text.MtColorsParser;

public class MtColorsParserTest {

    @Test
    public void keeps_nonempty_values_and_skips_empty_ones() throws Exception {
        JSONObject mode = new JSONObject(
                "{\"keyword\":\"#FF0000\",\"comment\":\"\",\"ident\":\"x\"}");
        Map<String, String> map = MtColorsParser.parseThemeColors(mode);
        assertEquals(2, map.size());
        assertEquals("#FF0000", map.get("keyword"));
        assertEquals("x", map.get("ident"));
    }

    @Test
    public void empty_object_parses_to_empty_map() throws Exception {
        Map<String, String> map = MtColorsParser.parseThemeColors(new JSONObject("{}"));
        assertEquals(0, map.size());
    }
}