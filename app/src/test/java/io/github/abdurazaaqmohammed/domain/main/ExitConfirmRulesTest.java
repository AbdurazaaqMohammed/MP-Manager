package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.main.ExitConfirmRules;

public class ExitConfirmRulesTest {
    private final ExitConfirmRules rules = ExitConfirmRules.defaultInstance;

    @Test public void dirtySessionAlwaysGuardsEvenWhenArmed() {
        Assert.assertEquals(ExitConfirmRules.ExitDecision.GUARD_DIRTY_EXIT, rules.decide(true, true));
        Assert.assertEquals(ExitConfirmRules.ExitDecision.GUARD_DIRTY_EXIT, rules.decide(true, false));
    }

    @Test public void cleanArmedConfirmsExit() {
        Assert.assertEquals(ExitConfirmRules.ExitDecision.CONFIRM_EXIT_NOW, rules.decide(false, true));
    }

    @Test public void cleanUnarmedArmsPrompt() {
        Assert.assertEquals(ExitConfirmRules.ExitDecision.ARM_EXIT_PROMPT, rules.decide(false, false));
    }

    @Test public void promptWindowMatchesProductionDelay() {
        Assert.assertEquals(2000, ExitConfirmRules.PROMPT_WINDOW_MS);
    }
}
