package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.viewpager2.widget.ViewPager2;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/** Checks class export through the real editor menu. */
@SdkSuppress(minSdkVersion = 24)
public class DexClassExportInstrumentedTest {

    private static final String TYPE = "Lcom/example/Foo;";
    private static final String OPEN_NAME = "com/example/Foo";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
    private File fontFile;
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
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");

        dexFile = File.createTempFile("history-header-", ".dex", context.getFilesDir());
        FileDataStore store = new FileDataStore(dexFile);
        try {
            DexPool pool = new DexPool(Opcodes.getDefault());
            pool.internClass(new ImmutableClassDef(
                    TYPE,
                    AccessFlags.PUBLIC.getValue(),
                    "Ljava/lang/Object;",
                    null,
                    null,
                    null,
                    null,
                    List.of(new ImmutableMethod(TYPE, "foo", Collections.emptyList(), "V",
                            AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(),
                            Collections.emptySet(), Collections.emptySet(),
                            new ImmutableMethodImplementation(1,
                                    List.of(new ImmutableInstruction10x(
                                            com.android.tools.smali.dexlib2.Opcode.RETURN_VOID)),
                                    null, null)))));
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
                                new ArrayList<>(List.of(dexFile.getPath())))));
        android.app.Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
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
        instrumentation.waitForIdleSync();
        androidx.test.uiautomator.UiObject hint = device().findObject(new androidx.test.uiautomator.UiSelector().text("Long-press actions"));
        if (hint.waitForExists(3000)) device().findObject(new androidx.test.uiautomator.UiSelector().resourceId("android:id/button1")).click();
    }

    @After public void tearDown() throws Exception {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (dexFile != null && dexFile.exists()) dexFile.delete();
        if (fontFile != null) fontFile.delete();
    }


    @Test public void exportsUnsavedTextAndHonorsOverwriteCancel() throws Exception {
        openClass();
        final String[] expected = new String[1];
        instrumentation.runOnMainSync(() -> {
            io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment fragment = activity.getCurrentFragment();
            fragment.getEditor().getText().insert(0, 0, "# export-only change\n");
            expected[0] = fragment.getCode();
            assertTrue(fragment.editorSession().document().isDirty());
        });
        File target = new File(android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS), "pr380-export.smali");
        if (target.exists()) assertTrue(target.delete());
        try {
            chooseExport(false, "pr380-export.smali");
            await(() -> target.isFile(), "Export file exists");
            assertEquals(expected[0], read(target));
            instrumentation.runOnMainSync(() -> assertTrue(activity.getCurrentFragment().editorSession().document().isDirty()));
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(target)) {
                out.write("keep me".getBytes(StandardCharsets.UTF_8));
            }
            chooseExport(false, "pr380-export.smali");
            clickText(activity.getString(R.string.translation_export_overwrite_title));
            device().findObject(new androidx.test.uiautomator.UiSelector().resourceId("android:id/button2")).click();
            assertEquals("keep me", read(target));
            chooseExport(false, "pr380-export.smali");
            await(() -> device().hasObject(androidx.test.uiautomator.By.text(activity.getString(R.string.translation_export_overwrite_title))), "Overwrite dialog");
            device().findObject(new androidx.test.uiautomator.UiSelector().resourceId("android:id/button1")).click();
            await(() -> expected[0].equals(read(target)), "Overwrite writes snapshot");
        } finally { target.delete(); }
    }

    @Test public void longPressExportsJavaAndMinimizeStillWorks() throws Exception {
        openClass();
        File target = new File(android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS), "pr380-export.java");
        if (target.exists()) assertTrue(target.delete());
        try {
            chooseExport(true, "pr380-export.java");
            await(() -> target.isFile(), "Java export exists");
            assertTrue(read(target), read(target).contains("class Foo"));
            androidx.test.uiautomator.UiObject more = device().findObject(new androidx.test.uiautomator.UiSelector()
                    .resourceId(activity.getResources().getResourceName(R.id.action_more)));
            assertTrue(more.exists());
            hold(more);
            await(() -> !activity.hasWindowFocus(), "Long press minimizes editor");
        } finally { target.delete(); }
    }

    private void openClass() throws Exception {
        shellRead("pm grant " + context.getPackageName() + " android.permission.WRITE_EXTERNAL_STORAGE");
        instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));
        await(() -> activity.getCurrentFragment() != null && activity.getCurrentFragment().getEditor() != null
                && activity.getCurrentFragment().editorSession() != null, "Editor initialized");
        instrumentation.waitForIdleSync();
    }

    private void chooseExport(boolean java, String name) throws Exception {
        androidx.test.uiautomator.UiObject more = device().findObject(new androidx.test.uiautomator.UiSelector()
                .resourceId(activity.getResources().getResourceName(R.id.action_more)));
        if (!more.waitForExists(5000)) {
            java.io.ByteArrayOutputStream dump = new java.io.ByteArrayOutputStream();
            device().dumpWindowHierarchy(dump);
            throw new AssertionError(dump.toString("UTF-8"));
        }
        more.click();
        androidx.test.uiautomator.UiObject item = device().findObject(new androidx.test.uiautomator.UiSelector()
                .text(activity.getString(R.string.export)));
        assertTrue("Export menu item", item.waitForExists(5000));
        if (java) hold(item); else item.click();
        androidx.test.uiautomator.UiObject filename = device().findObject(new androidx.test.uiautomator.UiSelector()
                .resourceId(activity.getResources().getResourceName(R.id.file_picker_filename)));
        assertTrue("Save picker", filename.waitForExists(30000));
        filename.setText(name);
        device().findObject(new androidx.test.uiautomator.UiSelector().resourceId("android:id/button1")).click();
    }

    private void hold(androidx.test.uiautomator.UiObject item) throws Exception {
        android.graphics.Rect bounds = item.getBounds();
        device().swipe(bounds.centerX(), bounds.centerY(), bounds.centerX(), bounds.centerY(), 220);
    }

    private androidx.test.uiautomator.UiDevice device() {
        return androidx.test.uiautomator.UiDevice.getInstance(instrumentation);
    }
    private void clickText(String text) throws Exception {
        androidx.test.uiautomator.UiObject item = device().findObject(new androidx.test.uiautomator.UiSelector().text(text));
        assertTrue(text, item.waitForExists(5000));
    }
    private interface Check { boolean get() throws Exception; }
    private void await(Check check, String message) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30000;
        while (SystemClock.uptimeMillis() < deadline) {
            final boolean[] ok = new boolean[1];
            final Exception[] failure = new Exception[1];
            instrumentation.runOnMainSync(() -> { try { ok[0] = check.get(); } catch (Exception e) { failure[0] = e; } });
            if (failure[0] != null) throw failure[0];
            if (ok[0]) return;
            SystemClock.sleep(50);
        }
        org.junit.Assert.fail(message);
    }
    private String read(File file) throws Exception {
        if (!file.isFile()) return "";
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }
    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor pfd = instrumentation.getUiAutomation().executeShellCommand(command);
             InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(pfd)) {
            return new String(org.apache.commons.io.IOUtils.toByteArray(in), StandardCharsets.UTF_8);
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
