package io.github.abdurazaaqmohammed.ui.reader.book;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;


/**
 * Huffman/CDIC-compressed MOBI (compression 17480) opens and renders
 * through UnifiedReaderActivity with no engine pack.
 * Fixture: androidTest/assets/huffman-sample.mobi, generated with a
 * Huff/CDIC encoder and validated byte-exact against calibre's decoder.
 */
@SdkSuppress(minSdkVersion = 26)
public class UnifiedHuffmanMobiInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<UnifiedReaderActivity> activities = new ArrayList<>();

    @Before
    public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
    }

    @After
    public void tearDown() {
        for (UnifiedReaderActivity activity : activities) {
            instrumentation.runOnMainSync(activity::finish);
        }
        activities.clear();
    }

    @Test
    public void huffmanMobiOpensInUnifiedReader() throws Exception {
        File mobi = copyFixture();
        UnifiedReaderActivity activity = launch(mobi);

        await(() -> onMain(() -> field(activity, "engine")) != null, "MOBI engine open");
        ReaderEngine engine = onMain(() -> field(activity, "engine"));
        assertEquals(ReaderFormat.MOBI, engine.format());
        assertTrue("one chapter", engine.unitCount() >= 1);

        String text = engine.unitText(0);
        assertNotNull(text);
        assertTrue("decoded heading", text.contains("Huffman Chapter"));
        assertTrue("decoded body", text.contains("Hello huffman world"));
        assertTrue("decoded closing paragraph", text.contains("Numbers 0123456789"));
        assertEquals(1, engine.search("huffman world").size());

        File chapter = engine.chapterFile(0);
        assertNotNull(chapter);
        assertTrue("chapter file exists", chapter.isFile() && chapter.length() > 0);
        assertTrue("activity still open", !activity.isFinishing());
    }

    private File copyFixture() throws Exception {
        File out = new File(context.getCacheDir(), "huffman-sample.mobi");
        try (InputStream in = instrumentation.getContext().getAssets().open("huffman-sample.mobi");
             OutputStream os = new FileOutputStream(out)) {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) os.write(buffer, 0, read);
        }
        return out;
    }

    private UnifiedReaderActivity launch(File file) {
        UnifiedReaderActivity activity = (UnifiedReaderActivity) instrumentation.startActivitySync(
                new Intent(context, UnifiedReaderActivity.class)
                        .putExtra(UnifiedReaderActivity.EXTRA_FILE_PATH, file.getAbsolutePath())
                        .putExtra(UnifiedReaderActivity.EXTRA_FILE_NAME, file.getName())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        activities.add(activity);
        assertNotNull("Unified reader launched", activity);
        return activity;
    }

    private <T> T onMain(Value<T> value) {
        AtomicReference<T> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                result.set(value.get());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return result.get();
    }

    private static void await(Condition condition, String message) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.check()) return;
            Thread.sleep(50);
        }
        assertTrue(message, condition.check());
    }

    private static Object[] lookupTargets(Object object) {
        if (object instanceof UnifiedReaderActivity) {
            UnifiedReaderActivity activity = (UnifiedReaderActivity) object;
            return new Object[]{
                    activity, activity.session(), activity.chrome, activity.pages,
                    activity.web, activity.marks, activity.selection, activity.gestures,
                    activity.theme, activity.search, activity.tts
            };
        }
        return new Object[]{object};
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object object, String name) {
        for (Object target : lookupTargets(object)) {
            if (target == null) continue;
            for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
                try {
                    Field field = type.getDeclaredField(name);
                    field.setAccessible(true);
                    return (T) field.get(target);
                } catch (NoSuchFieldException ignored) {
                    // Try next superclass or controller owner.
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            }
        }
        throw new AssertionError(new NoSuchFieldException(name));
    }

    private interface Value<T> {
        T get() throws Exception;
    }

    private interface Condition {
        boolean check() throws Exception;
    }
}
