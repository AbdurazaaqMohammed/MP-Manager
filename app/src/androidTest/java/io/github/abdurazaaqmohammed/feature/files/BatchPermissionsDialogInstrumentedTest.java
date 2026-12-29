package io.github.abdurazaaqmohammed.feature.files;
import io.github.abdurazaaqmohammed.ui.files.BatchPermissionsDialog;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;

/**
 * BatchPermissionsDialog elevated-channel gate (§8.149): the dialog's shared
 * construction (BaseDialog/MpFields/DialogUtil, builder context, keep-open
 * validation) is only reachable with a Root/Shizuku channel, which this
 * emulator lacks (Magisk {@code su} denies the app UID) — so the reachable
 * branch is pinned instead: an empty selection is a silent no-op, and a
 * non-empty selection without a channel shows the {@code tool_requires_root}
 * feedback with no dialog and no success callback. The dialog UI/validation
 * branches require a rooted fixture and remain unexercised (recorded in
 * §8.149); command building/validation is JVM-covered by
 * {@code BatchPrivilegeFileOpsTest}.
 */
@SdkSuppress(minSdkVersion = 29)
public class BatchPermissionsDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;
    private File fixtureDir;
    private String firstPath;
    private String secondPath;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixtureDir = new File(context.getCacheDir(), "batch-permissions-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        File first = new File(fixtureDir, "first.txt");
        File second = new File(fixtureDir, "second.txt");
        Files.write(first.toPath(), new byte[]{1});
        Files.write(second.toPath(), new byte[]{2});
        firstPath = first.getAbsolutePath();
        secondPath = second.getAbsolutePath();
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType()
                    == android.view.accessibility.AccessibilityEvent
                            .TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
    }

    @After public void tearDown() {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (fixtureDir != null && fixtureDir.exists()) {
            File[] files = fixtureDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            fixtureDir.delete();
        }
    }

    @Test public void emptySelectionIsSilentAndNoChannelShowsFeedback()
            throws Exception {
        boolean elevated = callOffMain(() ->
                PrivilegeManager.Root.isRootAvailable(context)
                        || PrivilegeManager.Shizuku.ready());
        Assume.assumeFalse("Dialog UI needs a rooted/Shizuku fixture; "
                + "this emulator has no elevated channel", elevated);

        AtomicBoolean success = new AtomicBoolean(false);
        String requiresRoot = context.getString(R.string.tool_requires_root);

        // Empty selection: silent no-op (no message, no dialog, no callback).
        instrumentation.runOnMainSync(() ->
                BatchPermissionsDialog.showBatchChmodChownDialog(
                        host, Collections.emptyList(), () -> success.set(true)));
        Thread.sleep(2_500);
        assertFalse("No requires-root feedback for empty selection",
                toastTexts.contains(requiresRoot));
        assertFalse("No dialog for empty selection", hasTitledDialog());

        // Non-empty selection without a channel: feedback, no dialog.
        instrumentation.runOnMainSync(() ->
                BatchPermissionsDialog.showBatchChmodChownDialog(
                        host, Arrays.asList(firstPath, secondPath),
                        () -> success.set(true)));
        pollToastText(requiresRoot, 15_000);
        Thread.sleep(2_000);
        assertFalse("No dialog without elevated channel", hasTitledDialog());
        assertFalse("Success callback not run without elevated channel",
                success.get());
    }

    // Toast windows are enumerated by neither WindowInspector nor
    // UiAutomation.getWindows() on this API level, but toasts fire
    // TYPE_NOTIFICATION_STATE_CHANGED accessibility events; collect their
    // texts via the UiAutomation event listener instead.
    private final java.util.concurrent.ConcurrentLinkedQueue<String> toastTexts =
            new java.util.concurrent.ConcurrentLinkedQueue<>();

    private void pollToastText(String expected, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (toastTexts.contains(expected)) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Toast text not shown: " + expected
                + "; seen: " + toastTexts);
    }

    private boolean hasTitledDialog() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host) continue;
            View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (titleView instanceof TextView textView
                    && !textView.getText().toString().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static android.app.Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof android.app.Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof android.app.Activity activity ? activity : null;
    }

    private <T> T callOffMain(java.util.concurrent.Callable<T> task) throws Exception {
        FutureTask<T> future = new FutureTask<>(task);
        Thread thread = new Thread(future, "batch-permissions-probe");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
    }
}
