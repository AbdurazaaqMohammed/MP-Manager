package io.github.abdurazaaqmohammed.domain.editor.text;

/**
 * Turns scroll positions into page turns for the paged editor's seamless
 * mode.
 *
 * <p>The editor still holds exactly one page, so "continuous" scrolling is
 * implemented by handing off to the next or previous page when the user
 * reaches the edge of the current one. This class decides when that hand-off
 * happens and prevents an echo: after a page is applied the user must scroll
 * away from the edge before it can fire again. Without that latch a fling
 * that ended at the bottom would immediately turn the freshly loaded page
 * (or, on a short page, chain through the whole file).</p>
 *
 * <p>Hysteresis is a multiple of the edge threshold: the edge arms a turn,
 * and only moving at least twice the threshold away from it re-arms the
 * opposite edge. Pure integer arithmetic so the rules are testable on the
 * host.</p>
 */
public final class PagedScrollTurnPolicy {

    /** No turn should happen. */
    public static final int NONE = 0;
    /** The viewport reached the bottom: show the next page. */
    public static final int NEXT = 1;
    /** The viewport reached the top: show the previous page. */
    public static final int PREVIOUS = -1;

    private final int thresholdPx;
    private boolean topArmed;
    private boolean bottomArmed;

    /**
     * @param thresholdPx distance from an edge that counts as reaching it;
     *                    values below one pixel are raised to one
     */
    public PagedScrollTurnPolicy(int thresholdPx) {
        this.thresholdPx = Math.max(1, thresholdPx);
    }

    public int thresholdPx() {
        return thresholdPx;
    }

    /**
     * Evaluates a scroll position and consumes an armed edge.
     *
     * @param scrollY    current vertical scroll offset from the top
     * @param maxScrollY maximum vertical scroll offset; {@code <= 0} means the
     *                   content fits the viewport and no turn is possible
     * @return {@link #NEXT}, {@link #PREVIOUS} or {@link #NONE}
     */
    public int evaluate(int scrollY, int maxScrollY) {
        if (maxScrollY <= 0) return NONE;
        if (scrollY > thresholdPx * 2) topArmed = true;
        if (scrollY < maxScrollY - thresholdPx * 2) bottomArmed = true;
        if (topArmed && scrollY <= thresholdPx) {
            topArmed = false;
            return PREVIOUS;
        }
        if (bottomArmed && scrollY >= maxScrollY - thresholdPx) {
            bottomArmed = false;
            return NEXT;
        }
        return NONE;
    }

    /**
     * Clears both latches. Call after a programmatic page change so the page
     * that just landed cannot immediately turn back.
     */
    public void reset() {
        topArmed = false;
        bottomArmed = false;
    }
}
