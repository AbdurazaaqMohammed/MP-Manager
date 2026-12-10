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

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.SigningProfilesDialog;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.util.security.Credential;
import io.github.abdurazaaqmohammed.util.security.SigningKeyStore;

/**
 * Signing-profile manager (§8.71 residue, §8.99): vault reads run off the UI
 * thread; seeded profiles load, Use hands the credential back, and delete
 * refreshes asynchronously. Seeded profiles are removed in teardown.
 */
@SdkSuppress(minSdkVersion = 29)
public class SigningProfilesManagerInstrumentedTest {

    private static final String LABEL_A = "Signing Test Alpha";
    private static final String LABEL_B = "Signing Test Beta";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SigningKeyStore store;
    private File keyFile;
    private ComponentGalleryActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        keyFile = new File(context.getCacheDir(), "signing-manager-test.keystore");
        try (FileOutputStream out = new FileOutputStream(keyFile)) {
            out.write(new byte[]{1, 2, 3});
        }
        store = callOffMain(() -> SigningKeyStore.open(context));
        String path = keyFile.getAbsolutePath();
        callOffMain(() -> store.save(LABEL_A, path, "arena", "secret-a"));
        // Distinct alias: save() dedupes on (keyPath, alias), so a second
        // profile on the same pair would overwrite the first.
        callOffMain(() -> store.save(LABEL_B, path, "arena-b", "secret-b"));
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
        callOffMain(() -> {
            for (Credential entry : store.saved()) {
                if (LABEL_A.equals(entry.label) || LABEL_B.equals(entry.label)) {
                    store.delete(entry.id);
                }
            }
            return null;
        });
        if (keyFile != null && keyFile.exists()) keyFile.delete();
    }

    @Test public void seededProfilesLoadUseAndDeleteRefresh() throws Exception {
        AtomicReference<Credential> chosen = new AtomicReference<>();
        AtomicBoolean closed = new AtomicBoolean(false);
        instrumentation.runOnMainSync(() -> SigningProfilesDialog.show(host, store,
                chosen::set, () -> closed.set(true)));

        View manager = pollDialog(context.getString(R.string.signing_profiles_title), 30_000);
        assertNotNull("Manager dialog shown", manager);
        boolean alphaLoaded = pollLabel(manager, LABEL_A, 15_000);
        assertTrue("Alpha loaded off-thread; dialog texts=" + dumpTexts(manager)
                + ", saved=" + callOffMain(() -> store.saved().stream().map(c -> c.label).toList()),
                alphaLoaded);
        assertTrue("Beta loaded off-thread", pollLabel(manager, LABEL_B, 15_000));

        // Use on alpha hands the credential back and dismisses (closing).
        View alphaRow = findRowWithLabel(manager, LABEL_A);
        assertNotNull("Alpha row present", alphaRow);
        MaterialButton use = findButton(alphaRow, context.getString(R.string.signing_profile_use));
        assertNotNull("Use button present", use);
        instrumentation.runOnMainSync(use::performClick);
        instrumentation.waitForIdleSync();
        assertNotNull("Chosen credential delivered", chosen.get());
        assertEquals(LABEL_A, chosen.get().label);
        assertEquals(keyFile.getAbsolutePath(), SigningKeyStore.keyPathOf(chosen.get()));
        assertNull("Manager dismissed after Use",
                pollDialog(context.getString(R.string.signing_profiles_title), 10_000));
        assertTrue("OnClosed fired", closed.get());

        // Reopen and delete beta; async refresh drops its row.
        closed.set(false);
        instrumentation.runOnMainSync(() -> SigningProfilesDialog.show(host, store,
                chosen::set, () -> closed.set(true)));
        manager = pollDialog(context.getString(R.string.signing_profiles_title), 30_000);
        assertNotNull("Manager re-shown", manager);
        assertTrue("Beta loaded on reopen", pollLabel(manager, LABEL_B, 15_000));
        View betaRow = findRowWithLabel(manager, LABEL_B);
        assertNotNull("Beta row present", betaRow);
        MaterialButton delete = findButton(betaRow,
                context.getString(R.string.signing_profile_delete));
        assertNotNull("Beta delete button present", delete);
        instrumentation.runOnMainSync(delete::performClick);
        View confirm = pollDialog(context.getString(R.string.signing_profile_delete), 15_000);
        assertNotNull("Delete confirmation shown", confirm);
        clickButton(confirm, android.R.id.button1);
        assertTrue("Beta gone after async refresh", pollLabelGone(manager, LABEL_B, 15_000));
        assertTrue("Alpha survives the refresh", labelPresent(manager, LABEL_A));

        clickButton(manager, android.R.id.button2);
        assertNull("Manager dismissed by OK",
                pollDialog(context.getString(R.string.signing_profiles_title), 10_000));
        assertTrue("OnClosed fired on second close", closed.get());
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

    private String dumpTexts(View root) {
        java.util.List<String> texts = new ArrayList<>();
        instrumentation.runOnMainSync(() -> collectTexts(root, texts));
        return texts.toString();
    }

    private static void collectTexts(View view, java.util.List<String> out) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().length() > 0) {
            out.add(textView.getText().toString());
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collectTexts(group.getChildAt(i), out);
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
