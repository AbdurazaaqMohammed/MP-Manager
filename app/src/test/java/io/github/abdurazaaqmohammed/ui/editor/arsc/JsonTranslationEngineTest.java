package io.github.abdurazaaqmohammed.ui.editor.arsc;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import io.github.abdurazaaqmohammed.re.translation.JsonTranslationEngine;

public class JsonTranslationEngineTest {

    @Test
    public void extractsOnlyNonEmptyStringValuesInDocumentOrder() {
        String json = "{\n"
                + "  \"id\": 101,\n"
                + "  \"flag\": true,\n"
                + "  \"empty\": \"\",\n"
                + "  \"speaker\": \"kae\",\n"
                + "  \"nested\": {\n"
                + "    \"name\": \"\\\\c[2]Kaelara\",\n"
                + "    \"lines\": [\"Well... where is she?\", \"She's... not here?\\nCheck now.\"]\n"
                + "  },\n"
                + "  \"repeat\": \"kae\"\n"
                + "}";

        JsonTranslationEngine.Document doc = JsonTranslationEngine.parse(json);
        assertEquals(
                Arrays.asList("kae", "\\c[2]Kaelara", "Well... where is she?", "She's... not here?\nCheck now."),
                doc.getUniqueStrings());
    }

    @Test
    public void appliesTranslationsPreservingKeysNumbersAndCompactArrays() {
        String json = "{\"displayName\":\"Royal Gate\",\"data\":[1536,1536,1536],\"events\":[{\"note\":\"\",\"msg\":\"Hello \\\"hero\\\"\\\\nLine 2\"}]}";
        JsonTranslationEngine.Document doc = JsonTranslationEngine.parse(json);

        Map<String, String> edits = new LinkedHashMap<>();
        edits.put("Royal Gate", "البوابة الملكية");
        edits.put("Hello \"hero\"\\nLine 2", "مرحباً \"بالبطل\"");

        JsonTranslationEngine.ApplyResult result = doc.applyTranslations(edits);
        assertEquals(2, result.replacedOccurrences);
        assertEquals(
                "{\"displayName\":\"البوابة الملكية\",\"data\":[1536,1536,1536],\"events\":[{\"note\":\"\",\"msg\":\"مرحباً \\\"بالبطل\\\"\"}]}",
                result.jsonText);
    }

    @Test
    public void handlesUnicodeEscapesAndSkipsIdenticalEntries() {
        String json = "{\"label\":\"\\u0048\\u0069\"}";
        JsonTranslationEngine.Document doc = JsonTranslationEngine.parse(json);
        assertEquals(Collections.singletonList("Hi"), doc.getUniqueStrings());

        JsonTranslationEngine.ApplyResult noChange = doc.applyTranslations(Collections.singletonMap("Hi", "Hi"));
        assertEquals(0, noChange.replacedOccurrences);
        assertEquals(json, noChange.jsonText);
    }

    @Test
    public void rejectsMalformedJson() {
        for (String invalid : new String[]{"{\"unclosed\":\"abc}", "   "}) {
            try {
                JsonTranslationEngine.parse(invalid);
                fail("Expected IllegalArgumentException for: " + invalid);
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }
}
