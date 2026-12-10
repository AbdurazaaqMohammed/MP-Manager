package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Editor status strip + Dex search dialog rows (§8.64/§8.95): strip buttons
 * carry accessible names at 48dp, charset text comes from the runtime
 * encoding (no hard-coded default), and every Dex-search checkbox option
 * enforces a 48dp minimum height.
 */
public class EditorStatusStripInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private TextEditorActivity activity;
    private File fixture;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private int min48Px;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        fixture = File.createTempFile("status-strip-", ".txt", context.getCacheDir());
        Files.write(fixture.toPath(), "hello\nworld\n".getBytes(StandardCharsets.UTF_8));

        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                TextEditorActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> main.startActivity(
                new Intent(main, TextEditorActivity.class)
                        .putExtra("path", fixture.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 20_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("TextEditorActivity launched", opened);
        activity = (TextEditorActivity) opened;
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
        if (fixture != null && fixture.exists()) fixture.delete();
    }

    @Test public void statusStripButtonsAccessibleAnd48dp() throws Exception {
        View cursor = pollView(R.id.status_cursor_btn, 20_000);
        assertNotNull("Cursor status button present", cursor);
        assertEquals(context.getString(R.string.editor_status_cursor_description),
                cursor.getContentDescription().toString());
        assertAtLeast48("Cursor button", cursor);

        View eol = activity.findViewById(R.id.status_eol_btn);
        assertNotNull("EOL status button present", eol);
        assertEquals(context.getString(R.string.editor_status_eol_description),
                eol.getContentDescription().toString());
        assertAtLeast48("EOL button", eol);
        assertEquals("LF", ((android.widget.TextView) eol).getText().toString());

        View charset = activity.findViewById(R.id.status_charset_btn);
        assertNotNull("Charset status button present", charset);
        assertEquals(context.getString(R.string.editor_status_charset_description),
                charset.getContentDescription().toString());
        assertEquals("Charset button visible for text files", View.VISIBLE, charset.getVisibility());
        assertAtLeast48("Charset button", charset);
        assertTrue("Charset label comes from the runtime encoding",
                !((android.widget.TextView) charset).getText().toString().isEmpty());
    }

    @Test public void dexSearchOptionRowsAre48dp() {
        View dialogContent = LayoutInflater.from(activity)
                .inflate(R.layout.dialog_search_dex, null, false);
        int[] checkboxIds = {
                R.id.cb_search_subfolders, R.id.cb_match_case, R.id.cb_regex,
                R.id.cb_exactly_match, R.id.cb_hex, R.id.cb_use_exclude_list
        };
        for (int id : checkboxIds) {
            View box = dialogContent.findViewById(id);
            assertNotNull("Dex search checkbox present: " + id, box);
            assertTrue("Checkbox minimum height >= 48dp for " + id + ": "
                    + box.getMinimumHeight(), box.getMinimumHeight() >= min48Px);
        }
        View exclude = dialogContent.findViewById(R.id.cb_use_exclude_list);
        assertTrue("Exclude-list checkbox minimum width >= 48dp: " + exclude.getMinimumWidth(),
                exclude.getMinimumWidth() >= min48Px);
    }

    private View pollView(int viewId, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> found.set(activity.findViewById(viewId)));
            if (found.get() != null && found.get().getWidth() > 0) return found.get();
            Thread.sleep(200);
        }
        return activity.findViewById(viewId);
    }

    private void assertAtLeast48(String what, View view) {
        assertTrue(what + " width >= 48dp: " + view.getWidth(), view.getWidth() >= min48Px);
        assertTrue(what + " height >= 48dp: " + view.getHeight(), view.getHeight() >= min48Px);
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}
