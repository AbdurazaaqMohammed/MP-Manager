package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure-decision rules for folder animation branching in MainActivity.playPaneTransition.
 *
 * <p>Source: MainActivity.playPaneTransition, lines 5297-5309.
 *
 * <p>Decision truth table (covers every mode in UiPrefs / UiPrefsPort):
 *
 * <pre>
 *  refresh  mode            result           original branch
 *  -------  --------------  ---------------  -----------------------------
 *  false    "fade"          ROW_FADE_IN      fade guard passes, not off
 *  false    not "fade"      CANCEL_AND_PLAY  cancelRowFadeIn + play
 *  true     "off"           EARLY_RETURN     reset pane, then return
 *  true     not "off"       ROW_FADE_IN      reset pane, then startRowFadeIn
 *  </pre>
 */
public final class FolderAnimRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final FolderAnimRules defaultInstance = new FolderAnimRules();


    private FolderAnimRules() {
        // no instances
    }

    // ── constant aliases (must match UiPrefs / UiPrefsPort) ──────────────

    /** Must equal {@code "off"} (UiPrefsPort.FOLDER_ANIM_OFF). */
    public static final String FOLDER_ANIM_OFF = "off";

    /** Must equal {@code "slide"} (UiPrefsPort.FOLDER_ANIM_SLIDE). */
    public static final String FOLDER_ANIM_SLIDE = "slide";

    /** Must equal {@code "slide_up"} (UiPrefsPort.FOLDER_ANIM_SLIDE_UP). */
    public static final String FOLDER_ANIM_SLIDE_UP = "slide_up";

    /** Must equal {@code "fade"} (UiPrefsPort.FOLDER_ANIM_FADE). */
    public static final String FOLDER_ANIM_FADE = "fade";

    /** Must equal {@code "slide_fade"} (UiPrefs.FOLDER_ANIM_SLIDE_FADE). */
    public static final String FOLDER_ANIM_SLIDE_FADE = "slide_fade";

    // ── decision enum ────────────────────────────────────────────────────

    /**
     * Represents every possible branch outcome of {@code playPaneTransition}.
     *
     * <p>Each constant is named for the action the original code path executes.
     */
    public enum Action {

        /** {@code list.cancelRowFadeIn(); FolderTransitionAnimator.play(pane);} */
        CANCEL_AND_PLAY,

        /** {@code return;} after pane reset (alpha/translation cleared). */
        EARLY_RETURN,

        /** {@code FolderTransitionAnimator.play(pane);} only. */
        PLAY_FOLDER,

        /** {@code list.startRowFadeIn();} — actual call gated by refresh/fadeRows/changed. */
        ROW_FADE_IN,

        /** No animation call reached; pane was reset and method fell through. */
        NONE
    }

    // ── pure decision ────────────────────────────────────────────────────

    /**
     * Returns the action the original {@code playPaneTransition} will take.
     *
     * @param refresh  original {@code refresh} expression value
     * @param mode     original {@code uiPrefs().folderAnim()} value (may be {@code null})
     * @return the action the original code path executes (may be {@code ROW_FADE_IN} or {@code NONE}
     *         when the final gated condition is not met — see truth table)
     */
    public static  Action decide(boolean refresh, String mode) {
        // L5298
        if (!refresh && !FOLDER_ANIM_FADE.equals(mode)) {
            // L5299-5301: cancelRowFadeIn() + FolderTransitionAnimator.play(pane)
            return Action.CANCEL_AND_PLAY;
        }

        // Reached only when refresh==true OR mode=="fade"
        // L5303-5306: pane.animate().cancel(); pane.setAlpha(1f); setTranslationX/Y(0f)

        // L5307: FOLDER_ANIM_OFF guard
        if (FOLDER_ANIM_OFF.equals(mode)) {
            return Action.EARLY_RETURN;
        }

        // L5308: refresh ? fadeRows : changed → list.startRowFadeIn()
        // The call is gated.  We return ROW_FADE_IN to signal "may call startRowFadeIn".
        return Action.ROW_FADE_IN;
    }
}
