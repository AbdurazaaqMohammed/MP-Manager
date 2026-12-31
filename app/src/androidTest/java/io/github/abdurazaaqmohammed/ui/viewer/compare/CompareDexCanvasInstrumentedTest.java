package io.github.abdurazaaqmohammed.ui.viewer.compare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.github.difflib.text.DiffRow;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasView;
import io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasSelectionOverlay;

public class CompareDexCanvasInstrumentedTest {
    private static final String TYPE = "Lcom/example/Foo;";
    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private CompareDexActivity activity;
    private File dex1;
    private File dex2;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences comparePrefs;
    private Map<String, ?> comparePrefsBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        comparePrefs = context.getSharedPreferences("compare_dex_prefs", Context.MODE_PRIVATE);
        comparePrefsBefore = new HashMap<>(comparePrefs.getAll());
        assertTrue(comparePrefs.edit().putString("view_mode", "SIDE_BY_SIDE")
                .putBoolean("word_wrap", true).commit());
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit()));
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { }
        }
        dex1 = writeLiteralDex("pr374-left-", "one");
        dex2 = writeLiteralDex("pr374-right-", "two");
        activity = (CompareDexActivity) instrumentation.startActivitySync(
                CompareDexActivity.intent(context, List.of(dex1), List.of(dex2))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
        if (comparePrefsBefore != null) instrumentation.runOnMainSync(() -> restore(comparePrefs, comparePrefsBefore));
        if (dex1 != null) dex1.delete();
        if (dex2 != null) dex2.delete();
    }

    @Test public void sideCanvasLayoutScrollAndSelection() throws Exception {
        pollClassesLoaded();
        openFirstDiff();
        pollDiffLinesLoaded();

        View container = activity.findViewById(R.id.dex_diff_container);
        View canvas = activity.findViewById(R.id.dex_diff_canvas);
        View listWrap = activity.findViewById(R.id.dex_diff_list_wrap);
        ViewGroup wrapper = (ViewGroup) canvas.getParent();
        instrumentation.runOnMainSync(() -> {
            assertEquals(View.VISIBLE, canvas.getVisibility());
            assertEquals(View.VISIBLE, wrapper.getVisibility());
            assertEquals(View.GONE, listWrap.getVisibility());
            assertTrue("Canvas should fill the diff area: " + canvas.getHeight()
                    + " of " + container.getHeight(), canvas.getHeight() > container.getHeight() * 0.8f);
            assertEquals("Wrapper height equals canvas height", canvas.getHeight(), wrapper.getHeight());
        });

        // Seed many lines to test scroll preservation and jump-to-line on equal rows.
        instrumentation.runOnMainSync(() -> {
            try {
                Field linesField = CompareDexActivity.class.getDeclaredField("diffLines");
                linesField.setAccessible(true);
                @SuppressWarnings("unchecked")
                List<LineDiff> lines = (List<LineDiff>) linesField.get(activity);
                lines.clear();
                lines.add(new LineDiff(DiffRow.Tag.CHANGE, "old0", "new0", 1, 1));
                for (int i = 1; i < 200; i++) {
                    lines.add(new LineDiff(DiffRow.Tag.EQUAL, "line " + i, "line " + i, i + 1, i + 1));
                }
                activity.diffAdapter.notifyDataSetChanged();
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();

        DualDiffCanvasView dcv = (DualDiffCanvasView) canvas;
        Field scrollYField = DualDiffCanvasView.class.getDeclaredField("scrollY");
        scrollYField.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                scrollYField.setFloat(dcv, 600f);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        Method setWordWrap = CompareDexActivity.class.getDeclaredMethod("setWordWrap", boolean.class);
        setWordWrap.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                setWordWrap.invoke(activity, false);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
        float afterWrap = scrollYField.getFloat(dcv);
        assertTrue("Word wrap toggle reset scroll position to " + afterWrap, Math.abs(afterWrap - 600f) < 5f);

        // Jump to an equal line far below the first hunk: scroll must move to that line.
        instrumentation.runOnMainSync(() -> {
            try {
                Method scrollToLine = CompareDexActivity.class.getDeclaredMethod("scrollToLineDiff", int.class);
                scrollToLine.setAccessible(true);
                scrollToLine.invoke(activity, 150);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
        float afterJump = scrollYField.getFloat(dcv);
        assertTrue("Jump to line 150 did not scroll: " + afterJump, afterJump > 100f);

        // Select all must include the last line text.
        DualDiffCanvasSelectionOverlay overlay = (DualDiffCanvasSelectionOverlay) dcv.getTag();
        assertNotNull(overlay);
        Field sideField = DualDiffCanvasSelectionOverlay.class.getDeclaredField("side");
        sideField.setAccessible(true);
        Method selectAll = DualDiffCanvasSelectionOverlay.class.getDeclaredMethod("selectAll");
        selectAll.setAccessible(true);
        Method selectedText = DualDiffCanvasSelectionOverlay.class.getDeclaredMethod("selectedText");
        selectedText.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                sideField.setInt(overlay, 1);
                selectAll.invoke(overlay);
                String text = (String) selectedText.invoke(overlay);
                assertTrue("Selected text should contain last line: tail="
                        + text.substring(Math.max(0, text.length() - 40)), text.endsWith("line 199"));
                assertTrue("Selected text should contain first line", text.startsWith("old0"));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });

        // Switch to unified and back: wrapper visibility must follow canvas.
        setViewMode("UNIFIED");
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            assertEquals(View.GONE, canvas.getVisibility());
            assertEquals(View.GONE, wrapper.getVisibility());
            assertEquals(View.VISIBLE, listWrap.getVisibility());
            assertTrue("Unified list should fill diff area: " + listWrap.getHeight()
                    + " of " + container.getHeight(), listWrap.getHeight() > container.getHeight() * 0.8f);
        });
        setViewMode("SIDE_BY_SIDE");
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            assertEquals(View.VISIBLE, canvas.getVisibility());
            assertEquals(View.VISIBLE, wrapper.getVisibility());
            assertEquals(View.GONE, listWrap.getVisibility());
            assertTrue(canvas.getHeight() > container.getHeight() * 0.8f);
        });
    }

    private void setViewMode(String name) throws Exception {
        Class<?> modeClass = Class.forName(
                "io.github.abdurazaaqmohammed.ui.viewer.compare.CompareDexActivity$ViewMode");
        Object mode = Enum.valueOf((Class<? extends Enum>) modeClass, name);
        Method setViewMode = CompareDexActivity.class.getDeclaredMethod("setViewMode", modeClass);
        setViewMode.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                setViewMode.invoke(activity, mode);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    private void pollClassesLoaded() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        int classes = -1;
        boolean progressHidden = false;
        while (SystemClock.uptimeMillis() < deadline) {
            classes = listSize("allClasses");
            progressHidden = progressHidden();
            if (progressHidden && classes > 0) return;
            Thread.sleep(200);
        }
        assertTrue("classes loaded=" + classes + " progressHidden=" + progressHidden, false);
    }

    private void pollDiffLinesLoaded() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        int lines = -1;
        boolean progressHidden = false;
        while (SystemClock.uptimeMillis() < deadline) {
            lines = listSize("diffLines");
            progressHidden = progressHidden();
            if (progressHidden && lines > 0) return;
            Thread.sleep(200);
        }
        assertTrue("diff lines loaded=" + lines + " progressHidden=" + progressHidden, false);
    }

    private int listSize(String name) {
        AtomicInteger size = new AtomicInteger(-1);
        instrumentation.runOnMainSync(() -> {
            try {
                Field f = CompareDexActivity.class.getDeclaredField(name);
                f.setAccessible(true);
                Object v = f.get(activity);
                if (v instanceof List) size.set(((List<?>) v).size());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return size.get();
    }

    private boolean progressHidden() {
        AtomicReference<Boolean> hidden = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View p = activity.findViewById(R.id.dex_compare_progress);
            hidden.set(p == null || p.getVisibility() != View.VISIBLE);
        });
        return Boolean.TRUE.equals(hidden.get());
    }

    private void openFirstDiff() throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                Field allClasses = CompareDexActivity.class.getDeclaredField("allClasses");
                allClasses.setAccessible(true);
                List<?> classes = (List<?>) allClasses.get(activity);
                Method openDiff = CompareDexActivity.class.getDeclaredMethod(
                        "openDiff", io.github.abdurazaaqmohammed.domain.compare.dex.ComparedClass.class);
                openDiff.setAccessible(true);
                openDiff.invoke(activity, classes.get(0));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private File writeLiteralDex(String prefix, String value) throws Exception {
        File file = File.createTempFile(prefix, ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(file);
        try {
            DexPool pool = new DexPool(Opcodes.getDefault());
            pool.internClass(new ImmutableClassDef(
                    TYPE, AccessFlags.PUBLIC.getValue(), "Ljava/lang/Object;",
                    null, null, null, null, List.of(literalMethod(value))));
            pool.writeTo(store);
        } finally {
            store.close();
        }
        return file;
    }

    private static ImmutableMethod literalMethod(String value) {
        return new ImmutableMethod(TYPE, "value", Collections.emptyList(), "Ljava/lang/String;",
                AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(),
                Collections.emptySet(), Collections.emptySet(),
                new ImmutableMethodImplementation(1, List.of(
                        new ImmutableInstruction21c(Opcode.CONST_STRING, 0,
                                new ImmutableStringReference(value)),
                        new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)), null, null));
    }

    private static void restore(SharedPreferences prefs, Map<String, ?> before) {
        SharedPreferences.Editor editor = prefs.edit().clear();
        for (Map.Entry<String, ?> e : before.entrySet()) {
            Object v = e.getValue();
            if (v instanceof String s) editor.putString(e.getKey(), s);
            else if (v instanceof Boolean b) editor.putBoolean(e.getKey(), b);
            else if (v instanceof Integer i) editor.putInt(e.getKey(), i);
            else if (v instanceof Long l) editor.putLong(e.getKey(), l);
            else if (v instanceof Float f) editor.putFloat(e.getKey(), f);
            else if (v instanceof java.util.Set) {
                @SuppressWarnings("unchecked")
                java.util.Set<String> set = (java.util.Set<String>) v;
                editor.putStringSet(e.getKey(), set);
            }
        }
        editor.commit();
    }
}
