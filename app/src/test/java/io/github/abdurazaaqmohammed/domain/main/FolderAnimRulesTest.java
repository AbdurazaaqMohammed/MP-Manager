package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.main.FolderAnimRules;

/** Truth table of {@link FolderAnimRules#decide}, mirroring MainActivity playPaneTransition. */
public class FolderAnimRulesTest {

    @Test
    public void nonRefreshNonFadeModesCancelRowFadeAndPlay() {
        String[] modes = {null, "off", "slide", "slide_up", "slide_fade", "unknown"};
        for (String mode : modes) {
            assertEquals("mode=" + mode, FolderAnimRules.Action.CANCEL_AND_PLAY,
                    FolderAnimRules.defaultInstance.decide(false, mode));
        }
    }

    @Test
    public void nonRefreshFadeModeReachesRowFade() {
        assertEquals(FolderAnimRules.Action.ROW_FADE_IN, FolderAnimRules.defaultInstance.decide(false, "fade"));
    }

    @Test
    public void refreshFadeAndOtherModesReachRowFade() {
        String[] modes = {null, "fade", "slide", "slide_up", "slide_fade", "unknown"};
        for (String mode : modes) {
            assertEquals("mode=" + mode, FolderAnimRules.Action.ROW_FADE_IN,
                    FolderAnimRules.defaultInstance.decide(true, mode));
        }
    }

    @Test
    public void refreshOffReturnsEarlyAfterPaneReset() {
        assertEquals(FolderAnimRules.Action.EARLY_RETURN, FolderAnimRules.defaultInstance.decide(true, "off"));
    }

    @Test
    public void modeConstantsKeepSavedValues() {
        assertEquals("off", FolderAnimRules.defaultInstance.FOLDER_ANIM_OFF);
        assertEquals("fade", FolderAnimRules.defaultInstance.FOLDER_ANIM_FADE);
        assertEquals("slide", FolderAnimRules.defaultInstance.FOLDER_ANIM_SLIDE);
        assertEquals("slide_up", FolderAnimRules.defaultInstance.FOLDER_ANIM_SLIDE_UP);
    }
}
