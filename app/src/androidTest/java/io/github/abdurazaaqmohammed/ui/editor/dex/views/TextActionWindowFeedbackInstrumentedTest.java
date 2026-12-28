package io.github.abdurazaaqmohammed.ui.editor.dex.views;

import io.github.abdurazaaqmohammed.ui.editor.core.TextActionWindow;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.widget.ImageButton;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * TextActionWindow feedback routing: the oversized-selection site now
 * routes through a static `MpFeedback` helper with no bottom-bar anchor
 * (the hosting DexEditorActivity has none). The real oversized leg needs
 * a registered external plugin entry plus a >150 KiB editor selection;
 * legs assert the observable helper contracts — completion with the
 * host alive and no dialog, and the null-activity guard returning.
 * The browser-fallback leg drives `openLinkInBrowser` over an
 * unresolvable scheme through its migrated feedback site (activity
 * unwrapped from the context; the Toast fallback remains for
 * non-activity contexts). The action-button tooltip helper also sets
 * an explicit content description on every API level (tooltips alone
 * left API 23-25 buttons unlabeled for screen readers).
 */
@SdkSuppress(minSdkVersion = 29)
public class TextActionWindowFeedbackInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so MainActivity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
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

    @Test public void feedbackHelperCompletes() throws Exception {
        Method feedback = TextActionWindow.class.getDeclaredMethod(
                "feedback", Activity.class, int.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(null, host, R.string.editor_selection_too_large);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void openLinkInBrowserFailureCompletes() throws Exception {
        instrumentation.runOnMainSync(() ->
                TextActionWindow.openLinkInBrowser(host, "probe-scheme://host/path"));
        Thread.sleep(400);
        assertTrue("Activity still alive after browser-failure feedback", !host.isDestroyed());
    }

    @Test public void feedbackHelperNullActivityReturns() throws Exception {
        Method feedback = TextActionWindow.class.getDeclaredMethod(
                "feedback", Activity.class, int.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(null, null, R.string.editor_selection_too_large);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(200);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void tooltipHelperSetsContentDescription() throws Exception {
        Method tooltip = TextActionWindow.class.getDeclaredMethod(
                "setTooltipText", View.class, String.class);
        tooltip.setAccessible(true);
        ImageButton[] holder = {null};
        instrumentation.runOnMainSync(() -> {
            ImageButton button = new ImageButton(host);
            try {
                tooltip.invoke(null, button, "probe-action");
                tooltip.invoke(null, null, "probe-action");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            holder[0] = button;
        });
        assertEquals("Button carries the tooltip text as its description",
                "probe-action", String.valueOf(holder[0].getContentDescription()));
        assertTrue("Activity still alive", !host.isDestroyed());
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
