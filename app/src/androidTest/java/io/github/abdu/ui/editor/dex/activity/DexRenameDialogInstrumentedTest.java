package io.github.abdu.ui.editor.dex.activity;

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
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.editor.dex.model.TreeNode;
import io.github.abdu.ui.editor.dex.activity.DexEditorActivity;

/**
 * DEX rename dialog (§8.60/§8.91): shared outlined field and checkbox, 48dp
 * help target, keep-open inline validation, and localized tree-menu dispatch
 * by item id (menu entry verified at the dialog level via the rename action).
 */
@SdkSuppress(minSdkVersion = 29)
public class DexRenameDialogInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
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
        // Same non-root fixture posture as EditorRegressionTest.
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

        dexFile = File.createTempFile("dex-rename-dialog-", ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(dexFile);
        try {
            DexPool pool = new DexPool(Opcodes.getDefault());
            pool.internClass(new ImmutableClassDef(
                    "Lcom/example/Foo;",
                    AccessFlags.PUBLIC.getValue(),
                    "Ljava/lang/Object;",
                    java.util.Collections.emptyList(),
                    null,
                    java.util.Collections.emptySet(),
                    java.util.Collections.emptyList(),
                    java.util.Collections.emptyList(),
                    java.util.Collections.emptyList(),
                    java.util.Collections.emptyList()));
            pool.writeTo(store);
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
        assertTrue("Dex editor resumed", activity.getLifecycle().getCurrentState()
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED));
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

    @Test public void renameDialogValidationKeepsOpenThenAccepts() throws Exception {
        TreeNode node = new TreeNode("Foo;", "com/example/Foo", false);
        instrumentation.runOnMainSync(() -> activity.showRenameDialog(node));

        View dialog = pollRenameDialog(30_000);
        assertNotNull("Rename dialog shown", dialog);

        TextInputLayout nameBox = find(dialog, TextInputLayout.class);
        assertNotNull("Outlined name field present", nameBox);
        assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, nameBox.getBoxBackgroundMode());
        TextInputEditText nameInput = (TextInputEditText) nameBox.getEditText();
        assertEquals("com/example/Foo", nameInput.getText().toString());

        MaterialCheckBox modifyStrings = findCheckBox(dialog,
                context.getString(R.string.dex_rename_modify_strings));
        assertNotNull("Modify-strings checkbox present", modifyStrings);
        assertTrue("Modify-strings defaults checked", modifyStrings.isChecked());

        TextView help = findText(dialog, "?");
        assertNotNull("Help affordance present", help);
        long helpDeadline = SystemClock.uptimeMillis() + 10_000;
        while (help.getWidth() == 0 && SystemClock.uptimeMillis() < helpDeadline) {
            Thread.sleep(100);
            instrumentation.waitForIdleSync();
        }
        assertTrue("Help target >= 48dp: " + help.getWidth() + "x" + help.getHeight(),
                help.getWidth() >= min48Px && help.getHeight() >= min48Px);

        // Empty name: inline error, dialog stays open.
        instrumentation.runOnMainSync(() -> nameInput.setText(""));
        clickButton(dialog, android.R.id.button1);
        AtomicReference<CharSequence> error = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            CharSequence nameError = nameBox.getError();
            error.set(nameError);
        });
        assertNotNull("Inline validation error shown", error.get());
        assertEquals(context.getString(R.string.dex_rename_empty_name), error.get().toString());
        assertNotNull("Dialog stays open on validation error", pollRenameDialog(2_000));

        // Valid name (dotted form; the validator rejects descriptor "L...;"):
        // dialog dismisses and rename proceeds asynchronously.
        instrumentation.runOnMainSync(() -> nameInput.setText("com.example.Bar"));
        clickButton(dialog, android.R.id.button1);
        View stillShown = pollRenameDialog(10_000);
        AtomicReference<String> diagError = new AtomicReference<>();
        AtomicReference<String> diagText = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            diagError.set(nameBox.getError() == null ? null : nameBox.getError().toString());
            diagText.set(nameInput.getText() == null ? null : nameInput.getText().toString());
        });
        assertNull("Rename dialog dismissed after valid name (input=" + diagText.get()
                + ", error=" + diagError.get() + ")", stillShown);
    }

    private View pollRenameDialog(long timeoutMs) throws InterruptedException {
        String title = context.getString(R.string.rename);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null
                        && findText(root, title) != null
                        && find(root, TextInputLayout.class) != null) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static MaterialCheckBox findCheckBox(View view, String text) {
        if (view instanceof MaterialCheckBox checkBox
                && text.contentEquals(checkBox.getText())) {
            return checkBox;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                MaterialCheckBox found = findCheckBox(group.getChildAt(i), text);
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
