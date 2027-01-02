package io.github.abdu.domain.editor.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import io.github.abdu.domain.editor.text.MtColorsParser;
import io.github.abdu.domain.editor.text.MtsxGrammarConverter;

/**
 * Bake cases 6, 7, 8, 12, 13, 14, 15 from SC.md test case list.
 * Cases 1-5 and 10 use the org.json JVM artifact from TINF-1.
 */
public class MtsxGrammarConverterTest {

    @Test
    public void cases6() {
        assertEquals("\\/data\\/.+",
                MtsxGrammarConverter.extractRegexExpression("/\\/data\\/.+/, 0: \"keyword\""));
        assertEquals("abc(?<![\\w-])(?:const)(?![\\w/-])",
                MtsxGrammarConverter.extractRegexExpression("\"abc\" + keywordsToRegex(\"const\")"));
    }

    @Test
    public void cases7() {
        assertEquals("my_syntax_v2", MtsxGrammarConverter.sanitizeSlug("My Syntax!! v2"));
        assertEquals("custom_syntax", MtsxGrammarConverter.sanitizeSlug(""));
    }

    @Test
    public void cases8() {
        assertEquals("grammar", MtsxGrammarConverter.stripExtension("grammar.tmLanguage.json"));
    }

    @Test
    public void cases12() {
        assertTrue(MtsxGrammarConverter.looksLikeMtsx("contains: [ ... ]"));
        assertFalse(MtsxGrammarConverter.looksLikeMtsx("{\"scopeName\":\"x\"}"));
    }

    @Test
    public void cases13() {
        assertEquals("keyword2",
                MtsxGrammarConverter.reverseMapTextMateScopeToMtColor("source.smali.keyword.control"));
        assertEquals("comment",
                MtsxGrammarConverter.reverseMapTextMateScopeToMtColor("comment.line.x"));
        assertEquals("type",
                MtsxGrammarConverter.reverseMapTextMateScopeToMtColor("entity.name.type"));
        assertEquals("default", MtsxGrammarConverter.reverseMapTextMateScopeToMtColor(null));
    }

    @Test
    public void cases14() {
        assertEquals("a\\.b\\*c", MtsxGrammarConverter.escapeRegex("a.b*c"));
    }

    @Test
    public void cases15() {
        String kw = MtsxGrammarConverter.buildKeywordsRegex(Arrays.asList("const", "const-string"));
        assertEquals("(?<![\\w-])(?:const-string|const)(?![\\w/-])", kw);
        assertTrue(kw.indexOf("const-string") < kw.lastIndexOf("const"));
    }

    @Test
    public void parseThemeColorsDropsEmptyValues() throws Exception {
        JSONObject modeObj = new JSONObject("{\"a\":\"#111111\",\"b\":\"#222222\",\"c\":\"\"}");
        java.util.Map<String, String> map = MtColorsParser.parseThemeColors(modeObj);
        assertEquals(2, map.size());
        assertEquals("#111111", map.get("a"));
        assertEquals("#222222", map.get("b"));
    }

    @Test
    public void recordMtsxColorEntryWritesLightAndDarkHex() throws Exception {
        JSONObject lightObj = new JSONObject();
        JSONObject darkObj = new JSONObject();
        MtsxGrammarConverter.recordMtsxColorEntry("keyword", "lineBgKey",
                Arrays.asList("#101010", "#202020"), "my_slug", lightObj, darkObj);
        assertEquals(1, lightObj.length());
        assertEquals("#101010", lightObj.getString(lightObj.keys().next()));
        assertEquals(1, darkObj.length());
        assertEquals("#202020", darkObj.getString(darkObj.keys().next()));
        MtsxGrammarConverter.recordMtsxColorEntry("keyword", "keyword",
                Arrays.asList("#101010", "#202020"), "my_slug", lightObj, darkObj);
        assertEquals(1, lightObj.length());
    }
}