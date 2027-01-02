package io.github.abdu.ui.editor.dex.fragment;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdu.ui.editor.dex.fragment.SearchFragment;

/**
 * SearchFragment feedback routing: every former `Extensions.showMessage`
 * site in the search/replace dialogs now routes through `MpFeedback`
 * helpers. DexEditorActivity has no bottom bar, so presentation falls
 * back to a Toast (or a Snackbar above a visible IME); legs assert the
 * observable contracts — both helper overloads completing with the
 * activity alive, and validation failures keeping their dialog open.
 */
@SdkSuppress(minSdkVersion = 29)
public class SearchFragmentFeedbackInstrumentedTest {

    private static final String MARKER = "probe-search-fragment-marker";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private SearchFragment fragment;
    private File dexFile;
    private SharedPreferences prefs;
    private SharedPreferences searchPrefs;
    private Map<String, ?> prefsBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        searchPrefs = context.getSharedPreferences("search_prefs", Context.MODE_PRIVATE);
        searchPrefs.edit().clear().putString("search_type", "Integer").commit();
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        dexFile = File.createTempFile("dex-search-feedback-", ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(dexFile);
        try {
            new DexPool(Opcodes.getDefault()).writeTo(store);
        } finally {
            store.close();
        }

        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                DexEditorActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> main.startActivity(
                new Intent(main, DexEditorActivity.class)
                        .putExtra("path", dexFile.getPath())
                        .putStringArrayListExtra("SelectedDexFiles",
                                new ArrayList<>(List.of(dexFile.getPath())))));
        Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("DexEditorActivity launched", opened);
        activity = (DexEditorActivity) opened;

        long deadline = SystemClock.uptimeMillis() + 20_000;
        while ((activity.classTree == null
                || !activity.getLifecycle().getCurrentState()
                        .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
                && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertNotNull("Class tree loaded", activity.classTree);

        fragment = new SearchFragment();
        instrumentation.runOnMainSync(() -> activity.getSupportFragmentManager()
                .beginTransaction()
                .add(android.R.id.content, fragment, "dex-search-feedback-test")
                .commitNow());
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
        if (searchPrefs != null) searchPrefs.edit().clear().commit();
        if (dexFile != null && dexFile.exists()) dexFile.delete();
    }

    @Test public void feedbackHelpersComplete() throws Exception {
        Method byText = SearchFragment.class.getDeclaredMethod("feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = SearchFragment.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(fragment, MARKER);
                byRes.invoke(fragment, R.string.dex_search_find_empty);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !activity.isDestroyed());
        assertTrue("Fragment still added", fragment.isAdded());
    }

    @Test public void replaceDialogEmptyFindStaysOpen() throws Exception {
        invokePrivate("showReplaceDialog");
        View dialog = pollDialog(context.getString(R.string.replace), 30_000);
        assertNotNull("Replace dialog shown", dialog);

        instrumentation.runOnMainSync(() -> {
            TextView find = dialog.findViewById(R.id.et_find);
            assertNotNull("Find field present", find);
            find.setText("");
        });
        instrumentation.runOnMainSync(() -> dialog.findViewById(android.R.id.button1).performClick());
        instrumentation.waitForIdleSync();
        Thread.sleep(400);
        assertNotNull("Replace dialog stays open after empty-find feedback",
                pollDialog(context.getString(R.string.replace), 5_000));
        assertTrue("Activity still alive", !activity.isDestroyed());

        clickButton(dialog, android.R.id.button2);
        assertNull("Replace dialog dismissed by Cancel",
                pollDialog(context.getString(R.string.replace), 10_000));
    }

    @Test public void searchDialogInvalidIntegerStaysOpen() throws Exception {
        invokePrivate("showSearchDialog", new Class<?>[]{boolean.class}, false);
        View dialog = pollDialog(context.getString(android.R.string.search_go), 30_000);
        assertNotNull("Search dialog shown", dialog);

        instrumentation.runOnMainSync(() -> {
            TextView find = dialog.findViewById(R.id.et_find);
            assertNotNull("Find field present", find);
            find.setText("not-a-number");
        });
        instrumentation.runOnMainSync(() -> dialog.findViewById(android.R.id.button1).performClick());
        instrumentation.waitForIdleSync();
        Thread.sleep(400);
        assertNotNull("Search dialog stays open after value-format feedback",
                pollDialog(context.getString(android.R.string.search_go), 5_000));
        assertTrue("Activity still alive", !activity.isDestroyed());

        clickButton(dialog, android.R.id.button2);
        assertNull("Search dialog dismissed by Cancel",
                pollDialog(context.getString(android.R.string.search_go), 10_000));
    }

    private void invokePrivate(String method, Class<?>[] types, Object... args)
            throws Exception {
        Method m = SearchFragment.class.getDeclaredMethod(method, types);
        m.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                m.invoke(fragment, args);
            } catch (Exception e) {
                throw new AssertionError(method + " invocation failed", e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void invokePrivate(String method) throws Exception {
        invokePrivate(method, new Class<?>[0]);
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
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
