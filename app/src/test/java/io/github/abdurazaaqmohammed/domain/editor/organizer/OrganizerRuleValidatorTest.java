package io.github.abdurazaaqmohammed.domain.editor.organizer;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.organizer.OrganizerRuleValidator;
import io.github.abdu.domain.editor.organizer.OrganizerRuleValidatorImpl;

/** Plain JUnit4 tests for {@link OrganizerRuleValidator}. */
public class OrganizerRuleValidatorTest {
    private static final io.github.abdu.domain.editor.organizer.OrganizerRuleValidator svc_organizerRuleValidator = new io.github.abdu.domain.editor.organizer.OrganizerRuleValidatorImpl();


    @Test
    public void validRulesPassValidation() {
        assertTrue(svc_organizerRuleValidator.isValid("Photos", "/sdcard/DCIM", "MOVE", "/sdcard/Pics"));
        assertTrue(svc_organizerRuleValidator.isValid("Copy", "/sdcard/a", "COPY", "/sdcard/b"));
        assertTrue(svc_organizerRuleValidator.isValid("Rename", "/sdcard/a", "RENAME", null));
        assertTrue(svc_organizerRuleValidator.isValid("Clean", "/sdcard/a", "DELETE", ""));
        assertTrue(svc_organizerRuleValidator.isTargetDirValid("MOVE", " /dest "));
        assertTrue(svc_organizerRuleValidator.needsTargetDir("MOVE"));
        assertTrue(svc_organizerRuleValidator.needsTargetDir("COPY"));
        assertFalse(svc_organizerRuleValidator.needsTargetDir("RENAME"));
        assertFalse(svc_organizerRuleValidator.needsTargetDir("DELETE"));
    }

    @Test
    public void missingFieldsFailValidation() {
        assertFalse(svc_organizerRuleValidator.isNameValid(null));
        assertFalse(svc_organizerRuleValidator.isNameValid(""));
        assertFalse(svc_organizerRuleValidator.isNameValid("   \t"));
        assertFalse(svc_organizerRuleValidator.isSourceDirValid(null));
        assertFalse(svc_organizerRuleValidator.isSourceDirValid("  "));
        assertFalse(svc_organizerRuleValidator.isTargetDirValid("MOVE", null));
        assertFalse(svc_organizerRuleValidator.isTargetDirValid("COPY", "   "));
        assertFalse(svc_organizerRuleValidator.isValid("", "/src", "MOVE", "/dst"));
        assertFalse(svc_organizerRuleValidator.isValid("n", null, "MOVE", "/dst"));
        assertFalse(svc_organizerRuleValidator.isValid("n", "/src", "MOVE", null));
        // Non-target actions ignore the target field.
        assertTrue(svc_organizerRuleValidator.isTargetDirValid("RENAME", null));
        assertTrue(svc_organizerRuleValidator.isTargetDirValid("DELETE", "  "));
        assertTrue(svc_organizerRuleValidator.isTargetDirValid(null, null));
    }

    @Test
    public void actionFlagsAndCaseSensitivity() {
        assertTrue(svc_organizerRuleValidator.usesNameTemplate("RENAME"));
        assertFalse(svc_organizerRuleValidator.usesNameTemplate("MOVE"));
        assertTrue(svc_organizerRuleValidator.usesConflict("MOVE"));
        assertFalse(svc_organizerRuleValidator.usesConflict("DELETE"));
        assertTrue(svc_organizerRuleValidator.usesTrash("DELETE"));
        assertTrue(svc_organizerRuleValidator.trashOnDelete("DELETE", true));
        assertFalse(svc_organizerRuleValidator.trashOnDelete("DELETE", false));
        assertFalse(svc_organizerRuleValidator.trashOnDelete("MOVE", true));
        assertFalse(svc_organizerRuleValidator.needsTargetDir(null));
        assertFalse(svc_organizerRuleValidator.needsTargetDir("move")); // enum name is exact
        assertFalse(svc_organizerRuleValidator.usesTrash(null));
    }

    @Test
    public void categoryAndInitialPatternNormalization() {
        assertEquals("ALL", svc_organizerRuleValidator.effectiveCategoryName("*.jpg", "IMAGE"));
        assertEquals("ALL", svc_organizerRuleValidator.effectiveCategoryName("  *.png  ", "VIDEO"));
        assertEquals("IMAGE", svc_organizerRuleValidator.effectiveCategoryName("", "IMAGE"));
        assertEquals("IMAGE", svc_organizerRuleValidator.effectiveCategoryName("   ", "IMAGE"));
        assertEquals("ALL", svc_organizerRuleValidator.effectiveCategoryName(null, null));

        assertEquals("*.jpg,*.png",
                svc_organizerRuleValidator.initialPattern(null, "IMAGE", "*.jpg,*.png"));
        assertEquals("*.jpg,*.png",
                svc_organizerRuleValidator.initialPattern("  ", "IMAGE", "*.jpg,*.png"));
        // ALL category keeps the stored text untouched (same as original fillFrom).
        assertEquals(" ", svc_organizerRuleValidator.initialPattern(" ", "ALL", ""));
        assertEquals(" *.custom ", svc_organizerRuleValidator.initialPattern(" *.custom ", "ALL", ""));
        assertEquals("", svc_organizerRuleValidator.initialPattern(null, "ALL", ""));
    }

    @Test
    public void withCurrentClampsSortsAndClones() {
        long[] presets = {0L, 10L, 100L};
        long[] same = svc_organizerRuleValidator.withCurrent(presets, 10L);
        assertArrayEquals(presets, same);
        assertNotSame(presets, same);

        assertArrayEquals(new long[]{0L, 10L, 50L, 100L},
                svc_organizerRuleValidator.withCurrent(presets, 50L));
        assertArrayEquals(new long[]{0L, 10L, 100L},
                svc_organizerRuleValidator.withCurrent(presets, -5L));
        assertArrayEquals(new long[]{0L, 10L, 100L, 500L},
                svc_organizerRuleValidator.withCurrent(presets, 500L));
        assertArrayEquals(new long[]{25L}, svc_organizerRuleValidator.withCurrent(null, 25L));
        assertArrayEquals(new long[]{0L}, svc_organizerRuleValidator.withCurrent(null, -1L));
        assertArrayEquals(new long[]{0L, 10L, 100L}, presets); // input untouched
    }

    @Test
    public void indexAndValueLookupBoundaries() {
        long[] values = {0L, 10L, 100L};
        assertEquals(0, svc_organizerRuleValidator.indexOfValue(values, 0L));
        assertEquals(2, svc_organizerRuleValidator.indexOfValue(values, 100L));
        assertEquals(0, svc_organizerRuleValidator.indexOfValue(values, 999L));
        assertEquals(0, svc_organizerRuleValidator.indexOfValue(null, 10L));

        assertEquals(10L, svc_organizerRuleValidator.valueAt(values, 1));
        assertEquals(0L, svc_organizerRuleValidator.valueAt(values, -1));
        assertEquals(0L, svc_organizerRuleValidator.valueAt(values, 3));
        assertEquals(0L, svc_organizerRuleValidator.valueAt(null, 0));
        assertEquals(0L, svc_organizerRuleValidator.valueAt(new long[]{-20L}, 0));
    }
}
