package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class SelectionSetRulesTest {

    private static final SelectionSetRules RULES = SelectionSetRules.defaultInstance;

    @Test
    public void countSelected_allTrue_returnsSize() {
        List<Boolean> flags = Arrays.asList(true, true, true);
        assertEquals(3, RULES.countSelected(flags));
    }

    @Test
    public void countSelected_mixed_returnsTrueCount() {
        List<Boolean> flags = Arrays.asList(true, false, true, false, true);
        assertEquals(3, RULES.countSelected(flags));
    }

    @Test
    public void countSelected_emptyList_returnsZero() {
        assertEquals(0, RULES.countSelected(Collections.emptyList()));
    }

    @Test
    public void countSelected_null_returnsZero() {
        assertEquals(0, RULES.countSelected(null));
    }

    @Test
    public void isAllSelected_allTrue_returnsTrue() {
        assertTrue(RULES.isAllSelected(Arrays.asList(true, true, true)));
    }

    @Test
    public void isAllSelected_oneFalse_returnsFalse() {
        assertFalse(RULES.isAllSelected(Arrays.asList(true, false, true)));
    }

    @Test
    public void isAllSelected_emptyList_returnsTrue() {
        assertTrue(RULES.isAllSelected(Collections.emptyList()));
    }

    @Test
    public void invertSelected_mixed_flags_flipsEach() {
        List<Boolean> out = RULES.invertSelected(Arrays.asList(true, false, true));
        assertEquals(Arrays.asList(false, true, false), out);
    }

    @Test
    public void invertSelected_null_returnsNull() {
        assertNull(RULES.invertSelected(null));
    }

    @Test
    public void invertSelected_doesNotMutateInput() {
        List<Boolean> input = new ArrayList<>(Arrays.asList(true, false));
        RULES.invertSelected(input);
        assertEquals(Arrays.asList(true, false), input);
    }

    @Test
    public void filterSelected_keepsSelected_inAllPathsOrder() {
        List<String> all = Arrays.asList("a", "b", "c");
        List<String> selected = Arrays.asList("c", "a");
        assertEquals(Arrays.asList("a", "c"), RULES.filterSelected(all, selected));
    }

    @Test
    public void filterSelected_nullSelected_returnsEmpty() {
        assertTrue(RULES.filterSelected(Arrays.asList("a", "b"), null).isEmpty());
    }

    @Test
    public void removeSelected_dropsSelected_keepsOrder() {
        List<String> all = Arrays.asList("a", "b", "c");
        List<String> selected = Arrays.asList("b");
        assertEquals(Arrays.asList("a", "c"), RULES.removeSelected(all, selected));
    }

    @Test
    public void removeSelected_nullSelected_returnsCopyOfAll() {
        assertEquals(Arrays.asList("a", "b"),
                RULES.removeSelected(Arrays.asList("a", "b"), null));
    }

    @Test
    public void removeSelected_nullAll_returnsEmpty() {
        assertTrue(RULES.removeSelected(null, Arrays.asList("a")).isEmpty());
    }
}
