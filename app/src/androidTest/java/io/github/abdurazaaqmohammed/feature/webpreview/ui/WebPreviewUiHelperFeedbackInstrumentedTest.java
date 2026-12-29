package io.github.abdurazaaqmohammed.feature.webpreview.ui;
import io.github.abdurazaaqmohammed.ui.webpreview.ui.WebPreviewUiHelper;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * WebPreviewUiHelper feedback routing (Wave F): all five raw
 * `Toast.makeText` sites (empty-library guards, rename outcome,
 * no-app-for-link fallback) now route through static `MpFeedback`
 * helpers anchored at the host bottom bar. Driven legs: both helper
 * overloads show their marker on the real MainActivity host; the
 * three empty-state guards show their localized feedback; and the
 * external-navigation confirm over an unresolvable scheme shows the
 * no-apps feedback through its migrated catch site. The rename
 * outcome leg needs a library project plus the rename dialog and is
 * not driven here.
 */
@SdkSuppress(minSdkVersion = 29)
public class WebPreviewUiHelperFeedbackInstrumentedTest {

    private static final String MARKER = "probe-ui-helper-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File libraryFile;
    private byte[] libraryBefore;
    private MainActivity host;
    // API 31 toast windows can be absent from WindowInspector; retain
    // accessibility feedback like the MainActivity harness does.
    private final ConcurrentLinkedQueue<String> toastTexts = new ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        libraryFile = new File(context.getFilesDir(), "web_preview_library.json");
        libraryBefore = libraryFile.exists() ? Files.readAllBytes(libraryFile.toPath()) : null;
        Files.write(libraryFile.toPath(), "[]".getBytes(StandardCharsets.UTF_8));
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

    @After public void tearDown() throws Exception {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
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
        if (libraryBefore == null) {
            Files.deleteIfExists(libraryFile.toPath());
        } else {
            Files.write(libraryFile.toPath(), libraryBefore);
        }
    }

    @Test public void feedbackHelpersShowMarkers() throws Exception {
        Method byText = WebPreviewUiHelper.class.getDeclaredMethod(
                "feedback", Activity.class, CharSequence.class);
        byText.setAccessible(true);
        Method byRes = WebPreviewUiHelper.class.getDeclaredMethod(
                "feedback", Activity.class, int.class);
        byRes.setAccessible(true);
        toastTexts.clear();
        instrumentation.runOnMainSync(() -> invoke(byText, host, MARKER));
        assertFeedbackShown(MARKER);
        toastTexts.clear();
        instrumentation.runOnMainSync(() -> invoke(byRes, host, R.string.no_apps_found));
        assertFeedbackShown(context.getString(R.string.no_apps_found));
    }

    @Test public void emptyLibraryGuardsShowFeedback() throws Exception {
        toastTexts.clear();
        instrumentation.runOnMainSync(() ->
                WebPreviewUiHelper.showProjectSwitcher(host, project -> { }));
        assertFeedbackShown(context.getString(R.string.wp_no_project_selected));

        toastTexts.clear();
        instrumentation.runOnMainSync(() ->
                WebPreviewUiHelper.showRecentProjectsDialog(host, null, project -> { }));
        assertFeedbackShown(context.getString(R.string.wp_lc_no_recent_projects));

        toastTexts.clear();
        instrumentation.runOnMainSync(() ->
                WebPreviewUiHelper.showEntryPointChooser(host, Collections.emptyList(), null, entry -> { }));
        assertFeedbackShown(context.getString(R.string.wp_unsupported_project_error));
    }

    @Test public void externalNavigationFallbackShowsFeedback() throws Exception {
        toastTexts.clear();
        instrumentation.runOnMainSync(() -> WebPreviewUiHelper.confirmExternalNavigation(
                host, Uri.parse("probe-scheme://host/path")));
        String title = context.getString(R.string.wp_external_link_title);
        View positive = pollWindows(() -> findButtonInWindowWithText(title, android.R.id.button1),
                "External-link dialog shown");
        assertNotNull("Positive button present", positive);
        instrumentation.runOnMainSync(positive::performClick);
        assertFeedbackShown(context.getString(R.string.no_apps_found));
    }

    private void invoke(Method method, Object... args) {
        try {
            method.invoke(null, args);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void assertFeedbackShown(String expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 4_000;
        boolean[] seen = {false};
        while (SystemClock.uptimeMillis() < deadline && !seen[0]) {
            seen[0] = toastTexts.contains(expected) || snackbarShown(expected);
            if (!seen[0]) Thread.sleep(200);
        }
        assertTrue("Feedback shown via MpFeedback: " + expected, seen[0]);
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
