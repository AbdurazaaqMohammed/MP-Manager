package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure decision rules for the main-screen back key after paste and caller checks.
 *
 * <p>Source: MainActivity.onBackPressed. The caller and same-pane paste checks
 * run first in the activity because they execute side effects directly.
 * This class decides the remaining drawer, filter, and pane branches only.</p>
 *
 * <p>NAVIGATE_GO_UP means the caller should attempt adapter.goUpOnBack() and
 * fall back to handleBackToExit() when it returns false. Keeping that call in
 * the activity preserves lazy evaluation and single execution.</p>
 */
public final class BackExitRules {
    /** Shared instance for callers. */
    public static final BackExitRules defaultInstance = new BackExitRules();

    private BackExitRules() {
    }

    /** Result of a back press, named after the real UI branch it maps to. */
    public enum BackAction {
        CLOSE_END_DRAWER,
        CLOSE_SIDEBAR_DRAWER,
        CLOSE_BOOKMARKS_DRAWER,
        HIDE_FILTER_BAR,
        CLEAR_MULTI_SELECT,
        CLEAR_SEARCH_RESULTS,
        EXIT_SHARE_SESSION,
        NAVIGATE_GO_UP,
        GO_HOME_OR_EXIT,
        GO_UP_REMOTE,
        GO_UP_FTP
    }

    /**
     * Decide the next back action from pure UI state booleans.
     * Parameter order matches the branch priority in MainActivity.
     */
    public BackAction decide(boolean endDrawerOpen, boolean sidebarOpen,
                             boolean bookmarksOpen, boolean filterVisible,
                             boolean isMainFiles, boolean isMultiSelect,
                             boolean isSearchResults, boolean backExitsShare,
                             boolean navigateOnBack, boolean isRemote) {
        if (endDrawerOpen) return BackAction.CLOSE_END_DRAWER;
        if (sidebarOpen) return BackAction.CLOSE_SIDEBAR_DRAWER;
        if (bookmarksOpen) return BackAction.CLOSE_BOOKMARKS_DRAWER;
        if (filterVisible) return BackAction.HIDE_FILTER_BAR;
        if (isMainFiles) {
            if (isMultiSelect) return BackAction.CLEAR_MULTI_SELECT;
            if (isSearchResults) return BackAction.CLEAR_SEARCH_RESULTS;
            if (backExitsShare) return BackAction.EXIT_SHARE_SESSION;
            if (navigateOnBack) return BackAction.NAVIGATE_GO_UP;
            return BackAction.GO_HOME_OR_EXIT;
        }
        if (backExitsShare) return BackAction.EXIT_SHARE_SESSION;
        if (!navigateOnBack) return BackAction.GO_HOME_OR_EXIT;
        if (isRemote) return BackAction.GO_UP_REMOTE;
        return BackAction.GO_UP_FTP;
    }
}
