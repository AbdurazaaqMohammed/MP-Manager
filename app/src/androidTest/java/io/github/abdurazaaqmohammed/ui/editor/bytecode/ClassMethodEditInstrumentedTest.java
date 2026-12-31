package io.github.abdurazaaqmohammed.ui.editor.bytecode;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdurazaaqmohammed.ui.editor.bytecode.ClassMethodEditActivity;

/** Real picker/editor/dialog/save/recreation paths; requires the isolated app ID. */
@SdkSuppress(minSdkVersion = 29)
public class ClassMethodEditInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final List<ClassMethodEditActivity> launched = new ArrayList<>();
    private Context context;
    private File fixture;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        fixture = File.createTempFile("jasm-editor-", ".class", context.getCacheDir());
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "EditorFixture", null, "java/lang/Object", null);
        for (String name : new String[]{"first", "second"}) {
            MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, "()I", null, null);
            method.visitCode(); method.visitInsn(Opcodes.ICONST_1); method.visitInsn(Opcodes.IRETURN);
            method.visitMaxs(1, 0); method.visitEnd();
        }
        writer.visitEnd();
        Files.write(fixture.toPath(), writer.toByteArray());
    }

    @After public void tearDown() {
        for (ClassMethodEditActivity activity : launched) {
            if (!activity.isDestroyed()) instrumentation.runOnMainSync(activity::finish);
        }
        instrumentation.waitForIdleSync();
        fixture.delete(); new File(fixture + ".bak").delete();
    }

    @Test public void dirtyPickerCancelKeepsTextAndDiscardLoadsNextWithoutSaving() throws Exception {
        ClassMethodEditActivity activity = launch();
        ready(activity);
        byte[] before = Files.readAllBytes(fixture.toPath());
        String edited = text(activity).replace("iconst_1", "bipush 42");
        edit(activity, edited);
        instrumentation.runOnMainSync(() -> spinner(activity).setSelection(1));
        click(dialog(), android.R.id.button2);
        assertEquals(edited, text(activity));
        assertEquals(0, onMain(() -> spinner(activity).getSelectedItemPosition()).intValue());
        instrumentation.runOnMainSync(() -> spinner(activity).setSelection(1));
        click(dialog(), android.R.id.button3);
        ready(activity);
        await(() -> text(activity).contains(".method second"));
        assertArrayEquals(before, Files.readAllBytes(fixture.toPath()));
        assertFalse(new File(fixture + ".bak").exists());
        instrumentation.runOnMainSync(() -> spinner(activity).setSelection(0));
        ready(activity);
        await(() -> text(activity).contains(".method first"));
        assertTrue(text(activity).contains("iconst_1"));
    }

    @Test public void draftSurvivesRecreationAndBackDiscardLeavesOriginal() throws Exception {
        ClassMethodEditActivity activity = launch(); ready(activity);
        byte[] original = Files.readAllBytes(fixture.toPath());
        String edited = text(activity).replace("iconst_1", "bipush 42");
        edit(activity, edited);
        ClassMethodEditActivity restored = recreate(activity); ready(restored);
        assertEquals(edited, text(restored));
        assertTrue(onMain(() -> state(restored).draft.dirty()));
        instrumentation.runOnMainSync(() -> restored.getOnBackPressedDispatcher().onBackPressed());
        click(dialog(), android.R.id.button2);
        assertEquals(edited, text(restored));
        instrumentation.runOnMainSync(() -> restored.getOnBackPressedDispatcher().onBackPressed());
        click(dialog(), android.R.id.button3);
        await(() -> restored.isFinishing() || restored.isDestroyed());
        assertArrayEquals(original, Files.readAllBytes(fixture.toPath()));
    }

    @Test public void toolbarSaveAndImmediateRecreateKeepCommittedBaseline() throws Exception {
        ClassMethodEditActivity activity = launch(); ready(activity);
        edit(activity, text(activity).replace("iconst_1", "bipush 42"));
        // Use the toolbar action listener, preserving the real save path.
        instrumentation.runOnMainSync(() -> findToolbar(activity).getMenu().performIdentifierAction(R.id.action_method_save, 0));
        ClassMethodEditActivity restored = recreate(activity); ready(restored);
        await(() -> !onMain(() -> state(restored).saving));
        assertFalse(onMain(() -> state(restored).draft.dirty()));
        assertTrue(ReGatewayHolder.gateway().jasmTools()
                .readMethodBody(fixture, "first", "()I").contains("bipush 42"));
        byte[] saved = Files.readAllBytes(fixture.toPath());
        edit(restored, text(restored).replace("bipush 42", "bipush 43"));
        instrumentation.runOnMainSync(() -> restored.getOnBackPressedDispatcher().onBackPressed());
        click(dialog(), android.R.id.button3);
        await(() -> restored.isFinishing() || restored.isDestroyed());
        assertArrayEquals(saved, Files.readAllBytes(fixture.toPath()));
    }

    @Test public void saveFromPickerConfirmationWritesThenSwitchesMethod() throws Exception {
        ClassMethodEditActivity activity = launch(); ready(activity);
        edit(activity, text(activity).replace("iconst_1", "bipush 42"));
        instrumentation.runOnMainSync(() -> spinner(activity).setSelection(1));
        click(dialog(), android.R.id.button1);
        await(() -> text(activity).contains(".method second"));
        assertTrue(ReGatewayHolder.gateway().jasmTools()
                .readMethodBody(fixture, "first", "()I").contains("bipush 42"));
        assertFalse(onMain(() -> state(activity).draft.dirty()));
    }

    @Test public void unsafeSaveKeepsDirtyDraftAndOriginalFile() throws Exception {
        ClassMethodEditActivity activity = launch(); ready(activity);
        byte[] original = Files.readAllBytes(fixture.toPath());
        String edited = text(activity).replace("iconst_1", "aconst_null");
        edit(activity, edited);
        instrumentation.runOnMainSync(() -> findToolbar(activity).getMenu().performIdentifierAction(R.id.action_method_save, 0));
        await(() -> onMain(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (findText(root, context.getString(R.string.jasm_save_failed)) != null) return true;
            }
            return false;
        }));
        assertEquals(edited, text(activity));
        assertTrue(onMain(() -> state(activity).draft.dirty()));
        assertArrayEquals(original, Files.readAllBytes(fixture.toPath()));
    }

    private ClassMethodEditActivity launch() {
        ClassMethodEditActivity activity = (ClassMethodEditActivity) instrumentation.startActivitySync(
                ClassMethodEditActivity.intent(context, fixture, "EditorFixture")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        launched.add(activity);
        return activity;
    }

    private ClassMethodEditActivity recreate(ClassMethodEditActivity activity) {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(ClassMethodEditActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(activity::recreate);
            Activity restored = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Recreated editor", restored);
            launched.add((ClassMethodEditActivity) restored);
            return (ClassMethodEditActivity) restored;
        } finally { instrumentation.removeMonitor(monitor); }
    }

    private void ready(ClassMethodEditActivity activity) throws Exception {
        await(() -> onMain(() -> state(activity).draft != null && !state(activity).loading && !state(activity).saving));
    }

    private void edit(ClassMethodEditActivity activity, String text) {
        instrumentation.runOnMainSync(() -> ((EditText) field(activity, "editor")).setText(text));
    }

    private String text(ClassMethodEditActivity activity) {
        return onMain(() -> ((EditText) field(activity, "editor")).getText().toString());
    }

    private View dialog() throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await(() -> onMain(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (findText(root, context.getString(R.string.jasm_unsaved_message)) != null) { found.set(root); return true; }
            }
            return false;
        }));
        return found.get();
    }

    private void click(View root, int id) {
        instrumentation.runOnMainSync(() -> { View button = root.findViewById(id); assertNotNull(button); button.performClick(); });
        instrumentation.waitForIdleSync();
    }

    private <T> T onMain(java.util.function.Supplier<T> action) {
        AtomicReference<T> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> value.set(action.get()));
        return value.get();
    }

    private static void await(BooleanSupplier ready) throws Exception {
        long end = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < end) {
            if (ready.getAsBoolean()) return;
            Thread.sleep(50);
        }
        fail("Editor condition timed out");
    }

    private static Spinner spinner(ClassMethodEditActivity activity) { return (Spinner) field(activity, "methodSpinner"); }
    private static ClassMethodEditActivity.EditorState state(ClassMethodEditActivity activity) { return (ClassMethodEditActivity.EditorState) field(activity, "state"); }
    private static Object field(Object target, String name) {
        try { Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(target); }
        catch (Exception e) { throw new AssertionError(e); }
    }

    private static com.google.android.material.appbar.MaterialToolbar findToolbar(ClassMethodEditActivity activity) {
        return findToolbar((ViewGroup) activity.findViewById(android.R.id.content));
    }

    private static com.google.android.material.appbar.MaterialToolbar findToolbar(ViewGroup root) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof com.google.android.material.appbar.MaterialToolbar) return (com.google.android.material.appbar.MaterialToolbar) child;
            if (child instanceof ViewGroup) {
                com.google.android.material.appbar.MaterialToolbar found = findToolbar((ViewGroup) child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findText(View root, String text) {
        if (root instanceof TextView && ((TextView) root).getText().toString().equals(text)) return (TextView) root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }
}
