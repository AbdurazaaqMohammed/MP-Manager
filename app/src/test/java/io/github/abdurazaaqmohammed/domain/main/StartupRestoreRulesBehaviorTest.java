package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Behavior tests for the pure startup restore rules. */
public class StartupRestoreRulesBehaviorTest {

    private final StartupRestoreRules rules = StartupRestoreRules.defaultInstance;

    @Test
    public void savedPathIsValidOnlyWhenTextIsPresent() {
        assertTrue(rules.isRestorablePath("/storage/emulated/0/Documents"));
        assertTrue(rules.isRestorablePath("entry.bin"));
        assertTrue(rules.isRestorablePath(" "));

        assertFalse(rules.isRestorablePath(null));
        assertFalse(rules.isRestorablePath(""));
    }

    @Test
    public void savedFocusRemainsValidOnlyForTheTwoPanes() {
        assertTrue(rules.isValidLastPane(1));
        assertTrue(rules.isValidLastPane(2));

        assertFalse(rules.isValidLastPane(Integer.MIN_VALUE));
        assertFalse(rules.isValidLastPane(-1));
        assertFalse(rules.isValidLastPane(0));
        assertFalse(rules.isValidLastPane(3));
        assertFalse(rules.isValidLastPane(Integer.MAX_VALUE));
    }

    @Test
    public void panePathIsSavedOnlyForAPresentLocalFolder() {
        assertTrue(rules.shouldSavePanePath(true, false));

        assertFalse(rules.shouldSavePanePath(true, true));
        assertFalse(rules.shouldSavePanePath(false, false));
        assertFalse(rules.shouldSavePanePath(false, true));

        assertEquals("", rules.zipPathOrDefault(null));
        assertEquals("saved-entry.bin", rules.zipPathOrDefault("saved-entry.bin"));
    }

    @Test
    public void missingRestoreTargetFallsBackToHomeWhilePresentTargetsRestore() {
        assertEquals(StartupRestoreRules.PaneAction.SKIP,
                rules.paneAction(false, true, true, true));
        assertEquals(StartupRestoreRules.PaneAction.ZIP,
                rules.paneAction(true, true, true, false));
        assertEquals(StartupRestoreRules.PaneAction.FOLDER,
                rules.paneAction(true, false, false, true));
        assertEquals(StartupRestoreRules.PaneAction.FALLBACK_HOME,
                rules.paneAction(true, true, false, true));
        assertEquals(StartupRestoreRules.PaneAction.FALLBACK_HOME,
                rules.paneAction(true, false, false, false));
    }

    @Test
    public void startupDecisionCountsOnlyPanesThatActuallyRestore() {
        assertFalse(rules.isRestored(StartupRestoreRules.PaneAction.SKIP));
        assertFalse(rules.isRestored(StartupRestoreRules.PaneAction.FALLBACK_HOME));
        assertTrue(rules.isRestored(StartupRestoreRules.PaneAction.ZIP));
        assertTrue(rules.isRestored(StartupRestoreRules.PaneAction.FOLDER));

        assertEquals(StartupRestoreRules.StartupDecision.RESTORE_BOTH,
                rules.startupDecision(true, true));
        assertEquals(StartupRestoreRules.StartupDecision.RESTORE_PANE1,
                rules.startupDecision(true, false));
        assertEquals(StartupRestoreRules.StartupDecision.RESTORE_PANE2,
                rules.startupDecision(false, true));
        assertEquals(StartupRestoreRules.StartupDecision.SKIP_RESTORE,
                rules.startupDecision(false, false));
    }
}
