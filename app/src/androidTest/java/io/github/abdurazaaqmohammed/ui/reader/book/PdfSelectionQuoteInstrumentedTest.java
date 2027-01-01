package io.github.abdurazaaqmohammed.ui.reader.book;

import io.github.abdurazaaqmohammed.domain.reader.library.Bookmark;
import io.github.abdurazaaqmohammed.domain.reader.library.Quote;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.feature.reader.MupdfPack;
import io.github.abdurazaaqmohammed.feature.reader.PdfPageEngine;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;
import io.github.abdurazaaqmohammed.ui.reader.pdf.PdfHighlightOverlay;
import io.github.abdurazaaqmohammed.ui.reader.pdf.PdfZoomImageView;

/**
 * PDF word selection quote: long-press on a known drawn word hit-tests via
 * MuPDF char quads, the dialog saves that word with its page rect, and the
 * highlight overlay renders it. Requires the MuPDF pack (consent download
 * in setup when absent) and the isolated regression application.
 */
@SdkSuppress(minSdkVersion = 26)
public class PdfSelectionQuoteInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<Activity> activities = new ArrayList<>();
    private File pdfFile;

    @Before
    public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        ReaderStore.deleteTree(new File(context.getFilesDir(), "reader-store"));
        if (!MupdfPack.isInstalled(context)) {
            MupdfPack.ensureInstalled(context, null);
        }
        instrumentation.runOnMainSync(() -> PreferenceManager.getDefaultSharedPreferences(context)
                .edit().putString("reader_page_mode", "SCROLL").commit());
        pdfFile = writeFixture();
    }

    @After
    public void tearDown() {
        for (Activity activity : activities) {
            instrumentation.runOnMainSync(activity::finish);
        }
        activities.clear();
    }

    @Test
    public void longPressWordSavesQuoteWithRectAndHighlights() throws Exception {
        UnifiedReaderActivity activity = launch(pdfFile);
        await(() -> {
            PdfPageEngine engine = pdfEngine(activity);
            return engine != null && engine.hasPageTexts();
        }, "PDF engine with MuPDF text", 60_000);
        PdfPageEngine engine = pdfEngine(activity);
        assertEquals(2, engine.unitCount());
        assertTrue("no quads before selection", engine.searchQuads(0).isEmpty());

        float[] touch = awaitValue(() -> touchPointForWordCenter(activity),
                "page image laid out", 30_000);
        longPress(touch[0], touch[1]);

        TextView dialogText = awaitView(() -> findTextContaining("QuokkaZebra"),
                "quote dialog", 30_000);
        final TextView foundDialogText = dialogText;
        String captured = onMain(() -> foundDialogText.getText().toString());
        assertEquals("dialog shows exactly the hit word", "QuokkaZebra", captured.trim());

        View saveButton = awaitView(() -> findDialogButton(), "save button", 10_000);
        instrumentation.runOnMainSync(saveButton::performClick);

        await(() -> storedQuotes().size() == 1, "quote stored", 20_000);
        Quote quote = storedQuotes().get(0);
        assertEquals("QuokkaZebra", quote.text);
        assertEquals(0, quote.unit);
        assertTrue("rect present", quote.hasRect());
        assertTrue("rect x0 near drawn x=72: " + quote.rectX0,
                quote.rectX0 >= 50f && quote.rectX0 <= 100f);
        assertTrue("rect x1 right of word start: " + quote.rectX1,
                quote.rectX1 > quote.rectX0 && quote.rectX1 <= 340f);
        assertTrue("rect y0 above baseline 120: " + quote.rectY0,
                quote.rectY0 >= 70f && quote.rectY0 <= 118f);
        assertTrue("rect y1 near baseline: " + quote.rectY1,
                quote.rectY1 > quote.rectY0 && quote.rectY1 <= 150f);

        await(() -> !pdfEngine(activity).searchQuads(0).isEmpty(),
                "engine quote rects", 20_000);
        boolean rectMatches = false;
        for (float[] rect : pdfEngine(activity).searchQuads(0)) {
            if (Math.abs(rect[0] - quote.rectX0) < 2f && Math.abs(rect[1] - quote.rectY0) < 2f) {
                rectMatches = true;
            }
        }
        assertTrue("engine exposes the stored quote rect", rectMatches);

        await(() -> findMarkedOverlay(activity) != null, "overlay marked", 20_000);
    }

    private List<Quote> storedQuotes() {
        ReaderStore store = new ReaderStore(new File(context.getFilesDir(), "reader-store"));
        return store.load(pdfFile).quotes;
    }

    /** Screen point at the centre of the drawn needle word on page 1. */
    private float[] touchPointForWordCenter(UnifiedReaderActivity activity) {
        PdfZoomImageView image = firstPageImage(activity);
        if (image == null || image.getDrawable() == null || image.getHeight() < 1000) {
            return null;
        }
        int intrinsicW = image.getDrawable().getIntrinsicWidth();
        int intrinsicH = image.getDrawable().getIntrinsicHeight();
        // Page is 612x792pt; needle drawn at x=72, baseline y=120 (28px font).
        float bitmapX = 150f * intrinsicW / 612f;
        float bitmapY = 112f * intrinsicH / 792f;
        float[] points = {bitmapX, bitmapY};
        image.getImageMatrix().mapPoints(points);
        int[] screenLoc = new int[2];
        image.getLocationOnScreen(screenLoc);
        int[] decorLoc = new int[2];
        activity.getWindow().getDecorView().getLocationOnScreen(decorLoc);
        // touch dispatch coords are window-local; convert screen -> window.
        return new float[]{points[0] + screenLoc[0] - decorLoc[0],
                points[1] + screenLoc[1] - decorLoc[1]};
    }

    private PdfZoomImageView firstPageImage(UnifiedReaderActivity activity) {
        Object list = field(activity, "pageList");
        if (!(list instanceof RecyclerView)) return null;
        RecyclerView recycler = (RecyclerView) list;
        if (recycler.getChildCount() == 0) return null;
        View wrapper = recycler.getChildAt(0);
        if (wrapper instanceof PdfZoomImageView) return (PdfZoomImageView) wrapper;
        if (wrapper instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) wrapper;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (group.getChildAt(i) instanceof PdfZoomImageView) {
                    return (PdfZoomImageView) group.getChildAt(i);
                }
            }
        }
        return null;
    }

    private void longPress(float x, float y) throws Exception {
        long downTime = SystemClock.uptimeMillis();
        send(MotionEvent.ACTION_DOWN, downTime, SystemClock.uptimeMillis(), x, y);
        Thread.sleep(1000);
        send(MotionEvent.ACTION_UP, downTime, SystemClock.uptimeMillis(), x, y);
    }

    private void send(int action, long downTime, long eventTime, float x, float y) {
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[1];
        props[0] = new MotionEvent.PointerProperties();
        props[0].id = 0;
        props[0].toolType = MotionEvent.TOOL_TYPE_FINGER;
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[1];
        coords[0] = new MotionEvent.PointerCoords();
        coords[0].x = x;
        coords[0].y = y;
        coords[0].pressure = 1f;
        coords[0].size = 0f;
        coords[0].touchMajor = 40f;
        coords[0].touchMinor = 40f;
        MotionEvent event = MotionEvent.obtain(downTime, eventTime, action, 1, props, coords,
                0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
        instrumentation.sendPointerSync(event);
        event.recycle();
    }

    private File writeFixture() throws Exception {
        File pdf = File.createTempFile("pdf-selection-", ".pdf", context.getCacheDir());
        PdfDocument document = new PdfDocument();
        try (FileOutputStream out = new FileOutputStream(pdf)) {
            Paint paint = new Paint();
            paint.setTextSize(28);
            PdfDocument.Page first = document.startPage(
                    new PdfDocument.PageInfo.Builder(612, 792, 1).create());
            first.getCanvas().drawText("QuokkaZebra jumps far.", 72, 120, paint);
            first.getCanvas().drawText("ordinary filler text lower down", 72, 220, paint);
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

    private PdfPageEngine pdfEngine(UnifiedReaderActivity activity) {
        Object engine = onMain(() -> field(activity, "engine"));
        return engine instanceof PdfPageEngine ? (PdfPageEngine) engine : null;
    }

    private PdfHighlightOverlay findMarkedOverlay(
            UnifiedReaderActivity activity) {
        View decor = onMain(() -> activity.getWindow().getDecorView());
        List<PdfHighlightOverlay> found = new ArrayList<>();
        collectOverlays(decor, found);
        for (PdfHighlightOverlay overlay : found) {
            if (!overlay.getBitmapRects().isEmpty()) return overlay;
        }
        return null;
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

    private TextView findTextContaining(String needle) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            TextView found = findTextContaining(root, needle);
            if (found != null) return found;
        }
        return null;
    }

    private static TextView findTextContaining(View view, String needle) {
        if (view instanceof TextView
                && ((TextView) view).getText().toString().contains(needle)) {
            return (TextView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextContaining(group.getChildAt(i), needle);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View findDialogButton() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            View button = root.findViewById(android.R.id.button1);
            if (button != null && button.isShown()) return button;
        }
        return null;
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

    private <T extends View> T awaitView(Supplier<T> supplier, String message, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            T view = supplier.get();
            if (view != null) return view;
            Thread.sleep(100);
        }
        T view = supplier.get();
        assertNotNull(message, view);
        return view;
    }

    private float[] awaitValue(Supplier<float[]> supplier, String message, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            float[] value = onMain(supplier::get);
            if (value != null) return value;
            Thread.sleep(100);
        }
        float[] value = onMain(supplier::get);
        assertNotNull(message, value);
        return value;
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
                    activity, activity.session(), activity.pages, activity.chrome,
                    activity.web, activity.selection, activity.gestures, activity.marks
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

    private interface Supplier<T> {
        T get() throws Exception;
    }

    private interface Value<T> {
        T get() throws Exception;
    }

    private interface Condition {
        boolean check() throws Exception;
    }
}
