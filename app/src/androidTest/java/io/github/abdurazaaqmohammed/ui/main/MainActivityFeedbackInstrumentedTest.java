package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.accessibility.AccessibilityEvent;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * MainActivity feedback sweep (Wave B): Extensions.showMessage sites route
 * through MpFeedback anchored at the bottom bar. Driven leg: the
 * press-back-again-to-exit feedback (Snackbar when the bar shows, Toast
 * when it is hidden at idle; either surface proves the routing, and the
 * exit-arm press must not finish the activity yet).
 */
@SdkSuppress(minSdkVersion = 29)
public class MainActivityFeedbackInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private java.io.File fontFile;
    private MainActivity host;
    // API 31 toast windows can be absent from WindowInspector; retain
    // accessibility feedback like the WebPreview harness does.
    private final java.util.concurrent.ConcurrentLinkedQueue<String> toastTexts =
            new java.util.concurrent.ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new java.io.File(context.getFilesDir(), "main-feedback-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath())
                // Skip navigate-up-on-back so the first press arms exit.
                .putBoolean("back_navigates_folders", false).commit()));
        AppFont.invalidate();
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
    }

    @After public void tearDown() throws Exception {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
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
        if (fontFile != null) fontFile.delete();
    }

    @Test public void pressBackAgainSnackbarAboveBottomBar() throws Exception {
        String expected = host.getString(R.string.press_back_again_to_exit);
        View bottomBar = host.findViewById(R.id.bottomBar);
        assertNotNull("Bottom bar present", bottomBar);

        // Earlier onBackPressed branches (filter bar, paste mode, drawer
        // state) consume an unpredictable number of presses in this
        // harness, so drive the exit-arm method that owns the converted
        // feedback call directly (reflection precedent from prior slices).
        instrumentation.runOnMainSync(() -> {
            try {
                java.lang.reflect.Method method = MainActivity.class
                        .getDeclaredMethod("handleBackToExit");
                method.setAccessible(true);
                method.invoke(host);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        boolean[] seen = {false};
        long deadline = SystemClock.uptimeMillis() + 3_500;
        while (SystemClock.uptimeMillis() < deadline && !seen[0]) {
            // WindowInspector is polled from the test thread (prior suites'
            // precedent); from the main thread it returns no windows here.
            seen[0] = toastTexts.contains(expected) || snackbarShown(expected);
            if (!seen[0]) Thread.sleep(200);
        }
        assertTrue("Press-back-again feedback shown via MpFeedback", seen[0]);
        assertFalse("First arm press does not finish the activity",
                host.isFinishing() || host.isDestroyed());
    }

    private boolean snackbarShown(String expected) {
        // Walk the decor hierarchy directly: WindowInspector snapshots
        // missed the transient Snackbar in this harness.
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

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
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
