package io.github.abdu.util.misc;

import static org.junit.Assert.*;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import androidx.core.content.ContextCompat;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.ui.common.util.BackgroundOperationService;

public class BackgroundOperationServiceInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();

    @Test public void rapidCompletionPromotesBeforeStoppingAndCanRestart() throws Exception {
        Context context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        MainActivity activity = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            for (int i = 0; i < 10; i++) {
                instrumentation.runOnMainSync(() -> {
                    ContextCompat.startForegroundService(context, new Intent(context, BackgroundOperationService.class));
                    BackgroundOperationService.stopIfIdle();
                });
                awaitStopped(context);
            }
            final ProgressManager[] operation = new ProgressManager[1];
            instrumentation.runOnMainSync(() -> operation[0] = new ProgressManager(activity, false)
                    .keepAliveInBackground().setText("Controlled background work").show());
            awaitForeground(context);
            instrumentation.runOnMainSync(operation[0]::dismiss);
            awaitStopped(context);
        } finally {
            instrumentation.runOnMainSync(activity::finish);
        }
    }

    private void awaitStopped(Context context) throws Exception { await(context, false); }
    private void awaitForeground(Context context) throws Exception { await(context, true); }
    private void await(Context context, boolean expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10000;
        do {
            instrumentation.waitForIdleSync();
            final boolean[] foreground = new boolean[1];
            instrumentation.runOnMainSync(() -> {
                android.app.ActivityManager manager = context.getSystemService(android.app.ActivityManager.class);
                for (android.app.ActivityManager.RunningServiceInfo info : manager.getRunningServices(100)) {
                    if (info.service.getClassName().equals(BackgroundOperationService.class.getName())) foreground[0] = info.foreground;
                }
            });
            if (foreground[0] == expected) return;
            SystemClock.sleep(25);
        } while (SystemClock.uptimeMillis() < deadline);
        fail("Unexpected foreground service state: " + expected);
    }
}
