package io.github.abdurazaaqmohammed.domain.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.settings.BehaviorPageRules;

/**
 * Unit tests for {@link BehaviorPageRules}.
 * All cases route through {@code defaultInstance}.
 */
public class BehaviorPageRulesTest {

    private static final BehaviorPageRules RULES = BehaviorPageRules.defaultInstance;

    // ---- menuSideToIndex ----

    @Test
    public void menuSideToIndex_leftReturnsOne() {
        assertEquals(1, RULES.menuSideToIndex(BehaviorPageRules.MenuSide.LEFT));
    }

    @Test
    public void menuSideToIndex_rightReturnsZero() {
        assertEquals(0, RULES.menuSideToIndex(BehaviorPageRules.MenuSide.RIGHT));
    }

    @Test
    public void menuSideToIndex_nullReturnsZero() {
        assertEquals(0, RULES.menuSideToIndex(BehaviorPageRules.MenuSide.fromStored(null)));
    }

    @Test
    public void menuSideToIndex_emptyReturnsZero() {
        assertEquals(0, RULES.menuSideToIndex(BehaviorPageRules.MenuSide.fromStored("")));
    }

    @Test
    public void menuSideToIndex_wrongCaseReturnsZero() {
        assertEquals(0, RULES.menuSideToIndex(BehaviorPageRules.MenuSide.fromStored("LEFT")));
    }

    // ---- menuSideFromIndex ----

    @Test
    public void menuSideFromIndex_oneReturnsLeft() {
        assertEquals(BehaviorPageRules.MenuSide.LEFT, RULES.menuSideFromIndex(1));
    }

    @Test
    public void menuSideFromIndex_zeroReturnsRight() {
        assertEquals(BehaviorPageRules.MenuSide.RIGHT, RULES.menuSideFromIndex(0));
    }

    @Test
    public void menuSideFromIndex_negativeReturnsRight() {
        assertEquals(BehaviorPageRules.MenuSide.RIGHT, RULES.menuSideFromIndex(-3));
    }

    @Test
    public void menuSideFromIndex_largeReturnsRight() {
        assertEquals(BehaviorPageRules.MenuSide.RIGHT, RULES.menuSideFromIndex(99));
    }

    @Test
    public void menuSideFromIndex_roundTripLeft() {
        assertEquals(1, RULES.menuSideToIndex(RULES.menuSideFromIndex(1)));
    }

    // ---- displayModeToIndex / displayModeFromIndex ----

    @Test
    public void displayModeToIndex_individualReturnsOne() {
        assertEquals(1, RULES.displayModeToIndex(BehaviorPageRules.DisplayMode.fromFlag(true)));
    }

    @Test
    public void displayModeToIndex_groupedReturnsZero() {
        assertEquals(0, RULES.displayModeToIndex(BehaviorPageRules.DisplayMode.fromFlag(false)));
    }

    @Test
    public void displayModeFromIndex_oneReturnsTrue() {
        assertTrue(RULES.displayModeFromIndex(1).asFlag());
    }

    @Test
    public void displayModeFromIndex_zeroReturnsFalse() {
        assertFalse(RULES.displayModeFromIndex(0).asFlag());
    }

    @Test
    public void displayModeFromIndex_negativeReturnsFalse() {
        assertFalse(RULES.displayModeFromIndex(-1).asFlag());
    }

    // ---- installInfoModeToIndex ----

    @Test
    public void installInfoModeToIndex_alwaysReturnsOne() {
        assertEquals(1, RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored("always")));
    }

    @Test
    public void installInfoModeToIndex_neverReturnsTwo() {
        assertEquals(2, RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored("never")));
    }

    @Test
    public void installInfoModeToIndex_whenDiffersReturnsZero() {
        assertEquals(0, RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored("when_differs")));
    }

    @Test
    public void installInfoModeToIndex_nullReturnsZero() {
        assertEquals(0, RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored(null)));
    }

    @Test
    public void installInfoModeToIndex_unknownReturnsZero() {
        assertEquals(0, RULES.installInfoModeToIndex(BehaviorPageRules.InstallInfoMode.fromStored("bogus")));
    }

    // ---- installInfoModeFromIndex ----

    @Test
    public void installInfoModeFromIndex_oneReturnsAlways() {
        assertEquals(BehaviorPageRules.InstallInfoMode.ALWAYS, RULES.installInfoModeFromIndex(1));
    }

    @Test
    public void installInfoModeFromIndex_twoReturnsNever() {
        assertEquals(BehaviorPageRules.InstallInfoMode.NEVER, RULES.installInfoModeFromIndex(2));
    }

    @Test
    public void installInfoModeFromIndex_zeroReturnsWhenDiffers() {
        assertEquals(BehaviorPageRules.InstallInfoMode.WHEN_DIFFERS, RULES.installInfoModeFromIndex(0));
    }

    @Test
    public void installInfoModeFromIndex_negativeReturnsWhenDiffers() {
        assertEquals(BehaviorPageRules.InstallInfoMode.WHEN_DIFFERS, RULES.installInfoModeFromIndex(-5));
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
