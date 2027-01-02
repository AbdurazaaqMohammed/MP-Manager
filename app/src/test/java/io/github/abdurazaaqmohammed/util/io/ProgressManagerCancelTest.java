package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;

import io.github.abdu.domain.loginjection.LogInjector;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;

/**
 * Verifies cooperative cancellation for {@link TransferControl} and
 * {@link LogInjector#inject} when a task is cancelled before/during execution.
 */
public class ProgressManagerCancelTest {

    @Test
    public void logInjectorAbortsImmediatelyWhenTransferControlCancelled() throws Exception {
        TransferControl control = new TransferControl();
        control.cancel();
        assertTrue(control.isCancelled());

        File dummyApk = new File("nonexistent.apk");
        File workDir = new File(System.getProperty("java.io.tmpdir"),
                "log_inject_cancel_test_" + System.nanoTime());
        try {
            LogInjector.inject(dummyApk, workDir, new LogInjector.Options(), null, control);
            fail("Expected TransferCancelledException");
        } catch (TransferCancelledException expected) {
            assertFalse("Work dir should not be created when already cancelled", workDir.exists());
        }
    }
}
