package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.html.HtmlViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
 * HtmlViewerActivity dialogs (Wave E): the non-cancelable security warning
 * and the view-source dialog on shared BaseDialog construction. Cancel
 * finishes; Proceed sets the accepted flag and loads; the source body is
 * builder-context, intentionally monospace, and height-bounded (55% cap)
 * even for a multi-thousand-line file.
 */
@SdkSuppress(minSdkVersion = 29)
public class HtmlViewerDialogInstrumentedTest {

    private static final String HINT_PREFS = "editor_long_press_hints";
    private static final String HINT_KEY = "hide_html_viewer";
    private static final String MARKER = "SOURCE-MARKER";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private Boolean hintBefore;
    private File fontFile;
    private File fixture;
    private HtmlViewerActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        SharedPreferences hintPrefs = context.getSharedPreferences(HINT_PREFS, Context.MODE_PRIVATE);
        hintBefore = hintPrefs.contains(HINT_KEY) ? hintPrefs.getBoolean(HINT_KEY, false) : null;
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "html-viewer-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        fixture = new File(context.getFilesDir(), "htmlviewer-fixture.html");
        StringBuilder html = new StringBuilder("<html><body><h1>" + MARKER + "</h1>\n");
        for (int i = 0; i < 3000; i++) html.append("<p>line-number-").append(i).append("</p>\n");
        html.append("</body></html>");
        Files.write(fixture.toPath(), html.toString().getBytes(StandardCharsets.UTF_8));
        instrumentation.runOnMainSync(() -> {
            assertTrue(prefs.edit().putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
            assertTrue(hintPrefs.edit().putBoolean(HINT_KEY, true).commit());
        });
        AppFont.invalidate();
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                SharedPreferences.Editor edit = context
                        .getSharedPreferences(HINT_PREFS, Context.MODE_PRIVATE).edit();
                if (hintBefore != null) edit.putBoolean(HINT_KEY, hintBefore);
                else edit.remove(HINT_KEY);
                assertTrue("Hint pref restored", edit.commit());
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fixture != null) fixture.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void warningCancelFinishes() throws Exception {
        launch();
        View dialog = pollByTitle(context.getString(R.string.html_warning_title), 30_000);
        assertNotNull("Security warning shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "warning title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Warning message", message);
            assertEquals(context.getString(R.string.html_warning_message),
                    String.valueOf(message.getText()));
            assertAppFont(message, "warning message");
            TextView proceed = dialog.findViewById(android.R.id.button1);
            assertEquals(context.getString(R.string.html_warn_proceed),
                    String.valueOf(proceed.getText()));
            assertAppFont(proceed, "warning proceed");
            assertAppFont(dialog.findViewById(android.R.id.button2), "warning cancel");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);
        clickButton(dialog, android.R.id.button2);
        pollUntil(() -> host.isFinishing() || host.isDestroyed(), "Cancel finishes the viewer");
    }

    @Test public void warningProceedLoadsAndSourceDialogIsBounded() throws Exception {
        launch();
        View dialog = pollByTitle(context.getString(R.string.html_warning_title), 30_000);
        assertNotNull("Security warning shown", dialog);
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        pollUntil(() -> Boolean.TRUE.equals(readField(host, "warningAccepted")),
                "Proceed sets warningAccepted");
        pollUntil(() -> {
            WebView webView = (WebView) readField(host, "webView");
            return webView != null && webView.getUrl() != null
                    && webView.getUrl().contains("htmlviewer-fixture.html");
        }, "Page load started");

        instrumentation.runOnMainSync(() -> {
            try {
                Method method = HtmlViewerActivity.class.getDeclaredMethod("showSourceDialog");
                method.setAccessible(true);
                method.invoke(host);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        String expectedTitle = context.getString(R.string.html_menu_view_source)
                + ": " + fixture.getName();
        View source = pollByTitle(expectedTitle, 30_000);
        assertNotNull("Source dialog shown", source);
        TextView body = findTextContaining(source, MARKER);
        assertNotNull("Source body carries the fixture marker", body);
        assertEquals("Source body keeps intentional monospace",
                Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL), body.getTypeface());
        instrumentation.runOnMainSync(() -> assertAppFont(
                source.findViewById(androidx.appcompat.R.id.alertTitle), "source title"));
        assertButton48(source, android.R.id.button1);

        // The dialog decor also contains AppCompat's internal title-panel
        // NestedScrollView (0x0 here); ours is the body's parent scroll.
        NestedScrollView scroll = null;
        View cursor = body;
        while (cursor != null) {
            if (cursor instanceof NestedScrollView found) {
                scroll = found;
                break;
            }
            cursor = (View) cursor.getParent();
        }
        assertNotNull("Bounded scroll body present", scroll);
        NestedScrollView boundedScroll = scroll;
        pollUntil(() -> boundedScroll.getHeight() > 0 && boundedScroll.isLaidOut(),
                "Source body laid out");
        int cap55 = Math.round(
                context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        assertTrue("Scroll body respects the 55% cap (height=" + scroll.getHeight()
                        + ", cap=" + cap55 + ")",
                scroll.getHeight() <= cap55 + 2);
        clickButton(source, android.R.id.button1);
        awaitDetached(source);
    }

    private void launch() {
        host = (HtmlViewerActivity) instrumentation.startActivitySync(
                new Intent(context, HtmlViewerActivity.class)
                        .putExtra(HtmlViewerActivity.EXTRA_PATH, fixture.getAbsolutePath())
                        .putExtra(HtmlViewerActivity.EXTRA_NAME, fixture.getName())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private Object readField(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Dialog dismissed");
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertButton48(View dialog, int id) throws Exception {
        pollUntil(() -> {
            View button = dialog.findViewById(id);
            return button != null && button.getHeight() >= dp(48) && isAppFont((TextView) button);
        }, "Button keeps 48dp + app font: " + id);
    }

    private boolean isAppFont(TextView view) {
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        if (font == null || view == null) return false;
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        return android.graphics.Typeface.create(font, style).equals(actual);
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private TextView findTextContaining(View root, String needle) {
        for (TextView text : all(root, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) {
                return text;
            }
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity act ? act : null;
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
