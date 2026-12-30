package io.github.abdurazaaqmohammed.domain.translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.domain.translation.TranslationNoiseFilter.Mode;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import io.github.abdurazaaqmohammed.domain.translation.TranslationNoiseFilter;

/**
 * Pure-Java unit tests for TranslationNoiseFilter across DEX, ARSC, and JSON modes.
 */
public class TranslationNoiseFilterTest {

    @Test
    public void filtersEmptyWhitespaceAndSymbolOnlyStringsInAllModes() {
        for (Mode mode : Mode.values()) {
            assertFalse(TranslationNoiseFilter.isTranslatable("", mode));
            assertFalse(TranslationNoiseFilter.isTranslatable("   \n\t ", mode));
            assertFalse(TranslationNoiseFilter.isTranslatable("]\n}", mode));
            assertFalse(TranslationNoiseFilter.isTranslatable("->", mode));
            assertFalse(TranslationNoiseFilter.isTranslatable(":", mode));
            assertFalse(TranslationNoiseFilter.isTranslatable("<", mode));
            assertFalse(TranslationNoiseFilter.isTranslatable("12345", mode));
            assertTrue(TranslationNoiseFilter.isTranslatable("保存设置", mode));
            assertTrue(TranslationNoiseFilter.isTranslatable("إعدادات", mode));
        }
    }

    @Test
    public void filtersDexTechnicalTokensWhilePreservingHumanStrings() {
        assertFalse(TranslationNoiseFilter.isTranslatable("P", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("P0D", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("PT0S", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("Lcom/example/App;", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("(Ljava/lang/String;I)V", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("android.intent.action.MAIN", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("https://example.com/api", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("application/json", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("#FF00AA", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("EXTRA_ARSC_FILE", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("UTF-8", Mode.DEX));
        assertFalse(TranslationNoiseFilter.isTranslatable("%1$d/%2$d", Mode.DEX));

        // Real human/UI strings from user examples and MP Manager
        assertTrue(TranslationNoiseFilter.isTranslatable("back:", Mode.DEX));
        assertTrue(TranslationNoiseFilter.isTranslatable("backNum:", Mode.DEX));
        assertTrue(TranslationNoiseFilter.isTranslatable("ctype:", Mode.DEX));
        assertTrue(TranslationNoiseFilter.isTranslatable("OK", Mode.DEX));
        assertTrue(TranslationNoiseFilter.isTranslatable("Generate dictionary", Mode.DEX));
        assertTrue(TranslationNoiseFilter.isTranslatable("Search %1$d XML files", Mode.DEX));
    }

    @Test
    public void filterHonorsAlwaysKeepPredicateForExistingTranslations() {
        List<String> input = Arrays.asList("", "]\n}", "P0D", "Save file", "OK");
        List<String> kept = TranslationNoiseFilter.filter(input, Mode.DEX, "P0D"::equals);
        assertEquals(Arrays.asList("P0D", "Save file", "OK"), kept);
    }
}
