package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure decision rules for double-press exit confirmation.
 *
 * <p>Source: MainActivity.handleBackToExit. The activity owns dirty-session
 * dialogs, toast feedback, handler callbacks, and finishAffinity calls.
 * This class decides which of the three branches to run.</p>
 */
public final class ExitConfirmRules {
    /** Shared instance for callers. */
    public static final ExitConfirmRules defaultInstance = new ExitConfirmRules();

    /** Time window of the exit prompt in milliseconds. */
    public static final int PROMPT_WINDOW_MS = 2000;

    private ExitConfirmRules() {
    }

    /** Branch to run for a back press that reached the exit handler. */
    public enum ExitDecision {
        GUARD_DIRTY_EXIT,
        CONFIRM_EXIT_NOW,
        ARM_EXIT_PROMPT
    }

    /**
     * Decide the exit branch from dirty-session state and prompt-armed flag.
     */
    public ExitDecision decide(boolean hasDirtySession, boolean promptArmed) {
        if (hasDirtySession) return ExitDecision.GUARD_DIRTY_EXIT;
        if (promptArmed) return ExitDecision.CONFIRM_EXIT_NOW;
        return ExitDecision.ARM_EXIT_PROMPT;
    }
}
