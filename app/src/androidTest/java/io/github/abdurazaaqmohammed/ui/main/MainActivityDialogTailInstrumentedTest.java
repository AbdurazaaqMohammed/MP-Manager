package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;

/**
 * MainActivity dialog tail (Wave B): the Shizuku guide prompt and the
 * recycle-bin dialogs (list, item actions, empty confirmation) on shared
 * BaseDialog construction with app-font chrome and 48dp actions.
 */
@SdkSuppress(minSdkVersion = 29)
public class MainActivityDialogTailInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File fixtureDir;
    private File seedFile;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "main-dialog-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        fixtureDir = new File(context.getFilesDir(), "main-dialog-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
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
        try {
            if (host == null) RecycleBin.emptyBin(context);
        } catch (Exception ignored) {
        }
        if (fixtureDir != null && fixtureDir.exists()) {
            File[] files = fixtureDir.listFiles();
            if (files != null) for (File file : files) file.delete();
            fixtureDir.delete();
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void shizukuPromptChrome() throws Exception {
        instrumentation.runOnMainSync(() -> invokeShowShizukuGuide());
        View dialog = pollByTitle("Shizuku", 30_000);
        assertNotNull("Shizuku prompt shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "shizuku title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Shizuku message", message);
            assertTrue("Message is one of the guidance strings",
                    message.getText().toString().contains(
                                    host.getString(R.string.shizuku_needed))
                            || message.getText().toString().contains(
                                    host.getString(R.string.shizuku_not_running_hint)));
            assertAppFont(message, "shizuku message");
            TextView positive = dialog.findViewById(android.R.id.button1);
            String label = positive.getText().toString();
            assertTrue("Positive label is a Shizuku action: " + label,
                    label.equals(host.getString(R.string.shizuku_install))
                            || label.equals(host.getString(R.string.shizuku_open))
                            || label.equals(host.getString(R.string.shizuku_grant)));
            assertAppFont(positive, "shizuku positive");
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertAppFont(cancel, "shizuku cancel");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);
        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    @Test public void recycleBinFlow() throws Exception {
        seedFile = new File(fixtureDir, "seed.txt");
        Files.write(seedFile.toPath(), "recycle me".getBytes(StandardCharsets.UTF_8));
        boolean[] moved = {false};
        instrumentation.runOnMainSync(() -> moved[0] = RecycleBin.moveToBin(host, seedFile));
        assertTrue("Seed moved to recycle bin", moved[0]);
        pollUntil(() -> !RecycleBin.entries(host).isEmpty(), "Bin entry visible");

        // Item dialog: cancel keeps the entry.
        showBinDialog();
        View list = pollByTitlePrefix(host.getString(R.string.recycle_bin), 30_000);
        assertNotNull("Recycle list dialog shown", list);
        clickListItemContaining(list, "seed.txt");
        View item = pollByTitle("seed.txt", 30_000);
        assertNotNull("Recycle item dialog shown", item);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(item.findViewById(androidx.appcompat.R.id.alertTitle), "item title");
            TextView restore = findButtonText(item, host.getString(R.string.restore));
            assertNotNull("Restore action present", restore);
            assertAppFont(restore, "restore action");
        });
        assertButton48(item, android.R.id.button2);
        clickButton(item, android.R.id.button2);
        awaitDetached(item);
        assertFalse("Bin still has the entry after cancel",
                RecycleBin.entries(host).isEmpty());

        // Empty-bin confirm: cancel keeps, confirm empties.
        showBinDialog();
        View list2 = pollByTitlePrefix(host.getString(R.string.recycle_bin), 30_000);
        assertNotNull("Recycle list dialog reshown", list2);
        clickButton(list2, android.R.id.button3);
        View confirm = pollByTitle(host.getString(R.string.empty_recycle_bin), 30_000);
        assertNotNull("Empty-bin confirmation shown", confirm);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(confirm.findViewById(androidx.appcompat.R.id.alertTitle),
                    "empty-bin title");
            assertAppFont(confirm.findViewById(android.R.id.message), "empty-bin message");
            TextView delete = confirm.findViewById(android.R.id.button1);
            assertEquals(host.getString(R.string.delete), delete.getText().toString());
            assertAppFont(delete, "empty-bin delete");
        });
        assertButton48(confirm, android.R.id.button1);
        assertButton48(confirm, android.R.id.button2);
        clickButton(confirm, android.R.id.button2);
        awaitDetached(confirm);
        assertFalse("Cancel keeps the bin entry", RecycleBin.entries(host).isEmpty());

        showBinDialog();
        View list3 = pollByTitlePrefix(host.getString(R.string.recycle_bin), 30_000);
        assertNotNull("Recycle list dialog reshown again", list3);
        clickButton(list3, android.R.id.button3);
        View confirm2 = pollByTitle(host.getString(R.string.empty_recycle_bin), 30_000);
        assertNotNull("Empty-bin confirmation reshown", confirm2);
        clickButton(confirm2, android.R.id.button1);
        awaitDetached(confirm2);
        pollUntil(() -> RecycleBin.entries(host).isEmpty(), "Bin emptied");

        // Empty state dialog.
        showBinDialog();
        View empty = pollByTitle(host.getString(R.string.recycle_bin), 30_000);
        assertNotNull("Empty recycle dialog shown", empty);
        instrumentation.runOnMainSync(() -> {
            TextView message = empty.findViewById(android.R.id.message);
            assertNotNull("Empty message", message);
            assertEquals(host.getString(R.string.recycle_bin_empty),
                    String.valueOf(message.getText()));
            assertAppFont(message, "empty message");
        });
        clickButton(empty, android.R.id.button1);
        awaitDetached(empty);
    }

    private void invokeShowShizukuGuide() {
        try {
            Method method = MainActivity.class.getDeclaredMethod(
                    "showShizukuGuideOnce", File.class, boolean.class);
            method.setAccessible(true);
            method.invoke(host, new File("/sdcard"), false);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void showBinDialog() {
        try {
            Method method = MainActivity.class.getDeclaredMethod("showRecycleBinDialog");
            method.setAccessible(true);
            instrumentation.runOnMainSync(() -> {
                try {
                    method.invoke(host);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        instrumentation.waitForIdleSync();
    }

    private void clickListItemContaining(View dialog, String needle) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = all(dialog, ListView.class).get(0);
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                for (TextView text : all(row, TextView.class)) {
                    if (text.getText() != null && text.getText().toString().contains(needle)) {
                        assertTrue(list.performItemClick(row, i, list.getAdapter().getItemId(i)));
                        return;
                    }
                }
            }
            throw new AssertionError("List item not found containing: " + needle);
        });
        instrumentation.waitForIdleSync();
    }

    private TextView findButtonText(View dialog, String text) {
        for (TextView candidate : all(dialog, TextView.class)) {
            if (text.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        return pollDialog(title, timeoutMs, false);
    }

    private View pollByTitlePrefix(String prefix, long timeoutMs) throws InterruptedException {
        return pollDialog(prefix, timeoutMs, true);
    }

    private View pollDialog(String title, long timeoutMs, boolean prefix)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                String text = candidate.getText().toString();
                if (prefix ? text.startsWith(title) : title.contentEquals(text)) return root;
            }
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
        assertFalse("Dialog dismissed", attached[0]);
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertButton48(View dialog, int id) throws Exception {
        pollUntil(() -> {
            View button = dialog.findViewById(id);
            return button != null && button.getHeight() >= dp(48) && isAppFont((TextView) button);
        }, "Button keeps 48dp + app font: " + id);
    }

    private boolean isAppFont(TextView view) {
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        if (font == null || view == null) return false;
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        return android.graphics.Typeface.create(font, style).equals(actual);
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

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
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
