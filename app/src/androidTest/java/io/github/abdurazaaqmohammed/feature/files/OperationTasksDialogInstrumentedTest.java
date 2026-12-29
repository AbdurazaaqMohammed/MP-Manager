package io.github.abdurazaaqmohammed.feature.files;
import io.github.abdurazaaqmohammed.ui.files.OperationTasksDialog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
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
import io.github.abdurazaaqmohammed.util.io.ProgressManager;

/**
 * OperationTasksDialog (Wave C): builder-context body with app fonts, a
 * bounded scroll and 48dp rows/targets. The empty leg needs no fixture;
 * the live leg seeds one {@link ProgressManager} (whose own progress dialog
 * is still unmigrated and out of scope here), opens Tasks over it, and
 * clicks the row, which dismisses Tasks and restores the operation dialog
 * after the production 180ms delay.
 */
@SdkSuppress(minSdkVersion = 29)
public class OperationTasksDialogInstrumentedTest {

    private static final String TITLE_MARKER = "task-title-marker";
    private static final String OPERATION_MARKER = "COPY";
    private static final String FILE_MARKER = "file.bin";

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
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "tasks-dialog-font.ttf");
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

    @Test public void emptyStateChrome() throws Exception {
        instrumentation.runOnMainSync(() -> OperationTasksDialog.show(host));
        View dialog = pollByTitle(context.getString(R.string.tasks), 30_000);
        assertNotNull("Tasks dialog shown", dialog);

        TextView empty = findTextContaining(dialog, context.getString(R.string.tasks_empty));
        assertNotNull("Empty state rendered", empty);
        assertAppFontOnMain(empty, "empty state");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "tasks title");
            android.widget.Button ok = dialog.findViewById(android.R.id.button2);
            assertNotNull("OK button present", ok);
            assertAppFont(ok, "OK button");
        });
        pollUntil(() -> {
            android.widget.Button ok = dialog.findViewById(android.R.id.button2);
            return ok != null && ok.isLaidOut() && ok.getHeight() >= dp48();
        }, "OK button at least 48dp");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    @Test public void liveRowRestoresOperation() throws Exception {
        instrumentation.runOnMainSync(() -> {
            progress = new ProgressManager(host, false);
            progress.setOperation(OPERATION_MARKER);
            progress.setText(TITLE_MARKER);
            progress.setFile(FILE_MARKER);
            progress.show();
        });
        try {
            pollUntil(() -> !ProgressManager.getLiveTasks().isEmpty(),
                    "Seeded operation is live");
            pollUntil(() -> findProgressTitle() != null, "Progress dialog shown");
            assertNotNull("Progress dialog title rendered", findProgressTitle());

            instrumentation.runOnMainSync(() -> OperationTasksDialog.show(host));
            View dialog = pollByTitle(context.getString(R.string.tasks), 30_000);
            assertNotNull("Tasks dialog shown", dialog);

            pollUntil(() -> findTextContaining(dialog, TITLE_MARKER) != null
                            && findTextContaining(dialog, OPERATION_MARKER) != null
                            && findTextContaining(dialog, FILE_MARKER) != null
                            && findTextContaining(dialog,
                                    context.getString(R.string.task_status_running)) != null,
                    "Live row rendered with operation/title/file/status");
            instrumentation.runOnMainSync(() -> {
                TextView title = findTextContaining(dialog, TITLE_MARKER);
                assertNotNull("Row title present", title);
                assertAppFont(title, "row title");
                assertAppFont(findTextContaining(dialog, OPERATION_MARKER), "row operation");
                assertAppFont(findTextContaining(dialog, FILE_MARKER), "row file");
                assertAppFont(findTextContaining(dialog,
                        context.getString(R.string.task_status_running)), "row status");
                View row = (View) title.getParent();
                assertNotNull("Row container present", row);
                assertTrue("Row at least 48dp (height=" + row.getHeight() + ")",
                        row.getHeight() >= dp48());
            });

            TextView titleText = findTextContaining(dialog, TITLE_MARKER);
            NestedScrollView scroll = climbScroll(titleText);
            assertNotNull("Bounded scroll body present", scroll);
            NestedScrollView boundedScroll = scroll;
            pollUntil(() -> boundedScroll.getHeight() > 0 && boundedScroll.isLaidOut(),
                    "Tasks body laid out");
            int cap55 = Math.round(
                    context.getResources().getDisplayMetrics().heightPixels * 0.55f);
            instrumentation.runOnMainSync(() ->
                    assertTrue("Scroll body respects the 55% cap (height="
                                    + boundedScroll.getHeight() + ", cap=" + cap55 + ")",
                            boundedScroll.getHeight() <= cap55 + 2));

            instrumentation.runOnMainSync(() -> {
                View row = (View) titleText.getParent();
                assertTrue("Row click handled", row.performClick());
            });
            awaitDetached(dialog);
            pollUntil(() -> findProgressTitle() != null,
                    "Operation progress dialog visible again after row click");
        } finally {
            dismissProgress();
        }
    }

    private int dp48() {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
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

    private TextView findProgressTitle() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                    || root == host.getWindow().peekDecorView()) continue;
            TextView title = root.findViewById(R.id.dialogTitle);
            if (title != null && title.getText() != null
                    && TITLE_MARKER.contentEquals(title.getText())) {
                return title;
            }
        }
        return null;
    }

    private NestedScrollView climbScroll(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor instanceof NestedScrollView found) return found;
            cursor = (View) cursor.getParent();
        }
        return null;
    }

    private void assertAppFontOnMain(TextView view, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertAppFont(view, role));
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

    private TextView findTextContaining(View root, String needle) {
        if (needle == null || needle.isEmpty()) return null;
        for (TextView text : all(root, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) {
                return text;
            }
        }
        return null;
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
