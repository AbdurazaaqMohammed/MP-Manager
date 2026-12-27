package io.github.abdurazaaqmohammed.ui.reader.library;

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
import android.widget.AdapterView;
import android.widget.ListView;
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
import io.github.abdurazaaqmohammed.feature.reader.ReaderLibraryStore;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;
import io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibraryActivity;

/**
 * Library end-to-end: scan a fixture folder, metadata titles show, tapping
 * a book opens the unified reader, long-press favorite persists.
 * Requires the isolated regression application.
 */
@SdkSuppress(minSdkVersion = 26)
public class ReaderLibraryInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<Activity> activities = new ArrayList<>();
    private File fixtureDir;
    private File fb2File;

    @Before
    public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        // Deterministic state: drop persisted library data and view prefs.
        ReaderStore.deleteTree(new File(context.getFilesDir(), "reader-library"));
        ReaderStore.deleteTree(new File(context.getFilesDir(), "reader-store"));
        instrumentation.runOnMainSync(() -> PreferenceManager.getDefaultSharedPreferences(context)
                .edit().remove("reader_library_sort").remove("reader_library_group")
                .remove("reader_library_shelf").remove("reader_library_format")
                .remove("reader_library_tree").commit());

        fixtureDir = new File(context.getCacheDir(), "reader-library-fixture");
        ReaderStore.deleteTree(fixtureDir);
        assertTrue(fixtureDir.mkdirs());
        writeEpub(new File(fixtureDir, "great.epub"), "Library EPUB", "Jane Writer");
        Files.copy(new File(fixtureDir, "great.epub").toPath(),
                new File(fixtureDir, "great-copy.epub").toPath());
        fb2File = new File(fixtureDir, "tale.fb2");
        Files.write(fb2File.toPath(), ("<?xml version=\"1.0\"?>"
                + "<FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\">"
                + "<description><title-info><author><first-name>John</first-name>"
                + "<last-name>Night</last-name></author>"
                + "<book-title>Library FB2 Tale</book-title></title-info></description>"
                + "<body><section><p>x</p></section></body></FictionBook>")
                .getBytes(StandardCharsets.UTF_8));
        File pdf = new File(fixtureDir, "paper.pdf");
        Files.write(pdf.toPath(), ("%PDF-1.4\n1 0 obj\n<</Title (Library PDF)"
                + "/Author (Pdf Author)>>\nendobj\n").getBytes(StandardCharsets.ISO_8859_1));
        Files.write(new File(fixtureDir, "notes.txt").toPath(),
                "plain notes".getBytes(StandardCharsets.UTF_8));
    }

    @After
    public void tearDown() {
        for (Activity activity : activities) {
            instrumentation.runOnMainSync(activity::finish);
        }
        activities.clear();
    }

    @Test
    public void scansListsOpensAndFavorites() throws Exception {
        ReaderLibraryActivity activity = launchLibrary();
        await(() -> adapterCount(activity) == 4, "four books listed", 30_000);

        List<String> texts = allTexts(activity);
        assertTrue("epub title listed: " + texts, texts.contains("Library EPUB"));
        assertTrue("fb2 title listed", texts.contains("Library FB2 Tale"));
        assertTrue("pdf title listed", texts.contains("Library PDF"));
        assertTrue("txt title listed", texts.contains("notes"));
        long epubTitles = texts.stream().filter("Library EPUB"::equals).count();
        assertEquals("duplicate copies collapse to one row", 1, epubTitles);
        await(() -> allTexts(activity).stream().anyMatch(t -> t.contains("2 copies")),
                "copies count shown", 20_000);

        // Tap the EPUB row -> unified reader opens.
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                UnifiedReaderActivity.class.getName(), null, false);
        View epubRow = rowContaining(activity, "Library EPUB");
        assertNotNull("epub row found", epubRow);
        instrumentation.runOnMainSync(epubRow::performClick);
        Activity reader = instrumentation.waitForMonitorWithTimeout(monitor, 20_000);
        assertNotNull("unified reader opened from library", reader);
        activities.add(reader);
        instrumentation.runOnMainSync(reader::finish);

        // Long-press the FB2 row -> favorite via popup menu, persisted.
        View fb2Row = rowContaining(activity, "Library FB2 Tale");
        assertNotNull("fb2 row found", fb2Row);
        instrumentation.runOnMainSync(() -> fb2Row.performLongClick());
        assertTrue("favorite menu item clicked",
                clickMenuItem(context.getString(R.string.library_favorite)));
        await(() -> isFavorite(fb2File), "favorite persisted", 15_000);

        // Remove-duplicates action tombstones the extra copy in the store.
        epubRow = rowContaining(activity, "Library EPUB");
        assertNotNull("epub row found for duplicates", epubRow);
        instrumentation.runOnMainSync(epubRow::performLongClick);
        assertTrue("remove duplicates clicked",
                clickMenuItem(context.getString(R.string.library_remove_duplicates)));
        await(() -> {
            int[] state = duplicateStoreState();
            return state[0] == 1 && state[1] == 1;
        }, "one copy removed in store", 20_000);
        await(() -> allTexts(activity).stream().noneMatch(t -> t.contains("2 copies")),
                "copies badge cleared", 20_000);
    }

    /** [alive, removed] counts for the duplicated EPUB title in the persisted index. */
    private int[] duplicateStoreState() {
        ReaderLibraryStore library = new ReaderLibraryStore(
                new File(context.getFilesDir(), "reader-library"));
        int alive = 0;
        int removed = 0;
        for (ReaderLibraryStore.Entry entry : library.entries().values()) {
            if (entry.info != null && "Library EPUB".equals(entry.info.title)) {
                if (entry.removed) removed++;
                else alive++;
            }
        }
        return new int[]{alive, removed};
    }

    private boolean isFavorite(File file) {
        ReaderStore states = new ReaderStore(new File(context.getFilesDir(), "reader-store"));
        ReaderLibraryStore library = new ReaderLibraryStore(
                new File(context.getFilesDir(), "reader-library"));
        ReaderLibraryStore.Entry entry = library.byBookId(states.bookId(file));
        return entry != null && entry.favorite;
    }

    private ReaderLibraryActivity launchLibrary() {
        ReaderLibraryActivity activity = (ReaderLibraryActivity) instrumentation.startActivitySync(
                new Intent(context, ReaderLibraryActivity.class)
                        .putExtra(ReaderLibraryActivity.EXTRA_SCAN_ROOT,
                                fixtureDir.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        activities.add(activity);
        assertNotNull("Library launched", activity);
        return activity;
    }

    private int adapterCount(ReaderLibraryActivity activity) {
        Object adapter = onMain(() -> field(activity, "adapter"));
        if (adapter == null) return -1;
        try {
            return (Integer) adapter.getClass().getMethod("getItemCount").invoke(adapter);
        } catch (Exception e) {
            return -1;
        }
    }

    private List<String> allTexts(Activity activity) {
        List<String> texts = new ArrayList<>();
        View decor = onMain(() -> activity.getWindow().getDecorView());
        collectTexts(decor, texts);
        return texts;
    }

    private View rowContaining(Activity activity, String text) {
        View decor = onMain(() -> activity.getWindow().getDecorView());
        TextView title = findText(decor, text);
        return title == null ? null : (View) title.getParent();
    }

    private static void collectTexts(View view, List<String> out) {
        if (view instanceof TextView) out.add(((TextView) view).getText().toString());
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectTexts(group.getChildAt(i), out);
        }
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView && text.equals(((TextView) view).getText().toString())) {
            return (TextView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private boolean clickMenuItem(String label) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            ListView list = findMenuList();
            if (list != null && clickLabelInList(list, label)) return true;
            Thread.sleep(100);
        }
        return false;
    }

    private ListView findMenuList() {
        for (View root : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
            ListView found = findListView(root);
            if (found != null) return found;
        }
        return null;
    }

    private static ListView findListView(View view) {
        if (view instanceof ListView) return (ListView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                ListView found = findListView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private boolean clickLabelInList(ListView list, String label) {
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < list.getCount(); i++) {
                Object item = list.getAdapter().getItem(i);
                if (label.equals(String.valueOf(item))) {
                    View child = list.getChildAt(i);
                    list.performItemClick(child, i, list.getAdapter().getItemId(i));
                    clicked.set(true);
                    return;
                }
            }
        });
        return clicked.get();
    }

    private void writeEpub(File file, String title, String author) throws Exception {
        String opf = "<?xml version=\"1.0\"?>"
                + "<package xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                + "<metadata><dc:title>" + title + "</dc:title>"
                + "<dc:creator>" + author + "</dc:creator></metadata>"
                + "<manifest><item id=\"a\" href=\"a.xhtml\"/></manifest>"
                + "<spine><itemref idref=\"a\"/></spine></package>";
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("META-INF/container.xml"));
            zip.write(("<container><rootfiles><rootfile full-path=\"book.opf\"/>"
                    + "</rootfiles></container>").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("book.opf"));
            zip.write(opf.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("a.xhtml"));
            zip.write("<html><body>chapter</body></html>".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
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
        assertTrue(message + " (last check)", condition.check());
    }

    private static Object field(Object object, String name) {
        try {
            Field field = ReaderLibraryActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(object);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private interface Value<T> {
        T get() throws Exception;
    }

    private interface Condition {
        boolean check() throws Exception;
    }
}
