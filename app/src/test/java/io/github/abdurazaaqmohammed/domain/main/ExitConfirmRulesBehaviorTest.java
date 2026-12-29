package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Behavior tests for ExitConfirmRules.
 * Each test names one exit prompt scenario. The tests cover window
 * activation, countdown remaining time, and state transition edges.
 * Logic authors read these tests without opening the source file.
 */
public class ExitConfirmRulesBehaviorTest {

    private static final long ARMED_AT = 1_000_000L;

    private final ExitConfirmRules rules = ExitConfirmRules.defaultInstance;

    // ----------------------------------------------------------------
    // 1. Window activation — first press arms, next press confirms
    // ----------------------------------------------------------------

    /**
     * The first back press arms the prompt. The next back press
     * confirms the exit. The prompt flag selects both branches.
     */
    @Test
    public void firstBackPressArmsPromptAndNextPressConfirmsExit() {
        // Prompt is clear: a back press arms the prompt.
        assertTrue(rules.shouldArmExitPrompt(false));

        // A clear prompt never confirms the exit.
        assertFalse(rules.confirmExitOnBack(false));

        // Prompt is armed: the next back press confirms the exit.
        assertTrue(rules.confirmExitOnBack(true));

        // An armed prompt does not arm again.
        assertFalse(rules.shouldArmExitPrompt(true));
    }

    // ----------------------------------------------------------------
    // 2. Activation edge — the window edge counts as expired
    // ----------------------------------------------------------------

    /**
     * The prompt stays active up to one millisecond before the
     * window edge. The edge itself and later times count as expired.
     */
    @Test
    public void promptStaysActiveUntilOneMillisecondBeforeWindowEdge() {
        long window = ExitConfirmRules.PROMPT_WINDOW_MS;

        // A clock behind the arm time still counts as active.
        assertTrue(rules.isPromptActive(ARMED_AT - 1, ARMED_AT));

        // The arm time and the last active millisecond stay active.
        assertTrue(rules.isPromptActive(ARMED_AT, ARMED_AT));
        assertTrue(rules.isPromptActive(ARMED_AT + window - 1, ARMED_AT));

        // The edge and later times count as expired.
        assertFalse(rules.isPromptActive(ARMED_AT + window, ARMED_AT));
        assertFalse(rules.isPromptActive(ARMED_AT + window + 1, ARMED_AT));
        assertFalse(rules.isPromptActive(ARMED_AT + window * 5, ARMED_AT));
    }

    // ----------------------------------------------------------------
    // 3. Countdown remaining — full window down to the zero clamp
    // ----------------------------------------------------------------

    /**
     * The countdown starts at the full window. It reaches one
     * millisecond at the last active tick. It clamps at zero later.
     */
    @Test
    public void windowRemainingCountsDownFromFullWindowAndClampsAtZero() {
        long window = ExitConfirmRules.PROMPT_WINDOW_MS;

        // Arm time: the full window remains.
        assertEquals(window, rules.windowRemainingMs(ARMED_AT, ARMED_AT));

        // Mid window: the countdown decreases.
        assertEquals(window / 2, rules.windowRemainingMs(ARMED_AT + window / 2, ARMED_AT));

        // Last active millisecond: one millisecond remains.
        assertEquals(1, rules.windowRemainingMs(ARMED_AT + window - 1, ARMED_AT));

        // The edge: zero remains.
        assertEquals(0, rules.windowRemainingMs(ARMED_AT + window, ARMED_AT));

        // Past the edge: the value clamps at zero.
        assertEquals(0, rules.windowRemainingMs(ARMED_AT + window + 5_000L, ARMED_AT));
    }

    // ----------------------------------------------------------------
    // 4. State transition — expire, reset, and re-arm
    // ----------------------------------------------------------------

    /**
     * Inside the window the prompt is active. At the edge the prompt
     * expires. The reset clears the flag and the next back press
     * arms a fresh prompt with a new countdown.
     */
    @Test
    public void expiredPromptResetsAndRearmsOnTheNextBackPress() {
        long window = ExitConfirmRules.PROMPT_WINDOW_MS;

        // Inside the window: the prompt is active with time left.
        assertTrue(rules.isPromptActive(ARMED_AT + 500, ARMED_AT));
        assertEquals(window - 500, rules.windowRemainingMs(ARMED_AT + 500, ARMED_AT));

        // At the edge: the prompt expires and the countdown is zero.
        assertFalse(rules.isPromptActive(ARMED_AT + window, ARMED_AT));
        assertEquals(0, rules.windowRemainingMs(ARMED_AT + window, ARMED_AT));

        // After the reset the flag is clear: a fresh press arms again.
        assertTrue(rules.shouldArmExitPrompt(false));

        // A new arm time restarts the countdown at the full window.
        long secondArmAt = ARMED_AT + window + 1;
        assertEquals(window, rules.windowRemainingMs(secondArmAt, secondArmAt));
        assertTrue(rules.isPromptActive(secondArmAt + 1, secondArmAt));
    }

    // ----------------------------------------------------------------
    // 5. Boundary agreement — active flag and countdown agree
    // ----------------------------------------------------------------

    /**
     * The active flag and the countdown describe the same boundary.
     * The last active millisecond has one millisecond left. The edge
     * and later times report zero remaining time and an expired flag.
     */
    @Test
    public void activeFlagAndRemainingTimeAgreeAcrossTheWindowEdge() {
        long window = ExitConfirmRules.PROMPT_WINDOW_MS;

        // Last active millisecond: active flag is true, one millisecond left.
        assertTrue(rules.isPromptActive(ARMED_AT + window - 1, ARMED_AT));
        assertEquals(1, rules.windowRemainingMs(ARMED_AT + window - 1, ARMED_AT));

        // The edge: active flag is false, zero remaining.
        assertFalse(rules.isPromptActive(ARMED_AT + window, ARMED_AT));
        assertEquals(0, rules.windowRemainingMs(ARMED_AT + window, ARMED_AT));

        // One millisecond past the edge: both readings stay expired.
        assertFalse(rules.isPromptActive(ARMED_AT + window + 1, ARMED_AT));
        assertEquals(0, rules.windowRemainingMs(ARMED_AT + window + 1, ARMED_AT));
    }
}