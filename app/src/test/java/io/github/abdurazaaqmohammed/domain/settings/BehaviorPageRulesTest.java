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

    @Test
    public void toggleDefaultVisible_bookmarksKeyIsTrue() {
        assertTrue(RULES.toggleDefaultVisible("sidebar_show_bookmarks"));
    }

    @Test
    public void toggleDefaultVisible_groupsKeyIsFalse() {
        assertFalse(RULES.toggleDefaultVisible("sidebar_show_bookmark_groups"));
    }

    @Test
    public void toggleDefaultVisible_pluginsKeyIsFalse() {
        assertFalse(RULES.toggleDefaultVisible("sidebar_show_plugins"));
    }

    @Test
    public void toggleDefaultVisible_nullIsFalse() {
        assertFalse(RULES.toggleDefaultVisible(null));
    }

    @Test
    public void toggleDefaultVisible_emptyIsFalse() {
        assertFalse(RULES.toggleDefaultVisible(""));
    }

    // ---- fold bits ----

    @Test
    public void setCollapseBit_setsRequestedBit() {
        int bits = RULES.setCollapseBit(0b0000, 1, true);
        assertEquals(0b0010, bits);
    }

    @Test
    public void setCollapseBit_clearsRequestedBit() {
        int bits = RULES.setCollapseBit(0b0010, 1, false);
        assertEquals(0b0000, bits);
    }

    @Test
    public void setCollapseBit_keepsOtherBits() {
        int bits = RULES.setCollapseBit(0b0001, 2, true);
        assertEquals(0b0101, bits);
    }

    @Test
    public void setCollapseBit_outOfRangeIndexKeepsBits() {
        assertEquals(0b1010, RULES.setCollapseBit(0b1010, -1, true));
        assertEquals(0b1010, RULES.setCollapseBit(0b1010, 31, true));
    }

    @Test
    public void isCollapsed_reportsBitState() {
        assertFalse(RULES.isCollapsed(0b0100, 1));
        assertTrue(RULES.isCollapsed(0b0100, 2));
    }

    @Test
    public void isCollapsed_outOfRangeIndexIsFalse() {
        assertFalse(RULES.isCollapsed(0xFFFFFFFF, -1));
        assertFalse(RULES.isCollapsed(0xFFFFFFFF, 31));
    }

    @Test
    public void foldBit_roundTrip() {
        int bits = 0;
        bits = RULES.setCollapseBit(bits, 0, true);
        bits = RULES.setCollapseBit(bits, 1, false);
        assertTrue(RULES.isCollapsed(bits, 0));
        assertFalse(RULES.isCollapsed(bits, 1));
    }

    // ---- clampSearchHistoryLimit ----

    @Test
    public void clampSearchHistoryLimit_inRangeUnchanged() {
        assertEquals(50, RULES.clampSearchHistoryLimit(50));
    }

    @Test
    public void clampSearchHistoryLimit_belowOneBecomesOne() {
        assertEquals(1, RULES.clampSearchHistoryLimit(0));
        assertEquals(1, RULES.clampSearchHistoryLimit(-7));
    }

    @Test
    public void clampSearchHistoryLimit_aboveMaxBecomesMax() {
        assertEquals(1000, RULES.clampSearchHistoryLimit(1001));
        assertEquals(1000, RULES.clampSearchHistoryLimit(Integer.MAX_VALUE));
    }

    @Test
    public void clampSearchHistoryLimit_boundsStay() {
        assertEquals(1, RULES.clampSearchHistoryLimit(1));
        assertEquals(1000, RULES.clampSearchHistoryLimit(1000));
    }
}
