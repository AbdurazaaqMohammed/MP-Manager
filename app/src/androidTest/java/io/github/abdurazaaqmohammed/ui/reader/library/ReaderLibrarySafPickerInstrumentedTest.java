package io.github.abdurazaaqmohammed.ui.reader.library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.UiScrollable;
import androidx.test.uiautomator.UiSelector;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;
import io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibraryActivity;

/**
 * Drives the real SAF folder-picker flow on device: opens the library via
 * the built-in tool launcher entry, runs the system DocumentsUI picker,
 * chooses a fixture folder inside the app-specific external files dir
 * (outside the default Downloads scan root), and asserts the library
 * rescans and lists that folder's books with the tree URI persisted.
 */
@SdkSuppress(minSdkVersion = 29)
public class ReaderLibrarySafPickerInstrumentedTest {

    private static final String FOLDER_NAME = "ReaderSafTest";
    private static final String EPUB_TITLE = "SAF Picked EPUB";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<Activity> activities = new ArrayList<>();
    private File fixtureDir;

    @Before
    public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        ReaderStore.deleteTree(new File(context.getFilesDir(), "reader-library"));
        instrumentation.runOnMainSync(() -> PreferenceManager.getDefaultSharedPreferences(context)
                .edit().remove("reader_library_tree").remove("reader_library_sort")
                .remove("reader_library_group").remove("reader_library_shelf")
                .remove("reader_library_format").commit());

        // Seed public Documents via MediaStore (no permission needed for
        // app-owned media). DocumentsUI blocks Android/data entirely, and
        // Documents is outside the library's default Downloads scan root,
        // so only the picker flow can surface these books.
        deleteSeededFiles();
        seededUris.add(insertMediaFile("picked.epub", "application/epub+zip",
                epubBytes(EPUB_TITLE, "Picker Author")));
        seededUris.add(insertMediaFile("picked.txt", "text/plain",
                "picked text".getBytes(StandardCharsets.UTF_8)));
    }

    @After
    public void tearDown() {
        for (Activity activity : activities) {
            instrumentation.runOnMainSync(activity::finish);
        }
        activities.clear();
        deleteSeededFiles();
    }

    private final List<Uri> seededUris = new ArrayList<>();

    private Uri insertMediaFile(String displayName, String mime, byte[] bytes) throws Exception {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOCUMENTS + "/" + FOLDER_NAME + "/");
        Uri uri = context.getContentResolver().insert(
                MediaStore.Files.getContentUri("external"), values);
        assertNotNull("media insert for " + displayName, uri);
        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            out.write(bytes);
        }
        try (android.database.Cursor cursor = context.getContentResolver().query(uri,
                new String[]{MediaStore.MediaColumns.RELATIVE_PATH}, null, null, null)) {
            assertTrue("Fixture row present", cursor != null && cursor.moveToFirst());
            assertEquals("Fixture remains in its selected folder",
                    Environment.DIRECTORY_DOCUMENTS + "/" + FOLDER_NAME + "/", cursor.getString(0));
        }
        return uri;
    }

    private void deleteSeededFiles() {
        try {
            String selection = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?";
            String[] args = {Environment.DIRECTORY_DOCUMENTS + "/" + FOLDER_NAME + "%"};
            try (android.database.Cursor cursor = context.getContentResolver().query(
                    MediaStore.Files.getContentUri("external"),
                    new String[]{MediaStore.MediaColumns._ID}, selection, args, null)) {
                while (cursor != null && cursor.moveToNext()) {
                    long id = cursor.getLong(0);
                    context.getContentResolver().delete(
                            android.content.ContentUris.withAppendedId(
                                    MediaStore.Files.getContentUri("external"), id), null, null);
                }
            }
        } catch (Exception ignored) {
        }
        seededUris.clear();
    }

    @Test
    public void pickerChoosesFolderAndLibraryListsItsBooks() throws Exception {
        Intent intent = io.github.abdurazaaqmohammed.ui.system.ToolLauncher
                .intentFor(context, "reader_library");
        assertNotNull("tool launcher resolves reader_library", intent);
        ReaderLibraryActivity activity = (ReaderLibraryActivity) instrumentation.startActivitySync(
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        activities.add(activity);
        assertNotNull("Library launched via tool entry", activity);

        // Initial scan (Downloads only) must not contain the fixture books.
        await(() -> adapterCount(activity) >= 0, "initial scan finished", 30_000);
        Thread.sleep(500);
        assertTrue("fixture not listed before picker",
                allTexts(activity).stream().noneMatch(t -> t.contains(EPUB_TITLE)));

        openChooseFolder(activity);
        driveDocumentsUiPicker();

        await(() -> allTexts(activity).stream().anyMatch(t -> t.contains(EPUB_TITLE)),
                "picked folder books listed after rescan; tree="
                        + PreferenceManager.getDefaultSharedPreferences(context)
                                .getString("reader_library_tree", "<none>")
                        + "; adapterCount=" + adapterCount(activity)
                        + "; texts=" + allTexts(activity).stream().limit(12).toList(),
                60_000);
        String tree = PreferenceManager.getDefaultSharedPreferences(context)
                .getString("reader_library_tree", "");
        assertTrue("tree uri persisted: " + tree, tree.contains(FOLDER_NAME));
    }

    private void openChooseFolder(ReaderLibraryActivity activity) throws Exception {
        UiDevice device = UiDevice.getInstance(instrumentation);
        UiObject2 overflow = awaitObject(() -> device.findObject(By.desc("More options")),
                "toolbar overflow", 15_000);
        overflow.click();
        UiObject2 choose = awaitObject(
                () -> device.findObject(By.text("Choose folder")), "Choose folder item", 15_000);
        choose.click();
    }

    private void driveDocumentsUiPicker() throws Exception {
        UiDevice device = UiDevice.getInstance(instrumentation);
        // Select primary storage because DocumentsUI can reopen on an SD card.
        UiObject2 roots = awaitObject(() -> device.findObject(By.desc("Show roots")),
                "storage roots", 45_000);
        roots.click();
        clickText(device, android.os.Build.MODEL, "primary storage root");
        if (findQuiet(device, "picked.epub", 10_000) == null) {
            if (findQuiet(device, FOLDER_NAME, 10_000) == null) {
                clickText(device, "Documents", "Documents folder");
            }
            clickText(device, FOLDER_NAME, "fixture folder");
        }
        clickText(device, "USE THIS FOLDER", "use this folder button");
        // Retry the grant click until the picker actually dismisses: a
        // single injected click can be lost while the dialog is appearing.
        // Positive button by resource first: text searches can match the
        // dialog title ("Allow MP Manager to access...") instead.
        long dismissDeadline = SystemClock.uptimeMillis() + 45_000;
        while (SystemClock.uptimeMillis() < dismissDeadline
                && !context.getPackageName().equals(device().getCurrentPackageName())) {
            UiObject2 allow = device.findObject(By.res("android:id/button1"));
            if (allow == null) allow = device.findObject(By.text("Allow"));
            if (allow != null) allow.click();
            Thread.sleep(700);
        }
        assertTrue("picker dismissed back to app; current="
                        + device().getCurrentPackageName()
                        + "; window=" + currentWindowDump(device()),
                context.getPackageName().equals(device().getCurrentPackageName()));
        Thread.sleep(300);
    }

    private UiObject2 findQuiet(UiDevice device, String text, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            UiObject2 found = device.findObject(By.text(text).res("android", "title"));
            if (found != null) return found;
            Thread.sleep(200);
        }
        return device.findObject(By.text(text).res("android", "title"));
    }

    private void clickText(UiDevice device, String text, String what) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 20_000;
        while (SystemClock.uptimeMillis() < deadline) {
            UiObject2 target = device.findObject(("Documents".equals(text) || FOLDER_NAME.equals(text))
                    ? By.text(text).res("android", "title") : By.text(text));
            try {
                if (target != null) {
                    target.click();
                    device.waitForIdle();
                    return;
                }
            } catch (androidx.test.uiautomator.StaleObjectException ignored) {
            }
            Thread.sleep(200);
        }
        assertTrue("Navigation target present: " + what + "; " + currentWindowDump(device), false);
    }

    private UiObject2 awaitObject(Supplier<UiObject2> supplier, String what, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            UiObject2 found = supplier.get();
            if (found != null) return found;
            Thread.sleep(200);
        }
        UiObject2 found = supplier.get();
        assertNotNull("not found: " + what + "; window=" + currentWindowDump(device()), found);
        return found;
    }

    private UiDevice device() {
        return UiDevice.getInstance(instrumentation);
    }

    private String currentWindowDump(UiDevice device) {
        try {
            List<UiObject2> texts = device.findObjects(By.clazz(android.widget.TextView.class));
            StringBuilder out = new StringBuilder(device.getCurrentPackageName()).append(": ");
            int shown = 0;
            for (UiObject2 node : texts) {
                CharSequence text = node.getText();
                if (text != null && text.length() > 0) {
                    out.append('[').append(text).append("] ");
                    if (++shown > 30) break;
                }
            }
            return out.toString();
        } catch (Exception e) {
            return "<dump failed: " + e + ">";
        }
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

    private static void collectTexts(View view, List<String> out) {
        if (view instanceof TextView) out.add(((TextView) view).getText().toString());
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectTexts(group.getChildAt(i), out);
        }
    }

    private byte[] epubBytes(String title, String author) throws Exception {
        String opf = "<?xml version=\"1.0\"?>"
                + "<package xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                + "<metadata><dc:title>" + title + "</dc:title>"
                + "<dc:creator>" + author + "</dc:creator></metadata>"
                + "<manifest><item id=\"a\" href=\"a.xhtml\"/></manifest>"
                + "<spine><itemref idref=\"a\"/></spine></package>";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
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
        return bytes.toByteArray();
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
            Thread.sleep(150);
        }
        assertTrue(message, condition.check());
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object object, String name) {
        try {
            Field field = ReaderLibraryActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(object);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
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
