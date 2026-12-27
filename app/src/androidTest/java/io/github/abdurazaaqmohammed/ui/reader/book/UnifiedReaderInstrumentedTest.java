package io.github.abdurazaaqmohammed.ui.reader.book;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.os.SystemClock;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.feature.epub.EpubFixtures;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;

/**
 * Unified reader smoke branches: EPUB chapter restore, TXT search + bookmark,
 * PDF page restore. Requires the isolated regression application.
 */
@SdkSuppress(minSdkVersion = 26)
public class UnifiedReaderInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<UnifiedReaderActivity> activities = new ArrayList<>();

    @Before
    public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        // Clear persisted state (including content-hash alias files) so re-runs on the
        // same device with identical fixture bytes cannot inherit earlier bookmarks.
        io.github.abdurazaaqmohammed.feature.reader.ReaderStore.deleteTree(
                new File(context.getFilesDir(), "reader-store"));
    }

    @After
    public void tearDown() {
        for (UnifiedReaderActivity activity : activities) {
            instrumentation.runOnMainSync(activity::finish);
        }
        activities.clear();
    }

    @Test
    public void epubRestoresSavedChapter() throws Exception {
        File epub = EpubFixtures.nestedBook(context.getCacheDir());
        ReaderStore store = new ReaderStore(new File(context.getFilesDir(), "reader-store"));
        ReaderStore.BookState state = store.load(epub);
        state.unit = 2;
        store.save(epub, state);

        UnifiedReaderActivity activity = launch(epub, "fixture.epub");
        await(() -> onMain(() -> field(activity, "engine")) != null, "EPUB engine open");
        ReaderEngine engine = onMain(() -> field(activity, "engine"));
        assertEquals(ReaderFormat.EPUB, engine.format());
        assertEquals(3, engine.unitCount());
        assertEquals(2, (int) onMain(() -> field(activity, "currentUnit")));
    }

    @Test
    public void txtSearchesAndBookmarks() throws Exception {
        File txt = File.createTempFile("unified-", ".txt", context.getCacheDir());
        Files.write(txt.toPath(),
                "Alpha line.\n\nA needle sentence here.\n\nOmega line.\n".getBytes(StandardCharsets.UTF_8));

        UnifiedReaderActivity activity = launch(txt, txt.getName());
        await(() -> onMain(() -> field(activity, "engine")) != null, "TXT engine open");
        ReaderEngine engine = onMain(() -> field(activity, "engine"));
        assertEquals(ReaderFormat.TXT, engine.format());
        List<ReaderEngine.SearchHit> hits = engine.search("needle");
        assertEquals(1, hits.size());

        onMain(() -> {
            invoke(activity, "addBookmark");
            return null;
        });
        ReaderStore store = new ReaderStore(new File(context.getFilesDir(), "reader-store"));
        assertEquals(1, store.load(txt).bookmarks.size());
    }

    @Test
    public void pdfRestoresSavedPage() throws Exception {
        File pdf = writePdf(3);
        ReaderStore store = new ReaderStore(new File(context.getFilesDir(), "reader-store"));
        ReaderStore.BookState state = store.load(pdf);
        state.unit = 1;
        store.save(pdf, state);

        UnifiedReaderActivity activity = launch(pdf, "pages.pdf");
        await(() -> onMain(() -> field(activity, "engine")) != null, "PDF engine open");
        ReaderEngine engine = onMain(() -> field(activity, "engine"));
        assertEquals(ReaderFormat.PDF, engine.format());
        assertEquals(3, engine.unitCount());
        assertEquals(1, (int) onMain(() -> field(activity, "currentUnit")));
    }

    private File writePdf(int pages) throws Exception {
        File pdf = File.createTempFile("unified-", ".pdf", context.getCacheDir());
        PdfDocument document = new PdfDocument();
        try (FileOutputStream out = new FileOutputStream(pdf)) {
            Paint paint = new Paint();
            for (int i = 0; i < pages; i++) {
                PdfDocument.Page page = document.startPage(
                        new PdfDocument.PageInfo.Builder(300, 600, i + 1).create());
                page.getCanvas().drawText("Page " + (i + 1), 20, 40, paint);
                document.finishPage(page);
            }
            document.writeTo(out);
        } finally {
            document.close();
        }
        return pdf;
    }

    private UnifiedReaderActivity launch(File file, String name) {
        UnifiedReaderActivity activity = (UnifiedReaderActivity) instrumentation.startActivitySync(
                new Intent(context, UnifiedReaderActivity.class)
                        .putExtra(UnifiedReaderActivity.EXTRA_FILE_PATH, file.getAbsolutePath())
                        .putExtra(UnifiedReaderActivity.EXTRA_FILE_NAME, name)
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
        long deadline = SystemClock.uptimeMillis() + 20_000;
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

    private static void invoke(Object object, String name) {
        for (Object target : lookupTargets(object)) {
            if (target == null) continue;
            try {
                Method method = target.getClass().getDeclaredMethod(name);
                method.setAccessible(true);
                method.invoke(target);
                return;
            } catch (NoSuchMethodException ignored) {
                // Try next controller owner.
            } catch (InvocationTargetException e) {
                throw new AssertionError(e.getCause());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        throw new AssertionError(new NoSuchMethodException(name));
    }

    private interface Value<T> {
        T get() throws Exception;
    }

    private interface Condition {
        boolean check() throws Exception;
    }
}
