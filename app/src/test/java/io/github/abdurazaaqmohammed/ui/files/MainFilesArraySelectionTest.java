package io.github.abdurazaaqmohammed.ui.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class MainFilesArraySelectionTest {

    @Test
    public void staleRestoredPositionBeyondShorterListingIsDropped() {
        // Crash report: values.length == 9 while position 14 was still selected.
        Set<Integer> restored = new HashSet<>(Arrays.asList(1, 4, 14));

        Set<Integer> valid = MainFilesArrayAdapter.sanitizeSelectionPositions(restored, 9);

        assertEquals(new HashSet<>(Arrays.asList(1, 4)), valid);
    }

    @Test
    public void onlyPositionsWithoutValidRowsBecomesEmptySelection() {
        Set<Integer> restored = new HashSet<>(Arrays.asList(0, 14, 22, -3));

        Set<Integer> valid = MainFilesArrayAdapter.sanitizeSelectionPositions(restored, 9);

        assertTrue(valid.isEmpty());
    }

    @Test
    public void selectionIsSortedAndSkipsNullAndOutOfRangeValues() {
        Set<Integer> valid = MainFilesArrayAdapter.sanitizeSelectionPositions(
                Arrays.asList(8, null, 2, 8, 9, 0, -1), 9);

        assertEquals(Arrays.asList(2, 8), Arrays.asList(valid.toArray(new Integer[0])));
    }

    @Test
    public void nullOrEmptyInputReturnsEmptySet() {
        assertTrue(MainFilesArrayAdapter.sanitizeSelectionPositions(null, 9).isEmpty());
        assertTrue(MainFilesArrayAdapter.sanitizeSelectionPositions(Collections.emptySet(), 9).isEmpty());
        assertTrue(MainFilesArrayAdapter.sanitizeSelectionPositions(Arrays.asList(1, 2), 0).isEmpty());
    }
}
