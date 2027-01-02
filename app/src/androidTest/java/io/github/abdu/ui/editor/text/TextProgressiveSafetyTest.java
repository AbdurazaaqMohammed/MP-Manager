package io.github.abdu.ui.editor.text;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdu.domain.editor.text.TextLineRules;
import io.github.abdu.util.misc.TextFileEncoding;

import static org.junit.Assert.*;
import io.github.abdu.ui.editor.text.TextEditorActivity;

/** Hold partial-document flags on the main thread to exercise destructive operation guards. */
public class TextProgressiveSafetyTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();
    private TextEditorActivity activity;
    private File source;
    private File recovery;

    @After public void cleanup() throws Exception {
        if (activity != null) {
            finishAndAwaitDestruction(() -> activity.finish());
        }
        if (recovery != null) recovery.delete();
        if (source != null) {
            source.delete();
            new File(context.getCacheDir(), "text_editor_session_"
                    + Integer.toHexString(source.getAbsolutePath().hashCode()) + ".json").delete();
        }
    }

    private void open() throws Exception {
        source = File.createTempFile("progressive-safety-", ".txt", context.getCacheDir());
        Files.write(source.toPath(), "complete original\n".getBytes("UTF-8"));
        recovery = new File(context.getCacheDir(),
                TextLineRules.defaultInstance.pathToDotNotation(source.getPath()));
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                TextEditorActivity.class.getName(), null, false);
        context.startActivity(new Intent(context, TextEditorActivity.class)
                .putExtra("path", source.getAbsolutePath()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activity = (TextEditorActivity) instrumentation.waitForMonitorWithTimeout(monitor, 15000);
        instrumentation.removeMonitor(monitor);
        assertNotNull(activity);
        long deadline = SystemClock.uptimeMillis() + 15000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> ready.set(tab().loaded && !tab().loading));
            if (ready.get()) return;
            SystemClock.sleep(20);
        }
        fail("Document did not load");
    }

    private TextEditorActivity.EditorTab tab() {
        try {
            Method method = TextEditorActivity.class.getDeclaredMethod("getCurrentTab");
            method.setAccessible(true);
            return (TextEditorActivity.EditorTab) method.invoke(activity);
        } catch (Exception error) {
            throw new AssertionError(error);
        }
    }

    private void finishAndAwaitDestruction(Runnable finishAction) throws Exception {
        TextEditorActivity target = activity;
        CountDownLatch destroyed = new CountDownLatch(1);
        ActivityLifecycleCallback callback = (observed, stage) -> {
            if (observed == target && stage == Stage.DESTROYED) destroyed.countDown();
        };
        instrumentation.runOnMainSync(() ->
                ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback));
        try {
            instrumentation.runOnMainSync(() -> {
                if (target.isDestroyed()) destroyed.countDown();
                else finishAction.run();
            });
            assertTrue("Editor destruction timed out", destroyed.await(15, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> assertTrue(target.isDestroyed()));
        } finally {
            instrumentation.runOnMainSync(() ->
                    ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(callback));
        }
    }

    @Test public void pendingTailRejectsConversionAndBothReloadPaths() throws Exception {
        open();
        instrumentation.runOnMainSync(() -> {
            TextEditorActivity.EditorTab tab = tab();
            TextFileEncoding original = tab.textEncoding;
            int token = tab.loadToken;
            tab.tailLoading = true;
            assertNull(activity.getTextFileEncoding());
            TextFileEncoding destination = new TextFileEncoding("UTF-16LE", true);
            activity.changeTextFileEncoding(destination, false);
            activity.changeTextFileEncoding(destination, true);
            activity.onReloadRequested();
            assertEquals(original, tab.textEncoding);
            assertEquals(token, tab.loadToken);
            assertFalse(tab.modified);
            assertFalse(tab.dirtyHold);
            assertFalse(tab.loading);
            assertTrue(tab.tailLoading);
        });
    }

    @Test public void pendingTailCannotWriteRecovery() throws Exception {
        assertNoPartialRecovery(false);
    }

    @Test public void failedTailCannotWriteRecoveryOrChangeEncoding() throws Exception {
        assertNoPartialRecovery(true);
    }

    private void assertNoPartialRecovery(boolean failed) throws Exception {
        open();
        finishAndAwaitDestruction(() -> {
            TextEditorActivity.EditorTab tab = tab();
            tab.tailLoading = !failed;
            tab.tailIncomplete = failed;
            TextFileEncoding original = tab.textEncoding;
            activity.changeTextFileEncoding(new TextFileEncoding("UTF-16LE", true), false);
            assertEquals(original, tab.textEncoding);
            // Force a dirty partial state to test the recovery guard independently.
            tab.modified = true;
            activity.finish();
        });
        activity = null;
        assertFalse("Partial documents must not create a recovery candidate", recovery.exists());
        assertArrayEquals("complete original\n".getBytes("UTF-8"), Files.readAllBytes(source.toPath()));
    }
}
