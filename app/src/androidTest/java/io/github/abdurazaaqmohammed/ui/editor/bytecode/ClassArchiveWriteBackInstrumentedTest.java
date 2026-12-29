package io.github.abdurazaaqmohammed.ui.editor.bytecode;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.bytecode.ClassFileViewerActivity;
import io.github.abdurazaaqmohammed.ui.editor.bytecode.ClassAnnotationEditActivity;

/**
 * Archive write-back wiring: a save in a class editor marks the viewer as
 * modified, and only an archive-backed viewer returns the staged file for the
 * archive update prompt. The container update itself belongs to MainActivity.
 */
@SdkSuppress(minSdkVersion = 29)
public class ClassArchiveWriteBackInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private File fixture;
    private File archive;
    private ClassFileViewerActivity viewer;
    private ClassAnnotationEditActivity editor;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixture = new File(context.getCacheDir(), "AnnFixture.class");
        Files.write(fixture.toPath(), annotatedClass("alpha"));
        archive = new File(context.getCacheDir(), "ann-fixture.zip");
        writeArchive(archive, "fixtures/AnnFixture.class", Files.readAllBytes(fixture.toPath()));
    }

    @After public void tearDown() {
        if (editor != null && !editor.isDestroyed()) {
            instrumentation.runOnMainSync(editor::finish);
        }
        if (viewer != null && !viewer.isDestroyed()) {
            instrumentation.runOnMainSync(viewer::finish);
        }
        instrumentation.waitForIdleSync();
        fixture.delete();
        new File(fixture + ".bak").delete();
        archive.delete();
    }

    @Test public void archiveBackedSaveBecomesPendingWriteBack() throws Exception {
        viewer = launchViewer(new Intent(ClassFileViewerActivity.intent(
                context, fixture, "AnnFixture", archive, "fixtures/AnnFixture.class")));
        assertFalse("Nothing saved yet", onMain(viewer::isArchiveWriteBackPending));

        editLabel("alpha", "omega");

        instrumentation.runOnMainSync(editor::finish);
        await(() -> onMain(viewer::isArchiveWriteBackPending));
        assertTrue("Saved staged copy holds the new value",
                classText().contains("omega"));
    }

    @Test public void plainFileSaveDoesNotRequestArchiveWriteBack() throws Exception {
        viewer = launchViewer(new Intent(ClassFileViewerActivity.intent(
                context, fixture, "AnnFixture")));
        assertFalse(onMain(viewer::isArchiveWriteBackPending));

        editLabel("alpha", "omega");

        instrumentation.runOnMainSync(editor::finish);
        instrumentation.waitForIdleSync();
        Thread.sleep(500);
        assertFalse("Plain file writes in place",
                onMain(viewer::isArchiveWriteBackPending));
        assertTrue(classText().contains("omega"));
    }

    /** Opens the annotations editor and replaces one String element value. */
    private void editLabel(String from, String to) throws Exception {
        ClassFileViewerActivity activity = viewer;
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                ClassAnnotationEditActivity.class.getName(), null, false);
        try {
            MaterialToolbar toolbar = activity.findViewById(R.id.classFileToolbar);
            assertNotNull(toolbar);
            instrumentation.runOnMainSync(() -> toolbar.getMenu()
                    .performIdentifierAction(R.id.action_edit_annotations_class, 0));
            Activity launched = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Annotations editor opened", launched);
            editor = (ClassAnnotationEditActivity) launched;
        } finally {
            instrumentation.removeMonitor(monitor);
        }

        String rowText = "label = \"" + from + "\"";
        AtomicReference<TextView> row = new AtomicReference<>();
        await(() -> onMain(() -> {
            TextView found = findText(editor.findViewById(android.R.id.content), rowText);
            if (found == null) found = findContains(editor.findViewById(android.R.id.content), rowText);
            row.set(found);
            return found != null;
        }));
        instrumentation.runOnMainSync(() -> row.get().performClick());

        AtomicReference<View> dialog = new AtomicReference<>();
        await(() -> onMain(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (findEditText(root) != null && root.findViewById(android.R.id.button1) != null) {
                    dialog.set(root);
                    return true;
                }
            }
            return false;
        }));
        instrumentation.runOnMainSync(() -> findEditText(dialog.get()).setText("\"" + to + "\""));
        instrumentation.runOnMainSync(() -> {
            View ok = dialog.get().findViewById(android.R.id.button1);
            assertNotNull(ok);
            ok.performClick();
        });
        // reload() runs after reportSavedFile(), so the refreshed row proves
        // both the save and the result were published before we finish.
        String expectedRow = "\"" + to + "\"";
        await(() -> onMain(() -> findContains(
                editor.findViewById(android.R.id.content), expectedRow) != null));
        assertTrue(classText().contains(to));
    }

    private ClassFileViewerActivity launchViewer(Intent intent) {
        return (ClassFileViewerActivity) instrumentation.startActivitySync(
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    private String classText() {
        try {
            return new String(Files.readAllBytes(fixture.toPath()), StandardCharsets.ISO_8859_1);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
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
        throw new AssertionError("Condition timed out");
    }

    private static TextView findText(View root, String text) {
        if (root instanceof TextView
                && ((TextView) root).getText().toString().equals(text)) {
            return (TextView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findContains(View root, String text) {
        if (root instanceof TextView
                && ((TextView) root).getText().toString().contains(text)) {
            return (TextView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findContains(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static EditText findEditText(View root) {
        if (root instanceof EditText) return (EditText) root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                EditText found = findEditText(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static byte[] annotatedClass(String label) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC,
                "fixtures/AnnFixture", null, "java/lang/Object", null);
        AnnotationVisitor annotation = writer.visitAnnotation("Lfixtures/Demo;", true);
        annotation.visit("label", label);
        annotation.visit("count", 7);
        annotation.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void writeArchive(File archive, String entry, byte[] bytes) throws Exception {
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(archive))) {
            out.putNextEntry(new ZipEntry(entry));
            out.write(bytes);
            out.closeEntry();
        }
    }
}
