package io.github.abdurazaaqmohammed.domain.editor.text;

import java.util.LinkedHashMap;
import java.util.Map;

import org.json.JSONObject;

/**
 * Pure parse of one mode object (.mtcolors light/dark block) into a color map.
 * Body moved verbatim from feature/editor/CustomSyntaxManager.java:208-215.
 */
public final class MtColorsParser {

    private MtColorsParser() {}

    public static Map<String, String> parseThemeColors(JSONObject modeObj) {
        Map<String, String> map = new LinkedHashMap<>();
        java.util.Iterator<String> keys = modeObj.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            String v = modeObj.optString(k, "");
            if (!v.isEmpty()) map.put(k, v);
        }
        return map;
    }
}