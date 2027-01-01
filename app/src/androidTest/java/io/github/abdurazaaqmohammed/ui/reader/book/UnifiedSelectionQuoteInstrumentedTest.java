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
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.epub.EpubBook;
import io.github.abdurazaaqmohammed.feature.reader.EpubEngine;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;

/**
 * Real text selection -> quote: long-press+drag on the first line selects
 * known text, the selection ActionMode carries our Add-quote item, saving
 * stores the captured selection (anchored) in ReaderStore and the chapter
 * HTML gains a mark highlight around it.
 */
@SdkSuppress(minSdkVersion = 27)
public class UnifiedSelectionQuoteInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<Activity> activities = new ArrayList<>();
    private File epubFile;

    @Before
    public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        ReaderStore.deleteTree(new File(context.getFilesDir(), "reader-store"));
        instrumentation.runOnMainSync(() -> {
            android.content.ClipboardManager clipboard = context.getSystemService(
                    android.content.ClipboardManager.class);
            if (clipboard != null) clipboard.clearPrimaryClip();
        });
        instrumentation.runOnMainSync(() -> PreferenceManager.getDefaultSharedPreferences(context)
                .edit().putInt("reader_font_size", 34).putInt("reader_margin_dp", 0)
                .commit());
        epubFile = writeEpub();
    }

    @After
    public void tearDown() {
        for (Activity activity : activities) {
            instrumentation.runOnMainSync(activity::finish);
        }
        activities.clear();
    }

    @Test
    public void selectionQuoteStoresSelectedTextAndHighlights() throws Exception {
        UnifiedReaderActivity activity = launch(epubFile);
        await(() -> onMain(() -> field(activity, "engine")) != null, "engine open", 30_000);
        await(() -> onMain(() -> {
            WebView webView = field(activity, "webView");
            return webView != null && webView.getProgress() == 100;
        }), "chapter rendered", 30_000);

        selectFirstLine(activity);
        await(() -> (Boolean) onMain(() -> field(activity, "selectionActive")),
                "selection mode started", 20_000);

        // Isolate gesture vs capture: click the toolbar Copy item through
        // UiAutomator (reliable injection) and read the clipboard directly.
        androidx.test.uiautomator.UiObject2 copyObject = null;
        {
            long copyDeadline = SystemClock.uptimeMillis() + 15_000;
            androidx.test.uiautomator.UiDevice device =
                    androidx.test.uiautomator.UiDevice.getInstance(instrumentation);
            while (SystemClock.uptimeMillis() < copyDeadline && copyObject == null) {
                copyObject = device.findObject(androidx.test.uiautomator.By.desc("Copy"));
                if (copyObject == null) Thread.sleep(150);
            }
            assertNotNull("copy object found", copyObject);
            copyObject.click();
        }
        String clipboard = "";
        {
            long clipDeadline = SystemClock.uptimeMillis() + 6_000;
            while (SystemClock.uptimeMillis() < clipDeadline) {
                clipboard = onMain(() -> {
                    android.content.ClipboardManager cm = context.getSystemService(
                            android.content.ClipboardManager.class);
                    if (cm == null || !cm.hasPrimaryClip()) return "";
                    android.content.ClipData clip = cm.getPrimaryClip();
                    if (clip == null || clip.getItemCount() == 0) return "";
                    CharSequence text = clip.getItemAt(0).coerceToText(context);
                    return text == null ? "" : text.toString();
                });
                if (clipboard.contains("QuokkaZebra")) break;
                Thread.sleep(150);
            }
        }
        assertTrue("clipboard after UiAutomator Copy contains needle: " + clipboard
                + "; " + touchDebug, clipboard.contains("QuokkaZebra"));
        assertTrue("clipboard is not whole document: " + clipboard,
                !clipboard.contains("Second paragraph"));

        // Copy dismissed the selection mode; select the word again.
        selectFirstLine(activity);
        await(() -> (Boolean) onMain(() -> field(activity, "selectionActive")),
                "selection mode restarted", 20_000);

        long deadline = SystemClock.uptimeMillis() + 30_000;
        boolean clicked = false;
        while (SystemClock.uptimeMillis() < deadline && !clicked) {
            clicked = clickQuoteItem();
            if (!clicked) Thread.sleep(150);
        }
        assertTrue("selection quote item clicked; windows: " + dumpWindows(), clicked);

        TextView dialogText = null;
        {
            long dialogDeadline = SystemClock.uptimeMillis() + 20_000;
            while (SystemClock.uptimeMillis() < dialogDeadline && dialogText == null) {
                dialogText = findTextContaining("QuokkaZebra");
                if (dialogText == null) Thread.sleep(150);
            }
        }
        assertNotNull("quote dialog; selectionActive="
                + onMain(() -> field(activity, "selectionActive"))
                + "; windows: " + dumpWindows(), dialogText);
        final TextView foundDialogText = dialogText;
        String captured = onMain(() -> foundDialogText.getText().toString());
        assertTrue("captured selection starts with the known word: " + captured
                        + "; touch=" + touchDebug, captured.startsWith("QuokkaZebra"));
        assertTrue("captured selection is short (not the excerpt fallback): "
                + captured.length(), captured.length() < 120);

        View saveButton = awaitView(() -> findDialogButton(), "save button", 10_000);
        instrumentation.runOnMainSync(saveButton::performClick);

        await(() -> storedQuotes().size() == 1, "quote stored", 20_000);
        Quote quote = storedQuotes().get(0);
        assertEquals("stored text matches the selection", captured.trim(), quote.text);
        assertEquals(0, quote.unit);
        assertTrue("suffix anchor present: " + quote.suffix, quote.suffix.contains("far"));

        await(() -> highlightedHtml(activity) != null, "highlighted chapter", 20_000);
        String html = highlightedHtml(activity);
        int markAt = html.indexOf("<mark");
        assertTrue("mark present", markAt >= 0);
        int needleAt = html.indexOf("QuokkaZebra");
        int closeAt = html.indexOf("</mark>", markAt);
        assertTrue("needle inside mark", needleAt > markAt && needleAt < closeAt);
    }

    private List<Quote> storedQuotes() {
        ReaderStore store = new ReaderStore(new File(context.getFilesDir(), "reader-store"));
        return store.load(epubFile).quotes;
    }

    private String highlightedHtml(UnifiedReaderActivity activity) throws Exception {
        ReaderEngine engine = onMain(() -> field(activity, "engine"));
        if (!(engine instanceof EpubEngine)) return null;
        EpubBook book = ((EpubEngine) engine).book();
        File[] files = book.rootDir.listFiles();
        if (files == null) return null;
        for (File file : files) {
            if (file.getName().contains("-q") && file.getName().endsWith(".html")) {
                String html = Files.readString(file.toPath());
                if (html.contains("<mark")) return html;
            }
        }
        return null;
    }

    private String touchDebug = "?";
    private String calibrationDebug = "?";

    private void selectFirstLine(UnifiedReaderActivity activity) throws Exception {
        androidx.test.uiautomator.UiDevice device =
                androidx.test.uiautomator.UiDevice.getInstance(instrumentation);
        androidx.test.uiautomator.UiObject2 target = null;
        long deadline = SystemClock.uptimeMillis() + 20_000;
        while (SystemClock.uptimeMillis() < deadline && target == null) {
            target = device.findObject(
                    androidx.test.uiautomator.By.textContains("QuokkaZebra"));
            if (target == null) Thread.sleep(150);
        }
        assertNotNull("word object found for long-click", target);
        touchDebug = "bounds=" + target.getVisibleBounds();
        target.longClick();
    }

    private boolean clickQuoteItem() throws Exception {
        String label = context.getString(R.string.reader_add_quote);
        View direct = findByContentDescription(label);
        if (direct != null) {
            instrumentation.runOnMainSync(direct::performClick);
            return true;
        }
        android.widget.ListView popup = findMenuList();
        if (popup != null && clickLabelInList(popup, label)) return true;
        View overflow = findByContentDescription("More options");
        if (overflow != null) {
            instrumentation.runOnMainSync(overflow::performClick);
            Thread.sleep(300);
            popup = findMenuList();
            return popup != null && clickLabelInList(popup, label);
        }
        return false;
    }

    private android.widget.ListView findMenuList() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            android.widget.ListView found = findListView(root);
            if (found != null) return found;
        }
        return null;
    }

    private static android.widget.ListView findListView(View view) {
        if (view instanceof android.widget.ListView) return (android.widget.ListView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                android.widget.ListView found = findListView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private boolean clickLabelInList(android.widget.ListView list, String label) {
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            if (list.getAdapter() == null) return;
            for (int i = 0; i < list.getCount(); i++) {
                if (label.equals(String.valueOf(list.getAdapter().getItem(i)))) {
                    list.performItemClick(list.getChildAt(i), i,
                            list.getAdapter().getItemId(i));
                    clicked.set(true);
                    return;
                }
            }
        });
        return clicked.get();
    }

    private String dumpWindows() {
        StringBuilder out = new StringBuilder();
        for (View root : WindowInspector.getGlobalWindowViews()) {
            out.append(" [window ");
            dumpView(root, out, 0);
            out.append(']');
            if (out.length() > 3000) break;
        }
        return out.toString();
    }

    private static void dumpView(View view, StringBuilder out, int depth) {
        if (out.length() > 3000) return;
        CharSequence cd = view.getContentDescription();
        if (cd != null && cd.length() > 0) {
            out.append("cd=").append(cd).append("; ");
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.length() > 0) out.append("txt=").append(text).append("; ");
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) dumpView(group.getChildAt(i), out, depth + 1);
        }
    }

    private View findByContentDescription(String description) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            View found = findByContentDescription(root, description);
            if (found != null) return found;
        }
        return null;
    }

    private static View findByContentDescription(View view, String description) {
        CharSequence contentDescription = view.getContentDescription();
        if (contentDescription != null && description.contentEquals(contentDescription)) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByContentDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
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

    private File writeEpub() throws Exception {
        File epub = File.createTempFile("selection-quote-", ".epub", context.getCacheDir());
        String chapter = "<html><head><title>Chapter One</title></head><body>"
                + "<p style=\"font-size:48px;line-height:1.2;margin:0\">QuokkaZebra</p>"
                + "<p>jumps far over the lazy dog near the river bank today.</p>"
                + "<p>Second paragraph follows here with more ordinary words.</p>"
                + "</body></html>";
        String opf = "<?xml version=\"1.0\"?>"
                + "<package xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                + "<metadata><dc:title>Selection Book</dc:title></metadata>"
                + "<manifest><item id=\"c1\" href=\"c1.xhtml\"/></manifest>"
                + "<spine><itemref idref=\"c1\"/></spine></package>";
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(epub))) {
            zip.putNextEntry(new ZipEntry("META-INF/container.xml"));
            zip.write(("<container><rootfiles><rootfile full-path=\"book.opf\"/>"
                    + "</rootfiles></container>").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("book.opf"));
            zip.write(opf.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("c1.xhtml"));
            zip.write(chapter.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return epub;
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
