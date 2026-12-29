package io.github.abdurazaaqmohammed.domain.compare;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Behavior tests that group the row decisions per diff scenario.
 * Each test covers one DiffRow.Tag and checks the whole decision
 * combination: difference, side highlights, and unified row visibility. */
public class DiffStatsRulesBehaviorTest {

    private final DiffStatsRules rules = DiffStatsRules.defaultInstance;

    /** DELETE: the row is a difference, the old side gets the highlight,
     * and the unified view keeps only the old row. */
    @Test
    public void deleteRowIsADifferenceThatHighlightsOnlyTheOldSideAndShowsOnlyTheOldRow() {
        assertTrue(rules.isDifference("DELETE"));
        assertTrue(rules.hasOldSideHighlight("DELETE"));
        assertFalse(rules.hasNewSideHighlight("DELETE"));
        assertTrue(rules.unifiedShowsOldRow("DELETE"));
        assertFalse(rules.unifiedShowsNewRow("DELETE"));
    }

    /** INSERT: the row is a difference, the new side gets the highlight,
     * and the unified view keeps only the new row. */
    @Test
    public void insertRowIsADifferenceThatHighlightsOnlyTheNewSideAndShowsOnlyTheNewRow() {
        assertTrue(rules.isDifference("INSERT"));
        assertFalse(rules.hasOldSideHighlight("INSERT"));
        assertTrue(rules.hasNewSideHighlight("INSERT"));
        assertFalse(rules.unifiedShowsOldRow("INSERT"));
        assertTrue(rules.unifiedShowsNewRow("INSERT"));
    }

    /** CHANGE: the row is a difference, both sides get a highlight,
     * and the unified view keeps both rows. */
    @Test
    public void changeRowIsADifferenceThatHighlightsBothSidesAndShowsBothRows() {
        assertTrue(rules.isDifference("CHANGE"));
        assertTrue(rules.hasOldSideHighlight("CHANGE"));
        assertTrue(rules.hasNewSideHighlight("CHANGE"));
        assertTrue(rules.unifiedShowsOldRow("CHANGE"));
        assertTrue(rules.unifiedShowsNewRow("CHANGE"));
    }

    /** EQUAL: the row is not a difference, no side gets a highlight,
     * and the unified view shows the old row without the new row. */
    @Test
    public void equalRowIsNotADifferenceThatHasNoHighlightAndShowsNoNewRowInUnifiedView() {
        assertFalse(rules.isDifference("EQUAL"));
        assertFalse(rules.hasOldSideHighlight("EQUAL"));
        assertFalse(rules.hasNewSideHighlight("EQUAL"));
        assertTrue(rules.unifiedShowsOldRow("EQUAL"));
        assertFalse(rules.unifiedShowsNewRow("EQUAL"));
    }

    /** Null and unknown tags: each row counts as a difference and follows
     * the default unified branch, which shows both rows. The mixed count
     * proves that only real tags add to the kind counters. */
    @Test
    public void nullAndUnknownRowsCountAsDifferencesAndFollowTheDefaultUnifiedBranch() {
        assertTrue(rules.isDifference(null));
        assertFalse(rules.hasOldSideHighlight(null));
        assertFalse(rules.hasNewSideHighlight(null));
        assertTrue(rules.unifiedShowsOldRow(null));
        assertTrue(rules.unifiedShowsNewRow(null));

        assertTrue(rules.isDifference("BOGUS"));
        assertFalse(rules.hasOldSideHighlight("BOGUS"));
        assertFalse(rules.hasNewSideHighlight("BOGUS"));

        assertArrayEquals(new int[]{1, 1, 0, 3},
                rules.countDiffLines(new String[]{"EQUAL", "DELETE", "INSERT", null}));
    }
}