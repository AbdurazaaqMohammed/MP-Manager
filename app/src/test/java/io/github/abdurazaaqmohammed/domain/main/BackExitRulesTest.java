package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Assert;
import org.junit.Test;

public class BackExitRulesTest {

    // flag index map for decide(int...):
    // 0 popsToCaller, 1 samePanePasteHandled, 2 endDrawerOpen, 3 sidebarOpen,
    // 4 bookmarksOpen, 5 filterVisible, 6 isMainFiles, 7 isMultiSelect,
    // 8 isSearchResults, 9 backExitsShare, 10 navigateOnBack, 11 canGoUp, 12 isRemote
    private static BackExitRules.BackAction decide(int... trueFlags) {
        boolean[] f = new boolean[13];
        for (int i : trueFlags) f[i] = true;
        return BackExitRules.defaultInstance.decide(
                f[0], f[1], f[2], f[3], f[4], f[5], f[6],
                f[7], f[8], f[9], f[10], f[11], f[12]);
    }

    @Test
    public void popsToCaller() {
        Assert.assertEquals(BackExitRules.BackAction.POP_TO_CALLER, decide(0));
    }

    @Test
    public void endSamePanePaste() {
        Assert.assertEquals(BackExitRules.BackAction.END_SAME_PANE_PASTE, decide(1));
    }

    @Test
    public void closeEndDrawer() {
        Assert.assertEquals(BackExitRules.BackAction.CLOSE_END_DRAWER, decide(2));
    }

    @Test
    public void closeSidebarDrawer() {
        Assert.assertEquals(BackExitRules.BackAction.CLOSE_SIDEBAR_DRAWER, decide(3));
    }

    @Test
    public void closeBookmarksDrawer() {
        Assert.assertEquals(BackExitRules.BackAction.CLOSE_BOOKMARKS_DRAWER, decide(4));
    }

    @Test
    public void hideFilterBar() {
        Assert.assertEquals(BackExitRules.BackAction.HIDE_FILTER_BAR, decide(5));
    }

    @Test
    public void clearMultiSelect() {
        Assert.assertEquals(BackExitRules.BackAction.CLEAR_MULTI_SELECT, decide(6, 7));
    }

    @Test
    public void clearSearchResults() {
        Assert.assertEquals(BackExitRules.BackAction.CLEAR_SEARCH_RESULTS, decide(6, 8));
    }

    @Test
    public void exitShareFromMainFiles() {
        Assert.assertEquals(BackExitRules.BackAction.EXIT_SHARE_SESSION, decide(6, 9));
    }

    @Test
    public void navigateGoUp() {
        Assert.assertEquals(BackExitRules.BackAction.NAVIGATE_GO_UP, decide(6, 10, 11));
    }

    @Test
    public void goHomeOrExitFromMainFilesWhenNotNavigating() {
        Assert.assertEquals(BackExitRules.BackAction.GO_HOME_OR_EXIT, decide(6));
    }

    @Test
    public void exitShareFromNonMain() {
        Assert.assertEquals(BackExitRules.BackAction.EXIT_SHARE_SESSION, decide(9));
    }

    @Test
    public void goHomeOrExitWhenNotNavigating() {
        Assert.assertEquals(BackExitRules.BackAction.GO_HOME_OR_EXIT, decide());
    }

    @Test
    public void goUpRemote() {
        Assert.assertEquals(BackExitRules.BackAction.GO_UP_REMOTE, decide(10, 12));
    }

    @Test
    public void goUpFtp() {
        Assert.assertEquals(BackExitRules.BackAction.GO_UP_FTP, decide(10));
    }
}
