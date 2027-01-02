package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.main.StartupRestoreRules;

/** Behavior tests for the pure startup restore rules. */
public class StartupRestoreRulesBehaviorTest {

    private final StartupRestoreRules rules = StartupRestoreRules.defaultInstance;


    @Test
    public void savedFocusRemainsValidOnlyForTheTwoPanes() {
        assertTrue(rules.isValidLastPane(1));
        assertTrue(rules.isValidLastPane(2));

        assertFalse(rules.isValidLastPane(Integer.MIN_VALUE));
        assertFalse(rules.isValidLastPane(-1));
        assertFalse(rules.isValidLastPane(0));
        assertFalse(rules.isValidLastPane(3));
        assertFalse(rules.isValidLastPane(Integer.MAX_VALUE));
    }



}
