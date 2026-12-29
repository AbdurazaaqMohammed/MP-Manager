package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Branch and boundary coverage for {@link FolderListFilterRules}. */
public class FolderListFilterRulesTest {

    // ── isSystemHiddenName ──

    @Test
    public void dotPrefixNameIsSystemHidden() {
        assertTrue(FolderListFilterRules.defaultInstance.isSystemHiddenName(".hidden"));
    }

    @Test
    public void dotOnlyNamesAreSystemHidden() {
        assertTrue(FolderListFilterRules.defaultInstance.isSystemHiddenName("."));
        assertTrue(FolderListFilterRules.defaultInstance.isSystemHiddenName(".."));
    }

    @Test
    public void plainNameIsNotSystemHidden() {
        assertFalse(FolderListFilterRules.defaultInstance.isSystemHiddenName("readme.txt"));
    }

    @Test
    public void innerDotDoesNotHideName() {
        assertFalse(FolderListFilterRules.defaultInstance.isSystemHiddenName("a.b.txt"));
    }

    @Test
    public void nullNameIsNotSystemHidden() {
        assertFalse(FolderListFilterRules.defaultInstance.isSystemHiddenName(null));
    }

    // ── isSystemHiddenVisible ──

    @Test
    public void showSystemHiddenShowsDotName() {
        assertTrue(FolderListFilterRules.defaultInstance.isSystemHiddenVisible(true, ".hidden"));
    }

    @Test
    public void nullNameStaysVisibleWhenSystemHiddenOff() {
        assertTrue(FolderListFilterRules.defaultInstance.isSystemHiddenVisible(false, null));
    }

    @Test
    public void plainNameStaysVisibleWhenSystemHiddenOff() {
        assertTrue(FolderListFilterRules.defaultInstance.isSystemHiddenVisible(false, "a.txt"));
    }

    @Test
    public void dotNameHidesWhenSystemHiddenOff() {
        assertFalse(FolderListFilterRules.defaultInstance.isSystemHiddenVisible(false, ".hidden"));
    }

    // ── isManualHiddenVisible ──

    @Test
    public void showManualHiddenShowsMarkedEntry() {
        assertTrue(FolderListFilterRules.defaultInstance.isManualHiddenVisible(true, true));
    }

    @Test
    public void markedEntryHidesWhenManualHiddenOff() {
        assertFalse(FolderListFilterRules.defaultInstance.isManualHiddenVisible(false, true));
    }

    @Test
    public void plainEntryStaysVisibleWhenManualHiddenOff() {
        assertTrue(FolderListFilterRules.defaultInstance.isManualHiddenVisible(false, false));
    }

    // ── isEntryVisible ──

    @Test
    public void plainEntryPassesBothGates() {
        assertTrue(FolderListFilterRules.defaultInstance.isEntryVisible(false, "a.txt", false, false));
    }

    @Test
    public void systemGateDropsDotName() {
        assertFalse(FolderListFilterRules.defaultInstance.isEntryVisible(false, ".hidden", true, false));
    }

    @Test
    public void manualGateDropsMarkedEntry() {
        assertFalse(FolderListFilterRules.defaultInstance.isEntryVisible(true, "a.txt", false, true));
    }

    @Test
    public void nullNamePassesSystemGate() {
        assertTrue(FolderListFilterRules.defaultInstance.isEntryVisible(false, null, false, false));
    }

    // ── shouldDropFromListing ──

    @Test
    public void dropsDotNameWhenSystemHiddenOff() {
        assertTrue(FolderListFilterRules.defaultInstance.shouldDropFromListing(false, ".hidden", true, false));
    }

    @Test
    public void keepsDotNameWhenSystemHiddenOn() {
        assertFalse(FolderListFilterRules.defaultInstance.shouldDropFromListing(true, ".hidden", true, false));
    }

    @Test
    public void dropsMarkedEntryWhenManualHiddenOff() {
        assertTrue(FolderListFilterRules.defaultInstance.shouldDropFromListing(true, "a.txt", false, true));
    }

    @Test
    public void keepsPlainEntry() {
        assertFalse(FolderListFilterRules.defaultInstance.shouldDropFromListing(false, "a.txt", false, false));
    }

    @Test
    public void nullNameEscapesSystemDropRule() {
        assertFalse(FolderListFilterRules.defaultInstance.shouldDropFromListing(false, null, false, false));
    }

    // ── matchesNameFilter ──

    @Test
    public void filterMatchesIgnoringCase() {
        assertTrue(FolderListFilterRules.defaultInstance.matchesNameFilter("ReadMe.TXT", "read"));
    }

    @Test
    public void parentEntryAlwaysMatches() {
        assertTrue(FolderListFilterRules.defaultInstance.matchesNameFilter("..", "xyz"));
    }

    @Test
    public void nonMatchingNameReturnsFalse() {
        assertFalse(FolderListFilterRules.defaultInstance.matchesNameFilter("video.mp4", "zip"));
    }

    @Test
    public void emptyFilterMatchesAnyName() {
        assertTrue(FolderListFilterRules.defaultInstance.matchesNameFilter("a.txt", ""));
    }

    @Test
    public void nullNameNeverMatchesFilter() {
        assertFalse(FolderListFilterRules.defaultInstance.matchesNameFilter(null, ""));
    }

    // ── compareDirFirst ──

    @Test
    public void folderSortsBeforeFile() {
        assertEquals(-1, FolderListFilterRules.defaultInstance.compareDirFirst(true, false));
    }

    @Test
    public void fileSortsAfterFolder() {
        assertEquals(1, FolderListFilterRules.defaultInstance.compareDirFirst(false, true));
    }

    @Test
    public void sameKindIsTie() {
        assertEquals(0, FolderListFilterRules.defaultInstance.compareDirFirst(true, true));
        assertEquals(0, FolderListFilterRules.defaultInstance.compareDirFirst(false, false));
    }

    // ── compareSize / compareDate ──

    @Test
    public void sizeOrderFollowsLongCompare() {
        assertTrue(FolderListFilterRules.defaultInstance.compareSize(1L, 2L) < 0);
        assertTrue(FolderListFilterRules.defaultInstance.compareSize(2L, 1L) > 0);
        assertEquals(0, FolderListFilterRules.defaultInstance.compareSize(5L, 5L));
    }

    @Test
    public void dateOrderFollowsLongCompare() {
        assertTrue(FolderListFilterRules.defaultInstance.compareDate(100L, 200L) < 0);
        assertTrue(FolderListFilterRules.defaultInstance.compareDate(200L, 100L) > 0);
        assertEquals(0, FolderListFilterRules.defaultInstance.compareDate(7L, 7L));
    }

    // ── compareType ──

    @Test
    public void typeOrderIgnoresCase() {
        assertTrue(FolderListFilterRules.defaultInstance.compareType("apk", "zip") < 0);
        assertTrue(FolderListFilterRules.defaultInstance.compareType("zip", "apk") > 0);
        assertEquals(0, FolderListFilterRules.defaultInstance.compareType("APK", "apk"));
    }

    // ── applyReverse ──

    @Test
    public void reverseFlipsSign() {
        assertEquals(5, FolderListFilterRules.defaultInstance.applyReverse(-5, true));
        assertEquals(-5, FolderListFilterRules.defaultInstance.applyReverse(5, true));
    }

    @Test
    public void forwardOrderKeepsSign() {
        assertEquals(-5, FolderListFilterRules.defaultInstance.applyReverse(-5, false));
        assertEquals(5, FolderListFilterRules.defaultInstance.applyReverse(5, false));
    }

    @Test
    public void reverseKeepsZero() {
        assertEquals(0, FolderListFilterRules.defaultInstance.applyReverse(0, true));
    }

    // ── extensionOf ──

    @Test
    public void extensionTakesTextAfterLastDot() {
        assertEquals("txt", FolderListFilterRules.defaultInstance.extensionOf("a.txt"));
        assertEquals("gz", FolderListFilterRules.defaultInstance.extensionOf("a.tar.gz"));
    }

    @Test
    public void missingExtensionYieldsEmptyString() {
        assertEquals("", FolderListFilterRules.defaultInstance.extensionOf("noext"));
        assertEquals("", FolderListFilterRules.defaultInstance.extensionOf("a."));
    }

    @Test
    public void nullNameYieldsEmptyExtension() {
        assertEquals("", FolderListFilterRules.defaultInstance.extensionOf(null));
    }

    @Test
    public void dotFileNameYieldsNameAsExtension() {
        assertEquals("hidden", FolderListFilterRules.defaultInstance.extensionOf(".hidden"));
    }
}
