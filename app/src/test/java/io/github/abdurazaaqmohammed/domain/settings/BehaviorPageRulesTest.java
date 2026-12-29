package io.github.abdurazaaqmohammed.domain.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for {@link BehaviorPageRules}.
 * All cases route through {@code defaultInstance}.
 */
public class BehaviorPageRulesTest {

    private static final BehaviorPageRules RULES = BehaviorPageRules.defaultInstance;

    // ---- menuSideToIndex ----

    @Test
    public void menuSideToIndex_leftReturnsOne() {
        assertEquals(1, RULES.menuSideToIndex("left"));
    }

    @Test
    public void menuSideToIndex_rightReturnsZero() {
        assertEquals(0, RULES.menuSideToIndex("right"));
    }

    @Test
    public void menuSideToIndex_nullReturnsZero() {
        assertEquals(0, RULES.menuSideToIndex(null));
    }

    @Test
    public void menuSideToIndex_emptyReturnsZero() {
        assertEquals(0, RULES.menuSideToIndex(""));
    }

    @Test
    public void menuSideToIndex_wrongCaseReturnsZero() {
        assertEquals(0, RULES.menuSideToIndex("LEFT"));
    }

    // ---- menuSideFromIndex ----

    @Test
    public void menuSideFromIndex_oneReturnsLeft() {
        assertEquals("left", RULES.menuSideFromIndex(1));
    }

    @Test
    public void menuSideFromIndex_zeroReturnsRight() {
        assertEquals("right", RULES.menuSideFromIndex(0));
    }

    @Test
    public void menuSideFromIndex_negativeReturnsRight() {
        assertEquals("right", RULES.menuSideFromIndex(-3));
    }

    @Test
    public void menuSideFromIndex_largeReturnsRight() {
        assertEquals("right", RULES.menuSideFromIndex(99));
    }

    @Test
    public void menuSideFromIndex_roundTripLeft() {
        assertEquals(1, RULES.menuSideToIndex(RULES.menuSideFromIndex(1)));
    }

    // ---- displayModeToIndex / displayModeFromIndex ----

    @Test
    public void displayModeToIndex_individualReturnsOne() {
        assertEquals(1, RULES.displayModeToIndex(true));
    }

    @Test
    public void displayModeToIndex_groupedReturnsZero() {
        assertEquals(0, RULES.displayModeToIndex(false));
    }

    @Test
    public void displayModeFromIndex_oneReturnsTrue() {
        assertTrue(RULES.displayModeFromIndex(1));
    }

    @Test
    public void displayModeFromIndex_zeroReturnsFalse() {
        assertFalse(RULES.displayModeFromIndex(0));
    }

    @Test
    public void displayModeFromIndex_negativeReturnsFalse() {
        assertFalse(RULES.displayModeFromIndex(-1));
    }

    // ---- installInfoModeToIndex ----

    @Test
    public void installInfoModeToIndex_alwaysReturnsOne() {
        assertEquals(1, RULES.installInfoModeToIndex("always"));
    }

    @Test
    public void installInfoModeToIndex_neverReturnsTwo() {
        assertEquals(2, RULES.installInfoModeToIndex("never"));
    }

    @Test
    public void installInfoModeToIndex_whenDiffersReturnsZero() {
        assertEquals(0, RULES.installInfoModeToIndex("when_differs"));
    }

    @Test
    public void installInfoModeToIndex_nullReturnsZero() {
        assertEquals(0, RULES.installInfoModeToIndex(null));
    }

    @Test
    public void installInfoModeToIndex_unknownReturnsZero() {
        assertEquals(0, RULES.installInfoModeToIndex("bogus"));
    }

    // ---- installInfoModeFromIndex ----

    @Test
    public void installInfoModeFromIndex_oneReturnsAlways() {
        assertEquals("always", RULES.installInfoModeFromIndex(1));
    }

    @Test
    public void installInfoModeFromIndex_twoReturnsNever() {
        assertEquals("never", RULES.installInfoModeFromIndex(2));
    }

    @Test
    public void installInfoModeFromIndex_zeroReturnsWhenDiffers() {
        assertEquals("when_differs", RULES.installInfoModeFromIndex(0));
    }

    @Test
    public void installInfoModeFromIndex_negativeReturnsWhenDiffers() {
        assertEquals("when_differs", RULES.installInfoModeFromIndex(-5));
    }

    @Test
    public void installInfoMode_roundTrip() {
        for (int pos = 0; pos <= 2; pos++) {
            assertEquals(pos, RULES.installInfoModeToIndex(RULES.installInfoModeFromIndex(pos)));
        }
    }

    // ---- toggleDefaultVisible ----






    // ---- fold bits ----








    // ---- clampSearchHistoryLimit ----




}
