package io.github.abdu.ui.editor.dex.fragment;

import static org.junit.Assert.assertEquals;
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
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdu.ui.editor.dex.fragment.SearchFragment;

/**
 * Dex search-type selector (§8.64 residue, §8.105): the exposed dropdown
 * replaces the platform Spinner in both SearchFragment dialogs, preserves the
 * persisted type seeding, and drives the same option-visibility rules.
 */
@SdkSuppress(minSdkVersion = 29)
public class DexSearchTypeInstrumentedTest {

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
        searchPrefs.edit().putString("search_type", "Integer").commit();
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        dexFile = File.createTempFile("dex-search-type-", ".dex", context.getCacheDir());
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
                                new ArrayList<>(java.util.List.of(dexFile.getPath())))));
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
                .add(android.R.id.content, fragment, "dex-search-type-test")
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
        if (dexFile != null && dexFile.exists()) dexFile.delete();
    }

    @Test public void searchDialogExposedSelectDrivesOptionVisibility() throws Exception {
        invokePrivate("showSearchDialog", new Class<?>[]{boolean.class}, false);
        View dialog = pollDialog(context.getString(android.R.string.search_go), 30_000);
        assertNotNull("Search dialog shown", dialog);
        assertNull("No platform Spinner remains", find(dialog, Spinner.class));

        MaterialAutoCompleteTextView typeInput = findTypeInput(dialog);
        assertNotNull("Exposed select present", typeInput);
        assertEquals("Seeded Integer type selected initially", "Integer",
                typeInput.getText().toString());
        assertEquals("Hex option visible for Integer", View.VISIBLE,
                dialog.findViewById(R.id.cb_hex).getVisibility());
        assertEquals("Match-case hidden for Integer", View.GONE,
                dialog.findViewById(R.id.cb_match_case).getVisibility());

        selectDropdownEntry(typeInput, dialog, 4, "String");
        assertEquals("String", typeInput.getText().toString());
        assertEquals("Hex hidden after switching to String", View.GONE,
                dialog.findViewById(R.id.cb_hex).getVisibility());
        assertEquals("Match-case visible for String", View.VISIBLE,
                dialog.findViewById(R.id.cb_match_case).getVisibility());

        clickButton(dialog, android.R.id.button2);
        assertNull("Search dialog dismissed by Cancel",
                pollDialog(context.getString(android.R.string.search_go), 10_000));
    }

    @Test public void replaceDialogExposedSelectDrivesOptionVisibility() throws Exception {
        setStringField("lastSearchType", "String");
        invokePrivate("showReplaceDialog", new Class<?>[0]);
        View dialog = pollDialog(context.getString(R.string.replace), 30_000);
        assertNotNull("Replace dialog shown", dialog);
        assertNull("No platform Spinner remains", find(dialog, Spinner.class));

        MaterialAutoCompleteTextView typeInput = findTypeInput(dialog);
        assertNotNull("Exposed select present", typeInput);
        assertEquals("String", typeInput.getText().toString());
        assertEquals("Exactly-match visible for String", View.VISIBLE,
                dialog.findViewById(R.id.cb_exactly_match).getVisibility());

        selectDropdownEntry(typeInput, dialog, 0, "Smali");
        assertEquals("Smali", typeInput.getText().toString());
        assertEquals("Exactly-match hidden for Smali", View.GONE,
                dialog.findViewById(R.id.cb_exactly_match).getVisibility());

        clickButton(dialog, android.R.id.button2);
        assertNull("Replace dialog dismissed by Cancel",
                pollDialog(context.getString(R.string.replace), 10_000));
    }

    private void selectDropdownEntry(MaterialAutoCompleteTextView input, View dialogRoot,
                                     int position, String expectedText) throws Exception {
        instrumentation.runOnMainSync(() -> input.showDropDown());
        instrumentation.waitForIdleSync();
        View popup = pollDropdownPopup(dialogRoot, 15_000);
        assertNotNull("Dropdown popup shown for " + expectedText, popup);
        ListView list = find(popup, ListView.class);
        assertNotNull("Dropdown list present", list);
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(position, null, list), position,
                list.getAdapter().getItemId(position)));
        instrumentation.waitForIdleSync();
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> text.set(input.getText().toString()));
        assertEquals(expectedText, text.get());
    }

    private View pollDropdownPopup(View dialogRoot, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == dialogRoot || ownerActivity(root) != activity) continue;
                if (find(root, ListView.class) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private MaterialAutoCompleteTextView findTypeInput(View dialog) {
        // The find field is also inflated as a MaterialAutoCompleteTextView by
        // the Material inflater, so scope the search to the type container.
        View container = dialog.findViewById(R.id.spinner_search_type_container);
        return container == null ? null : find(container, MaterialAutoCompleteTextView.class);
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

    private void setStringField(String name, String value) throws Exception {
        Field field = SearchFragment.class.getDeclaredField(name);
        field.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                field.set(fragment, value);
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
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
