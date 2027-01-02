package io.github.abdu.ui.system.linux;

import static org.junit.Assert.*;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import io.github.abdu.ui.system.linux.TerminalSessionService;

public class TerminalSessionServiceInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();

    @Test public void rejectedStartCanRetry() {
        Context context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        Context rejected = new ContextWrapper(context) {
            @Override public ComponentName startForegroundService(Intent service) {
                throw new IllegalStateException("controlled rejection");
            }
            @Override public ComponentName startService(Intent service) {
                throw new IllegalStateException("controlled rejection");
            }
        };
        try {
            instrumentation.runOnMainSync(() -> {
                TerminalSessionService.acquire(rejected);
                assertFalse((boolean) state("requested"));
                TerminalSessionService.acquire(context);
            });
            awaitActive(true);
        } finally {
            instrumentation.runOnMainSync(() -> TerminalSessionService.release(context));
            awaitActive(false);
        }
    }

    @Test public void rapidReleasePromotesAndStopsThenRestarts() {
        Context context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        try {
            instrumentation.runOnMainSync(() -> {
                TerminalSessionService.acquire(context);
                TerminalSessionService.release(context);
            });
            instrumentation.waitForIdleSync();
            awaitActive(false);
            instrumentation.runOnMainSync(() -> TerminalSessionService.acquire(context));
            awaitActive(true);
        } finally {
            instrumentation.runOnMainSync(() -> TerminalSessionService.release(context));
            awaitActive(false);
        }
    }

    private void awaitActive(boolean expected) {
        long deadline = SystemClock.uptimeMillis() + 10000;
        AtomicReference<Boolean> found = new AtomicReference<>(false);
        do {
            instrumentation.runOnMainSync(() -> {
                android.app.ActivityManager manager = (android.app.ActivityManager)
                        instrumentation.getTargetContext().getSystemService(Context.ACTIVITY_SERVICE);
                boolean foreground = false;
                for (android.app.ActivityManager.RunningServiceInfo info : manager.getRunningServices(100)) {
                    if (info.service.getClassName().equals(TerminalSessionService.class.getName())) {
                        foreground = info.foreground;
                        break;
                    }
                }
                found.set(expected ? state("active") != null && foreground : state("active") != null || foreground);
            });
            if (found.get() == expected) return;
            SystemClock.sleep(20);
        } while (SystemClock.uptimeMillis() < deadline);
        assertEquals("Unexpected service state", expected, found.get());
    }

    private static Object state(String name) {
        try {
            Field field = TerminalSessionService.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
