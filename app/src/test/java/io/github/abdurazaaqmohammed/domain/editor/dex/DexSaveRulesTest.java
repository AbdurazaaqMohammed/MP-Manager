package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.dex.DexSaveRules;

public class DexSaveRulesTest {

    // ---- shouldSaveTab ----

    @Test
    public void shouldSaveTab_typeZeroAndChanged_saves() {
        assertTrue(DexSaveRules.defaultInstance.shouldSaveTab(0, false));
    }

    @Test
    public void shouldSaveTab_typeZeroUnchanged_skips() {
        assertFalse(DexSaveRules.defaultInstance.shouldSaveTab(0, true));
    }

    @Test
    public void shouldSaveTab_typeOneNeverSaves() {
        assertFalse(DexSaveRules.defaultInstance.shouldSaveTab(1, false));
        assertFalse(DexSaveRules.defaultInstance.shouldSaveTab(1, true));
    }

    @Test
    public void shouldSaveTab_otherTypesNeverSave() {
        assertFalse(DexSaveRules.defaultInstance.shouldSaveTab(2, false));
        assertFalse(DexSaveRules.defaultInstance.shouldSaveTab(-1, false));
    }

    // ---- isSaveCancelled ----

    @Test
    public void isSaveCancelled_noneSet_doesNotCancel() {
        assertFalse(DexSaveRules.defaultInstance.isSaveCancelled(false, false));
    }

    @Test
    public void isSaveCancelled_flagOnly_cancels() {
        assertTrue(DexSaveRules.defaultInstance.isSaveCancelled(true, false));
    }

    @Test
    public void isSaveCancelled_progressOnly_cancels() {
        assertTrue(DexSaveRules.defaultInstance.isSaveCancelled(false, true));
    }

    @Test
    public void isSaveCancelled_bothSet_cancels() {
        assertTrue(DexSaveRules.defaultInstance.isSaveCancelled(true, true));
    }

    // ---- resolveErrorDetail ----

    @Test
    public void resolveErrorDetail_messagePresent_returnsMessage() {
        assertEquals("boom", DexSaveRules.defaultInstance.resolveErrorDetail("boom", "fallback"));
    }

    @Test
    public void resolveErrorDetail_messageNull_returnsFallback() {
        assertEquals("fallback", DexSaveRules.defaultInstance.resolveErrorDetail(null, "fallback"));
    }

    @Test
    public void resolveErrorDetail_emptyMessage_returnsEmpty() {
        assertEquals("", DexSaveRules.defaultInstance.resolveErrorDetail("", "fallback"));
    }

    @Test
    public void resolveErrorDetail_bothNull_returnsNull() {
        assertNull(DexSaveRules.defaultInstance.resolveErrorDetail(null, null));
    }

    // ---- shouldMarkSaved ----

    @Test
    public void shouldMarkSaved_allTrue_marks() {
        assertTrue(DexSaveRules.defaultInstance.shouldMarkSaved(true, true, true));
    }

    @Test
    public void shouldMarkSaved_noSession_doesNotMark() {
        assertFalse(DexSaveRules.defaultInstance.shouldMarkSaved(false, true, true));
    }

    @Test
    public void shouldMarkSaved_failedStatus_doesNotMark() {
        assertFalse(DexSaveRules.defaultInstance.shouldMarkSaved(true, false, true));
    }

    @Test
    public void shouldMarkSaved_staleRevision_doesNotMark() {
        assertFalse(DexSaveRules.defaultInstance.shouldMarkSaved(true, true, false));
    }

    // ---- resolveTargetVersion ----

    @Test
    public void resolveTargetVersion_configuredPositive_wins() {
        assertEquals(30, DexSaveRules.defaultInstance.resolveTargetVersion(30, true, 41));
        assertEquals(30, DexSaveRules.defaultInstance.resolveTargetVersion(30, false, 0));
    }

    @Test
    public void resolveTargetVersion_noConfigured_usesOpened() {
        assertEquals(41, DexSaveRules.defaultInstance.resolveTargetVersion(0, true, 41));
    }

    @Test
    public void resolveTargetVersion_noConfigured_noTree_defaults35() {
        assertEquals(35, DexSaveRules.defaultInstance.resolveTargetVersion(0, false, 41));
    }

    @Test
    public void resolveTargetVersion_nonPositiveResult_defaults35() {
        assertEquals(35, DexSaveRules.defaultInstance.resolveTargetVersion(0, true, 0));
        assertEquals(35, DexSaveRules.defaultInstance.resolveTargetVersion(-1, true, -5));
    }

    // ---- normalizeTargetPackage ----

    @Test
    public void normalizeTargetPackage_null_becomesEmpty() {
        assertEquals("", DexSaveRules.defaultInstance.normalizeTargetPackage(null));
    }

    @Test
    public void normalizeTargetPackage_trimsWhitespace() {
        assertEquals("com.foo", DexSaveRules.defaultInstance.normalizeTargetPackage("  com.foo  "));
    }

    @Test
    public void normalizeTargetPackage_stripsSlashes() {
        assertEquals("a/b", DexSaveRules.defaultInstance.normalizeTargetPackage("/a/b/"));
        assertEquals("a", DexSaveRules.defaultInstance.normalizeTargetPackage("//a//"));
    }

    @Test
    public void normalizeTargetPackage_emptyStaysEmpty() {
        assertEquals("", DexSaveRules.defaultInstance.normalizeTargetPackage(""));
    }

    // ---- computeDesiredPath ----

    @Test
    public void computeDesiredPath_emptyPackage_returnsRelative() {
        assertEquals("a.smali", DexSaveRules.defaultInstance.computeDesiredPath("", "a.smali"));
    }

    @Test
    public void computeDesiredPath_singleSegment() {
        assertEquals("a/b.smali", DexSaveRules.defaultInstance.computeDesiredPath("a", "b.smali"));
    }

    @Test
    public void computeDesiredPath_dottedPackage() {
        assertEquals("com/example/A.smali", DexSaveRules.defaultInstance.computeDesiredPath("com.example", "A.smali"));
    }

    @Test
    public void computeDesiredPath_nullPackage_returnsRelative() {
        assertEquals("x/y.smali", DexSaveRules.defaultInstance.computeDesiredPath(null, "x/y.smali"));
    }
}
