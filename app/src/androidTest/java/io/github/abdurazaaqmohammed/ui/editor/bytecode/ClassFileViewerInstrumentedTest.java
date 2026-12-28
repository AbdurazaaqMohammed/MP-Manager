package io.github.abdurazaaqmohammed.ui.editor.bytecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.bytecode.ClassFileViewerActivity;

/**
 * Class-file viewer (§8.72/§8.106): MaterialToolbar layout with themed text
 * roles, synthetic class rendering, clipboard copy of the loaded text, and the
 * display-length cap guarding layout/binder limits.
 */
public class ClassFileViewerInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ClassFileViewerActivity activity;
    private File fixture;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixture = new File(context.getCacheDir(), "SyntheticFoo.class");
        Files.write(fixture.toPath(), syntheticClass());
    }

    @After public void tearDown() {
        if (activity != null && !activity.isDestroyed()) {
            instrumentation.runOnMainSync(() -> activity.finish());
            instrumentation.waitForIdleSync();
        }
        if (fixture != null && fixture.exists()) fixture.delete();
    }

    @Test public void rendersSyntheticClassAndCopiesText() throws Exception {
        activity = (ClassFileViewerActivity) instrumentation.startActivitySync(
                ClassFileViewerActivity.intent(context, fixture, "SyntheticFoo")
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();

        MaterialToolbar toolbar = activity.findViewById(R.id.classFileToolbar);
        assertNotNull("MaterialToolbar present", toolbar);
        assertEquals("SyntheticFoo", toolbar.getTitle().toString());
        assertNotNull("Copy action inflated", toolbar.getMenu().findItem(R.id.action_copy_class));
        assertNotNull("Share action inflated", toolbar.getMenu().findItem(R.id.action_share_class));

        TextView content = pollContent(15_000);
        assertNotNull("Viewer text present", content);
        assertTrue("Monospace dump preserved", content.getTypeface() == Typeface.MONOSPACE);
        String text = content.getText().toString();
        assertTrue("Class rendered: " + text, text.contains("com.example.Foo"));
        assertTrue("Super rendered: " + text, text.contains("java.lang.Object"));

        // Copy action puts the loaded text on the clipboard.
        instrumentation.runOnMainSync(() ->
                toolbar.getMenu().performIdentifierAction(R.id.action_copy_class, 0));
        instrumentation.waitForIdleSync();
        ClipboardManager clipboard =
                (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        assertNotNull(clipboard);
        ClipData clip = clipboard.getPrimaryClip();
        assertNotNull("Clipboard populated", clip);
        assertTrue("Copied text is the class dump",
                clip.getItemAt(0).getText().toString().contains("com.example.Foo"));
    }

    @Test public void displayCapTruncatesPathologicalText() {
        activity = (ClassFileViewerActivity) instrumentation.startActivitySync(
                ClassFileViewerActivity.intent(context, fixture, "SyntheticFoo")
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
        String huge = "a".repeat(ClassFileViewerActivity.MAX_DISPLAY_CHARS + 1000);
        String capped = activity.capForDisplay(huge);
        assertTrue("Capped near the limit: " + capped.length(),
                capped.length() <= ClassFileViewerActivity.MAX_DISPLAY_CHARS + 64);
        assertTrue("Truncation marker present",
                capped.endsWith(context.getString(R.string.class_file_text_truncated)));
        assertEquals("Short text untouched", "short", activity.capForDisplay("short"));
    }

    private TextView pollContent(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<TextView> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                TextView view = activity.findViewById(R.id.classFileContent);
                if (view != null && view.getText() != null
                        && view.getText().toString().contains("com.example.Foo")) {
                    found.set(view);
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        return activity.findViewById(R.id.classFileContent);
    }

    private static byte[] syntheticClass() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(0xCAFEBABE);
            out.writeShort(0);
            out.writeShort(52);
            out.writeShort(10);
            writeUtf8(out, "com/example/Foo");        // 1
            writeClass(out, 1);                        // 2
            out.writeByte(5); out.write(new byte[8]);  // 3-4 long (two slots)
            out.writeByte(18); out.write(new byte[4]); // 5 invokedynamic
            out.writeByte(15); out.write(new byte[3]); // 6 method handle
            out.writeByte(19); out.writeShort(1);      // 7 module
            writeUtf8(out, "java/lang/Object");        // 8
            writeClass(out, 8);                        // 9
            out.writeShort(0x0021);
            out.writeShort(2);
            out.writeShort(9);
            out.writeShort(0);
            out.writeShort(0);
            out.writeShort(0);
            out.writeShort(0);
        }
        return bytes.toByteArray();
    }

    private static void writeUtf8(DataOutputStream out, String value) throws IOException {
        out.writeByte(1);
        out.writeUTF(value);
    }

    private static void writeClass(DataOutputStream out, int nameIndex) throws IOException {
        out.writeByte(7);
        out.writeShort(nameIndex);
    }
}
