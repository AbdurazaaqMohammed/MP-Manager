package io.github.abdurazaaqmohammed.domain.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * Unit checks for the pure tools hub catalog rules: the search filter
 * and the external plugin dedup rule.
 */
public class ToolCatalogRulesTest {

    // ---- matchesQuery: filter conditions ----

    @Test
    public void emptyQueryMatchesEveryValue() {
        assertTrue(ToolCatalogRules.matchesQuery("", "any", "value"));
        assertTrue(ToolCatalogRules.matchesQuery("", (String) null));
    }

    @Test
    public void blankQueryMatchesEveryValue() {
        assertTrue(ToolCatalogRules.matchesQuery("   ", "tools"));
    }

    @Test
    public void queryMatchesCaseInsensitively() {
        assertTrue(ToolCatalogRules.matchesQuery("OCR", "Screen OCR Tool"));
        assertTrue(ToolCatalogRules.matchesQuery("ocr", "screen ocr tool"));
    }

    @Test
    public void queryMatchesSubstring() {
        assertTrue(ToolCatalogRules.matchesQuery("tool", "File Manager Tools"));
    }

    @Test
    public void queryMatchesAnyOfSeveralValues() {
        assertTrue(ToolCatalogRules.matchesQuery("zip", null, "Archive", "file.zip"));
    }

    @Test
    public void noMatchReturnsFalse() {
        assertFalse(ToolCatalogRules.matchesQuery("zip", "ocr", "shell", null));
    }

    @Test
    public void nullValuesNeverMatch() {
        assertFalse(ToolCatalogRules.matchesQuery("ocr", (String) null));
    }

    @Test
    public void queryIsTrimmedBeforeMatch() {
        assertTrue(ToolCatalogRules.matchesQuery("  ocr  ", "screen ocr"));
    }

    @Test
    public void realQueryWithNoValuesReturnsFalse() {
        assertFalse(ToolCatalogRules.matchesQuery("ocr"));
    }

    // ---- addIfAbsent: dedup boundaries ----

    @Test
    public void addsFirstItemToEmptyList() {
        List<String> list = new ArrayList<>();
        ToolCatalogRules.addIfAbsent(list, "com.alpha:Tool", packageName());
        assertEquals(List.of("com.alpha:Tool"), list);
    }

    @Test
    public void duplicateKeyIsNotAddedAgain() {
        List<String> list = new ArrayList<>(List.of("com.alpha:Tool"));
        ToolCatalogRules.addIfAbsent(list, "com.alpha:Other", packageName());
        assertEquals(List.of("com.alpha:Tool"), list);
    }

    @Test
    public void keepsFirstEntryForDuplicateKey() {
        List<String> list = new ArrayList<>();
        ToolCatalogRules.addIfAbsent(list, "com.alpha:first", packageName());
        ToolCatalogRules.addIfAbsent(list, "com.alpha:second", packageName());
        assertEquals("com.alpha:first", list.get(0));
        assertEquals(1, list.size());
    }

    @Test
    public void differentKeysBothEnterTheList() {
        List<String> list = new ArrayList<>();
        ToolCatalogRules.addIfAbsent(list, "com.alpha:a", packageName());
        ToolCatalogRules.addIfAbsent(list, "com.beta:b", packageName());
        ToolCatalogRules.addIfAbsent(list, "com.gamma:c", packageName());
        assertEquals(Arrays.asList("com.alpha:a", "com.beta:b", "com.gamma:c"), list);
    }

    @Test
    public void appendsAtTheEndAfterExistingEntries() {
        List<String> list = new ArrayList<>(Arrays.asList("com.alpha:a", "com.beta:b"));
        ToolCatalogRules.addIfAbsent(list, "com.gamma:c", packageName());
        assertEquals(Arrays.asList("com.alpha:a", "com.beta:b", "com.gamma:c"), list);
    }

    /** Package-like key: the part before the first colon. */
    private static Function<String, String> packageName() {
        return value -> value.substring(0, value.indexOf(':'));
    }
}