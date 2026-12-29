package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Unit tests for {@link StartupRestoreRules}. */
public class StartupRestoreRulesTest {

    private final StartupRestoreRules rules = StartupRestoreRules.defaultInstance;

    @Test
    public void isRestorablePath_rejectsNull() {
        assertFalse(rules.isRestorablePath(null));
    }

    @Test
    public void isRestorablePath_rejectsEmptyString() {
        assertFalse(rules.isRestorablePath(""));
    }

    @Test
    public void isRestorablePath_acceptsRealPath() {
        assertTrue(rules.isRestorablePath("/sdcard/docs"));
    }

    @Test
    public void isRestorablePath_acceptsWhitespaceOnlyPath() {
        assertTrue(rules.isRestorablePath(" "));
    }

    @Test
    public void isValidLastPane_acceptsOneAndTwo() {
        assertTrue(rules.isValidLastPane(1));
        assertTrue(rules.isValidLastPane(2));
    }

    @Test
    public void isValidLastPane_rejectsOutOfRange() {
        assertFalse(rules.isValidLastPane(0));
        assertFalse(rules.isValidLastPane(3));
        assertFalse(rules.isValidLastPane(-1));
    }

    @Test
    public void shouldSavePanePath_savesLocalFolderOnly() {
        assertTrue(rules.shouldSavePanePath(true, false));
        assertFalse(rules.shouldSavePanePath(true, true));
        assertFalse(rules.shouldSavePanePath(false, false));
        assertFalse(rules.shouldSavePanePath(false, true));
    }

    @Test
    public void zipPathOrDefault_mapsNullToEmpty() {
        assertEquals("", rules.zipPathOrDefault(null));
        assertEquals("", rules.zipPathOrDefault(""));
    }

    @Test
    public void zipPathOrDefault_keepsPresentPath() {
        assertEquals("/sdcard/a.zip", rules.zipPathOrDefault("/sdcard/a.zip"));
        assertEquals("entry.bin", rules.zipPathOrDefault("entry.bin"));
    }

    @Test
    public void paneAction_skipsWhenNoPath() {
        assertEquals(StartupRestoreRules.PaneAction.SKIP,
                rules.paneAction(false, false, false, false));
        assertEquals(StartupRestoreRules.PaneAction.SKIP,
                rules.paneAction(false, true, true, true));
    }

    @Test
    public void paneAction_usesZipWhenFileMatches() {
        assertEquals(StartupRestoreRules.PaneAction.ZIP,
                rules.paneAction(true, true, true, false));
        assertEquals(StartupRestoreRules.PaneAction.FALLBACK_HOME,
                rules.paneAction(true, true, false, true));
    }

    @Test
    public void paneAction_usesFolderWhenTargetExists() {
        assertEquals(StartupRestoreRules.PaneAction.FOLDER,
                rules.paneAction(true, false, false, true));
        assertEquals(StartupRestoreRules.PaneAction.FALLBACK_HOME,
                rules.paneAction(true, false, false, false));
    }

    @Test
    public void isRestored_countsZipAndFolderOnly() {
        assertTrue(rules.isRestored(StartupRestoreRules.PaneAction.ZIP));
        assertTrue(rules.isRestored(StartupRestoreRules.PaneAction.FOLDER));
        assertFalse(rules.isRestored(StartupRestoreRules.PaneAction.SKIP));
        assertFalse(rules.isRestored(StartupRestoreRules.PaneAction.FALLBACK_HOME));
    }

    @Test
    public void startupDecision_reportsBothPanes() {
        assertEquals(StartupRestoreRules.StartupDecision.RESTORE_BOTH,
                rules.startupDecision(true, true));
    }

    @Test
    public void startupDecision_reportsSinglePane() {
        assertEquals(StartupRestoreRules.StartupDecision.RESTORE_PANE1,
                rules.startupDecision(true, false));
        assertEquals(StartupRestoreRules.StartupDecision.RESTORE_PANE2,
                rules.startupDecision(false, true));
    }

    @Test
    public void startupDecision_reportsSkipWhenNothingRestored() {
        assertEquals(StartupRestoreRules.StartupDecision.SKIP_RESTORE,
                rules.startupDecision(false, false));
    }

    @Test
    public void allowsImmediateScroll_needsFadeAndValidRow() {
        assertTrue(rules.allowsImmediateScroll(true, 0));
        assertTrue(rules.allowsImmediateScroll(true, 42));
        assertFalse(rules.allowsImmediateScroll(true, -1));
        assertFalse(rules.allowsImmediateScroll(false, 7));
    }

    @Test
    public void hasScrollRows_checksListSize() {
        assertTrue(rules.hasScrollRows(1));
        assertTrue(rules.hasScrollRows(100));
        assertFalse(rules.hasScrollRows(0));
        assertFalse(rules.hasScrollRows(-5));
    }

    @Test
    public void isScrollRowInRange_checksBounds() {
        assertTrue(rules.isScrollRowInRange(0, 5));
        assertTrue(rules.isScrollRowInRange(4, 5));
        assertFalse(rules.isScrollRowInRange(5, 5));
        assertFalse(rules.isScrollRowInRange(-1, 5));
        assertFalse(rules.isScrollRowInRange(0, 0));
        assertFalse(rules.isScrollRowInRange(2, -1));
    }

    @Test
    public void keyConstants_matchSavedStateNames() {
        assertEquals("pane1_path", StartupRestoreRules.KEY_PANE1_PATH);
        assertEquals("pane2_path", StartupRestoreRules.KEY_PANE2_PATH);
        assertEquals("pane1_in_zip", StartupRestoreRules.KEY_PANE1_IN_ZIP);
        assertEquals("pane1_zip_path", StartupRestoreRules.KEY_PANE1_ZIP_PATH);
        assertEquals("pane2_in_zip", StartupRestoreRules.KEY_PANE2_IN_ZIP);
        assertEquals("pane2_zip_path", StartupRestoreRules.KEY_PANE2_ZIP_PATH);
        assertEquals("last_pane", StartupRestoreRules.KEY_LAST_PANE);
    }
}
