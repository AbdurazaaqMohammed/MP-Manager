package io.github.abdurazaaqmohammed.ui.reader.book;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.feature.reader.MupdfPack;
import io.github.abdurazaaqmohammed.feature.reader.PdfPageEngine;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;
import io.github.abdurazaaqmohammed.ui.reader.pdf.PdfHighlightOverlay;

/**
 * PDF search highlighting: before a search the page overlay is empty;
 * after searching for a word drawn at a known position, MuPDF quads land
 * on that region and the overlay actually paints highlight pixels.
 * Requires the isolated regression application and the MuPDF pack.
 */
@SdkSuppress(minSdkVersion = 26)
public class PdfSearchHighlightInstrumentedTest {

    private static final String NEEDLE = "FindMeWord";
    private static final float NEEDLE_X = 72f;
    private static final float NEEDLE_BASELINE_Y = 100f;

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<UnifiedReaderActivity> activities = new ArrayList<>();

    @Before
    public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        if (!MupdfPack.isInstalled(context)) {
            MupdfPack.ensureInstalled(context, null);
        }
        instrumentation.runOnMainSync(() -> PreferenceManager.getDefaultSharedPreferences(context)
                .edit().putString("reader_page_mode", "SCROLL").commit());
    }

    @After
    public void tearDown() {
        for (UnifiedReaderActivity activity : activities) {
            instrumentation.runOnMainSync(activity::finish);
        }
        activities.clear();
    }

    @Test
    public void searchMarksNeedleRegionAfterBeingEmptyBefore() throws Exception {
        File pdf = writeFixture();
        UnifiedReaderActivity activity = launch(pdf);

        await(() -> {
            PdfPageEngine engine = pdfEngine(activity);
            return engine != null && engine.hasPageTexts();
        }, "PDF engine with MuPDF text", 60_000);
        PdfPageEngine engine = pdfEngine(activity);
        assertEquals(2, engine.unitCount());

        // BEFORE: no quads anywhere, overlays paint nothing.
        await(() -> !findOverlays(activity).isEmpty(), "page overlay present", 30_000);
        assertTrue("no quads before search", engine.searchQuads(0).isEmpty());
        assertTrue("no quads on page 2 before search", engine.searchQuads(1).isEmpty());
        for (PdfHighlightOverlay overlay : findOverlays(activity)) {
            assertTrue("overlay empty before search", overlay.getBitmapRects().isEmpty());
        }

        onMain(() -> {
            invoke(activity, "runSearch", new Class<?>[]{String.class}, NEEDLE);
            return null;
        });

        await(() -> !pdfEngine(activity).searchQuads(0).isEmpty(),
                "MuPDF quads after search", 60_000);

        // AFTER (engine): quads sit on the drawn needle, nothing on page 2.
        List<float[]> quads = engine.searchQuads(0);
        float[] rect = quads.get(0);
        assertTrue("quad x0 near drawn x: " + rect[0], rect[0] >= 55f && rect[0] <= 95f);
        assertTrue("quad x1 right of x0", rect[2] > rect[0] && rect[2] <= 280f);
        assertTrue("quad y0 above baseline region: " + rect[1],
                rect[1] >= 55f && rect[1] <= NEEDLE_BASELINE_Y);
        assertTrue("quad y1 below y0 near baseline: " + rect[3],
                rect[3] > rect[1] && rect[3] <= NEEDLE_BASELINE_Y + 30f);
        assertTrue("no quads on filler page", engine.searchQuads(1).isEmpty());

        // AFTER (view): an overlay holds rects and paints highlight pixels.
        await(() -> findMarkedOverlay(activity) != null, "overlay marked after search", 30_000);
        PdfHighlightOverlay overlay = findMarkedOverlay(activity);
        assertTrue("overlay laid out", overlay.getWidth() > 0 && overlay.getHeight() > 0);
        int painted = countHighlightPixels(overlay);
        assertTrue("overlay paints highlight pixels: " + painted, painted > 100);
    }

    private File writeFixture() throws Exception {
        File pdf = File.createTempFile("pdf-highlight-", ".pdf", context.getCacheDir());
        PdfDocument document = new PdfDocument();
        try (FileOutputStream out = new FileOutputStream(pdf)) {
            Paint paint = new Paint();
            paint.setTextSize(24);
            PdfDocument.Page first = document.startPage(
                    new PdfDocument.PageInfo.Builder(612, 792, 1).create());
            first.getCanvas().drawText(NEEDLE, NEEDLE_X, NEEDLE_BASELINE_Y, paint);
            first.getCanvas().drawText("ordinary filler text on this page", 72, 140, paint);
            first.getCanvas().drawText("more filler lower down", 72, 400, paint);
            document.finishPage(first);
            PdfDocument.Page second = document.startPage(
                    new PdfDocument.PageInfo.Builder(612, 792, 2).create());
            second.getCanvas().drawText("second page filler only", 72, 120, paint);
            document.finishPage(second);
            document.writeTo(out);
        } finally {
            document.close();
        }
        return pdf;
    }

    private int countHighlightPixels(PdfHighlightOverlay overlay) {
        Bitmap bitmap = Bitmap.createBitmap(overlay.getWidth(), overlay.getHeight(),
                Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.WHITE);
            overlay.draw(new Canvas(bitmap));
            int count = 0;
            for (int y = 0; y < bitmap.getHeight(); y += 2) {
                for (int x = 0; x < bitmap.getWidth(); x += 2) {
                    int pixel = bitmap.getPixel(x, y);
                    int r = (pixel >> 16) & 0xFF;
                    int g = (pixel >> 8) & 0xFF;
                    int b = pixel & 0xFF;
                    // Amber fill/stroke blended over white: blue drops well below 255.
                    if (b < 220 && g < 245 && !(r > 250 && g > 250)) count++;
                }
            }
            return count;
        } finally {
            bitmap.recycle();
        }
    }

    private PdfHighlightOverlay findMarkedOverlay(UnifiedReaderActivity activity) {
        for (PdfHighlightOverlay overlay : findOverlays(activity)) {
            if (!overlay.getBitmapRects().isEmpty()) return overlay;
        }
        return null;
    }

    private List<PdfHighlightOverlay> findOverlays(UnifiedReaderActivity activity) {
        List<PdfHighlightOverlay> found = new ArrayList<>();
        View decor = onMain(() -> activity.getWindow().getDecorView());
        collectOverlays(decor, found);
        return found;
    }

    private static void collectOverlays(View view,
                                        List<PdfHighlightOverlay> out) {
        if (view instanceof PdfHighlightOverlay) {
            out.add((PdfHighlightOverlay) view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectOverlays(group.getChildAt(i), out);
        }
    }

    private PdfPageEngine pdfEngine(UnifiedReaderActivity activity) {
        Object engine = onMain(() -> field(activity, "engine"));
        return engine instanceof PdfPageEngine ? (PdfPageEngine) engine : null;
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
                    activity.web, activity.search, activity.selection, activity.marks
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

    private static void invoke(Object object, String name, Class<?>[] types, Object... args)
            throws Exception {
        for (Object target : lookupTargets(object)) {
            if (target == null) continue;
            try {
                Method method = target.getClass().getDeclaredMethod(name, types);
                method.setAccessible(true);
                method.invoke(target, args);
                return;
            } catch (NoSuchMethodException ignored) {
                // Try next controller owner.
            }
        }
        throw new NoSuchMethodException(name);
    }

    private interface Value<T> {
        T get() throws Exception;
    }

    private interface Condition {
        boolean check() throws Exception;
    }
}
