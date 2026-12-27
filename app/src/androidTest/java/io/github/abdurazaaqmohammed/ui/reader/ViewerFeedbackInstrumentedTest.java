package io.github.abdurazaaqmohammed.ui.reader;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.reader.epub.EpubReaderActivity;
import io.github.abdurazaaqmohammed.ui.reader.pdf.PdfViewerActivity;

/**
 * Viewer feedback sweep (Wave F): the {@code cannot_open_item} Toasts in
 * PdfViewerActivity (all pre-{@code finish()}) and EpubReaderActivity, and
 * the EPUB open-failure Toast, route through {@code MpFeedback} with a null
 * anchor (Toast fallback, matching the previous surface). The open-failure
 * site drops from LONG to the helper's SHORT duration. The EPUB
 * chapter-load failure site shares the same call shape but needs a valid
 * book with a failing chapter to drive.
 */
@SdkSuppress(minSdkVersion = 29)
public class ViewerFeedbackInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final ConcurrentLinkedQueue<String> toastTexts =
            new ConcurrentLinkedQueue<>();
    private final List<Activity> launched = new ArrayList<>();
    private final List<File> fixtures = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
    }

    @After public void tearDown() throws Exception {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
        for (Activity activity : launched) {
            if (activity != null && !activity.isDestroyed()) {
                instrumentation.runOnMainSync(activity::finish);
                instrumentation.waitForIdleSync();
            }
        }
        launched.clear();
        for (File fixture : fixtures) fixture.delete();
        fixtures.clear();
    }

    @Test public void pdfMissingFileFinishesWithFeedback() throws Exception {
        File missing = new File(context.getFilesDir(), "viewer-feedback-missing.pdf");
        assertFalse(missing.exists());
        Activity activity = launchPdf(missing.getAbsolutePath());
        awaitFinishing(activity, "PDF viewer finishes on a missing file");
        awaitFeedback(context.getString(R.string.cannot_open_item));
    }

    @Test public void pdfBadHeaderFinishesWithFeedback() throws Exception {
        File corrupt = fixture("viewer-feedback-corrupt.pdf", "NOPE-not-a-pdf");
        Activity activity = launchPdf(corrupt.getAbsolutePath());
        awaitFinishing(activity, "PDF viewer finishes on a bad header");
        awaitFeedback(context.getString(R.string.cannot_open_item));
    }

    @Test public void epubMissingFileFinishesWithFeedback() throws Exception {
        File missing = new File(context.getFilesDir(), "viewer-feedback-missing.epub");
        assertFalse(missing.exists());
        Activity activity = launchEpub(missing.getAbsolutePath());
        awaitFinishing(activity, "EPUB reader finishes on a missing file");
        awaitFeedback(context.getString(R.string.cannot_open_item));
    }

    @Test public void epubCorruptOpenShowsFailedFeedback() throws Exception {
        File corrupt = fixture("viewer-feedback-corrupt.epub", "this is not a zip archive");
        Activity activity = launchEpub(corrupt.getAbsolutePath());
        awaitFeedback(context.getString(R.string.epub_open_failed));
        boolean[] finishing = {true};
        instrumentation.runOnMainSync(() -> finishing[0] = activity.isFinishing());
        assertFalse("Open failure keeps the reader alive", finishing[0]);
    }

    private Activity launchPdf(String path) {
        Activity activity = instrumentation.startActivitySync(
                new Intent(context, PdfViewerActivity.class)
                        .putExtra(PdfViewerActivity.EXTRA_FILE_PATH, path)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        launched.add(activity);
        instrumentation.waitForIdleSync();
        assertNotNull("PDF viewer launched", activity);
        return activity;
    }

    private Activity launchEpub(String path) {
        Activity activity = instrumentation.startActivitySync(
                new Intent(context, EpubReaderActivity.class)
                        .putExtra(EpubReaderActivity.EXTRA_FILE_PATH, path)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        launched.add(activity);
        assertNotNull("EPUB reader launched", activity);
        return activity;
    }

    private File fixture(String name, String contents) throws Exception {
        File file = new File(context.getFilesDir(), name);
        Files.write(file.toPath(), contents.getBytes(StandardCharsets.UTF_8));
        fixtures.add(file);
        return file;
    }

    private void awaitFinishing(Activity activity, String what) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        boolean[] done = {false};
        while (SystemClock.uptimeMillis() < deadline && !done[0]) {
            instrumentation.runOnMainSync(() ->
                    done[0] = activity.isFinishing() || activity.isDestroyed());
            if (!done[0]) Thread.sleep(200);
        }
        assertTrue(what, done[0]);
    }

    private void awaitFeedback(String expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (toastTexts.contains(expected)) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Feedback shown: " + expected + " (saw " + toastTexts + ")");
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
            return out.toString().trim();
        }
    }
}
