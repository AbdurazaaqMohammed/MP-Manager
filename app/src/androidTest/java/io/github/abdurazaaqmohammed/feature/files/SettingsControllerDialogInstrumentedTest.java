package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;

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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.files.SettingsController;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * SettingsController dialog tail (Wave B): installed-themes dialog
 * (empty-message or discovered-list variant, per device state) and
 * clear-cache confirmation on shared construction, driven through
 * the controller's own setup methods with fabricated settings views.
 * Feedback sites across the controller route through MpFeedback.
 */
@SdkSuppress(minSdkVersion = 29)
public class SettingsControllerDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File cacheSeed;
    private MainActivity host;
    private SettingsController controller;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "settings-controller-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> {
            assertTrue(prefs.edit()
                    .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
            ThemePacks.deactivate(context);
        });
        AppFont.invalidate();
        ThemeRegistry.reload(context);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> controller = new SettingsController(host));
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
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (cacheSeed != null && cacheSeed.exists()) cacheSeed.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void installedThemesEmptyDialog() throws Exception {
        MaterialButton button = new MaterialButton(host);
        MaterialButtonToggleGroup group = new MaterialButtonToggleGroup(host);
        instrumentation.runOnMainSync(() -> invokeShowInstalledThemes(button, group));
        View dialog = pollByTitle(host.getString(R.string.installed_themes), 30_000);
        assertNotNull("Installed themes dialog shown", dialog);
        // Discovery is package-based: a leftover provider app on this
        // device makes the dialog a list instead of the empty message.
        // Accept either variant, asserting the chrome that is present.
        pollUntil(() -> dialog.findViewById(android.R.id.message) != null
                || !all(dialog, ListView.class).isEmpty(),
                "Installed themes content laid out");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "installed themes title");
            TextView message = dialog.findViewById(android.R.id.message);
            if (message != null) {
                assertEquals(host.getString(R.string.installed_themes_empty),
                        String.valueOf(message.getText()));
                assertAppFont(message, "empty message");
            } else {
                ListView list = all(dialog, ListView.class).get(0);
                assertTrue("Discovered pack rows present", list.getChildCount() > 0);
                assertAppFont((TextView) list.getChildAt(0), "pack row");
            }
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertEquals(host.getString(android.R.string.cancel), cancel.getText().toString());
            assertAppFont(cancel, "cancel action");
        });
        assertButton48(dialog, android.R.id.button2);
        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    @Test public void clearCacheConfirmCancelKeepsAndConfirmClears() throws Exception {
        cacheSeed = new File(context.getCacheDir(), "settings-controller-seed.bin");
        Files.write(cacheSeed.toPath(), new byte[4096]);

        View[] fabricated = new View[2];
        instrumentation.runOnMainSync(() -> {
            Button clearButton = new Button(host);
            TextView cacheDesc = new TextView(host);
            fabricated[0] = clearButton;
            fabricated[1] = cacheDesc;
            invokeSetupClearCache(new SettingsController.ViewFinder() {
                @Override public <T extends View> T findViewById(int id) {
                    if (id == R.id.btnClearCache) return (T) clearButton;
                    if (id == R.id.cacheSizeText) return (T) cacheDesc;
                    return null;
                }
            });
        });
        instrumentation.runOnMainSync(() -> fabricated[0].performClick());
        View dialog = pollByTitle(host.getString(R.string.clear_cache_confirm_title), 30_000);
        assertNotNull("Clear-cache confirmation shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "clear-cache title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Clear-cache message", message);
            assertAppFont(message, "clear-cache message");
            TextView clear = dialog.findViewById(android.R.id.button1);
            assertEquals(host.getString(R.string.clear_cache), clear.getText().toString());
            assertAppFont(clear, "clear action");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        assertTrue("Cancel keeps the cache seed", cacheSeed.exists());

        instrumentation.runOnMainSync(() -> fabricated[0].performClick());
        View dialog2 = pollByTitle(host.getString(R.string.clear_cache_confirm_title), 30_000);
        assertNotNull("Clear-cache confirmation reshown", dialog2);
        clickButton(dialog2, android.R.id.button1);
        awaitDetached(dialog2);
        pollUntil(() -> !cacheSeed.exists(), "Confirm clears the cache seed");
    }

    private void invokeShowInstalledThemes(MaterialButton button,
                                           MaterialButtonToggleGroup group) {
        try {
            Method method = SettingsController.class.getDeclaredMethod(
                    "showInstalledThemes", View.class, TextView.class,
                    MaterialButtonToggleGroup.class);
            method.setAccessible(true);
            method.invoke(controller, button, button, group);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void invokeSetupClearCache(SettingsController.ViewFinder finder) {
        try {
            Method method = SettingsController.class.getDeclaredMethod(
                    "setupClearCache", SettingsController.ViewFinder.class);
            method.setAccessible(true);
            method.invoke(controller, finder);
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
