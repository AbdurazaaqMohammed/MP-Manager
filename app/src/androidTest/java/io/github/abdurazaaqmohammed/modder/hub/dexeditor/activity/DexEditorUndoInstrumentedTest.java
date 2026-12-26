package modder.hub.dexeditor.activity;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali2.Smali;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.rosemoe.sora.text.Content;
import modder.hub.dexeditor.fragment.SearchFragment;
import modder.hub.dexeditor.fragment.SmaliMethodFieldListFragment;
import modder.hub.dexeditor.model.TreeNode;
import modder.hub.dexeditor.smali.SharedSmaliUtils;

/** On-device undo coverage for the DEX editor batch-edit paths. */
@SdkSuppress(minSdkVersion = 29)
public class DexEditorUndoInstrumentedTest {

    private static final String CLS = "com/example/UndoSample";
    private static final String CLS2 = "com/example/OtherSample";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;

    @Before
    public void setUp() throws Exception {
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

        dexFile = File.createTempFile("dex-undo-test-", ".dex", context.getCacheDir());
        ClassDef def1 = Smali.assemble(sampleSmali(), SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);
        ClassDef def2 = Smali.assemble(
                ".class public Lcom/example/OtherSample;\n.super Ljava/lang/Object;\n",
                SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);
        FileDataStore store = new FileDataStore(dexFile);
        try {
            DexPool pool = new DexPool(Opcodes.getDefault());
            pool.internClass(def1);
            pool.internClass(def2);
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
        Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("DexEditorActivity launched", opened);
        activity = (DexEditorActivity) opened;
        assertTrue("Class tree loaded", pollMain(20_000,
                () -> activity.classTree != null && !activity.classTree.classMap.isEmpty()));
        instrumentation.waitForIdleSync();
    }

    @After
    public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            prefs.edit().clear().commit();
            restore(prefs, prefsBefore);
        }
        if (dexFile != null && dexFile.exists()) dexFile.delete();
    }

    @Test
    public void clearMethodBodyIsUndoableAndKeepsUnsavedEdits() throws Exception {
        UnifiedEditorFragment frag = openSmaliReady(CLS, "clearMe()Ljava/lang/String;");
        DexEditorActivity.EditorTab tab = activity.getTabForClassName(CLS, 0);
        assertNotNull(tab);
        onMain(() -> {
            Content content = frag.getEditor().getText();
            content.insert(lineOf(content, "keepMe()V") + 1, 0, "    # keepMarker\n");
        });
        String beforeClear = frag.getEditor().getText().toString();
        assertTrue(tab.isModified);

        boolean applied = onMain(() -> SmaliMethodFieldListFragment.clearMethodBodyInTab(
                activity, CLS, "clearMe", "()Ljava/lang/String;"));
        assertTrue(applied);
        String afterClear = frag.getEditor().getText().toString();
        assertTrue(afterClear.contains("# keepMarker"));
        assertTrue(afterClear.contains(".method public clearMe()Ljava/lang/String;\n    .registers"));
        assertFalse(afterClear.contains("alphaValue"));
        assertTrue("Clear leaves tab modified for Save", tab.isModified);
        assertTrue("Clear is undoable", frag.getEditor().canUndo());

        onMain(() -> frag.getEditor().undo());
        assertEqualsText(beforeClear, frag.getEditor().getText().toString());
    }

    @Test
    public void fontChangeKeepsBufferAndUndoHistory() throws Exception {
        UnifiedEditorFragment frag = openSmaliReady(CLS, "keepMe()V");
        onMain(() -> frag.getEditor().getText().insert(
                lineOf(frag.getEditor().getText(), "keepMe()V") + 1, 0, "    # fontMarker\n"));
        String beforeFont = frag.getEditor().getText().toString();

        onMain(() -> {
            context.getSharedPreferences("editor_prefs", Context.MODE_PRIVATE)
                    .edit().putString("font_type", "monospace").commit();
            frag.loadEditorSettings(false);
        });
        assertEqualsText(beforeFont, frag.getEditor().getText().toString());
        assertTrue("Undo survives font change", frag.getEditor().canUndo());
        onMain(() -> frag.getEditor().undo());
        assertFalse(frag.getEditor().getText().toString().contains("# fontMarker"));
        onMain(() -> frag.getEditor().redo());
        assertTrue(frag.getEditor().getText().toString().contains("# fontMarker"));
    }

    @Test
    public void reloadBatchReplaceIsUndoable() throws Exception {
        UnifiedEditorFragment frag = openSmaliReady(CLS, "keepMe()V");
        onMain(() -> frag.getEditor().getText().insert(
                lineOf(frag.getEditor().getText(), "keepMe()V") + 1, 0, "    # reloadMarker\n"));
        onMain(() -> activity.reloadCurrentTab());
        onMain(() -> clickTextInWindows(activity.getString(R.string.reload_file)));
        assertTrue("Reload replaces editor text", pollMain(15_000,
                () -> !frag.getEditor().getText().toString().contains("# reloadMarker")));
        assertTrue("Reload is undoable", frag.getEditor().canUndo());
        onMain(() -> frag.getEditor().undo());
        assertTrue(frag.getEditor().getText().toString().contains("# reloadMarker"));
    }

    @Test
    public void searchReplaceAndStringReplaceKeepOpenTabUndoable() throws Exception {
        UnifiedEditorFragment frag = openSmaliReady(CLS, "alphaValue");
        DexEditorActivity.EditorTab tab = activity.getTabForClassName(CLS, 0);
        assertNotNull(tab);

        SearchFragment sf = onMain(() -> {
            SearchFragment s = new SearchFragment();
            activity.getSupportFragmentManager().beginTransaction()
                    .add(s, "undo_test_search").commitNow();
            return s;
        });
        Class<?> taskClass = Class.forName("modder.hub.dexeditor.fragment.SearchFragment$ReplaceTask");
        Constructor<?> ctor = taskClass.getDeclaredConstructor(SearchFragment.class, String.class,
                String.class, String.class, boolean.class, boolean.class, boolean.class, List.class);
        ctor.setAccessible(true);
        Object task = ctor.newInstance(sf, "alphaValue", "omegaValue", "String", true, false, false, null);
        Method start = taskClass.getDeclaredMethod("start");
        start.setAccessible(true);
        onMain(() -> start.invoke(task));
        assertTrue("Search replace applied", pollMain(30_000,
                () -> frag.getEditor().getText().toString().contains("omegaValue")));
        assertTrue("Open tab keeps undo after search replace", frag.getEditor().canUndo());
        assertTrue(tab.isModified);
        onMain(() -> frag.getEditor().undo());
        assertTrue(frag.getEditor().getText().toString().contains("alphaValue"));

        Class<?> stringTaskClass = Class.forName("modder.hub.dexeditor.activity.DexEditorActivity$StringBatchTask");
        Constructor<?> stringCtor = stringTaskClass.getDeclaredConstructor(DexEditorActivity.class,
                Map.class, String.class, String.class, boolean.class, Runnable.class);
        stringCtor.setAccessible(true);
        Object stringTask = stringCtor.newInstance(activity, null, "alphaValue", "sigmaValue", true, null);
        Method stringStart = stringTaskClass.getDeclaredMethod("start");
        stringStart.setAccessible(true);
        onMain(() -> stringStart.invoke(stringTask));
        assertTrue("String replace applied", pollMain(30_000,
                () -> frag.getEditor().getText().toString().contains("sigmaValue")));
        assertTrue("Open tab keeps undo after string replace", frag.getEditor().canUndo());
        onMain(() -> frag.getEditor().undo());
        assertTrue(frag.getEditor().getText().toString().contains("alphaValue"));
    }

    @Test
    public void renameOpenTabKeepsUndoAndDeleteSnackbarRestores() throws Exception {
        UnifiedEditorFragment frag = openSmaliReady(CLS, "clearMe()Ljava/lang/String;");
        Method rename = DexEditorActivity.class.getDeclaredMethod(
                "executeRename", String.class, String.class, boolean.class, boolean.class);
        rename.setAccessible(true);
        String newCls = "com/example/RenamedSample";
        onMain(() -> rename.invoke(activity, CLS, newCls, false, false));
        assertTrue("Rename updates open tab", pollMain(40_000,
                () -> frag.getEditor().getText().toString().contains("L" + newCls + ";")));
        assertTrue("Rename keeps undo history on open tab", frag.getEditor().canUndo());

        // Snapshot/restore API and Snackbar quick undo for deleted classes.
        Class<?> removalSnapClass = Class.forName("modder.hub.dexeditor.utils.ClassTree$RemovalSnapshot");
        Method removeSnap = activity.classTree.getClass().getMethod("removeClassesWithSnapshot", List.class);
        Object snap = removeSnap.invoke(activity.classTree, List.of(CLS2));
        assertFalse(activity.classTree.snapshotClassMap().containsKey(CLS2));
        Method restoreSnap = activity.classTree.getClass().getMethod("restoreRemovedClasses", removalSnapClass);
        int restored = (Integer) restoreSnap.invoke(activity.classTree, snap);
        assertTrue(restored >= 1);
        assertTrue(activity.classTree.snapshotClassMap().containsKey(CLS2));

        Method deleteMethod = DexEditorActivity.class.getDeclaredMethod(
                "deleteTreeTargetsWithUndo", List.class, boolean.class, Runnable.class);
        deleteMethod.setAccessible(true);
        TreeNode node = new TreeNode("OtherSample", CLS2, 0, false);
        onMain(() -> deleteMethod.invoke(activity, List.of(node), false, null));
        assertTrue("Class removed", pollMain(15_000,
                () -> !activity.classTree.snapshotClassMap().containsKey(CLS2)));
        assertTrue("Undo snackbar action appears", pollMain(5_000,
                () -> findClickableText(activity.getString(R.string.undo)) != null));
        onMain(() -> findClickableText(activity.getString(R.string.undo)).performClick());
        assertTrue("Snackbar undo restores deleted class", pollMain(15_000,
                () -> activity.classTree.snapshotClassMap().containsKey(CLS2)));
    }

    private static String sampleSmali() {
        return ".class public Lcom/example/UndoSample;\n"
                + ".super Ljava/lang/Object;\n"
                + ".method public keepMe()V\n"
                + "    .registers 2\n"
                + "    const/4 v0, 0x1\n"
                + "    return-void\n"
                + ".end method\n"
                + ".method public clearMe()Ljava/lang/String;\n"
                + "    .registers 3\n"
                + "    const-string v0, \"alphaValue\"\n"
                + "    return-object v0\n"
                + ".end method\n";
    }

    private UnifiedEditorFragment openSmaliReady(String cls, String marker) throws Exception {
        onMain(() -> activity.openClass(cls));
        assertTrue("Editor opened for " + cls, pollMain(20_000, () -> {
            UnifiedEditorFragment f = activity.getCurrentFragment();
            return f != null && f.getEditor() != null
                    && f.getEditor().getText().toString().contains(marker)
                    && f.getEditor().getText().toString().contains(".method");
        }));
        return activity.getCurrentFragment();
    }

    private static int lineOf(Content content, String needle) {
        for (int i = 0; i < content.getLineCount(); i++) {
            if (content.getLineString(i).contains(needle)) return i;
        }
        throw new IllegalArgumentException("Line not found: " + needle);
    }

    private void assertEqualsText(String expected, String actual) {
        assertTrue("Expected text to match\nExpected len=" + expected.length() + " actual len=" + actual.length(),
                expected.equals(actual));
    }

    private <T> T onMain(Callable<T> callable) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) return callable.call();
        FutureTask<T> task = new FutureTask<>(callable);
        instrumentation.runOnMainSync(task);
        return task.get();
    }

    private void onMain(ThrowingRunnable r) throws Exception {
        onMain(() -> {
            r.run();
            return null;
        });
    }

    private boolean pollMain(long timeoutMs, Callable<Boolean> condition) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (Boolean.TRUE.equals(onMain(condition))) return true;
            Thread.sleep(100);
        }
        return Boolean.TRUE.equals(onMain(condition));
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private boolean clickTextInWindows(String label) {
        View found = findClickableText(label);
        return found != null && found.performClick();
    }

    private View findClickableText(String label) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            View match = findTextRecursive(root, label);
            if (match != null) return match;
        }
        return null;
    }

    private View findTextRecursive(View view, String label) {
        if (view instanceof TextView tv && label.contentEquals(tv.getText())) {
            if (tv.isClickable()) return tv;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findTextRecursive(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit();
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
