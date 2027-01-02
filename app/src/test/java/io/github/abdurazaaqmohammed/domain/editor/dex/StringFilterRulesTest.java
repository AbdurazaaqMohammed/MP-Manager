package io.github.abdurazaaqmohammed.domain.editor.dex;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.PatternSyntaxException;
import io.github.abdu.domain.editor.dex.StringFilterRules;

public class StringFilterRulesTest {

    private final StringFilterRules rules = StringFilterRules.defaultInstance;

    @Test
    public void filterStringsSkipsNullAndMatchesCaseInsensitiveQuery() {
        List<String> all = Arrays.asList(null, "Hello World", "HELLO", "other", "hello world");
        List<String> result = rules.filterStrings(all, true, null, 0, "hello",
                false, false, false, false, false, s -> false);
        assertEquals(Arrays.asList("Hello World", "HELLO", "hello world"), result);
    }

    @Test
    public void filterStringsHonorsMatchCaseExactAndExclude() {
        List<String> all = Arrays.asList("Foo", "foobar", "foo", "bar");
        assertEquals(Arrays.asList("foobar", "foo"), rules.filterStrings(all, true, null, 0, "foo",
                true, false, false, false, false, s -> false));
        assertEquals(Arrays.asList("Foo", "foo"), rules.filterStrings(all, true, null, 0, "foo",
                false, false, true, false, false, s -> false));
        assertEquals(Arrays.asList("foobar", "foo", "bar"),
                rules.filterStrings(all, true, null, 0, "Foo",
                        true, false, false, true, false, s -> false));
    }

    @Test
    public void filterStringsHonorsWhitelistAndStatus() {
        List<String> all = Arrays.asList("a", "b", "c", "d");
        Set<String> whitelist = Set.of("a", "b", "c");
        Map<String, Boolean> translated = Map.of("a", true, "b", false, "c", true);
        assertEquals(List.of("a", "c"), rules.filterStrings(all, true, whitelist, 1, "",
                false, false, false, false, false, translated::get));
        assertEquals(List.of("b"), rules.filterStrings(all, true, whitelist, 2, "",
                false, false, false, false, false, translated::get));
    }

    @Test
    public void filterStringsMatchesRegexAndSkipsQueryWhenWhitelistOnly() {
        List<String> all = Arrays.asList("abc", "a1c", "ABC");
        assertEquals(List.of("a1c"), rules.filterStrings(all, true, null, 0, "a1c",
                true, true, false, false, false, s -> false));
        assertEquals(List.of("abc", "a1c", "ABC"), rules.filterStrings(all, true, null, 0, "A.C",
                false, true, false, false, false, s -> false));
        assertEquals(List.of("c"), rules.filterStrings(List.of("a", "c", "b"), true, Set.of("c"), 0, "c",
                true, false, false, false, false, s -> false));
        assertEquals(List.of(), rules.filterStrings(List.of("a", "c", "b"), true, Set.of("c"), 0, "zzz",
                true, false, false, false, false, s -> false));
    }

    @Test
    public void filterStringsWithoutSpecUsesUntranslatedOnlyAndIgnoresWhitelist() {
        List<String> all = Arrays.asList("a", "b", "c");
        List<String> result = rules.filterStrings(all, false, Set.of("a"), 2, "a",
                true, false, false, false, true, s -> s.equals("b"));
        assertEquals(List.of("a", "c"), result);
    }

    @Test
    public void filterStringsThrowsOnInvalidRegexWithoutReturningPartialList() {
        try {
            rules.filterStrings(List.of("a"), true, null, 0, "[",
                    false, true, false, false, false, s -> false);
            fail("Expected PatternSyntaxException");
        } catch (PatternSyntaxException expected) {
            assertEquals("[", expected.getPattern());
        }
    }

    @Test
    public void filterStringsBoundsRegexSubjectToOneMegachar() {
        int max = 1 << 20;
        String longTailMatch = "x".repeat(max) + "NEEDLE";
        String headMatch = "NEEDLE" + "x".repeat(max);
        List<String> result = rules.filterStrings(List.of(longTailMatch, headMatch), true, null, 0, "NEEDLE",
                true, true, false, false, false, s -> false);
        assertEquals(List.of(headMatch), result);
    }

    @Test
    public void validateRegexSyntaxThrowsOnlyForInvalidPattern() {
        rules.validateRegexSyntax("a+b", false);
        rules.validateRegexSyntax("", true);
        try {
            rules.validateRegexSyntax("(unclosed", false);
            fail("Expected PatternSyntaxException");
        } catch (PatternSyntaxException expected) {
            // Expected outcome.
        }
    }

    @Test
    public void hasTranslationPrefersPendingEntryAndHonorsEmptyPolicy() {
        Map<String, String> modified = new LinkedHashMap<>();
        Map<String, String> baseline = new HashMap<>();
        baseline.put("a", "base");
        modified.put("a", "");
        assertTrue(rules.hasTranslation("a", modified, baseline, true));
        assertFalse(rules.hasTranslation("a", modified, baseline, false));

        modified.put("a", null);
        assertFalse(rules.hasTranslation("a", modified, baseline, true));

        modified.put("a", "new");
        assertTrue(rules.hasTranslation("a", modified, baseline, false));

        assertTrue(rules.hasTranslation("a", new HashMap<>(), baseline, false));
        baseline.put("b", "");
        assertFalse(rules.hasTranslation("b", new HashMap<>(), baseline, false));
        assertFalse(rules.hasTranslation("missing", new HashMap<>(), baseline, false));
    }

    @Test
    public void countTranslatedUsesFastPathAndFullScan() {
        List<String> all = Arrays.asList("a", "b", null, "c");
        Map<String, String> modified = new LinkedHashMap<>();
        modified.put("a", null);
        modified.put("extra", "x");
        assertEquals(2, rules.countTranslated(all, modified, new HashMap<>(), true));

        assertEquals(0, rules.countTranslated(all, modified, new HashMap<>(), false));
        modified.put("a", "ok");
        modified.put("b", "ok");
        assertEquals(2, rules.countTranslated(all, modified, new HashMap<>(), false));

        Map<String, String> baseline = new HashMap<>();
        baseline.put("c", "base");
        assertEquals(1, rules.countTranslated(all, new HashMap<>(), baseline, true));
    }

    @Test
    public void countTranslatedCombinesPendingAndBaselineAcrossAllStrings() {
        List<String> all = new ArrayList<>(Arrays.asList("a", "b", "c", null));
        Map<String, String> modified = Map.of("a", "A", "b", "");
        Map<String, String> baseline = Map.of("b", "B", "c", "C");
        assertEquals(2, rules.countTranslated(all, modified, baseline, false));
        assertEquals(3, rules.countTranslated(all, modified, baseline, true));
    }

    @Test
    public void formatPreviewHandlesNullControlsAndShortText() {
        assertEquals("", rules.formatPreview(null, 240));
        assertEquals("plain text", rules.formatPreview("plain text", 240));
        assertEquals("a b c d", rules.formatPreview("a\nb\rc\td", 240));
        assertEquals("a\uFFFDb", rules.formatPreview("a\u0001b", 240));
    }

    @Test
    public void formatPreviewTruncatesAndProtectsSurrogatePairs() {
        assertEquals("ab\u2026", rules.formatPreview("abcdef", 2));
        String pair = new String(Character.toChars(0x1F600));
        assertEquals("a\u2026", rules.formatPreview("a" + pair + "z", 2));
        assertEquals("a" + pair + "\u2026", rules.formatPreview("a" + pair + "z", 3));
    }
}
