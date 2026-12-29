package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Unit tests for {@link ExitConfirmRules}. */
public class ExitConfirmRulesTest {

    private static final long ARMED_AT = 1_000_000L;

    // --- confirmExitOnBack flag combinations ---

    @Test
    public void confirmExitOnBack_armedPrompt_returnsTrue() {
        assertTrue(ExitConfirmRules.defaultInstance.confirmExitOnBack(true));
    }

    @Test
    public void confirmExitOnBack_clearPrompt_returnsFalse() {
        assertFalse(ExitConfirmRules.defaultInstance.confirmExitOnBack(false));
    }

    // --- shouldArmExitPrompt flag combinations ---

    @Test
    public void shouldArmExitPrompt_clearPrompt_returnsTrue() {
        assertTrue(ExitConfirmRules.defaultInstance.shouldArmExitPrompt(false));
    }

    @Test
    public void shouldArmExitPrompt_armedPrompt_returnsFalse() {
        assertFalse(ExitConfirmRules.defaultInstance.shouldArmExitPrompt(true));
    }

    // --- isPromptActive below the window edge ---

    @Test
    public void isPromptActive_negativeElapsed_returnsTrue() {
        assertTrue(ExitConfirmRules.defaultInstance.isPromptActive(ARMED_AT - 1, ARMED_AT));
    }

    @Test
    public void isPromptActive_zeroElapsed_returnsTrue() {
        assertTrue(ExitConfirmRules.defaultInstance.isPromptActive(ARMED_AT, ARMED_AT));
    }

    @Test
    public void isPromptActive_oneBelowWindow_returnsTrue() {
        assertTrue(ExitConfirmRules.defaultInstance.isPromptActive(
                ARMED_AT + ExitConfirmRules.PROMPT_WINDOW_MS - 1, ARMED_AT));
    }

    // --- isPromptActive at and over the window edge ---

    @Test
    public void isPromptActive_exactWindow_returnsFalse() {
        assertFalse(ExitConfirmRules.defaultInstance.isPromptActive(
                ARMED_AT + ExitConfirmRules.PROMPT_WINDOW_MS, ARMED_AT));
    }

    @Test
    public void isPromptActive_oneOverWindow_returnsFalse() {
        assertFalse(ExitConfirmRules.defaultInstance.isPromptActive(
                ARMED_AT + ExitConfirmRules.PROMPT_WINDOW_MS + 1, ARMED_AT));
    }

    @Test
    public void isPromptActive_farOverWindow_returnsFalse() {
        assertFalse(ExitConfirmRules.defaultInstance.isPromptActive(
                ARMED_AT + ExitConfirmRules.PROMPT_WINDOW_MS * 5, ARMED_AT));
    }

    // --- windowRemainingMs ---

    @Test
    public void windowRemainingMs_atArm_returnsFullWindow() {
        assertEquals(ExitConfirmRules.PROMPT_WINDOW_MS,
                ExitConfirmRules.defaultInstance.windowRemainingMs(ARMED_AT, ARMED_AT));
    }

    @Test
    public void windowRemainingMs_oneBelowWindow_returnsOne() {
        assertEquals(1, ExitConfirmRules.defaultInstance.windowRemainingMs(
                ARMED_AT + ExitConfirmRules.PROMPT_WINDOW_MS - 1, ARMED_AT));
    }

    @Test
    public void windowRemainingMs_exactWindow_returnsZero() {
        assertEquals(0, ExitConfirmRules.defaultInstance.windowRemainingMs(
                ARMED_AT + ExitConfirmRules.PROMPT_WINDOW_MS, ARMED_AT));
    }

    @Test
    public void windowRemainingMs_overWindow_clampsAtZero() {
        assertEquals(0, ExitConfirmRules.defaultInstance.windowRemainingMs(
                ARMED_AT + ExitConfirmRules.PROMPT_WINDOW_MS + 5_000L, ARMED_AT));
    }
}
