package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Verifies that back after a dex search restores the previous class and line.
 * Also covers nested searches that unwind one origin at a time.
 */
@SdkSuppress(minSdkVersion = 29)
public class DexSearchBackNavigationInstrumentedTest {

    private static final String TYPE_A = "Lcom/example/A;";
    private static final String TYPE_B = "Lcom/example/B;";
    private static final String OPEN_A = "com/example/A";
    private static final String OPEN_B = "com/example/B";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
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
        instrumentation.runOnMainSync(AppFont::invalidate);

        dexFile = File.createTempFile("search-back-", ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(dexFile);
        try {
            DexPool pool = new DexPool(Opcodes.getDefault());
            pool.internClass(classDef(TYPE_A, "Ljava/lang/Object;"));
            pool.internClass(classDef(TYPE_B, TYPE_A));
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
    }

    @Test public void backReturnsToOriginClassAndLine() throws Exception {
        instrumentation.runOnMainSync(() -> activity.openClass(OPEN_A));
        awaitEditorClass(OPEN_A);
        setCursorLine(2);

        instrumentation.runOnMainSync(() ->
                activity.searchMethodOverrides(OPEN_A, "foo", "()V"));
        awaitEditorHidden();

        // Back from search results returns to the class and line before searching.
        instrumentation.runOnMainSync(() -> activity.onBackPressed());
        awaitEditor(OPEN_A, 2);

        // A nested search chain unwinds one origin at a time.
        instrumentation.runOnMainSync(() ->
                activity.searchMethodOverrides(OPEN_A, "foo", "()V"));
        awaitEditorHidden();
        instrumentation.runOnMainSync(() ->
                activity.openSearchResultAtLine(OPEN_B, 1, -1, null));
        awaitEditor(OPEN_B, 1);
        setCursorLine(2);

        instrumentation.runOnMainSync(() ->
                activity.searchMethodOverrides(OPEN_B, "foo", "()V"));
        awaitEditorHidden();
        instrumentation.runOnMainSync(() ->
                activity.openSearchResultAtLine(OPEN_A, 1, -1, null));
        awaitEditor(OPEN_A, 1);

        instrumentation.runOnMainSync(() -> activity.onBackPressed());
        awaitEditor(OPEN_B, 2);
        instrumentation.runOnMainSync(() -> activity.onBackPressed());
        awaitEditor(OPEN_A, 2);
    }

    private void setCursorLine(int line) throws Exception {
        instrumentation.runOnMainSync(() -> {
            UnifiedEditorFragment fragment = activity.getCurrentFragment();
            assertNotNull("Editor fragment present", fragment);
            assertNotNull("Editor present", fragment.getEditor());
            fragment.getEditor().setSelection(line, 0);
        });
        instrumentation.waitForIdleSync();
        awaitCursorLine(line);
    }

    private void awaitEditorClass(String className) throws Exception {
        pollUntil(() -> {
            View pager = activity.findViewById(R.id.view_pager);
            if (pager == null || pager.getVisibility() != View.VISIBLE
                    || pager.getTranslationX() != 0) return false;
            UnifiedEditorFragment fragment = activity.getCurrentFragment();
            if (fragment == null || fragment.getEditor() == null) return false;
            if (!className.equals(fragment.getClassName())) return false;
            return fragment.getEditor().getText().getLineCount() > 2;
        }, "Editor at " + className);
    }

    private void awaitEditor(String className, int line) throws Exception {
        pollUntil(() -> {
            View pager = activity.findViewById(R.id.view_pager);
            if (pager == null || pager.getVisibility() != View.VISIBLE
                    || pager.getTranslationX() != 0) return false;
            UnifiedEditorFragment fragment = activity.getCurrentFragment();
            if (fragment == null || fragment.getEditor() == null) return false;
            if (!className.equals(fragment.getClassName())) return false;
            if (fragment.getEditor().getText().getLineCount() <= line) return false;
            return fragment.getEditor().getCursor().getLeftLine() == line;
        }, "Editor at " + className + ":" + line);
    }

    private void awaitCursorLine(int line) throws Exception {
        pollUntil(() -> {
            UnifiedEditorFragment fragment = activity.getCurrentFragment();
            return fragment != null && fragment.getEditor() != null
                    && fragment.getEditor().getCursor().getLeftLine() == line;
        }, "Cursor at line " + line);
    }

    private void awaitEditorHidden() throws Exception {
        pollUntil(() -> {
            View pager = activity.findViewById(R.id.view_pager);
            return pager != null && pager.getVisibility() != View.VISIBLE;
        }, "Editor hidden for search results");
    }

    private void pollUntil(BooleanSupplier condition, String what) throws Exception {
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

    private static ImmutableClassDef classDef(String type, String superType) {
        ImmutableMethod method = new ImmutableMethod(
                type, "foo", Collections.emptyList(), "V",
                AccessFlags.PUBLIC.getValue(),
                Collections.emptySet(), Collections.emptySet(),
                new ImmutableMethodImplementation(1,
                        List.of(new ImmutableInstruction10x(
                                com.android.tools.smali.dexlib2.Opcode.RETURN_VOID)),
                        null, null));
        return new ImmutableClassDef(
                type,
                AccessFlags.PUBLIC.getValue(),
                superType,
                null,
                null,
                null,
                null,
                List.of(method));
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
