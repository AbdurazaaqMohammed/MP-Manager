package io.github.abdurazaaqmohammed.domain.editor;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.HangingIndentWordwrapLayoutRules;

public class HangingIndentWordwrapLayoutRulesTest {
    private final HangingIndentWordwrapLayoutRules r = HangingIndentWordwrapLayoutRules.defaultInstance;

    @Test
    public void restrictRowDirectionsToLongLinesWithManyRuns() {
        assertFalse(r.needsRowDirections(16383, 8000));
        assertFalse(r.needsRowDirections(192020, 3));
        assertFalse(r.needsRowDirections(16384, 255));
        assertTrue(r.needsRowDirections(16384, 256));
        assertTrue(r.needsRowDirections(192020, 48001));
    }

    @Test
    public void combiningMarksAndSurrogatesNeedShaping() {
        assertTrue(r.isCjkIdeograph('\u4e2d'));
        assertTrue(r.isFullwidthUniformChar('\uff0c'));
        assertFalse(r.isFullwidthUniformChar('\u302a'));
        assertTrue(r.isComplexBreakChar('\u302a'));
        assertTrue(r.isComplexBreakChar('\u0639'));
        assertTrue(r.isComplexBreakChar('\ud83d'));
    }

    @Test
    public void isComplexBreakCharCases0() {
        assertFalse(r.isComplexBreakChar('a'));
        assertFalse(r.isComplexBreakChar('0'));
        assertFalse(r.isComplexBreakChar(','));
        assertFalse(r.isComplexBreakChar('/'));
        assertTrue(r.isBreakableWordChar('a'));
        assertTrue(r.isBreakableWordChar('0'));
        assertFalse(r.isBreakableWordChar(','));
        assertFalse(r.isBreakableWordChar('/'));
    }
}
