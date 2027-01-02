package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import io.github.abdu.domain.main.StartupFolderRules;

/**
 * Tests for {@link StartupFolderRules#resolveStartupPath(String, String, boolean, String)}.
 *
 * <p>Covers every branch of the original MainActivity.resolveStartupFolder:
 * the "last" mode with a usable, unusable, empty, or null saved path; every
 * non-"last" mode value; and null-parameter scenarios.</p>
 */
public class StartupFolderRulesTest {

    private static final String HOME = "/sdcard/home";
    private static final String SAVED = "/sdcard/last-folder";

    // ── "last" mode branch (L2207-L2213) ─────────────────────────────────

    @Test
    public void lastMode_savedPathUsable_returnsSavedPath() {
        // L2212: isDirectory() || exists() is true → return f
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("last", SAVED, true, HOME);
        assertEquals(SAVED, result);
    }

    @Test
    public void lastMode_savedPathNotUsable_returnsHome() {
        // L2212: isDirectory() || exists() is false → fall through to home
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("last", SAVED, false, HOME);
        assertEquals(HOME, result);
    }

    @Test
    public void lastMode_savedPathEmpty_returnsHome() {
        // L2210: TextUtils.isEmpty("") is true → guard fails → home
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("last", "", true, HOME);
        assertEquals(HOME, result);
    }

    @Test
    public void lastMode_savedPathEmpty_notUsable_returnsHome() {
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("last", "", false, HOME);
        assertEquals(HOME, result);
    }

    @Test
    public void lastMode_savedPathNull_returnsHome() {
        // getString(..., null) returned null → L2210 guard fails → home
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("last", null, true, HOME);
        assertEquals(HOME, result);
    }

    @Test
    public void lastMode_savedPathNull_notUsable_returnsHome() {
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("last", null, false, HOME);
        assertEquals(HOME, result);
    }

    // ── non-"last" mode branch (L2207 guard fails) ───────────────────────

    @Test
    public void firstMode_returnsHome() {
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("first", SAVED, true, HOME);
        assertEquals(HOME, result);
    }

    @Test
    public void recentMode_returnsHome() {
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("recent", SAVED, true, HOME);
        assertEquals(HOME, result);
    }

    @Test
    public void emptyMode_returnsHome() {
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("", SAVED, true, HOME);
        assertEquals(HOME, result);
    }

    @Test
    public void modeWrongCase_returnsHome() {
        // "LAST" != "last" (case-sensitive equals at L2207)
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("LAST", SAVED, true, HOME);
        assertEquals(HOME, result);
    }

    // ── null-parameter scenarios ─────────────────────────────────────────

    @Test
    public void modeNull_returnsHome() {
        // "last".equals(null) is false → L2207 guard fails → home
        String result = StartupFolderRules.defaultInstance.resolveStartupPath(null, SAVED, true, HOME);
        assertEquals(HOME, result);
    }

    @Test
    public void modeNull_savedNull_returnsHome() {
        String result = StartupFolderRules.defaultInstance.resolveStartupPath(null, null, false, HOME);
        assertEquals(HOME, result);
    }

    @Test
    public void nonLastMode_homePathNull_returnsNull() {
        // Null branch: fallback homePath is null → method returns null
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("first", SAVED, true, null);
        assertNull(result);
    }

    @Test
    public void lastMode_savedUsable_homePathNull_returnsSaved() {
        // The "last" branch wins before the null homePath is reached
        String result = StartupFolderRules.defaultInstance.resolveStartupPath("last", SAVED, true, null);
        assertEquals(SAVED, result);
    }

    // ── full truth-table sweep (assertion group) ─────────────────────────

    @Test
    public void resolveStartupPath_covers_full_truth_table() {
        // Every row of the truth table in StartupFolderRules, in one group.
        assertEquals("last + usable", SAVED,
                StartupFolderRules.defaultInstance.resolveStartupPath("last", SAVED, true, HOME));
        assertEquals("last + not usable", HOME,
                StartupFolderRules.defaultInstance.resolveStartupPath("last", SAVED, false, HOME));
        assertEquals("last + empty", HOME,
                StartupFolderRules.defaultInstance.resolveStartupPath("last", "", true, HOME));
        assertEquals("last + null", HOME,
                StartupFolderRules.defaultInstance.resolveStartupPath("last", null, true, HOME));
        assertEquals("first mode", HOME,
                StartupFolderRules.defaultInstance.resolveStartupPath("first", SAVED, true, HOME));
        assertEquals("recent mode", HOME,
                StartupFolderRules.defaultInstance.resolveStartupPath("recent", SAVED, true, HOME));
        assertEquals("null mode", HOME,
                StartupFolderRules.defaultInstance.resolveStartupPath(null, SAVED, true, HOME));
        assertEquals("wrong case", HOME,
                StartupFolderRules.defaultInstance.resolveStartupPath("LAST", SAVED, true, HOME));
        assertNull("null home fallback",
                StartupFolderRules.defaultInstance.resolveStartupPath("first", SAVED, true, null));
        assertEquals("last wins over null home", SAVED,
                StartupFolderRules.defaultInstance.resolveStartupPath("last", SAVED, true, null));
    }
}