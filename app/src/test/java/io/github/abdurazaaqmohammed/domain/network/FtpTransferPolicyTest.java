package io.github.abdurazaaqmohammed.domain.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.TimeUnit;
import io.github.abdu.domain.network.FtpTransferPolicy;

public class FtpTransferPolicyTest {

    /** Minimal fake clock so timeout decisions run on a synthetic timeline. */
    private static final class FakeClock {
        private long millis;

        void advance(long amount, TimeUnit unit) {
            millis += unit.toMillis(amount);
        }

        /** True when the elapsed wait reached the policy settle bound. */
        boolean reachedDeadline(long startMillis) {
            long boundMillis = TimeUnit.MILLISECONDS.convert(
                    FtpTransferPolicy.SETTLE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return millis - startMillis >= boundMillis;
        }
    }

    @Test
    public void settleWaitExpiresExactlyAtPolicyBound() {
        FakeClock clock = new FakeClock();
        long start = clock.millis;
        clock.advance(59, TimeUnit.SECONDS);
        assertFalse("59s must not time out", clock.reachedDeadline(start));
        clock.advance(1, TimeUnit.SECONDS);
        assertTrue("60s must time out", clock.reachedDeadline(start));
        assertEquals(FtpTransferPolicy.Outcome.TIMED_OUT,
                FtpTransferPolicy.decideSettle(clock.reachedDeadline(start), true));
    }

    @Test
    public void timeoutWinsOverAnyRecordedResult() {
        // The wait gave up at the bound. A late result cannot change that.
        FtpTransferPolicy.Completion completion = new FtpTransferPolicy.Completion();
        completion.markCompleted();
        assertEquals(FtpTransferPolicy.Outcome.TIMED_OUT,
                FtpTransferPolicy.decideSettle(true, completion.isCompleted()));
    }

    @Test
    public void completedSettleWithinBoundSucceeds() {
        FakeClock clock = new FakeClock();
        long start = clock.millis;
        clock.advance(30, TimeUnit.SECONDS);
        FtpTransferPolicy.Completion completion = new FtpTransferPolicy.Completion();
        completion.markCompleted();
        assertFalse(clock.reachedDeadline(start));
        assertEquals(FtpTransferPolicy.Outcome.COMPLETED,
                FtpTransferPolicy.decideSettle(clock.reachedDeadline(start), completion.isCompleted()));
    }

    @Test
    public void failedSettleKeepsRecordedMessage() {
        FtpTransferPolicy.Completion completion = new FtpTransferPolicy.Completion();
        completion.markFailed("550 access denied");
        assertEquals(FtpTransferPolicy.Outcome.FAILED,
                FtpTransferPolicy.decideSettle(false, completion.isCompleted()));
        assertEquals("550 access denied", completion.failureMessage());
    }

    @Test
    public void errorSettleWithoutMessageStillFails() {
        FtpTransferPolicy.Completion completion = new FtpTransferPolicy.Completion();
        assertEquals(FtpTransferPolicy.Outcome.FAILED,
                FtpTransferPolicy.decideSettle(false, completion.isCompleted()));
        assertNull(completion.failureMessage());
    }

    @Test
    public void lateErrorDoesNotClearCompletedState() {
        // Mirrors the callback order: COMPLETED, then a stray onErr.
        FtpTransferPolicy.Completion completion = new FtpTransferPolicy.Completion();
        completion.markCompleted();
        completion.markFailed("late error");
        assertTrue(completion.isCompleted());
        assertEquals(FtpTransferPolicy.Outcome.COMPLETED,
                FtpTransferPolicy.decideSettle(false, completion.isCompleted()));
    }

    @Test
    public void integrityRequiresExistingFileAndMatchingSize() {
        assertTrue(FtpTransferPolicy.isIntact(true, 128L, 128L));
        assertFalse(FtpTransferPolicy.isIntact(false, 0L, 128L));
        assertFalse(FtpTransferPolicy.isIntact(true, 127L, 128L));
        assertFalse(FtpTransferPolicy.isIntact(true, 129L, 128L));
        assertTrue(FtpTransferPolicy.isIntact(true, 0L, 0L));
    }

    @Test
    public void deleteSourceSettleUsesSameBoundAndRule() {
        // copyToLocal awaits the remote delete with the same policy bound.
        FakeClock clock = new FakeClock();
        long start = clock.millis;
        clock.advance(60, TimeUnit.SECONDS);
        boolean timedOut = clock.reachedDeadline(start);
        String failure = null;
        assertEquals(FtpTransferPolicy.Outcome.TIMED_OUT,
                FtpTransferPolicy.decideSettle(timedOut, failure == null));
        failure = "delete rejected";
        assertEquals(FtpTransferPolicy.Outcome.FAILED,
                FtpTransferPolicy.decideSettle(false, failure == null));
    }
}