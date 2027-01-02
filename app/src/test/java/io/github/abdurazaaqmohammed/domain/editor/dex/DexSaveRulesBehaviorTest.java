package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.dex.DexSaveRules;

/**
 * Behavior tests for the dex save flow rules.
 * Each test names one business behavior, not one method call.
 */
public class DexSaveRulesBehaviorTest {

    private final DexSaveRules rules = DexSaveRules.defaultInstance;

    /** The editor saves only the editable tab whose snapshot changed. */
    @Test
    public void editorSavesOnlyChangedSnapshotOfEditableTab() {
        assertTrue(rules.shouldSaveTab(0, false));
        assertFalse(rules.shouldSaveTab(0, true));
        assertFalse(rules.shouldSaveTab(1, false));
        assertFalse(rules.shouldSaveTab(2, false));
        assertFalse(rules.shouldSaveTab(-1, false));
    }

    /** A transfer cancellation or a progress-dialog cancellation stops the save. */
    @Test
    public void saveStopsWhenAnyCancellationSignalAppears() {
        assertFalse(rules.isSaveCancelled(false, false));
        assertTrue(rules.isSaveCancelled(true, false));
        assertTrue(rules.isSaveCancelled(false, true));
        assertTrue(rules.isSaveCancelled(true, true));
    }

    /** The dirty flag clears only for a live session with a matching revision. */
    @Test
    public void documentClearsDirtyFlagOnlyForCurrentSavedRevision() {
        assertTrue(rules.shouldMarkSaved(true, true, true));
        assertFalse(rules.shouldMarkSaved(false, true, true));
        assertFalse(rules.shouldMarkSaved(true, false, true));
        assertFalse(rules.shouldMarkSaved(true, true, false));
    }

    /** The target version follows configuration, then the opened tree, then 35. */
    @Test
    public void targetVersionFollowsConfigurationThenOpenedTreeThenDefault() {
        assertEquals(30, rules.resolveTargetVersion(30, true, 41));
        assertEquals(30, rules.resolveTargetVersion(30, false, 0));
        assertEquals(41, rules.resolveTargetVersion(0, true, 41));
        assertEquals(35, rules.resolveTargetVersion(0, false, 41));
        assertEquals(35, rules.resolveTargetVersion(0, true, 0));
        assertEquals(35, rules.resolveTargetVersion(-1, true, -5));
    }

    /** The error detail prefers the exception message over the fallback text. */
    @Test
    public void errorDetailPrefersExceptionMessageOverFallback() {
        assertEquals("boom", rules.resolveErrorDetail("boom", "fallback"));
        assertEquals("fallback", rules.resolveErrorDetail(null, "fallback"));
        assertEquals("", rules.resolveErrorDetail("", "fallback"));
        assertNull(rules.resolveErrorDetail(null, null));
    }
}