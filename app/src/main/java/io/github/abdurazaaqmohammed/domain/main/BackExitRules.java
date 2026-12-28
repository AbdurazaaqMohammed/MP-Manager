package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure decision rules for the main-screen back key.
 *
 * <p>Source: MainActivity.onBackPressed, lines 2583-2624.</p>
 *
 * <p>The original method reads the intent, the same-pane paste flag, the drawer
 * and filter-bar state, the current pane adapter, and several booleans, then
 * runs one of the actions below. This class keeps only the branch decision.
 * Callers pass every state value in as a boolean parameter. The class imports
 * no types, so it stays platform independent.</p>
 *
 * <p>Decision order (first match wins):</p>
 *
 * <pre>
 *  popsToCaller            POP_TO_CALLER
 *  samePanePasteHandled    END_SAME_PANE_PASTE
 *  endDrawerOpen           CLOSE_END_DRAWER
 *  sidebarOpen             CLOSE_SIDEBAR_DRAWER
 *  bookmarksOpen           CLOSE_BOOKMARKS_DRAWER
 *  filterVisible           HIDE_FILTER_BAR
 *  isMainFiles:
 *     isMultiSelect        CLEAR_MULTI_SELECT
 *     isSearchResults      CLEAR_SEARCH_RESULTS
 *     backExitsShare       EXIT_SHARE_SESSION
 *     navigateOnBack && canGoUp  NAVIGATE_GO_UP
 *     (otherwise)          GO_HOME_OR_EXIT
 *  (not isMainFiles):
 *     backExitsShare       EXIT_SHARE_SESSION
 *     !navigateOnBack      GO_HOME_OR_EXIT
 *     isRemote             GO_UP_REMOTE
 *     (otherwise)          GO_UP_FTP
 * </pre>
 */
public final class BackExitRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final BackExitRules defaultInstance = new BackExitRules();


    private BackExitRules() {
        // no instances
    }

    /** Result of a back press, named after the real branch it maps to. */
    public enum BackAction {
        /** Intent extra back_pops_to_caller: pop this instance. */
        POP_TO_CALLER,
        /** Same-pane paste mode ends on back. */
        END_SAME_PANE_PASTE,
        /** End navigation drawer open: close it. */
        CLOSE_END_DRAWER,
        /** Sidebar drawer open: close it. */
        CLOSE_SIDEBAR_DRAWER,
        /** Bookmarks drawer open: close it. */
        CLOSE_BOOKMARKS_DRAWER,
        /** Filter bar visible: hide it. */
        HIDE_FILTER_BAR,
        /** File list in multi-select: clear selection. */
        CLEAR_MULTI_SELECT,
        /** File list showing search results: clear them. */
        CLEAR_SEARCH_RESULTS,
        /** Sharing session active: finish and exit share. */
        EXIT_SHARE_SESSION,
        /** File list go-up succeeded (navigateOnBack and canGoUp). */
        NAVIGATE_GO_UP,
        /** Remote list: go up a level. */
        GO_UP_REMOTE,
        /** FTP list: go to parent. */
        GO_UP_FTP,
        /** Nothing above handled it: double-press-to-exit. */
        GO_HOME_OR_EXIT
    }

    /**
     * Decide the back action from pure state.
     *
     * @param popsToCaller        intent extra back_pops_to_caller
     * @param samePanePasteHandled same-pane paste consumed the back press
     * @param endDrawerOpen       end navigation drawer is open
     * @param sidebarOpen         sidebar drawer is open
     * @param bookmarksOpen       bookmarks drawer is open
     * @param filterVisible       filter bar is visible
     * @param isMainFiles         current adapter is a main file-list adapter
     * @param isMultiSelect       file list is in multi-select mode
     * @param isSearchResults     file list is in search-results mode
     * @param backExitsShare      sharing session is active
     * @param navigateOnBack      setting: back navigates folders
     * @param canGoUp             file-list go-up would succeed
     * @param isRemote            current adapter is a remote adapter
     * @return the back action
     */
    public static  BackAction decide(
            boolean popsToCaller,
            boolean samePanePasteHandled,
            boolean endDrawerOpen,
            boolean sidebarOpen,
            boolean bookmarksOpen,
            boolean filterVisible,
            boolean isMainFiles,
            boolean isMultiSelect,
            boolean isSearchResults,
            boolean backExitsShare,
            boolean navigateOnBack,
            boolean canGoUp,
            boolean isRemote) {
        if (popsToCaller) return BackAction.POP_TO_CALLER;
        if (samePanePasteHandled) return BackAction.END_SAME_PANE_PASTE;
        if (endDrawerOpen) return BackAction.CLOSE_END_DRAWER;
        if (sidebarOpen) return BackAction.CLOSE_SIDEBAR_DRAWER;
        if (bookmarksOpen) return BackAction.CLOSE_BOOKMARKS_DRAWER;
        if (filterVisible) return BackAction.HIDE_FILTER_BAR;
        if (isMainFiles) {
            if (isMultiSelect) return BackAction.CLEAR_MULTI_SELECT;
            if (isSearchResults) return BackAction.CLEAR_SEARCH_RESULTS;
            if (backExitsShare) return BackAction.EXIT_SHARE_SESSION;
            if (navigateOnBack && canGoUp) return BackAction.NAVIGATE_GO_UP;
            return BackAction.GO_HOME_OR_EXIT;
        }
        if (backExitsShare) return BackAction.EXIT_SHARE_SESSION;
        if (!navigateOnBack) return BackAction.GO_HOME_OR_EXIT;
        if (isRemote) return BackAction.GO_UP_REMOTE;
        return BackAction.GO_UP_FTP;
    }
}
