package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordsDialog;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.util.archive.ArchivePasswordStore;
import io.github.abdurazaaqmohammed.util.security.Credential;

/**
 * Archive-password manager (§8.74/§8.97): vault reads run off the UI thread;
 * seeded entries load, delete refreshes asynchronously, and add round-trips
 * through the manager. Seeded credentials are removed in teardown.
 */
@SdkSuppress(minSdkVersion = 29)
public class ArchivePasswordsManagerInstrumentedTest {

    private static final String LABEL_A = "Manager Test Alpha";
    private static final String LABEL_B = "Manager Test Beta";
    private static final String LABEL_ADDED = "Manager Test Added";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ArchivePasswordStore store;
    private final List<String> seededIds = new ArrayList<>();
    private ComponentGalleryActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        store = callOffMain(() -> ArchivePasswordStore.open(context));
        seededIds.add(callOffMain(() -> store.remember(LABEL_A, "secret-a", "").id));
        seededIds.add(callOffMain(() -> store.remember(LABEL_B, "secret-b", "").id));
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        if (host != null) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        // Remove everything this test added (seeded plus UI-added entries).
        callOffMain(() -> {
            for (Credential entry : store.saved()) {
                if (LABEL_A.equals(entry.label) || LABEL_B.equals(entry.label)
                        || LABEL_ADDED.equals(entry.label)) {
                    store.forget(entry.id);
                }
            }
            return null;
        });
    }

    @Test public void seededEntriesLoadDeleteAndAddRefresh() throws Exception {
        instrumentation.runOnMainSync(() -> ArchivePasswordsDialog.show(host));
        View manager = pollDialog(context.getString(R.string.archive_saved_passwords), 30_000);
        assertNotNull("Manager dialog shown", manager);
        assertTrue("Seeded alpha loaded off-thread", pollLabel(manager, LABEL_A, 15_000));
        assertTrue("Seeded beta loaded off-thread", pollLabel(manager, LABEL_B, 15_000));

        // Delete alpha through its row action + confirmation; the async
        // refresh must drop the row.
        View alphaRow = findRowWithLabel(manager, LABEL_A);
        assertNotNull("Alpha row present", alphaRow);
        MaterialButton delete = findButton(alphaRow, context.getString(R.string.archive_password_delete));
        assertNotNull("Alpha delete button present", delete);
        instrumentation.runOnMainSync(delete::performClick);
        View confirm = pollDialog(context.getString(R.string.archive_password_delete_title), 15_000);
        assertNotNull("Delete confirmation shown", confirm);
        clickButton(confirm, android.R.id.button1);
        assertTrue("Alpha row gone after async refresh",
                pollLabelGone(manager, LABEL_A, 15_000));
        assertTrue("Beta survives the refresh", labelPresent(manager, LABEL_B));

        // Add a new entry through the manager's own dialog.
        MaterialButton add = findButton(manager, context.getString(R.string.archive_password_add));
        assertNotNull("Add button present", add);
        instrumentation.runOnMainSync(add::performClick);
        View addDialog = pollDialog(context.getString(R.string.archive_password_add), 15_000);
        assertNotNull("Add dialog shown", addDialog);
        List<TextInputLayout> fields = findAll(addDialog, TextInputLayout.class);
        assertEquals(3, fields.size());
        instrumentation.runOnMainSync(() -> {
            fields.get(0).getEditText().setText(LABEL_ADDED);
            fields.get(1).getEditText().setText("secret-added");
        });
        clickButton(addDialog, android.R.id.button1);
        assertNull("Add dialog dismissed after save",
                pollDialog(context.getString(R.string.archive_password_add), 10_000));
        assertTrue("Added entry appears after async refresh",
                pollLabel(manager, LABEL_ADDED, 15_000));

        clickButton(manager, android.R.id.button2);
        assertNull("Manager dismissed by OK",
                pollDialog(context.getString(R.string.archive_saved_passwords), 10_000));
    }

    private <T> T callOffMain(Callable<T> task) throws Exception {
        FutureTask<T> future = new FutureTask<>(task);
        Thread thread = new Thread(future, "vault-test-io");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            View found = findDialog(title);
            if (found != null) return found;
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private View findDialog(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host) continue;
            View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (titleView instanceof TextView textView
                    && title.equals(textView.getText().toString())) {
                return root;
            }
        }
        return null;
    }

    private boolean pollLabel(View dialog, String label, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (labelPresent(dialog, label)) return true;
            Thread.sleep(200);
        }
        return labelPresent(dialog, label);
    }

    private boolean pollLabelGone(View dialog, String label, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (!labelPresent(dialog, label)) return true;
            Thread.sleep(200);
        }
        return !labelPresent(dialog, label);
    }

    private boolean labelPresent(View dialog, String label) {
        AtomicReference<Boolean> present = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> present.set(findText(dialog, label) != null));
        return Boolean.TRUE.equals(present.get());
    }

    private View findRowWithLabel(View dialog, String label) {
        TextView labelView = findText(dialog, label);
        return labelView == null ? null : (View) labelView.getParent();
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static MaterialButton findButton(View view, String text) {
        if (view instanceof MaterialButton button && text.contentEquals(button.getText())) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                MaterialButton found = findButton(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> List<T> findAll(View view, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(view, type, out);
        return out;
    }

    private static <T extends View> void collect(View view, Class<T> type, List<T> out) {
        if (type.isInstance(view)) out.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), type, out);
            }
        }
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }
}
