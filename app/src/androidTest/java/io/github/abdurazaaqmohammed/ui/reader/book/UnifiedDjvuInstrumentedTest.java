package io.github.abdurazaaqmohammed.ui.reader.book;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.reader.DjvuPack;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;

/**
 * Real DJVU end-to-end: consent dialog, verified DjVuLibre pack download,
 * engine open through UnifiedReaderActivity, first page renders non-blank.
 * Fixture: androidTest/assets/reader-sample.djvu — Wikimedia Commons
 * File:Example.djvu (3 pages, Ghostscript examples, free software license).
 * Requires the isolated regression application and network to the MuPDF
 * Maven repository, like the other pack device tests.
 */
@SdkSuppress(minSdkVersion = 26)
public class UnifiedDjvuInstrumentedTest {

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
    public void djvuOpensAfterConsentAndFirstPageRenders() throws Exception {
        // Force the consent path even if an earlier pack test installed the libs.
        for (File installed : new File[]{DjvuPack.libdjvuFile(context), DjvuPack.jniFile(context)}) {
            if (installed.isFile()) {
                assertTrue("pack lib removed for consent path", installed.delete());
            }
        }
        File djvu = copyFixture();

        UnifiedReaderActivity activity = launch(djvu);
        clickConsentDownload(activity);

        await(() -> onMain(() -> field(activity, "engine")) != null,
                "DJVU engine open after pack download", 180_000);
        ReaderEngine engine = onMain(() -> field(activity, "engine"));
        assertEquals(ReaderFormat.DJVU, engine.format());
        assertEquals("fixture page count", 3, engine.unitCount());

        Bitmap firstPage = engine.renderPage(0, 1000);
        assertNotNull("first page renders", firstPage);
        assertTrue("rendered width", firstPage.getWidth() >= 900);
        int nonWhite = countNonWhite(firstPage);
        int total = firstPage.getWidth() * firstPage.getHeight();
        firstPage.recycle();
        assertTrue("first page is not blank (non-white=" + nonWhite + "/" + total + ")",
                nonWhite > total / 50);
        assertTrue("activity still open", !activity.isFinishing());
    }

    private File copyFixture() throws Exception {
        File out = new File(context.getCacheDir(), "reader-sample.djvu");
        try (InputStream in = instrumentation.getContext().getAssets().open("reader-sample.djvu");
             OutputStream os = new FileOutputStream(out)) {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) os.write(buffer, 0, read);
        }
        assertEquals("fixture size", 212_046L, out.length());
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

    private void clickConsentDownload(UnifiedReaderActivity activity) throws Exception {
        String label = context.getString(R.string.reader_pack_install);
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            View button = findDialogButton(label);
            if (button != null) {
                instrumentation.runOnMainSync(button::performClick);
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Consent download button not found: " + label);
    }

    private View findDialogButton(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            View button = root.findViewById(android.R.id.button1);
            if (button instanceof TextView && text.equals(((TextView) button).getText().toString())) {
                return button;
            }
        }
        return null;
    }

    private static int countNonWhite(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        // Sample a coarse grid instead of allocating the whole page.
        int stepX = Math.max(1, width / 400);
        int stepY = Math.max(1, height / 400);
        int count = 0;
        int sampled = 0;
        for (int y = 0; y < height; y += stepY) {
            for (int x = 0; x < width; x += stepX) {
                int pixel = bitmap.getPixel(x, y);
                sampled++;
                int r = (pixel >> 16) & 0xFF;
                int g = (pixel >> 8) & 0xFF;
                int b = pixel & 0xFF;
                if (r < 240 || g < 240 || b < 240) count++;
            }
        }
        // Scale the sample count back to full-page terms for the assertion ratio.
        return sampled == 0 ? 0 : count * (width * height / sampled);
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

    private static void await(Condition condition, String message, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.check()) return;
            Thread.sleep(100);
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
