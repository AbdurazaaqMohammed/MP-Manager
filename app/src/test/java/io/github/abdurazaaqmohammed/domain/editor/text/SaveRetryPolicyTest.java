package io.github.abdurazaaqmohammed.domain.editor.text;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.editor.text.SaveRetryPolicy;

/** Decision-table coverage for the elevated save-retry escalation. */
public class SaveRetryPolicyTest {

    @Test
    public void allGatesOpenEscalate() {
        // Normal retry path: alive editor, real file, elevated backend on.
        assertEquals(SaveRetryPolicy.Outcome.ESCALATE,
                SaveRetryPolicy.decide(true, true, true));
    }

    @Test
    public void eachClosedGateGivesUp() {
        // Boundary: exactly one gate closed at a time, in gate order.
        assertEquals(SaveRetryPolicy.Outcome.GIVE_UP,
                SaveRetryPolicy.decide(false, true, true));
        assertEquals(SaveRetryPolicy.Outcome.GIVE_UP,
                SaveRetryPolicy.decide(true, false, true));
        assertEquals(SaveRetryPolicy.Outcome.GIVE_UP,
                SaveRetryPolicy.decide(true, true, false));
    }

    @Test
    public void allGatesClosedGiveUp() {
        assertEquals(SaveRetryPolicy.Outcome.GIVE_UP,
                SaveRetryPolicy.decide(false, false, false));
    }

    @Test
    public void copyVerifiedOnlyWhenTargetExists() {
        assertTrue(SaveRetryPolicy.copyVerified(true));
        assertFalse(SaveRetryPolicy.copyVerified(false));
    }

    @Test
    public void readOnlyProviderNeedsUriWithoutFilePath() {
        assertTrue(SaveRetryPolicy.isReadOnlyProvider(true, true));
        assertFalse(SaveRetryPolicy.isReadOnlyProvider(false, true));
        assertFalse(SaveRetryPolicy.isReadOnlyProvider(true, false));
        assertFalse(SaveRetryPolicy.isReadOnlyProvider(false, false));
    }
}