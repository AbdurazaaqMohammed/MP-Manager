package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Test;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Real Sora/Activity I/O; run with -PeditorRegressionBuild to isolate app data. */
public class TextEditorEncodingTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();
    private final List<File> fixtures = new ArrayList<>();
    private TextEditorActivity activity;

    private byte[] fixtureBytes(String charset, boolean bom, String text) throws Exception {
        byte[] body = text.getBytes(Charset.forName(charset));
        byte[] prefix = !bom ? new byte[0] : charset.equals("UTF-8")
                ? new byte[]{(byte) 239, (byte) 187, (byte) 191}
                : charset.equals("UTF-16LE") ? new byte[]{(byte) 255, (byte) 254}
                : new byte[]{(byte) 254, (byte) 255};
        byte[] bytes = new byte[prefix.length + body.length];
        System.arraycopy(prefix, 0, bytes, 0, prefix.length);
        System.arraycopy(body, 0, bytes, prefix.length, body.length);
        return bytes;
    }

    private void closeEditor() {
        if (activity == null) return;
        instrumentation.runOnMainSync(() -> activity.finish());
        instrumentation.waitForIdleSync();
        activity = null;
    }

    @After public void cleanup() {
        closeEditor();
        for (File file : fixtures) {
            file.delete();
            new File(context.getCacheDir(), "text_editor_session_"
                    + Integer.toHexString(file.getAbsolutePath().hashCode()) + ".json").delete();
        }
    }

    private File open(byte[] bytes) throws Exception {
        closeEditor();
        File file = File.createTempFile("encoding-test-", ".txt", context.getCacheDir());
        fixtures.add(file);
        Files.write(file.toPath(), bytes);
        launch(file);
        return file;
    }

    private void launch(File file) throws Exception {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(TextEditorActivity.class.getName(), null, false);
        context.startActivity(new Intent(context, TextEditorActivity.class)
                .putExtra("path", file.getAbsolutePath()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activity = (TextEditorActivity) instrumentation.waitForMonitorWithTimeout(monitor, 15000);
        instrumentation.removeMonitor(monitor);
        assertNotNull(activity);
        await(() -> (boolean) field(tab(), "loaded") && !(boolean) field(tab(), "loading"));
    }

    private Object field(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private Object tab() throws Exception {
        Method method = TextEditorActivity.class.getDeclaredMethod("getCurrentTab");
        method.setAccessible(true);
        return method.invoke(activity);
    }

    private UnifiedEditorFragment fragment() {
        return (UnifiedEditorFragment) activity.getSupportFragmentManager().findFragmentById(R.id.editor_container);
    }

    private String text() {
        AtomicReference<String> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> value.set(fragment().getEditor().getText().toString()));
        return value.get();
    }

    private void save() {
        instrumentation.runOnMainSync(() -> {
            try {
                Method method = TextEditorActivity.class.getDeclaredMethod("saveFile");
                method.setAccessible(true);
                method.invoke(activity);
            } catch (Exception error) { throw new AssertionError(error); }
        });
    }

    private interface Condition { boolean ready() throws Exception; }
    private void await(Condition condition) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 20000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.ready()) return;
            SystemClock.sleep(50);
        }
        fail("Editor condition timed out");
    }

    @Test public void detectsAndSavesOriginalBytesThroughRealEditor() throws Exception {
        for (String charset : new String[]{"UTF-8", "UTF-16LE", "UTF-16BE", "windows-1251", "windows-1252"}) {
            String content = charset.equals("windows-1251")
                    ? "Привет, мир! Это русский текст для проверки определения кодировки.\r\nСохранение исходного текста.\n"
                    : charset.equals("windows-1252")
                    ? "Résumé français: déjà vu, café, naïve, élève. “Hello” — £25 €30.\r\n"
                    : "Hello file editor. A long English line for BOM-less detection. Привет 😀\r\nSecond\rThird\n";
            for (boolean bom : new boolean[]{false, true}) {
                if (bom && charset.startsWith("windows")) continue;
                byte[] expected = fixtureBytes(charset, bom, content);
                File file = open(expected);
                assertEquals(new TextFileEncoding(charset, bom), activity.getTextFileEncoding());
                assertEquals(content, text());
                save();
                await(() -> !(boolean) field(tab(), "modified"));
                assertArrayEquals(expected, Files.readAllBytes(file.toPath()));
            }
        }
    }

    @Test public void manualReloadConversionAndReopenRetainSelection() throws Exception {
        byte[] original = "Привет, мир!".getBytes("UTF-8");
        File file = open(original);
        TextFileEncoding legacy = new TextFileEncoding("windows-1251", false);
        instrumentation.runOnMainSync(() -> activity.changeTextFileEncoding(legacy, true));
        await(() -> legacy.equals(activity.getTextFileEncoding()));
        String decoded = new String(original, "windows-1251");
        assertEquals(decoded, text());
        TextFileEncoding destination = new TextFileEncoding("UTF-16LE", true);
        instrumentation.runOnMainSync(() -> activity.changeTextFileEncoding(destination, false));
        save();
        // The write may complete asynchronously (e.g. Dead-Man guard), so
        // wait for the modified flag to clear before reading the file back,
        // as detectsAndSavesOriginalBytesThroughRealEditor does.
        await(() -> !(boolean) field(tab(), "modified"));
        assertArrayEquals(fixtureBytes("UTF-16LE", true, decoded), Files.readAllBytes(file.toPath()));
        closeEditor();
        launch(file);
        assertEquals(destination, activity.getTextFileEncoding());
        assertEquals(decoded, text());
    }

    @Test public void lossySaveAndWrongReloadKeepOriginalFileAndBuffer() throws Exception {
        String content = "Привет, мир! Это русский текст для проверки определения кодировки.\n";
        byte[] original = content.getBytes("windows-1251");
        File file = open(original);
        instrumentation.runOnMainSync(() -> activity.changeTextFileEncoding(TextFileEncoding.UTF8, true));
        await(() -> !(boolean) field(tab(), "loading"));
        assertEquals(content, text());
        instrumentation.runOnMainSync(() -> {
            fragment().getEditor().getText().insert(0, 0, "😀");
            activity.changeTextFileEncoding(new TextFileEncoding("windows-1252", false), false);
        });
        save();
        assertArrayEquals(original, Files.readAllBytes(file.toPath()));
        assertTrue(text().startsWith("😀"));
        assertTrue((boolean) field(tab(), "modified"));
    }

    @Test public void largeDocumentStreamingSavePreservesEncodingAndBom() throws Exception {
        StringBuilder value = new StringBuilder();
        while (value.length() < 70000) value.append("Hello café 😀\r\n");
        String content = value.toString();
        File file = open(fixtureBytes("UTF-16LE", true, content));
        instrumentation.runOnMainSync(() -> fragment().getEditor().getText().insert(0, 0, "Edit\r\n"));
        save();
        await(() -> !(boolean) field(tab(), "modified"));
        assertArrayEquals(fixtureBytes("UTF-16LE", true, "Edit\r\n" + content), Files.readAllBytes(file.toPath()));
    }
}
