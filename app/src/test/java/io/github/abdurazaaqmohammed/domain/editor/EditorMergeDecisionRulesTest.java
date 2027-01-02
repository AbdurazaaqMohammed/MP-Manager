package io.github.abdurazaaqmohammed.domain.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.EditorMergeDecisionRules;

public class EditorMergeDecisionRulesTest {

    private final EditorMergeDecisionRules rules = EditorMergeDecisionRules.defaultInstance;

    @Test
    public void defaultInstanceIsNonNull() {
        assertNotNull(EditorMergeDecisionRules.defaultInstance);
    }

    @Test
    public void xmlModeRequiresXmlWithoutJsonPrecedence() {
        assertFalse(rules.isXmlTranslationMode(true, true));
        assertTrue(rules.isXmlTranslationMode(false, true));
        assertFalse(rules.isXmlTranslationMode(true, false));
        assertFalse(rules.isXmlTranslationMode(false, false));
    }

    @Test
    public void stagingExtensionMatchesMode() {
        assertEquals(".xml", rules.translationStagingExtension(true));
        assertEquals(".json", rules.translationStagingExtension(false));
    }

    @Test
    public void stagingPrefixMatchesMode() {
        assertEquals("xml_translation_", rules.translationStagingPrefix(true));
        assertEquals("json_translation_", rules.translationStagingPrefix(false));
    }

    @Test
    public void stagingFileNameConcatenatesPrefixTimestampAndExtension() {
        assertEquals("xml_translation_12345.xml", rules.translationStagingFileName(true, 12345L));
        assertEquals("json_translation_67890.json", rules.translationStagingFileName(false, 67890L));
    }

    @Test
    public void displayTitlePrefersFileNameOverTitleAndFallback() {
        assertEquals("strings.xml", rules.translationDisplayTitle(true, "strings.xml", "Title"));
        assertEquals("strings.json", rules.translationDisplayTitle(false, "strings.json", "Title"));
    }

    @Test
    public void displayTitleFallsBackToTitleWhenFileNameEmptyOrNull() {
        assertEquals("MyTitle", rules.translationDisplayTitle(true, null, "MyTitle"));
        assertEquals("MyTitle", rules.translationDisplayTitle(false, "", "MyTitle"));
        assertEquals("MyTitle", rules.translationDisplayTitle(true, "", "MyTitle"));
    }

    @Test
    public void displayTitleUsesModeFallbackWhenBothEmptyOrNull() {
        assertEquals("xml", rules.translationDisplayTitle(true, null, null));
        assertEquals("xml", rules.translationDisplayTitle(true, "", ""));
        assertEquals("json", rules.translationDisplayTitle(false, null, ""));
        assertEquals("json", rules.translationDisplayTitle(false, "", null));
    }
}
