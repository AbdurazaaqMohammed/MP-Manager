package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Guards the folder-path header against resetting the marquee when the same
 * location is re-applied (for example by a tap in the active pane or a
 * redundant header refresh).
 */
public class UIHelperPathDisplayTest {

    @Test
    public void unchangedMarqueeHeaderIsKept() {
        assertTrue(UIHelper.shouldKeepMarquee(true, true, true, true));
    }

    @Test
    public void changedPathRerendersHeader() {
        assertFalse(UIHelper.shouldKeepMarquee(false, true, true, true));
    }

    @Test
    public void compressedOrNonScrollingHeaderIsRerenderedWhenSwitchingModes() {
        assertFalse(UIHelper.shouldKeepMarquee(true, false, false, true));
        assertFalse(UIHelper.shouldKeepMarquee(true, true, false, true));
        assertFalse(UIHelper.shouldKeepMarquee(true, true, true, false));
    }
}
