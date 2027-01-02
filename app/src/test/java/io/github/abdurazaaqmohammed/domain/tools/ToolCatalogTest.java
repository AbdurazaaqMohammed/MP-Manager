package io.github.abdurazaaqmohammed.domain.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import io.github.abdu.domain.tools.ToolCatalog;

/**
 * Unit checks for the pure tools hub catalog rules: the search filter
 * and the external plugin dedup rule.
 */
public class ToolCatalogTest {

    // ---- matchesQuery: filter conditions ----

    @Test
    public void emptyQueryMatchesEveryValue() {
        assertTrue(ToolCatalog.matchesQuery("", "any", "value"));
        assertTrue(ToolCatalog.matchesQuery("", (String) null));
    }

    @Test
    public void blankQueryMatchesEveryValue() {
        assertTrue(ToolCatalog.matchesQuery("   ", "tools"));
    }

    @Test
    public void queryMatchesCaseInsensitively() {
        assertTrue(ToolCatalog.matchesQuery("OCR", "Screen OCR Tool"));
        assertTrue(ToolCatalog.matchesQuery("ocr", "screen ocr tool"));
    }

    @Test
    public void queryMatchesSubstring() {
        assertTrue(ToolCatalog.matchesQuery("tool", "File Manager Tools"));
    }

    @Test
    public void queryMatchesAnyOfSeveralValues() {
        assertTrue(ToolCatalog.matchesQuery("zip", null, "Archive", "file.zip"));
    }

    @Test
    public void noMatchReturnsFalse() {
        assertFalse(ToolCatalog.matchesQuery("zip", "ocr", "shell", null));
    }

    @Test
    public void nullValuesNeverMatch() {
        assertFalse(ToolCatalog.matchesQuery("ocr", (String) null));
    }

    @Test
    public void queryIsTrimmedBeforeMatch() {
        assertTrue(ToolCatalog.matchesQuery("  ocr  ", "screen ocr"));
    }

    @Test
    public void realQueryWithNoValuesReturnsFalse() {
        assertFalse(ToolCatalog.matchesQuery("ocr"));
    }

    // ---- addIfAbsent: dedup boundaries ----

    @Test
    public void addsFirstItemToEmptyList() {
        List<String> list = new ArrayList<>();
        ToolCatalog.addIfAbsent(list, "com.alpha:Tool", packageName());
        assertEquals(List.of("com.alpha:Tool"), list);
    }

    @Test
    public void duplicateKeyIsNotAddedAgain() {
        List<String> list = new ArrayList<>(List.of("com.alpha:Tool"));
        ToolCatalog.addIfAbsent(list, "com.alpha:Other", packageName());
        assertEquals(List.of("com.alpha:Tool"), list);
    }

    @Test
    public void keepsFirstEntryForDuplicateKey() {
        List<String> list = new ArrayList<>();
        ToolCatalog.addIfAbsent(list, "com.alpha:first", packageName());
        ToolCatalog.addIfAbsent(list, "com.alpha:second", packageName());
        assertEquals("com.alpha:first", list.get(0));
        assertEquals(1, list.size());
    }

    @Test
    public void differentKeysBothEnterTheList() {
        List<String> list = new ArrayList<>();
        ToolCatalog.addIfAbsent(list, "com.alpha:a", packageName());
        ToolCatalog.addIfAbsent(list, "com.beta:b", packageName());
        ToolCatalog.addIfAbsent(list, "com.gamma:c", packageName());
        assertEquals(Arrays.asList("com.alpha:a", "com.beta:b", "com.gamma:c"), list);
    }

    @Test
    public void appendsAtTheEndAfterExistingEntries() {
        List<String> list = new ArrayList<>(Arrays.asList("com.alpha:a", "com.beta:b"));
        ToolCatalog.addIfAbsent(list, "com.gamma:c", packageName());
        assertEquals(Arrays.asList("com.alpha:a", "com.beta:b", "com.gamma:c"), list);
    }

    /** Package-like key: the part before the first colon. */
    private static Function<String, String> packageName() {
        return value -> value.substring(0, value.indexOf(':'));
    }
}