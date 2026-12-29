package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SearchHistoryRulesTest {

    private final SearchHistoryRules rules = SearchHistoryRules.defaultInstance;

    private static List<String> letters(int count) {
        List<String> out = new ArrayList<>();
        for (char c = 'a'; c < 'a' + count; c++) {
            out.add(String.valueOf(c));
        }
        return out;
    }

    // --- appendRecentEntry ---

    @Test
    public void appendRecentEntry_emptyList_addsFirstEntry() {
        List<String> names = new ArrayList<>();
        String preview = rules.appendRecentEntry(names, "a.txt");
        assertEquals("• a.txt", preview);
        assertEquals(1, names.size());
        assertEquals("a.txt", names.get(0));
    }

    @Test
    public void appendRecentEntry_twoEntries_joinsWithNewline() {
        List<String> names = new ArrayList<>(Arrays.asList("a.txt"));
        String preview = rules.appendRecentEntry(names, "b.txt");
        assertEquals("• a.txt\n• b.txt", preview);
        assertEquals(2, names.size());
    }

    @Test
    public void appendRecentEntry_atCapBoundary_removesOldestEntry() {
        List<String> names = letters(10);
        String preview = rules.appendRecentEntry(names, "k");
        assertEquals(10, names.size());
        assertEquals("b", names.get(0));
        assertEquals("k", names.get(9));
        assertTrue(preview.startsWith("• b"));
        assertTrue(preview.endsWith("• k"));
        assertFalse(preview.contains("• a"));
    }

    @Test
    public void appendRecentEntry_belowCap_growsList() {
        List<String> names = letters(9);
        String preview = rules.appendRecentEntry(names, "j");
        assertEquals(10, names.size());
        assertTrue(preview.startsWith("• a"));
        assertTrue(preview.endsWith("• j"));
    }

    @Test
    public void appendRecentEntry_overCap_removesOnlyOneEntry() {
        List<String> names = letters(11);
        String preview = rules.appendRecentEntry(names, "l");
        assertEquals(11, names.size());
        assertEquals("b", names.get(0));
        assertEquals("l", names.get(10));
        assertTrue(preview.startsWith("• b"));
        assertTrue(preview.endsWith("• l"));
    }

    @Test
    public void appendRecentEntry_nullName_appendsLiteralNull() {
        List<String> names = new ArrayList<>();
        String preview = rules.appendRecentEntry(names, null);
        assertEquals("• null", preview);
        assertEquals(1, names.size());
        assertNull(names.get(0));
    }

    // --- appendEntryToStatus ---

    @Test
    public void appendEntryToStatus_nullHit_returnsBase() {
        assertEquals("scanning", rules.appendEntryToStatus("scanning", null));
    }

    @Test
    public void appendEntryToStatus_emptyHit_returnsBase() {
        assertEquals("scanning", rules.appendEntryToStatus("scanning", ""));
    }

    @Test
    public void appendEntryToStatus_nonEmptyHit_appendsWithSeparator() {
        assertEquals("scanning · a.txt", rules.appendEntryToStatus("scanning", "a.txt"));
    }

    @Test
    public void appendEntryToStatus_emptyBase_keepsSeparatorAndHit() {
        assertEquals(" · a.txt", rules.appendEntryToStatus("", "a.txt"));
    }

    @Test
    public void appendEntryToStatus_nullBaseAndNullHit_returnsNull() {
        assertNull(rules.appendEntryToStatus(null, null));
    }

    // --- distinctEntries ---

    @Test
    public void distinctEntries_emptyList_returnsEmptyList() {
        List<String> out = rules.distinctEntries(new ArrayList<>());
        assertTrue(out.isEmpty());
    }

    @Test
    public void distinctEntries_nullEntryIsSkipped() {
        List<String> out = rules.distinctEntries(Arrays.asList(null, "a", null, "b"));
        assertEquals(2, out.size());
        assertTrue(out.contains("a"));
        assertTrue(out.contains("b"));
        assertFalse(out.contains(null));
    }

    @Test
    public void distinctEntries_duplicatesAreRemoved() {
        List<String> out = rules.distinctEntries(Arrays.asList("a", "b", "a", "c", "b"));
        assertEquals(3, out.size());
        assertTrue(out.contains("a"));
        assertTrue(out.contains("b"));
        assertTrue(out.contains("c"));
    }

    @Test
    public void distinctEntries_allNullEntries_returnsEmptyList() {
        List<String> out = rules.distinctEntries(Arrays.asList(null, null));
        assertTrue(out.isEmpty());
    }
}
