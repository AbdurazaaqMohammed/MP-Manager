package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure time window and flag rules for the exit confirm prompt.
 *
 * <p>Source: MainActivity handleBackToExit. The prompt arms on the first
 * back press and resets after a fixed time window. A second back press
 * while the prompt is armed confirms the exit.</p>
 *
 * <p>The class imports nothing, so it stays platform independent.
 * Callers pass every value in as a parameter.</p>
 *
 * <p>Decision truth table:</p>
 *
 * <pre>
 *  promptArmed  confirmExitOnBack  shouldArmExitPrompt
 *  ----------  -----------------  -------------------
 *  false       false              true
 *  true        true               false
 * </pre>
 */
public final class ExitConfirmRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final ExitConfirmRules defaultInstance = new ExitConfirmRules();

    /** Time window of the exit prompt, in milliseconds. */
    public static final int PROMPT_WINDOW_MS = 2000;

    private ExitConfirmRules() {
        // no instances
    }

    /**
     * Return true when a back press must confirm the exit.
     *
     * <p>Source: handleBackToExit. The confirm branch runs when the exit
     * prompt flag is already set.</p>
     *
     * @param promptArmed true when the exit prompt flag is set
     * @return true when the caller should finish the activity
     */
    public boolean confirmExitOnBack(boolean promptArmed) {
        return promptArmed;
    }

    /**
     * Return true when a back press must arm the exit prompt.
     *
     * <p>Source: handleBackToExit else branch. The flag is clear on the
     * first back press, so the prompt arms and the window starts.</p>
     *
     * @param promptArmed true when the exit prompt flag is set
     * @return true when the caller should arm the prompt
     */
    public boolean shouldArmExitPrompt(boolean promptArmed) {
        return !promptArmed;
    }

    /**
     * Return true when the exit prompt is still inside its time window.
     *
     * <p>The prompt resets after the full window elapses, so the window
     * edge itself counts as expired. Use the strict less than operator.</p>
     *
     * @param nowMs current time, in milliseconds
     * @param armedAtMs time when the prompt armed, in milliseconds
     * @return true when the prompt is still active
     */
    public boolean isPromptActive(long nowMs, long armedAtMs) {
        return (nowMs - armedAtMs) < PROMPT_WINDOW_MS;
    }

    /**
     * Return the milliseconds left in the exit prompt window.
     *
     * @param nowMs current time, in milliseconds
     * @param armedAtMs time when the prompt armed, in milliseconds
     * @return remaining milliseconds, clamped at zero
     */
    public int windowRemainingMs(long nowMs, long armedAtMs) {
        int remaining = (int) (PROMPT_WINDOW_MS - (nowMs - armedAtMs));
        return remaining < 0 ? 0 : remaining;
    }
}
