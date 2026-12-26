package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * About dialog + library license dialog (Wave A common UI): builder-context
 * inflation with the bounded-scroll body (55% cap), explicit app-font body
 * chrome over the programmatic library rows, 48dp buttons/rows, and the
 * shared horizontal action bar on both dialogs.
 */
@SdkSuppress(minSdkVersion = 29)
public class AboutDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fontFile = new File(context.getFilesDir(), "about-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        // MainActivity redirects to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
    }

    @After public void tearDown() throws Exception {
        closeHost();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void aboutAndLibraryDialogsAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.DARK_ID, BuiltInThemes.LIGHT_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            instrumentation.runOnMainSync(() -> new UIHelper(host).showAboutDialog());
            View dialog = pollAboutDialog(30_000);
            assertNotNull("About dialog shown (" + theme + ")", dialog);
            pollAboutReady(dialog);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                List<NestedScrollView> scrolls = all(dialog, NestedScrollView.class);
                assertFalse("Body is a bounded scroll view", scrolls.isEmpty());
                int cap55 = Math.round(
                        host.getResources().getDisplayMetrics().heightPixels * 0.55f);
                assertTrue("Body stays within the 55% cap (" + scrolls.get(0).getHeight()
                        + " <= " + cap55 + ")", scrolls.get(0).getHeight() <= cap55);

                TextView version = dialog.findViewById(R.id.aboutVersion);
                assertAppFont(version, "version label");
                assertEquals("Version label uses colorOnSurfaceVariant token",
                        MaterialColors.getColor(version.getContext(),
                                com.google.android.material.R.attr.colorOnSurfaceVariant,
                                Color.GRAY),
                        version.getCurrentTextColor());
                for (int id : new int[]{R.id.aboutGithub, R.id.aboutTg, R.id.donate,
                        R.id.aboutSettings}) {
                    View button = dialog.findViewById(id);
                    assertNotNull("About button present: " + id, button);
                    assertTrue("About button keeps 48dp: " + id, button.getHeight() >= dp(48));
                    assertAppFont((TextView) button, "about button " + id);
                }

                ViewGroup libs = dialog.findViewById(R.id.aboutLibs);
                assertNotNull("Library list present", libs);
                assertTrue("Library rows inflated", libs.getChildCount() > 10);
                View firstRow = libs.getChildAt(0);
                assertTrue("First library row keeps 48dp", firstRow.getHeight() >= dp(48));
                TextView name = firstRow.findViewById(R.id.aboutLibName);
                assertEquals("DEX Editor", name.getText().toString());
                assertAppFont(name, "library name");
                TextView author = firstRow.findViewById(R.id.aboutLibAuthor);
                assertAppFont(author, "library author");
                assertEquals("Library author uses colorOnSurfaceVariant token",
                        MaterialColors.getColor(author.getContext(),
                                com.google.android.material.R.attr.colorOnSurfaceVariant,
                                Color.GRAY),
                        author.getCurrentTextColor());
                TextView licenseHint = null;
                for (TextView candidate : all(dialog, TextView.class)) {
                    if (candidate.getText() != null && context.getString(
                            R.string.about_tap_for_license).contentEquals(candidate.getText())) {
                        licenseHint = candidate;
                    }
                }
                assertNotNull("License hint present", licenseHint);
                assertEquals("License hint uses colorOnSurfaceVariant token",
                        MaterialColors.getColor(licenseHint.getContext(),
                                com.google.android.material.R.attr.colorOnSurfaceVariant,
                                Color.GRAY),
                        licenseHint.getCurrentTextColor());
                assertAppFont(firstRow.findViewById(R.id.aboutLibLicense), "license chip");
            });
            assertButton48(dialog, android.R.id.button1);

            // Library row -> license dialog over the still-open About dialog.
            instrumentation.runOnMainSync(() -> {
                ViewGroup libs = dialog.findViewById(R.id.aboutLibs);
                assertTrue(libs.getChildAt(0).performClick());
            });
            View library = pollByTitle("DEX Editor", 30_000);
            assertNotNull("Library license dialog shown", library);
            instrumentation.runOnMainSync(() -> {
                assertAppFont(library.findViewById(androidx.appcompat.R.id.alertTitle),
                        "library title");
                TextView message = library.findViewById(android.R.id.message);
                assertNotNull("License message", message);
                assertTrue("Message carries the license name",
                        message.getText().toString().contains("Apache-2.0"));
                assertAppFont(message, "license message");
                TextView github = library.findViewById(android.R.id.button1);
                assertEquals(host.getString(R.string.github), github.getText().toString());
                assertAppFont(github, "GitHub action");
                TextView close = library.findViewById(android.R.id.button2);
                assertEquals(host.getString(R.string.close), close.getText().toString());
                assertAppFont(close, "library Close");
            });
            assertButton48(library, android.R.id.button1);
            assertButton48(library, android.R.id.button2);
            clickButton(library, android.R.id.button2);
            awaitDetached(library);

            clickButton(dialog, android.R.id.button1);
            awaitDetached(dialog);
            closeHost();
        }
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (MainActivity) instrumentation.startActivitySync(new Intent(context,
                MainActivity.class).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View pollAboutDialog(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                if (root.findViewById(R.id.aboutLibs) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void pollAboutReady(View dialog) throws Exception {
        pollUntil(() -> {
            ViewGroup libs = dialog.findViewById(R.id.aboutLibs);
            View button = dialog.findViewById(android.R.id.button1);
            return libs != null && libs.getChildCount() > 10
                    && libs.getChildAt(0).getHeight() >= dp(48)
                    && button != null && button.getHeight() >= dp(48);
        }, "About body laid out");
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
            if (owner instanceof android.app.Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity activity ? activity : null;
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
                java.util.Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
