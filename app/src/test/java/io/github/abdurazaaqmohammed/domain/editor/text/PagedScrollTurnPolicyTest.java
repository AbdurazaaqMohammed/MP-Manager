package io.github.abdurazaaqmohammed.domain.editor.text;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.editor.text.PagedScrollTurnPolicy;

/** Verifies the seamless page-turn edge rules. */
public class PagedScrollTurnPolicyTest {

    private static final int MAX = 10000;
    private static final int THRESHOLD = 12;

    @Test
    public void bottomEdgeTurnsNextAndFiresOnce() {
        PagedScrollTurnPolicy policy = new PagedScrollTurnPolicy(THRESHOLD);

        // Scroll down past the re-arm distance, then reach the bottom.
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX / 2, MAX));
        assertEquals(PagedScrollTurnPolicy.NEXT, policy.evaluate(MAX, MAX));
        // Same position again (a duplicated scroll event) must not chain.
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX, MAX));
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX - THRESHOLD, MAX));
    }

    @Test
    public void topEdgeTurnsPreviousAndFiresOnce() {
        PagedScrollTurnPolicy policy = new PagedScrollTurnPolicy(THRESHOLD);

        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX / 2, MAX));
        assertEquals(PagedScrollTurnPolicy.PREVIOUS, policy.evaluate(0, MAX));
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(0, MAX));
        // A tiny overscroll bounce at the top must not turn again.
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(THRESHOLD, MAX));
    }

    @Test
    public void turnNeedsScrollingAwayFirst() {
        PagedScrollTurnPolicy policy = new PagedScrollTurnPolicy(THRESHOLD);

        // Starting at the top: no turn until the view has moved.
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(0, MAX));
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX / 4, MAX));
        assertEquals(PagedScrollTurnPolicy.PREVIOUS, policy.evaluate(0, MAX));
        policy.reset();

        // Starting at the bottom: same rule.
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX, MAX));
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX / 4, MAX));
        assertEquals(PagedScrollTurnPolicy.NEXT, policy.evaluate(MAX, MAX));
    }

    @Test
    public void rearmNeedsTwiceTheThreshold() {
        PagedScrollTurnPolicy policy = new PagedScrollTurnPolicy(THRESHOLD);

        // Visit the bottom and turn once.
        policy.evaluate(MAX / 2, MAX);
        assertEquals(PagedScrollTurnPolicy.NEXT, policy.evaluate(MAX, MAX));

        // Leaving by exactly the threshold is not enough to re-arm the bottom.
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX - THRESHOLD, MAX));
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX, MAX));

        // Moving twice the threshold away re-arms it.
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX - THRESHOLD * 2 - 1, MAX));
        assertEquals(PagedScrollTurnPolicy.NEXT, policy.evaluate(MAX, MAX));
    }

    @Test
    public void contentThatFitsNeverTurns() {
        PagedScrollTurnPolicy policy = new PagedScrollTurnPolicy(THRESHOLD);

        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(0, 0));
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(0, -5));
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(MAX, 0));
    }

    @Test
    public void resetBlocksImmediateOppositeTurn() {
        PagedScrollTurnPolicy policy = new PagedScrollTurnPolicy(THRESHOLD);
        policy.evaluate(MAX / 2, MAX);
        assertEquals(PagedScrollTurnPolicy.NEXT, policy.evaluate(MAX, MAX));

        // The newly applied page sits at the top; without reset the armed top
        // latch would turn straight back to the previous page.
        policy.reset();
        assertEquals(PagedScrollTurnPolicy.NONE, policy.evaluate(0, MAX));
    }

    @Test
    public void thresholdBelowOnePixelIsRaised() {
        assertEquals(1, new PagedScrollTurnPolicy(0).thresholdPx());
        assertEquals(1, new PagedScrollTurnPolicy(-40).thresholdPx());
        assertEquals(THRESHOLD, new PagedScrollTurnPolicy(THRESHOLD).thresholdPx());
    }
}
