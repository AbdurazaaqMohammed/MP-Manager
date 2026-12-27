package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Looper;
import android.os.SystemClock;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Shared harness for the DEX editor device acceptance tests (lane D1).
 * Launches MainActivity plus DexEditorActivity against an isolated
 * regression package and a temp dex fixture with one class and one method.
 * Every test restores preferences and deletes its fixture afterwards.
 */
final class DexEditorDeviceTestSupport {

    final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    final Context context = instrumentation.getTargetContext();
    MainActivity main;
    DexEditorActivity activity;
    File dexFile;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;

    void setUp() throws Exception {
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        onMain(AppFont::invalidate);
        dexFile = writeFooDex();
        launchEditor();
    }

    void tearDown() throws Exception {
        onMain(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        // A failed test can leave a finish() in flight. Do not return while
        // either activity is still alive, or the next startActivitySync can
        // time out on the leftover task.
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] gone = {true};
            onMain(() -> {
                if (activity != null && !activity.isDestroyed()) gone[0] = false;
                if (main != null && !main.isDestroyed()) gone[0] = false;
            });
            if (gone[0]) break;
            Thread.sleep(100);
        }
        activity = null;
        main = null;
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            onMain(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (dexFile != null && dexFile.exists()) dexFile.delete();
    }

    /** Opens the editor for the fixture dex and waits for the class tree. */
    void launchEditor() throws Exception {
        // CLEAR_TASK guarantees a fresh MainActivity instance: singleTop
        // would otherwise reuse a leftover one and startActivitySync would
        // wait forever for a new instance that never comes.
        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                DexEditorActivity.class.getName(), null, false);
        onMain(() -> main.startActivity(
                new Intent(main, DexEditorActivity.class)
                        .putExtra("path", dexFile.getPath())
                        .putStringArrayListExtra("SelectedDexFiles",
                                new ArrayList<>(List.of(dexFile.getPath())))));
        android.app.Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("DexEditorActivity launched", opened);
        activity = (DexEditorActivity) opened;
        waitForClassTree();
    }

    void waitForClassTree() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 20_000;
        while ((activity.classTree == null
                || !activity.getLifecycle().getCurrentState()
                        .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
                && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertNotNull("Class tree loaded", activity.classTree);
        instrumentation.waitForIdleSync();
    }

    /** Opens the smali tab for the fixture class and waits for editor text. */
    UnifiedEditorFragment openFooClass() throws Exception {
        onMain(() -> activity.openClass("com/example/Foo"));
        pollUntil(() -> {
            UnifiedEditorFragment fragment = activity.getCurrentFragment();
            return fragment != null && fragment.getEditor() != null
                    && fragment.getEditor().getText().length() > 0;
        }, "Editor fragment ready");
        instrumentation.waitForIdleSync();
        return activity.getCurrentFragment();
    }

    /** Runs a toolbar menu action on the editor app bar. */
    void performToolbarAction(int itemId) throws Exception {
        onMain(() -> {
            androidx.appcompat.widget.Toolbar toolbar = activity.findViewById(io.github.abdurazaaqmohammed.MPManager.R.id._toolbar);
            assertNotNull("Editor toolbar present", toolbar);
            assertTrue("Menu action handled: " + itemId,
                    toolbar.getMenu().performIdentifierAction(itemId, 0));
        });
        instrumentation.waitForIdleSync();
    }

    String editorText(UnifiedEditorFragment fragment) throws Exception {
        return onMain(() -> fragment.getEditor().getText().toString());
    }

    void pollUntil(BooleanSupplier condition, String what) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (onMain(condition::getAsBoolean)) return;
            Thread.sleep(200);
        }
        assertTrue(what, onMain(condition::getAsBoolean));
    }

    /**
     * Runs the callable on the main thread. Executes inline when the caller
     * already is on the main thread, so polled conditions may nest it.
     */
    <T> T onMain(Callable<T> callable) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) return callable.call();
        FutureTask<T> task = new FutureTask<>(callable);
        instrumentation.runOnMainSync(task);
        return task.get();
    }

    void onMain(ThrowingRunnable runnable) throws Exception {
        onMain(() -> {
            runnable.run();
            return null;
        });
    }

    interface ThrowingRunnable {
        void run() throws Exception;
    }

    private File writeFooDex() throws Exception {
        File file = File.createTempFile("lane-d1-", ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(file);
        try {
            DexPool pool = new DexPool(Opcodes.getDefault());
            List<com.android.tools.smali.dexlib2.iface.instruction.Instruction> instructions = new ArrayList<>();
            instructions.add(new ImmutableInstruction21c(
                    com.android.tools.smali.dexlib2.Opcode.CONST_STRING, 0,
                    new ImmutableStringReference("lane-d1-marker")));
            instructions.add(new ImmutableInstruction10x(com.android.tools.smali.dexlib2.Opcode.RETURN_VOID));
            pool.internClass(new ImmutableClassDef(
                    "Lcom/example/Foo;",
                    AccessFlags.PUBLIC.getValue(),
                    "Ljava/lang/Object;",
                    null, null, null, null,
                    List.of(new ImmutableMethod(
                            "Lcom/example/Foo;", "foo", Collections.emptyList(), "V",
                            AccessFlags.PUBLIC.getValue(),
                            Collections.emptySet(), Collections.emptySet(),
                            new ImmutableMethodImplementation(1, instructions, null, null)))));
            pool.writeTo(store);
        } finally {
            store.close();
        }
        return file;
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
