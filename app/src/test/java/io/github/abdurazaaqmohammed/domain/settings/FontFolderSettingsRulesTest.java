package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Test;
import org.junit.Assert;

/**
 * Unit tests for {@link FontFolderSettingsRules}.
 */
public class FontFolderSettingsRulesTest {

    private final FontFolderSettingsRules rules = FontFolderSettingsRules.defaultInstance;

    // ---- indexOfSelectedFontValue ----

    @Test
    public void indexOfSelectedFontValue_foundInMiddle() {
        String[] values = {"", "/system/fonts/Roboto.ttf", "/system/fonts/DroidSans.ttf"};
        Assert.assertEquals(2, rules.indexOfSelectedFontValue(values, "/system/fonts/DroidSans.ttf"));
    }

    @Test
    public void indexOfSelectedFontValue_foundAtStart() {
        String[] values = {"", "/system/fonts/Roboto.ttf"};
        Assert.assertEquals(0, rules.indexOfSelectedFontValue(values, ""));
    }

    @Test
    public void indexOfSelectedFontValue_notFound() {
        String[] values = {"", "/system/fonts/Roboto.ttf"};
        Assert.assertEquals(-1, rules.indexOfSelectedFontValue(values, "/missing.ttf"));
    }

    @Test
    public void indexOfSelectedFontValue_nullArray() {
        Assert.assertEquals(-1, rules.indexOfSelectedFontValue(null, "any"));
    }

    @Test
    public void indexOfSelectedFontValue_nullSelected() {
        String[] values = {null, "/system/fonts/Roboto.ttf"};
        Assert.assertEquals(0, rules.indexOfSelectedFontValue(values, null));
    }

    // ---- startupModeFromIndex ----

    @Test
    public void startupModeFromIndex_last() {
        Assert.assertEquals("last", rules.startupModeFromIndex(1));
    }

    @Test
    public void startupModeFromIndex_home() {
        Assert.assertEquals("home", rules.startupModeFromIndex(0));
    }

    @Test
    public void startupModeFromIndex_otherPosition() {
        Assert.assertEquals("home", rules.startupModeFromIndex(99));
    }

    @Test
    public void startupModeRoundTrip() {
        Assert.assertEquals("last", rules.startupModeFromIndex(1));
        Assert.assertEquals("home", rules.startupModeFromIndex(0));
    }

    // ---- clampFileListScale ----

    @Test
    public void clampFileListScale_belowMin() {
        Assert.assertEquals(60, rules.clampFileListScale(0));
    }

    @Test
    public void clampFileListScale_atMin() {
        Assert.assertEquals(60, rules.clampFileListScale(60));
    }

    @Test
    public void clampFileListScale_atMax() {
        Assert.assertEquals(140, rules.clampFileListScale(140));
    }

    @Test
    public void clampFileListScale_aboveMax() {
        Assert.assertEquals(140, rules.clampFileListScale(200));
    }

    @Test
    public void clampFileListScale_inRange() {
        Assert.assertEquals(100, rules.clampFileListScale(100));
    }

    // ---- clampFilenameMaxLines ----

    @Test
    public void clampFilenameMaxLines_belowMin() {
        Assert.assertEquals(1, rules.clampFilenameMaxLines(0));
    }

    @Test
    public void clampFilenameMaxLines_atMin() {
        Assert.assertEquals(1, rules.clampFilenameMaxLines(1));
    }

    @Test
    public void clampFilenameMaxLines_atMax() {
        Assert.assertEquals(8, rules.clampFilenameMaxLines(8));
    }

    @Test
    public void clampFilenameMaxLines_aboveMax() {
        Assert.assertEquals(8, rules.clampFilenameMaxLines(100));
    }

    @Test
    public void clampFilenameMaxLines_inRange() {
        Assert.assertEquals(5, rules.clampFilenameMaxLines(5));
    }
}
