package io.github.abdurazaaqmohammed.ui.reader.epub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.epub.EpubBook;
import io.github.abdurazaaqmohammed.feature.epub.EpubFixtures;
import io.github.abdurazaaqmohammed.ui.reader.epub.EpubReaderActivity;

/** Deterministic ordering and ownership tests; run in the isolated regression package. */
public class EpubReaderLifecycleInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final List<EpubReaderActivity> activities = new ArrayList<>();
    private final List<File> roots = new ArrayList<>();
    private Context context;
    private File fixture;
    private SharedPreferences prefs;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixture = EpubFixtures.nestedBook(context.getCacheDir());
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().remove(progressKey()).commit();
    }

    @After public void tearDown() throws Exception {
        for (EpubReaderActivity activity : activities) {
            if (!activity.isDestroyed()) instrumentation.runOnMainSync(activity::finish);
        }
        instrumentation.waitForIdleSync();
        await(() -> activities.stream().allMatch(EpubReaderActivity::isDestroyed)
                && roots.stream().noneMatch(File::exists), "Reader teardown");
        if (fixture != null) {
            prefs.edit().remove(progressKey()).commit();
            fixture.delete();
        }
    }

    @Test public void actualWebViewRendersWithNetworkContentAndFileAccessDisabled() throws Exception {
        EpubReaderActivity activity = launch();
        awaitTitle(activity, "Fixture first");
        instrumentation.runOnMainSync(() -> {
            WebView view = field(activity, "webView");
            WebSettings settings = view.getSettings();
            assertFalse(settings.getJavaScriptEnabled());
            assertFalse(settings.getAllowFileAccess());
            assertFalse(settings.getAllowContentAccess());
            assertFalse(settings.getAllowFileAccessFromFileURLs());
            assertFalse(settings.getAllowUniversalAccessFromFileURLs());
            assertTrue(settings.getBlockNetworkLoads());
            assertEquals(WebSettings.MIXED_CONTENT_NEVER_ALLOW, settings.getMixedContentMode());
            assertTrue(view.getUrl(), view.getUrl().startsWith("https://epub.invalid/epub-"));
        });
    }

    @Test public void olderChapterCompletionCannotReplaceNewerContentOrSavedProgress() throws Exception {
        EpubReaderActivity activity = launch();
        awaitTitle(activity, "Fixture first");
        ManualExecutor tasks = new ManualExecutor();
        instrumentation.runOnMainSync(() -> {
            activity.chapterExecutor = tasks;
            invoke(activity, "loadChapter", new Class<?>[] {int.class}, 1);
            invoke(activity, "loadChapter", new Class<?>[] {int.class}, 2);
        });
        assertEquals(2, tasks.size());
        // Finish Next(2) first, then release the obsolete Next(1) preparation.
        tasks.run(1);
        awaitTitle(activity, "Fixture third");
        String current = onMain(() -> ((WebView) field(activity, "webView")).getUrl());
        tasks.run(0);
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            WebView view = field(activity, "webView");
            TextView label = field(activity, "chapterLabel");
            assertEquals(current, view.getUrl());
            assertEquals("Fixture third", view.getTitle());
            assertEquals(activity.getString(R.string.epub_chapter_progress, 3, 3), label.getText().toString());
            assertEquals(2, (int) field(activity, "chapterIndex"));
            assertFalse(((Button) field(activity, "nextButton")).isEnabled());
            assertTrue(((Button) field(activity, "prevButton")).isEnabled());
        });
        assertEquals(2, prefs.getInt(progressKey(), -1));
    }

    @Test public void finishingOneReaderReleasesOnlyItsSessionAndRejectsQueuedChapterWork() throws Exception {
        EpubReaderActivity first = launch();
        awaitTitle(first, "Fixture first");
        EpubBook one = onMain(() -> field(first, "book"));
        EpubReaderActivity second = launch();
        awaitTitle(second, "Fixture first");
        EpubBook two = onMain(() -> field(second, "book"));
        assertFalse(one.rootDir.equals(two.rootDir));
        ManualExecutor queued = new ManualExecutor();
        instrumentation.runOnMainSync(() -> {
            first.chapterExecutor = queued;
            invoke(first, "loadChapter", new Class<?>[] {int.class}, 1);
            first.finish();
        });
        await(() -> first.isDestroyed() && !one.rootDir.exists(), "First session cleanup");
        queued.run(0);
        instrumentation.waitForIdleSync();
        assertNull(onMain(() -> field(first, "book")));
        assertNull(onMain(() -> field(first, "webView")));
        assertFalse(one.rootDir.exists());
        assertTrue(two.rootDir.isDirectory());
        instrumentation.runOnMainSync(() -> ((Button) field(second, "nextButton")).performClick());
        awaitTitle(second, "Fixture second");
    }

    @Test public void openCompletingAfterDestroyReleasesItsUnclaimedSession() throws Exception {
        EpubReaderActivity activity = launch();
        awaitTitle(activity, "Fixture first");
        EpubBook old = onMain(() -> field(activity, "book"));
        ManualExecutor opens = new ManualExecutor();
        instrumentation.runOnMainSync(() -> {
            activity.bookExecutor = opens;
            invoke(activity, "openBook", new Class<?>[0]);
            activity.finish();
        });
        await(() -> activity.isDestroyed() && !old.rootDir.exists(), "Destroyed reader cleanup");
        assertEquals(1, opens.size());
        File cache = new File(context.getCacheDir(), "epub");
        int sessions = sessionCount(cache);
        opens.run(0);
        instrumentation.waitForIdleSync();
        await(() -> sessionCount(cache) == sessions, "Unclaimed open cleanup");
        assertNull(onMain(() -> field(activity, "book")));
        assertNull(onMain(() -> field(activity, "webView")));
    }

    @Test public void scrollPositionRestoredAcrossRecreation() throws Exception {
        EpubReaderActivity activity = launch();
        awaitTitle(activity, "Fixture first");
        instrumentation.runOnMainSync(() ->
                ((WebView) field(activity, "webView")).scrollTo(0, 300));
        await(() -> onMain(() -> ((WebView) field(activity, "webView")).getScrollY()) > 0,
                "Scrolled into chapter");
        int savedY = onMain(() -> ((WebView) field(activity, "webView")).getScrollY());

        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                EpubReaderActivity.class.getName(), null, false);
        EpubReaderActivity restored;
        try {
            instrumentation.runOnMainSync(activity::recreate);
            restored = (EpubReaderActivity) instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Reader recreated", restored);
            activities.add(restored);
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        awaitTitle(restored, "Fixture first");
        await(() -> onMain(() -> ((WebView) field(restored, "webView")).getScrollY()) > 0,
                "Scroll restored");
        assertEquals("Scroll offset restored after recreation", savedY,
                onMain(() -> ((WebView) field(restored, "webView")).getScrollY()).intValue());
    }

    private EpubReaderActivity launch() throws Exception {
        EpubReaderActivity activity = (EpubReaderActivity) instrumentation.startActivitySync(
                new Intent(context, EpubReaderActivity.class)
                        .putExtra(EpubReaderActivity.EXTRA_FILE_PATH, fixture.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        activities.add(activity);
        await(() -> onMain(() -> field(activity, "book")) != null, "Book open");
        roots.add(onMain(() -> ((EpubBook) field(activity, "book")).rootDir));
        return activity;
    }

    private void awaitTitle(EpubReaderActivity activity, String title) throws Exception {
        await(() -> onMain(() -> {
            WebView view = field(activity, "webView");
            return view != null && title.equals(view.getTitle()) && view.getProgress() == 100;
        }), title + " rendered");
    }

    private <T> T onMain(Value<T> value) {
        AtomicReference<T> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> result.set(value.get()));
        return result.get();
    }

    private static void await(Condition condition, String message) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.check()) return;
            Thread.sleep(50);
        }
        assertTrue(message, condition.check());
    }

    private String progressKey() {
        return "epub_progress_" + fixture.getAbsolutePath();
    }

    private static int sessionCount(File cache) {
        File[] dirs = cache.listFiles(File::isDirectory);
        return dirs == null ? 0 : dirs.length;
    }

    @SuppressWarnings("unchecked") private static <T> T field(Object object, String name) {
        try {
            Field field = EpubReaderActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(object);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void invoke(Object object, String name, Class<?>[] types, Object... args) {
        try {
            Method method = EpubReaderActivity.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            method.invoke(object, args);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private interface Value<T> { T get(); }
    private interface Condition { boolean check() throws Exception; }

    private static final class ManualExecutor implements Executor {
        private final List<Runnable> tasks = new ArrayList<>();
        @Override public synchronized void execute(Runnable command) { tasks.add(command); }
        synchronized int size() { return tasks.size(); }
        void run(int index) {
            Runnable command;
            synchronized (this) { command = tasks.get(index); }
            command.run();
        }
    }
}
