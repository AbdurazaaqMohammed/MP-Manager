package io.github.abdurazaaqmohammed.ui.system.linux;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRootfsManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import org.junit.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Exercises the real PTY with an isolated rootfs and optional app-managed installation. */
public class CortexPtyInstrumentedTest {
    @Test public void commandOutputAndInterruptKeepShellUsable() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Use the isolated test package", context.getPackageName().endsWith(".editorregression"));
        assumeTrue("Cortex runtime is unavailable", CortexRuntime.isSupported()
                && CortexRuntime.isRuntimeShipped(context));
        prepareRootfs(context);

        Output output = new Output();
        CortexPtySession session = CortexPtySession.open(context, 24, 80, 0, 0, output);
        try {
            session.start();
            // Split markers so terminal input echo cannot satisfy output assertions.
            write(session, "printf 'MPPTY_%s\\n' READY\r");
            assertTrue("No command output", output.ready.await(10, TimeUnit.SECONDS));

            write(session, "printf 'MPPTY_%s\\n' SLEEPING; sleep 30; printf 'MPPTY_%s\\n' FINISHED\r");
            assertTrue("Sleep command did not start", output.sleeping.await(10, TimeUnit.SECONDS));
            assertFalse("Sleep ended before interruption", output.finished.await(1, TimeUnit.SECONDS));
            assertEquals("Shell exited before interruption", 1L, output.exited.getCount());

            AppExecutors.io().submit(session::interrupt).get(5, TimeUnit.SECONDS);
            write(session, "printf 'MPPTY_%s\\n' AFTER_INTERRUPT\r");
            assertTrue("Interrupt did not release the foreground sleep",
                    output.afterInterrupt.await(10, TimeUnit.SECONDS));
            assertEquals("Interrupt ended the shell", 1L, output.exited.getCount());
            assertTrue("Shell is no longer open", session.isOpen());
        } finally {
            AppExecutors.io().submit(session::close).get(5, TimeUnit.SECONDS);
            assertTrue("Closed PTY did not report exit", output.exited.await(10, TimeUnit.SECONDS));
        }
    }

    private static void prepareRootfs(Context context) throws Exception {
        if (CortexRuntime.isRootfsInstalled(context)) return;
        boolean install = Boolean.parseBoolean(InstrumentationRegistry.getArguments()
                .getString("installCortexRootfs", "false"));
        assumeTrue("No installed isolated rootfs; set installCortexRootfs=true to install", install);
        assertTrue("Rootfs installation requires the isolated package",
                context.getPackageName().endsWith(".editorregression"));
        CortexRootfsManager manager = CortexRootfsManager.shared();
        CountDownLatch complete = new CountDownLatch(1);
        AtomicReference<CortexRootfsManager.Status> latest = new AtomicReference<>();
        CortexRootfsManager.Listener listener = status -> {
            latest.set(status);
            if (status.phase == CortexRootfsManager.Phase.READY
                    || status.phase == CortexRootfsManager.Phase.FAILED) complete.countDown();
        };
        try {
            manager.install(context, listener);
            boolean completed = complete.await(4, TimeUnit.MINUTES);
            CortexRootfsManager.Status status = latest.get();
            String detail = status == null ? "no status" : status.phase + ": " + status.detail;
            if (!completed) manager.cancel();
            assertTrue("Requested rootfs installation timed out: " + detail, completed);
            assertNotNull("Requested rootfs installation returned no status", status);
            assertEquals("Requested rootfs installation failed: " + detail,
                    CortexRootfsManager.Phase.READY, status.phase);
            assertTrue("Rootfs installation reported READY without an installed rootfs",
                    CortexRuntime.isRootfsInstalled(context));
        } finally {
            manager.clearListener(listener);
        }
    }

    private static void write(CortexPtySession session, String text) throws Exception {
        assertTrue("PTY input failed", AppExecutors.io().submit(() -> session.write(text))
                .get(5, TimeUnit.SECONDS));
    }

    private static final class Output implements CortexPtySession.Listener {
        final CountDownLatch ready = new CountDownLatch(1);
        final CountDownLatch sleeping = new CountDownLatch(1);
        final CountDownLatch finished = new CountDownLatch(1);
        final CountDownLatch afterInterrupt = new CountDownLatch(1);
        final CountDownLatch exited = new CountDownLatch(1);
        private final StringBuilder text = new StringBuilder();

        @Override public synchronized void onOutput(String chunk) {
            text.append(chunk);
            signal("MPPTY_READY", ready);
            signal("MPPTY_SLEEPING", sleeping);
            signal("MPPTY_FINISHED", finished);
            signal("MPPTY_AFTER_INTERRUPT", afterInterrupt);
            if (text.length() > 8192) text.delete(0, text.length() - 1024);
        }

        private void signal(String marker, CountDownLatch latch) {
            if (text.indexOf(marker) >= 0) latch.countDown();
        }

        @Override public void onExit(int code) { exited.countDown(); }
    }
}
