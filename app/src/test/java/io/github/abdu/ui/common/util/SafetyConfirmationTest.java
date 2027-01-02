package io.github.abdu.ui.common.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import io.github.abdu.ui.common.util.SafetyConfirmation;

public class SafetyConfirmationTest {
    @Test
    public void cancellationReleasesWaiterAndNeverStartsPrimaryOrFallbackMutations() throws Exception {
        AtomicInteger mutations = new AtomicInteger();
        AtomicInteger cancelled = new AtomicInteger();
        CountDownLatch waiter = new CountDownLatch(1);
        SafetyConfirmation.Decision decision = new SafetyConfirmation.Decision(
                () -> { mutations.incrementAndGet(); mutations.incrementAndGet(); },
                () -> { cancelled.incrementAndGet(); waiter.countDown(); });
        decision.finish(false);
        decision.finish(false);
        decision.finish(true);
        assertTrue(waiter.await(1, TimeUnit.SECONDS));
        assertEquals(0, mutations.get());
        assertEquals(1, cancelled.get());
    }

    @Test
    public void confirmedDismissAndDestructionCannotDeliverASecondCallback() {
        AtomicInteger proceeded = new AtomicInteger();
        AtomicInteger cancelled = new AtomicInteger();
        SafetyConfirmation.Decision decision = new SafetyConfirmation.Decision(
                proceeded::incrementAndGet, cancelled::incrementAndGet);
        decision.finish(true);
        decision.finish(false);
        decision.finish(true);
        assertEquals(1, proceeded.get());
        assertEquals(0, cancelled.get());
    }
}
