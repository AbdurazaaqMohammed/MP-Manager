package io.github.abdurazaaqmohammed.domain.editor.organizer;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Plain JUnit4 tests for {@link OrganizerRuleValidator}. */
public class OrganizerRuleValidatorTest {

    @Test
    public void validRulesPassValidation() {
        assertTrue(OrganizerRuleValidator.isValid("Photos", "/sdcard/DCIM", "MOVE", "/sdcard/Pics"));
        assertTrue(OrganizerRuleValidator.isValid("Copy", "/sdcard/a", "COPY", "/sdcard/b"));
        assertTrue(OrganizerRuleValidator.isValid("Rename", "/sdcard/a", "RENAME", null));
        assertTrue(OrganizerRuleValidator.isValid("Clean", "/sdcard/a", "DELETE", ""));
        assertTrue(OrganizerRuleValidator.isTargetDirValid("MOVE", " /dest "));
        assertTrue(OrganizerRuleValidator.needsTargetDir("MOVE"));
        assertTrue(OrganizerRuleValidator.needsTargetDir("COPY"));
        assertFalse(OrganizerRuleValidator.needsTargetDir("RENAME"));
        assertFalse(OrganizerRuleValidator.needsTargetDir("DELETE"));
    }

    @Test
    public void missingFieldsFailValidation() {
        assertFalse(OrganizerRuleValidator.isNameValid(null));
        assertFalse(OrganizerRuleValidator.isNameValid(""));
        assertFalse(OrganizerRuleValidator.isNameValid("   \t"));
        assertFalse(OrganizerRuleValidator.isSourceDirValid(null));
        assertFalse(OrganizerRuleValidator.isSourceDirValid("  "));
        assertFalse(OrganizerRuleValidator.isTargetDirValid("MOVE", null));
        assertFalse(OrganizerRuleValidator.isTargetDirValid("COPY", "   "));
        assertFalse(OrganizerRuleValidator.isValid("", "/src", "MOVE", "/dst"));
        assertFalse(OrganizerRuleValidator.isValid("n", null, "MOVE", "/dst"));
        assertFalse(OrganizerRuleValidator.isValid("n", "/src", "MOVE", null));
        // Non-target actions ignore the target field.
        assertTrue(OrganizerRuleValidator.isTargetDirValid("RENAME", null));
        assertTrue(OrganizerRuleValidator.isTargetDirValid("DELETE", "  "));
        assertTrue(OrganizerRuleValidator.isTargetDirValid(null, null));
    }

    @Test
    public void actionFlagsAndCaseSensitivity() {
        assertTrue(OrganizerRuleValidator.usesNameTemplate("RENAME"));
        assertFalse(OrganizerRuleValidator.usesNameTemplate("MOVE"));
        assertTrue(OrganizerRuleValidator.usesConflict("MOVE"));
        assertFalse(OrganizerRuleValidator.usesConflict("DELETE"));
        assertTrue(OrganizerRuleValidator.usesTrash("DELETE"));
        assertTrue(OrganizerRuleValidator.trashOnDelete("DELETE", true));
        assertFalse(OrganizerRuleValidator.trashOnDelete("DELETE", false));
        assertFalse(OrganizerRuleValidator.trashOnDelete("MOVE", true));
        assertFalse(OrganizerRuleValidator.needsTargetDir(null));
        assertFalse(OrganizerRuleValidator.needsTargetDir("move")); // enum name is exact
        assertFalse(OrganizerRuleValidator.usesTrash(null));
    }

    @Test
    public void categoryAndInitialPatternNormalization() {
        assertEquals("ALL", OrganizerRuleValidator.effectiveCategoryName("*.jpg", "IMAGE"));
        assertEquals("ALL", OrganizerRuleValidator.effectiveCategoryName("  *.png  ", "VIDEO"));
        assertEquals("IMAGE", OrganizerRuleValidator.effectiveCategoryName("", "IMAGE"));
        assertEquals("IMAGE", OrganizerRuleValidator.effectiveCategoryName("   ", "IMAGE"));
        assertEquals("ALL", OrganizerRuleValidator.effectiveCategoryName(null, null));

        assertEquals("*.jpg,*.png",
                OrganizerRuleValidator.initialPattern(null, "IMAGE", "*.jpg,*.png"));
        assertEquals("*.jpg,*.png",
                OrganizerRuleValidator.initialPattern("  ", "IMAGE", "*.jpg,*.png"));
        // ALL category keeps the stored text untouched (same as original fillFrom).
        assertEquals(" ", OrganizerRuleValidator.initialPattern(" ", "ALL", ""));
        assertEquals(" *.custom ", OrganizerRuleValidator.initialPattern(" *.custom ", "ALL", ""));
        assertEquals("", OrganizerRuleValidator.initialPattern(null, "ALL", ""));
    }

    @Test
    public void withCurrentClampsSortsAndClones() {
        long[] presets = {0L, 10L, 100L};
        long[] same = OrganizerRuleValidator.withCurrent(presets, 10L);
        assertArrayEquals(presets, same);
        assertNotSame(presets, same);

        assertArrayEquals(new long[]{0L, 10L, 50L, 100L},
                OrganizerRuleValidator.withCurrent(presets, 50L));
        assertArrayEquals(new long[]{0L, 10L, 100L},
                OrganizerRuleValidator.withCurrent(presets, -5L));
        assertArrayEquals(new long[]{0L, 10L, 100L, 500L},
                OrganizerRuleValidator.withCurrent(presets, 500L));
        assertArrayEquals(new long[]{25L}, OrganizerRuleValidator.withCurrent(null, 25L));
        assertArrayEquals(new long[]{0L}, OrganizerRuleValidator.withCurrent(null, -1L));
        assertArrayEquals(new long[]{0L, 10L, 100L}, presets); // input untouched
    }

    @Test
    public void indexAndValueLookupBoundaries() {
        long[] values = {0L, 10L, 100L};
        assertEquals(0, OrganizerRuleValidator.indexOfValue(values, 0L));
        assertEquals(2, OrganizerRuleValidator.indexOfValue(values, 100L));
        assertEquals(0, OrganizerRuleValidator.indexOfValue(values, 999L));
        assertEquals(0, OrganizerRuleValidator.indexOfValue(null, 10L));

        assertEquals(10L, OrganizerRuleValidator.valueAt(values, 1));
        assertEquals(0L, OrganizerRuleValidator.valueAt(values, -1));
        assertEquals(0L, OrganizerRuleValidator.valueAt(values, 3));
        assertEquals(0L, OrganizerRuleValidator.valueAt(null, 0));
        assertEquals(0L, OrganizerRuleValidator.valueAt(new long[]{-20L}, 0));
    }
}
