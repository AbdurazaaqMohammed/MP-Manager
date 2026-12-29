package io.github.abdurazaaqmohammed.domain.compare;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

/** Unit tests for the pure diff-row conditions in DiffStatsRules. */
public class DiffStatsRulesTest {

    // isDifference

    @Test
    public void isDifference_equalIsNotADifference() {
        assertFalse(DiffStatsRules.defaultInstance.isDifference("EQUAL"));
    }

    @Test
    public void isDifference_deleteIsADifference() {
        assertTrue(DiffStatsRules.defaultInstance.isDifference("DELETE"));
    }

    @Test
    public void isDifference_nullCountsAsDifference() {
        assertTrue(DiffStatsRules.defaultInstance.isDifference(null));
    }

    @Test
    public void isDifference_emptyStringCountsAsDifference() {
        assertTrue(DiffStatsRules.defaultInstance.isDifference(""));
    }

    // hasOldSideHighlight

    @Test
    public void hasOldSideHighlight_deleteHighlightsOldSide() {
        assertTrue(DiffStatsRules.defaultInstance.hasOldSideHighlight("DELETE"));
    }

    @Test
    public void hasOldSideHighlight_changeHighlightsOldSide() {
        assertTrue(DiffStatsRules.defaultInstance.hasOldSideHighlight("CHANGE"));
    }

    @Test
    public void hasOldSideHighlight_insertDoesNotHighlightOldSide() {
        assertFalse(DiffStatsRules.defaultInstance.hasOldSideHighlight("INSERT"));
    }

    @Test
    public void hasOldSideHighlight_nullDoesNotHighlightOldSide() {
        assertFalse(DiffStatsRules.defaultInstance.hasOldSideHighlight(null));
    }

    // hasNewSideHighlight

    @Test
    public void hasNewSideHighlight_insertHighlightsNewSide() {
        assertTrue(DiffStatsRules.defaultInstance.hasNewSideHighlight("INSERT"));
    }

    @Test
    public void hasNewSideHighlight_changeHighlightsNewSide() {
        assertTrue(DiffStatsRules.defaultInstance.hasNewSideHighlight("CHANGE"));
    }

    @Test
    public void hasNewSideHighlight_deleteDoesNotHighlightNewSide() {
        assertFalse(DiffStatsRules.defaultInstance.hasNewSideHighlight("DELETE"));
    }

    @Test
    public void hasNewSideHighlight_equalDoesNotHighlightNewSide() {
        assertFalse(DiffStatsRules.defaultInstance.hasNewSideHighlight("EQUAL"));
    }

    // unifiedShowsOldRow

    @Test
    public void unifiedShowsOldRow_equalShowsOldRow() {
        assertTrue(DiffStatsRules.defaultInstance.unifiedShowsOldRow("EQUAL"));
    }

    @Test
    public void unifiedShowsOldRow_deleteShowsOldRow() {
        assertTrue(DiffStatsRules.defaultInstance.unifiedShowsOldRow("DELETE"));
    }

    @Test
    public void unifiedShowsOldRow_insertHidesOldRow() {
        assertFalse(DiffStatsRules.defaultInstance.unifiedShowsOldRow("INSERT"));
    }

    @Test
    public void unifiedShowsOldRow_nullShowsOldRow() {
        assertTrue(DiffStatsRules.defaultInstance.unifiedShowsOldRow(null));
    }

    // unifiedShowsNewRow

    @Test
    public void unifiedShowsNewRow_insertShowsNewRow() {
        assertTrue(DiffStatsRules.defaultInstance.unifiedShowsNewRow("INSERT"));
    }

    @Test
    public void unifiedShowsNewRow_changeShowsNewRow() {
        assertTrue(DiffStatsRules.defaultInstance.unifiedShowsNewRow("CHANGE"));
    }

    @Test
    public void unifiedShowsNewRow_equalHidesNewRow() {
        assertFalse(DiffStatsRules.defaultInstance.unifiedShowsNewRow("EQUAL"));
    }

    @Test
    public void unifiedShowsNewRow_deleteHidesNewRow() {
        assertFalse(DiffStatsRules.defaultInstance.unifiedShowsNewRow("DELETE"));
    }

    // countDiffLines(String[])

    @Test
    public void countDiffLines_nullArrayReturnsZeros() {
        assertArrayEquals(new int[]{0, 0, 0, 0}, DiffStatsRules.defaultInstance.countDiffLines((String[]) null));
    }

    @Test
    public void countDiffLines_emptyArrayReturnsZeros() {
        assertArrayEquals(new int[]{0, 0, 0, 0}, DiffStatsRules.defaultInstance.countDiffLines(new String[0]));
    }

    @Test
    public void countDiffLines_allEqualCountsNoChanges() {
        assertArrayEquals(new int[]{0, 0, 0, 0},
                DiffStatsRules.defaultInstance.countDiffLines(new String[]{"EQUAL", "EQUAL"}));
    }

    @Test
    public void countDiffLines_mixedTagsCountEachKind() {
        assertArrayEquals(new int[]{1, 1, 1, 3},
                DiffStatsRules.defaultInstance.countDiffLines(
                        new String[]{"EQUAL", "DELETE", "INSERT", "CHANGE"}));
    }

    @Test
    public void countDiffLines_nullAndUnknownTagsCountOnlyAsDifferences() {
        assertArrayEquals(new int[]{0, 0, 0, 2},
                DiffStatsRules.defaultInstance.countDiffLines(new String[]{null, "BOGUS"}));
    }

    // countDiffLines(List<String>)

    @Test
    public void countDiffLinesList_nullListReturnsZeros() {
        assertArrayEquals(new int[]{0, 0, 0, 0}, DiffStatsRules.defaultInstance.countDiffLines((java.util.List<String>) null));
    }

    @Test
    public void countDiffLinesList_emptyListReturnsZeros() {
        assertArrayEquals(new int[]{0, 0, 0, 0},
                DiffStatsRules.defaultInstance.countDiffLines(Collections.<String>emptyList()));
    }

    @Test
    public void countDiffLinesList_singleDeleteCountsOne() {
        assertArrayEquals(new int[]{1, 0, 0, 1},
                DiffStatsRules.defaultInstance.countDiffLines(Arrays.asList("DELETE")));
    }

    @Test
    public void countDiffLinesList_twoInsertsCountTwo() {
        assertArrayEquals(new int[]{0, 2, 0, 2},
                DiffStatsRules.defaultInstance.countDiffLines(Arrays.asList("INSERT", "INSERT")));
    }
}
