package io.github.abdu.ui.editor.dex.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.editor.dex.activity.AIOverViewActivity;

/**
 * AIOverViewActivity dialogs (Wave E): disclaimer (non-cancelable) and
 * prompt-editor dialogs on shared BaseDialog construction (prompt field
 * via builder-context MpFields), plus press-back-again feedback via
 * MpFeedback. The analysis request itself is network work and is only
 * entered, not completed. The markdown body text resolves the
 * `colorOnSurface` token (layout and programmatic set).
 */
@SdkSuppress(minSdkVersion = 29)
public class AIOverViewDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private SharedPreferences editorPrefs;
    private Map<String, ?> prefsBefore;
    private Map<String, ?> editorPrefsBefore;
    private File fontFile;
    private AIOverViewActivity host;
    private final ConcurrentLinkedQueue<String> toastTexts =
            new ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        editorPrefs = context.getSharedPreferences("editor_prefs", Context.MODE_PRIVATE);
        editorPrefsBefore = new HashMap<>(editorPrefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "ai-overview-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath())
                .putString("gemini_api_key", "test-api-key").commit()));
        AppFont.invalidate();
        instrumentation.runOnMainSync(() -> assertTrue(editorPrefs.edit()
                .remove("ai_disclaimer_accepted")
                .putBoolean("edit_ai_prompt", true).commit()));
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
        closeHost();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                restore(editorPrefs, editorPrefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void disclaimerNonCancelableAndPressAgainFeedback() throws Exception {
        openHost();
        View dialog = pollByTitle(host.getString(R.string.ai_usage_disclaimer), 30_000);
        assertNotNull("Disclaimer dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "disclaimer title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Disclaimer message", message);
            assertEquals(host.getString(R.string.ai_warning), String.valueOf(message.getText()));
            assertAppFont(message, "disclaimer message");
            TextView agree = dialog.findViewById(android.R.id.button1);
            assertEquals(host.getString(R.string.agree), agree.getText().toString());
            assertAppFont(agree, "agree action");
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertAppFont(cancel, "disclaimer cancel");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);

        // Non-cancelable: BACK does not dismiss it.
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
        Thread.sleep(600);
        assertTrue("Disclaimer survives BACK (non-cancelable)",
                pollByTitle(host.getString(R.string.ai_usage_disclaimer), 2_000) != null);
        assertFalse("Disclaimer pref not yet accepted",
                editorPrefs.getBoolean("ai_disclaimer_accepted", false));

        // Press-again feedback: direct dispatch arms (dialog window would
        // otherwise consume the key); the Toast proves MpFeedback routing.
        instrumentation.runOnMainSync(() -> host.onBackPressed());
        pollUntil(() -> toastTexts.contains("Press back again to exit"),
                "Press-again Toast captured; toasts=" + toastTexts);

        clickButton(dialog, android.R.id.button2);
        pollUntil(() -> host.isDestroyed(), "Cancel finishes the activity");
    }

    @Test public void agreePersistsAndPromptEditorShows() throws Exception {
        openHost();
        View dialog = pollByTitle(host.getString(R.string.ai_usage_disclaimer), 30_000);
        assertNotNull("Disclaimer dialog shown", dialog);
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        pollUntil(() -> editorPrefs.getBoolean("ai_disclaimer_accepted", false),
                "Disclaimer acceptance persisted");

        View prompt = pollByTitle("Edit Prompt", 30_000);
        assertNotNull("Prompt editor shown after agree", prompt);
        pollUntil(() -> !all(prompt, TextInputLayout.class).isEmpty()
                && all(prompt, TextInputLayout.class).get(0).getEditText() != null
                && all(prompt, TextInputLayout.class).get(0).getHeight() > 0,
                "Prompt field laid out");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(prompt.findViewById(androidx.appcompat.R.id.alertTitle), "prompt title");
            TextInputLayout field = all(prompt, TextInputLayout.class).get(0);
            CharSequence placeholder = field.getPlaceholderText();
            assertTrue("Placeholder carries the prompt hint",
                    placeholder != null && placeholder.toString()
                            .contains("Enter your custom prompt"));
            assertAppFont(field.getEditText(), "prompt input");
            field.getEditText().setText("Explain the registers");
        });
        assertButton48(prompt, android.R.id.button1);
        assertButton48(prompt, android.R.id.button2);
        // OK enters startAnalysis (network); only assert the prompt dialog
        // dismisses through its positive action, then finish the host.
        clickButton(prompt, android.R.id.button1);
        awaitDetached(prompt);
        closeHost();
    }

    @Test public void markdownTextUsesOnSurfaceToken() throws Exception {
        openHost();
        instrumentation.runOnMainSync(() -> {
            TextView markdown = host.findViewById(R.id.markdownText);
            assertNotNull("Markdown text present", markdown);
            assertEquals("Markdown text uses colorOnSurface token",
                    MaterialColors.getColor(markdown,
                            com.google.android.material.R.attr.colorOnSurface),
                    markdown.getCurrentTextColor());
        });
        closeHost();
    }

    private void openHost() throws Exception {
        host = (AIOverViewActivity) instrumentation.startActivitySync(
                new Intent(context, AIOverViewActivity.class)
                        .putExtra("smali", ".method public static foo()V\n.end method")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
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
        assertFalse("Dialog dismissed", attached[0]);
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
        return Math.round(value * host.getResources().getDisplayMetrics().density);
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
