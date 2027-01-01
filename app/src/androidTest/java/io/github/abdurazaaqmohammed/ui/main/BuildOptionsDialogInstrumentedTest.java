package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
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
import android.widget.RadioButton;
import android.widget.RadioGroup;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.radiobutton.MaterialRadioButton;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Build Options dialog (§8.62/§8.92): builder-context construction, Material
 * radio buttons with localized labels and preserved tag values, and responsive
 * actions. The build itself is not run (Cancel path only).
 */
@SdkSuppress(minSdkVersion = 29)
public class BuildOptionsDialogInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private File fixtureDir;
    private SharedPreferences prefs;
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
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        fixtureDir = new File(context.getFilesDir(), "build_dialog_fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        try (FileOutputStream out = new FileOutputStream(new File(fixtureDir, "AndroidManifest.xml"))) {
            out.write("<manifest/>".getBytes(StandardCharsets.UTF_8));
        }
        assertTrue(new File(fixtureDir, "smali").isDirectory()
                || new File(fixtureDir, "smali").mkdirs());
        assertTrue(new File(fixtureDir, "res").isDirectory()
                || new File(fixtureDir, "res").mkdirs());

        activity = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (activity != null && !activity.isDestroyed()) {
            instrumentation.runOnMainSync(() -> activity.finish());
            instrumentation.waitForIdleSync();
        }
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
        deleteRecursively(fixtureDir);
    }

    @Test public void buildOptionsRadiosLocalizedAndValued() throws Exception {
        instrumentation.runOnMainSync(() -> activity.showBuildApkDialog(
                fixtureDir, com.reandroid.apkeditor.compile.BuildOptions.TYPE_XML, false));

        View dialog = pollDialog(30_000);
        assertNotNull("Build Options dialog shown", dialog);

        com.google.android.material.textfield.TextInputLayout rgExtract = dialog.findViewById(R.id.extract_native_libs);
        com.google.android.material.textfield.TextInputLayout rgDexLib = dialog.findViewById(R.id.dex_lib);
        assertNotNull("Extract group present", rgExtract);
        assertNotNull("Dex-lib group present", rgDexLib);

        assertOptions(rgExtract,
                new String[]{"manifest", "none", "false", "true"},
                new int[]{R.string.build_extract_default, R.string.build_extract_none,
                        R.string.build_false, R.string.build_true},
                "manifest");
        assertOptions(rgDexLib,
                new String[]{com.reandroid.apkeditor.compile.BuildOptions.DEX_LIB_INTERNAL,
                        com.reandroid.apkeditor.compile.BuildOptions.DEX_LIB_JF},
                new int[]{R.string.build_dex_lib_internal, R.string.build_dex_lib_developer},
                com.reandroid.apkeditor.compile.BuildOptions.DEX_LIB_INTERNAL);

        // XML flag checkboxes are MaterialCheckBoxes.
        assertTrue(dialog.findViewById(R.id.cb_vrd) instanceof MaterialCheckBox);
        assertTrue(dialog.findViewById(R.id.autosign) instanceof MaterialCheckBox);

        // Selecting "None" flows through the preserved tag-value contract.
        AtomicReference<String> valueAfterClick = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            android.widget.AutoCompleteTextView input = (android.widget.AutoCompleteTextView) rgExtract.getEditText();
            input.setText(input.getAdapter().getItem(1).toString(), false);
            input.getOnItemClickListener().onItemClick(null, null, 1, 1);
            valueAfterClick.set(input.getText().toString());
        });
        assertEquals(context.getString(R.string.build_extract_none), valueAfterClick.get());

        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        instrumentation.waitForIdleSync();
        assertNull("Dialog dismissed by Cancel", pollDialog(10_000));
    }

    private void assertOptions(com.google.android.material.textfield.TextInputLayout field, String[] expectedValues,
                               int[] expectedLabelRes, String expectedCheckedValue) {
        instrumentation.runOnMainSync(() -> {
            android.widget.AutoCompleteTextView input = (android.widget.AutoCompleteTextView) field.getEditText();
            assertNotNull(input);
            assertEquals("Option count", expectedValues.length, input.getAdapter().getCount());
            for (int i = 0; i < expectedValues.length; i++) {
                assertEquals("Label " + i, context.getString(expectedLabelRes[i]), input.getAdapter().getItem(i).toString());
                if (expectedValues[i].equals(expectedCheckedValue)) {
                    assertEquals("Default selection", context.getString(expectedLabelRes[i]), input.getText().toString());
                }
            }
        });
    }

    private View pollDialog(long timeoutMs) throws InterruptedException {
        String title = context.getString(R.string.build_options);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null
                        && findTextView(root, title) != null
                        && root.findViewById(R.id.extract_native_libs) != null) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private static android.widget.TextView findTextView(View view, String text) {
        if (view instanceof android.widget.TextView textView
                && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                android.widget.TextView found = findTextView(group.getChildAt(i), text);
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

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        file.delete();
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
