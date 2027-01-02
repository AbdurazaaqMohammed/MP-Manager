package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;
import org.junit.Before;
import org.junit.After;
import okhttp3.internal.platform.Platform;

import java.io.File;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import io.github.abdu.util.io.CancellableHttp;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;

/**
 * Pause/cancel token semantics (§8.107/§8.110): a worker parked in
 * {@link TransferControl#checkpoint()} is released by resume (continues) and
 * by cancel (throws), which is what the ProgressManager destroy watcher
 * relies on when the host activity dies mid-pause.
 */
public class TransferControlTest {
    private Platform previousPlatform;

    @Before public void useJvmPlatform() {
        previousPlatform = Platform.Companion.get();
        Platform.Companion.resetForTests(new Platform());
    }

    @After public void restorePlatform() {
        if (previousPlatform != null) Platform.Companion.resetForTests(previousPlatform);
    }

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

    @Test
    public void cancellableHttpPreCancelledThrowsWithoutCreatingFile() throws Exception {
        TransferControl control = new TransferControl();
        control.cancel();
        File tmp = File.createTempFile("cancellable_http_test_", ".part");
        //noinspection ResultOfMethodCallIgnored
        tmp.delete();
        try {
            CancellableHttp.downloadWithRetries("http://127.0.0.1:1/never", tmp, 3, control, null);
            fail("expected TransferCancelledException");
        } catch (TransferCancelledException expected) {
            assertFalse("partial file must not be created after cancel", tmp.exists());
        }
    }

    @Test
    public void listenerAddedAfterCancelFiresImmediately() {
        TransferControl control = new TransferControl();
        control.cancel();
        AtomicBoolean fired = new AtomicBoolean(false);
        control.addListener(new TransferControl.Listener() {
            @Override
            public void onCancel() {
                fired.set(true);
            }
        });
        assertTrue(fired.get());
    }

    @Test
    public void isCancellationRecognizesFutureCancellationAndCauses() {
        assertTrue(TransferCancelledException.isCancellation(new TransferCancelledException("stop")));
        assertTrue(TransferCancelledException.isCancellation(new CancellationException("future")));
        assertTrue(TransferCancelledException.isCancellation(
                new RuntimeException(new CancellationException("wrapped"))));
        assertTrue(TransferCancelledException.isCancellation(
                new RuntimeException(new TransferCancelledException("wrapped"))));
        assertFalse(TransferCancelledException.isCancellation(new IllegalStateException("other")));
        assertFalse(TransferCancelledException.isCancellation(null));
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
