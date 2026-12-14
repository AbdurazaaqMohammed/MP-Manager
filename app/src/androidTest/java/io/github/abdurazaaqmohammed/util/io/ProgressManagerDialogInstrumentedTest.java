package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * ProgressManager dialogs (shared infra): builder-context construction of
 * the live progress dialog with app fonts and 48dp buttons, the cancel
 * confirmation chrome, and the double-back cancel contract. Feedback
 * routing itself (Toast fallback with no page anchor) is not asserted —
 * the observable contracts are the cancel state transitions.
 */
@SdkSuppress(minSdkVersion = 29)
public class ProgressManagerDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;
    private ProgressManager progress;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so MainActivity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "progress-manager-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        dismissProgress();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void progressDialogChromeAndBuilderContext() throws Exception {
        View root = showProgress("probe-title");
        instrumentation.runOnMainSync(() -> {
            TextView title = root.findViewById(R.id.dialogTitle);
            assertNotNull("Progress title present", title);
            assertTrue("Progress body built under the dialog builder context",
                    title.getContext() != host);
            assertAppFont(title, "progress title");
            assertAppFont(root.findViewById(R.id.operationLabel), "operation label");
            assertAppFont(root.findViewById(R.id.currentFile), "current file");
            assertAppFont(root.findViewById(R.id.hideButton), "hide button");
            assertAppFont(root.findViewById(R.id.pauseButton), "pause button");
            assertAppFont(root.findViewById(R.id.cancelButton), "cancel button");
            assertEquals("Controllable operation shows its controls", View.VISIBLE,
                    root.findViewById(R.id.controlRow).getVisibility());
        });
        pollUntil(() -> {
            View hide = root.findViewById(R.id.hideButton);
            View pause = root.findViewById(R.id.pauseButton);
            View cancel = root.findViewById(R.id.cancelButton);
            return hide != null && pause != null && cancel != null
                    && hide.isLaidOut() && pause.isLaidOut() && cancel.isLaidOut()
                    && hide.getHeight() >= dp48() && pause.getHeight() >= dp48()
                    && cancel.getHeight() >= dp48();
        }, "Progress buttons at least 48dp");
    }

    @Test public void confirmCancelKeepWaitingAndCancel() throws Exception {
        View root = showProgress("probe-confirm");
        View cancelButton = root.findViewById(R.id.cancelButton);
        instrumentation.runOnMainSync(() -> assertTrue("Cancel button click handled",
                cancelButton.performClick()));

        View confirm = pollByTitle(context.getString(R.string.progress_cancel_confirm), 30_000);
        assertNotNull("Cancel confirmation shown", confirm);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(confirm.findViewById(androidx.appcompat.R.id.alertTitle),
                    "confirm title");
            assertAppFont(confirm.findViewById(android.R.id.message), "confirm message");
            assertAppFont(confirm.findViewById(android.R.id.button1), "confirm cancel action");
            assertAppFont(confirm.findViewById(android.R.id.button2), "confirm keep waiting");
        });
        pollUntil(() -> {
            Button positive = confirm.findViewById(android.R.id.button1);
            Button negative = confirm.findViewById(android.R.id.button2);
            return positive != null && negative != null
                    && positive.isLaidOut() && negative.isLaidOut()
                    && positive.getHeight() >= dp48() && negative.getHeight() >= dp48();
        }, "Confirm buttons at least 48dp");

        clickButton(confirm, android.R.id.button2);
        awaitDetached(confirm);
        pollUntil(() -> !isCancelled(), "Keep-waiting leaves the operation running");
        assertTrue("Progress dialog still up after keep-waiting",
                findProgressRoot("probe-confirm") != null);

        instrumentation.runOnMainSync(() -> assertTrue("Cancel button click handled",
                cancelButton.performClick()));
        View confirmAgain = pollByTitle(
                context.getString(R.string.progress_cancel_confirm), 30_000);
        assertNotNull("Cancel confirmation reshown", confirmAgain);
        clickButton(confirmAgain, android.R.id.button1);
        awaitDetached(confirmAgain);
        pollUntil(this::isCancelled, "Confirming cancel cancels the operation");
    }

    @Test public void doubleBackCancels() throws Exception {
        showProgress("probe-back");
        dispatchBack();
        Thread.sleep(600);
        assertFalse("First back only arms the cancel (feedback shown)",
                isCancelledMain());
        assertTrue("Progress dialog survives the first back",
                findProgressRoot("probe-back") != null);

        dispatchBack();
        pollUntil(this::isCancelled, "Second back within the window cancels");
    }

    private View showProgress(String title) throws Exception {
        instrumentation.runOnMainSync(() -> {
            progress = new ProgressManager(host, false);
            progress.setOperation("COPY");
            progress.setText(title);
            progress.setFile("file.bin");
            progress.setControllable(true);
            progress.show();
        });
        pollUntil(() -> findProgressRoot(title) != null, "Progress dialog shown: " + title);
        return findProgressRoot(title);
    }

    private void dispatchBack() throws Exception {
        instrumentation.runOnMainSync(() -> {
            AlertDialog dialog = progress.dialog;
            assertNotNull("Progress dialog present", dialog);
            assertTrue("Progress dialog showing", dialog.isShowing());
            long now = SystemClock.uptimeMillis();
            dialog.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_BACK, 0));
            dialog.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP,
                    KeyEvent.KEYCODE_BACK, 0));
        });
        instrumentation.waitForIdleSync();
    }

    private boolean isCancelled() {
        try {
            Field field = ProgressManager.class.getDeclaredField("control");
            field.setAccessible(true);
            return ((TransferControl) field.get(progress)).isCancelled();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private boolean isCancelledMain() throws Exception {
        boolean[] cancelled = {false};
        instrumentation.runOnMainSync(() -> cancelled[0] = isCancelled());
        return cancelled[0];
    }

    private View findProgressRoot(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                    || root == host.getWindow().peekDecorView()) continue;
            TextView titleView = root.findViewById(R.id.dialogTitle);
            if (titleView != null && titleView.getText() != null
                    && title.contentEquals(titleView.getText())) {
                return root;
            }
        }
        return null;
    }

    private void dismissProgress() throws Exception {
        if (progress != null) {
            ProgressManager seeded = progress;
            progress = null;
            instrumentation.runOnMainSync(seeded::dismiss);
            instrumentation.waitForIdleSync();
            pollUntil(() -> ProgressManager.getLiveTasks().isEmpty(),
                    "Seeded operation dismissed");
        }
    }

    private int dp48() {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            if (timeoutMs <= 1) return null;
            Thread.sleep(200);
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Dialog dismissed");
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity act ? act : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
            return out.toString().trim();
        }
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
