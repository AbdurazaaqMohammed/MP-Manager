package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.main.BackExitRules;

public class BackExitRulesTest {
    private final BackExitRules rules = BackExitRules.defaultInstance;

    @Test public void drawersCloseInExactPriorityOrder() {
        Assert.assertEquals(BackExitRules.BackAction.CLOSE_END_DRAWER,
                rules.decide(true, true, true, true, true, true, true, true, true, false));
        Assert.assertEquals(BackExitRules.BackAction.CLOSE_SIDEBAR_DRAWER,
                rules.decide(false, true, true, true, true, true, true, true, true, false));
        Assert.assertEquals(BackExitRules.BackAction.CLOSE_BOOKMARKS_DRAWER,
                rules.decide(false, false, true, true, true, true, true, true, true, false));
    }

    @Test public void filterBeatsPaneBranches() {
        Assert.assertEquals(BackExitRules.BackAction.HIDE_FILTER_BAR,
                rules.decide(false, false, false, true, true, true, true, true, true, false));
    }

    @Test public void mainFilesBranchPriority() {
        Assert.assertEquals(BackExitRules.BackAction.CLEAR_MULTI_SELECT,
                rules.decide(false, false, false, false, true, true, true, true, true, false));
        Assert.assertEquals(BackExitRules.BackAction.CLEAR_SEARCH_RESULTS,
                rules.decide(false, false, false, false, true, false, true, true, true, false));
        Assert.assertEquals(BackExitRules.BackAction.EXIT_SHARE_SESSION,
                rules.decide(false, false, false, false, true, false, false, true, true, false));
        Assert.assertEquals(BackExitRules.BackAction.NAVIGATE_GO_UP,
                rules.decide(false, false, false, false, true, false, false, false, true, false));
        Assert.assertEquals(BackExitRules.BackAction.GO_HOME_OR_EXIT,
                rules.decide(false, false, false, false, true, false, false, false, false, false));
    }

    @Test public void nonMainFilesBranchPriority() {
        Assert.assertEquals(BackExitRules.BackAction.EXIT_SHARE_SESSION,
                rules.decide(false, false, false, false, false, false, false, true, true, true));
        Assert.assertEquals(BackExitRules.BackAction.GO_HOME_OR_EXIT,
                rules.decide(false, false, false, false, false, false, false, false, false, true));
        Assert.assertEquals(BackExitRules.BackAction.GO_UP_REMOTE,
                rules.decide(false, false, false, false, false, false, false, false, true, true));
        Assert.assertEquals(BackExitRules.BackAction.GO_UP_FTP,
                rules.decide(false, false, false, false, false, false, false, false, true, false));
    }

    @Test public void goUpCandidateDoesNotRequirePrecomputedCanGoUp() throws Exception {
        // The contract takes state booleans only; goUpOnBack() runs once in UI on NAVIGATE_GO_UP.
        java.lang.reflect.Method m = BackExitRules.class.getMethod("decide",
                boolean.class, boolean.class, boolean.class, boolean.class, boolean.class,
                boolean.class, boolean.class, boolean.class, boolean.class, boolean.class);
        Assert.assertEquals(BackExitRules.BackAction.class, m.getReturnType());
        Assert.assertFalse(java.lang.reflect.Modifier.isStatic(m.getModifiers()));
    }
}
