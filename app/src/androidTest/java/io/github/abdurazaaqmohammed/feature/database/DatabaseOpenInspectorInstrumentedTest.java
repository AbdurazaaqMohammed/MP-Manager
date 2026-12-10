package io.github.abdurazaaqmohammed.feature.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;

/**
 * DatabaseOpen inspector/message dialogs (§8.152, #162 smallest surface):
 * shared BaseDialog construction + DialogUtil responsive actions. A
 * DuckDB-signature fixture routes {@code openFile} to the inspector (title,
 * format label/description, path, read-only line; OK ≥48dp; OK dismisses),
 * and a null readable routes to the cannot-open message dialog.
 */
@SdkSuppress(minSdkVersion = 29)
public class DatabaseOpenInspectorInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;
    private File fixture;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixture = new File(context.getCacheDir(), "inspector-fixture.duckdb");
        if (fixture.exists()) fixture.delete();
        byte[] bytes = new byte[128];
        bytes[0] = 'D';
        bytes[1] = 'U';
        bytes[2] = 'C';
        bytes[3] = 'K';
        Files.write(fixture.toPath(), bytes);
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (fixture != null && fixture.exists()) fixture.delete();
    }

    @Test public void inspectorAndErrorDialogsUseSharedConstruction()
            throws Exception {
        String title = context.getString(R.string.database_inspector_title);

        // Inspector: DuckDB detection routes to the read-only inspector.
        instrumentation.runOnMainSync(() ->
                DatabaseOpen.openFile(host, fixture, fixture));
        View dialog = pollDialog(title, 30_000);
        assertNotNull("Inspector dialog shown", dialog);

        TextView message = dialog.findViewById(android.R.id.message);
        assertNotNull("Inspector message present", message);
        String body = message.getText().toString();
        assertTrue("Body names the format: " + body, body.contains("DuckDB"));
        assertTrue("Body includes the path: " + body,
                body.contains(fixture.getAbsolutePath()));
        assertTrue("Body includes the read-only line: " + body,
                body.contains(context.getString(R.string.database_read_only_format)));

        int min48 = Math.round(48 * host.getResources().getDisplayMetrics().density);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        int okHeight = 0;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Integer> current = new AtomicReference<>(0);
            instrumentation.runOnMainSync(() -> {
                View ok = dialog.findViewById(android.R.id.button1);
                if (ok != null) current.set(ok.getHeight());
            });
            okHeight = current.get();
            if (okHeight >= min48) break;
            Thread.sleep(200);
        }
        assertTrue("OK action height >= 48dp: " + okHeight, okHeight >= min48);

        clickOk(dialog);
        assertTrue("Inspector dismissed on OK",
                pollDialog(title, 3_000) == null);

        // Error branch: null readable shows the cannot-open message dialog.
        instrumentation.runOnMainSync(() ->
                DatabaseOpen.openFile(host, null, null));
        View errorDialog = pollDialog(title, 30_000);
        assertNotNull("Cannot-open dialog shown", errorDialog);
        TextView errorMessage = errorDialog.findViewById(android.R.id.message);
        assertNotNull("Cannot-open message present", errorMessage);
        assertEquals("Cannot-open message text",
                context.getString(R.string.cannot_open_item),
                errorMessage.getText().toString());
        clickOk(errorDialog);
        assertTrue("Error dialog dismissed on OK",
                pollDialog(title, 3_000) == null);
    }

    private void clickOk(View dialog) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View ok = dialog.findViewById(android.R.id.button1);
            assertNotNull("OK button present", ok);
            ok.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private static android.app.Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof android.app.Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof android.app.Activity activity ? activity : null;
    }
}
