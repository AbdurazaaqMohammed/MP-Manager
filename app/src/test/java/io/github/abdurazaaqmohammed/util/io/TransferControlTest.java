package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Pause/cancel token semantics (§8.107/§8.110): a worker parked in
 * {@link TransferControl#checkpoint()} is released by resume (continues) and
 * by cancel (throws), which is what the ProgressManager destroy watcher
 * relies on when the host activity dies mid-pause.
 */
public class TransferControlTest {

    @Test
    public void checkpointParksWhilePausedAndThrowsOnCancel() throws Exception {
        TransferControl control = new TransferControl();
        control.pause();
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            try {
                control.checkpoint();
            } catch (Throwable t) {
                thrown.set(t);
            }
        }, "transfer-control-test-cancel");
        worker.start();
        assertTrue("worker parks", pollParked(control, 1, 5_000));

        control.cancel();
        worker.join(5_000);
        assertFalse("worker unwound after cancel", worker.isAlive());
        assertTrue("checkpoint threw TransferCancelledException: " + thrown.get(),
                thrown.get() instanceof TransferCancelledException);
        assertTrue(control.isCancelled());
        assertFalse(control.isPaused());
    }

    @Test
    public void checkpointParksWhilePausedAndContinuesOnResume() throws Exception {
        TransferControl control = new TransferControl();
        control.pause();
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            try {
                control.checkpoint();
            } catch (Throwable t) {
                thrown.set(t);
            } finally {
                done.countDown();
            }
        }, "transfer-control-test-resume");
        worker.start();
        assertTrue(pollParked(control, 1, 5_000));

        control.resume();
        assertTrue("worker completes after resume",
                done.await(5, TimeUnit.SECONDS));
        worker.join(5_000);
        assertNull("no exception on resume path", thrown.get());
        assertEquals(0, control.parkedWorkers());
    }

    @Test
    public void checkpointAfterCancelThrowsImmediately() {
        TransferControl control = new TransferControl();
        control.cancel();
        try {
            control.checkpoint();
            fail("expected TransferCancelledException");
        } catch (TransferCancelledException expected) {
            // expected
        }
    }

    private static boolean pollParked(TransferControl control, int expected, long timeoutMs)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < deadline) {
            if (control.parkedWorkers() == expected) return true;
            Thread.sleep(10);
        }
        return control.parkedWorkers() == expected;
    }
}
