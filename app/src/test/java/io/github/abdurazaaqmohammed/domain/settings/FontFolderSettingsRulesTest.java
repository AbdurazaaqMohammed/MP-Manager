package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Test;
import org.junit.Assert;
import io.github.abdu.domain.settings.FontFolderSettingsRules;

/**
 * Unit tests for {@link FontFolderSettingsRules}.
 */
public class FontFolderSettingsRulesTest {

    private final FontFolderSettingsRules rules = FontFolderSettingsRules.defaultInstance;

    // ---- indexOfSelectedFontValue ----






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






    // ---- clampFilenameMaxLines ----





}
