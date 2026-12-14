package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;

/**
 * MainActivity archive-feedback tail: the three plain
 * `Extensions.showMessage` sites (startup restored-session notice,
 * discard-all confirm, unsaved-exit ignore) now route through
 * `MpFeedback` anchored at the bottom bar; the create-failure
 * details-overload site stays on `Extensions` by design. Driven
 * legs seed a real staging session, drive the two discard dialogs
 * to their feedback sites, and assert the localized discarded
 * feedback surfaces (Snackbar above the bar, or Toast when the bar
 * is hidden) with the staged changes actually discarded. The
 * restored-session startup leg needs cache staging + open-panes
 * state at cold start and is not driven here.
 */
@SdkSuppress(minSdkVersion = 29)
public class MainActivityArchiveFeedbackInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File zipFile;
    private File payloadFile;
    // API 31 toast windows can be absent from WindowInspector; retain
    // accessibility feedback like the MainActivity harness does.
    private final ConcurrentLinkedQueue<String> toastTexts = new ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        instrumentation.runOnMainSync(AppFont::invalidate);
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.findViewById(R.id.bottomBar) != null, "Bottom bar present");
    }

    @After public void tearDown() {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
        if (zipFile != null) {
            ArchiveStagingStore.discard(zipFile);
            zipFile.delete();
        }
        if (payloadFile != null) payloadFile.delete();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
    }

    @Test public void unsavedExitIgnoreLegShowsDiscardedFeedback() throws Exception {
        seedStagingSession("probe-unsaved.zip");
        AtomicBoolean proceeded = new AtomicBoolean(false);
        Method show = MainActivity.class.getDeclaredMethod(
                "showUnsavedArchiveDialog", File.class, boolean.class, Runnable.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host, new Object[]{zipFile, true, (Runnable) () -> proceeded.set(true)});
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        clickButtonWithText(context.getString(R.string.archive_exit_ignore));
        assertTrue("Ignore action proceeded", proceeded.get());
        assertEquals("Staged changes discarded", 0, ArchiveStagingStore.pendingCount(zipFile));
        assertDiscardedFeedbackShown();
    }

    @Test public void pendingChangesDiscardAllLegShowsDiscardedFeedback() throws Exception {
        ArchiveStagingSession session = seedStagingSession("probe-pending.zip");
        Method show = MainActivity.class.getDeclaredMethod(
                "showPendingArchiveChangesDialog", ArchiveStagingSession.class, boolean.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host, session, true);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        clickButtonWithText(context.getString(R.string.archive_discard_all));
        // Confirm dialog: scope the positive-button search to the window
        // carrying the discard-confirm message, so a stray button1 in an
        // unrelated window cannot be clicked instead. WindowInspector is
        // polled from the test thread (prior suites' precedent); from the
        // main thread it returns no windows here.
        String confirmMessage = context.getString(
                R.string.archive_discard_all_confirm, zipFile.getName(), 1);
        View confirm = pollWindows(() -> findButtonInWindowWithText(
                confirmMessage, android.R.id.button1), "Confirm dialog shown");
        assertNotNull("Confirm button present", confirm);
        instrumentation.runOnMainSync(confirm::performClick);
        pollUntil(() -> ArchiveStagingStore.pendingCount(zipFile) == 0, "Staged changes discarded");
        assertDiscardedFeedbackShown();
    }

    private ArchiveStagingSession seedStagingSession(String name) throws Exception {
        zipFile = new File(context.getCacheDir(), name);
        Files.write(zipFile.toPath(), new byte[]{'P', 'K', 5, 6});
        payloadFile = new File(context.getFilesDir(), name + ".payload.txt");
        Files.write(payloadFile.toPath(), "probe".getBytes(StandardCharsets.UTF_8));
        ArchiveStagingSession[] holder = new ArchiveStagingSession[1];
        instrumentation.runOnMainSync(() -> {
            try {
                ArchiveStagingSession session = ArchiveStagingStore.getOrCreateSession(
                        context.getCacheDir(), zipFile, null, null);
                session.stageUpsertFile("probe.txt", payloadFile, false, null);
                holder[0] = session;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertTrue("Pending change seeded", ArchiveStagingStore.pendingCount(zipFile) > 0);
        return holder[0];
    }

    private void assertDiscardedFeedbackShown() throws Exception {
        String expected = context.getString(R.string.archive_changes_discarded);
        long deadline = SystemClock.uptimeMillis() + 4_000;
        boolean[] seen = {false};
        while (SystemClock.uptimeMillis() < deadline && !seen[0]) {
            seen[0] = toastTexts.contains(expected) || snackbarShown(expected);
            if (!seen[0]) Thread.sleep(200);
        }
        assertTrue("Discarded feedback shown via MpFeedback", seen[0]);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private boolean snackbarShown(String expected) {
        boolean[] found = {false};
        instrumentation.runOnMainSync(() -> {
            View decor = host.getWindow().getDecorView();
            for (TextView text : all(decor, TextView.class)) {
                if (text.getText() != null && expected.contentEquals(text.getText())) {
                    found[0] = true;
                    return;
                }
            }
        });
        return found[0];
    }

    private void clickButtonWithText(String text) throws Exception {
        View button = pollWindows(() -> findButtonWithText(text), "Button shown: " + text);
        instrumentation.runOnMainSync(button::performClick);
        instrumentation.waitForIdleSync();
    }

    private View pollWindows(java.util.function.Supplier<View> finder, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        View found = finder.get();
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(200);
            found = finder.get();
        }
        assertNotNull(what, found);
        return found;
    }

    private View findButtonWithText(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())
                        && (candidate.isClickable() || candidate.getParent() instanceof View parent
                        && parent.isClickable())) {
                    return candidate.isClickable() ? candidate : (View) candidate.getParent();
                }
            }
        }
        return null;
    }

    private View findButtonInWindowWithText(String text, int buttonId) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            boolean hasText = false;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    hasText = true;
                    break;
                }
            }
            if (hasText) {
                View found = root.findViewById(buttonId);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(150);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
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

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
