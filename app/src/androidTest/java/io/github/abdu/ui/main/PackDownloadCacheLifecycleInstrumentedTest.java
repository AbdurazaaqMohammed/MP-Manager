package io.github.abdu.ui.main;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import io.github.abdu.ui.main.MainActivity;

public class PackDownloadCacheLifecycleInstrumentedTest {
    private static final byte[] SENTINEL =
            "pack-download-lifecycle-sentinel".getBytes(StandardCharsets.UTF_8);
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final List<File> sentinels = new ArrayList<>();
    private Application application;
    private volatile MainActivity host;
    private MainActivity observed;
    private CountDownLatch destroyed;
    private CountDownLatch replacementResumed;
    private final CountDownLatch launchResumed = new CountDownLatch(1);

    private final Application.ActivityLifecycleCallbacks callbacks =
            new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityCreated(Activity activity, Bundle state) {
                    if (activity instanceof MainActivity) host = (MainActivity) activity;
                }

                @Override public void onActivityResumed(Activity activity) {
                    if (activity instanceof MainActivity) {
                        host = (MainActivity) activity;
                        launchResumed.countDown();
                    }
                    if (replacementResumed != null && activity instanceof MainActivity
                            && activity != observed) {
                        replacementResumed.countDown();
                    }
                }

                @Override public void onActivityDestroyed(Activity activity) {
                    if (activity == observed && destroyed != null) destroyed.countDown();
                }

                @Override public void onActivityStarted(Activity activity) { }
                @Override public void onActivityPaused(Activity activity) { }
                @Override public void onActivityStopped(Activity activity) { }
                @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) { }
            };

    @Before public void setUp() throws Exception {
        Context context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                    "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
                 InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
                byte[] buffer = new byte[4096];
                while (input.read(buffer) != -1) { /* Wait for appops to finish. */ }
            }
            assertTrue("External storage permission is required before launch",
                    Environment.isExternalStorageManager());
        }
        application = (Application) context.getApplicationContext();
        instrumentation.runOnMainSync(() -> application.registerActivityLifecycleCallbacks(callbacks));
        // Observe resume directly because singleTop can reuse an existing activity.
        context.startActivity(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        assertTrue("MainActivity launch did not resume", launchResumed.await(30, TimeUnit.SECONDS));
        assertHostRunning();
        for (String name : new String[]{"pack-downloads", "cortex-download"}) {
            File directory = new File(context.getCacheDir(), name);
            assertTrue("Cannot create " + directory, directory.isDirectory() || directory.mkdirs());
            File sentinel = File.createTempFile("lifecycle-regression-", ".part", directory);
            sentinels.add(sentinel);
            try (FileOutputStream output = new FileOutputStream(sentinel)) {
                output.write(SENTINEL);
            }
        }
        assertSentinelsIntact();
    }

    @After public void tearDown() throws Exception {
        try {
            if (host != null) {
                MainActivity last = host;
                instrumentation.runOnMainSync(() -> {
                    observed = last;
                    destroyed = new CountDownLatch(last.isDestroyed() ? 0 : 1);
                    replacementResumed = null;
                    if (!last.isDestroyed()) last.finish();
                });
                assertTrue("Cleanup activity was not destroyed", destroyed.await(30, TimeUnit.SECONDS));
            }
        } finally {
            if (application != null) {
                instrumentation.runOnMainSync(() ->
                        application.unregisterActivityLifecycleCallbacks(callbacks));
            }
            for (File sentinel : sentinels) {
                assertTrue("Cannot remove test sentinel " + sentinel,
                        !sentinel.exists() || sentinel.delete());
            }
        }
    }

    @Test public void recreateKeepsPackAndCortexDownloadFiles() throws Exception {
        MainActivity original = host;
        instrumentation.runOnMainSync(() -> {
            observed = original;
            destroyed = new CountDownLatch(1);
            replacementResumed = new CountDownLatch(1);
            original.recreate();
        });
        assertTrue("Original activity was not destroyed", destroyed.await(30, TimeUnit.SECONDS));
        assertTrue("Replacement activity did not resume", replacementResumed.await(30, TimeUnit.SECONDS));
        assertHostRunning();
        assertNotSame("Recreation kept the original activity", original, host);
        assertSentinelsIntact();
    }

    @Test public void finishKeepsPackAndCortexDownloadFiles() throws Exception {
        MainActivity original = host;
        instrumentation.runOnMainSync(() -> {
            observed = original;
            destroyed = new CountDownLatch(1);
            original.finish();
        });
        assertTrue("Finished activity was not destroyed", destroyed.await(30, TimeUnit.SECONDS));
        assertSentinelsIntact();
    }

    private void assertHostRunning() {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Resumed MainActivity is unavailable", host != null
                    && !host.isFinishing() && !host.isDestroyed());
        });
    }

    private void assertSentinelsIntact() throws Exception {
        assertEquals(2, sentinels.size());
        for (File sentinel : sentinels) {
            assertTrue("Lifecycle cleanup removed " + sentinel, sentinel.isFile());
            byte[] actual = new byte[SENTINEL.length];
            try (DataInputStream input = new DataInputStream(new FileInputStream(sentinel))) {
                input.readFully(actual);
                assertEquals("Lifecycle cleanup changed sentinel size", -1, input.read());
            }
            assertArrayEquals("Lifecycle cleanup changed " + sentinel, SENTINEL, actual);
        }
    }
}
