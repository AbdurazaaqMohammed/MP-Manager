package io.github.abdurazaaqmohammed.re.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inspector.WindowInspector;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;

/**
 * SignatureInfoDialog over the regression package's own signed APK: scheme /
 * status / certificate rows, colon/case format switches reformatting the hex
 * digests, and the missing-file error dialog. Copy-to-clipboard is never
 * clicked.
 */
@SdkSuppress(minSdkVersion = 29)
public class SignatureInfoDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private StorageManagerActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private File fixtureDirectory;
    private File fontFile;
    private File realApk;
    private final List<File> ownedFiles = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());

        fixtureDirectory = new File(context.getFilesDir(), "signature-info-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
        fontFile = new File(fixtureDirectory, "bundled-app-font.ttf");
        ownedFiles.add(fontFile);
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        realApk = new File(context.getApplicationInfo().sourceDir);
        assertTrue("Regression APK exists", realApk.isFile());
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            ThemeRegistry.reload(context);
        });
    }

    @After public void tearDown() throws Exception {
        Throwable failure = null;
        try {
            finishHost();
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (defaultsBefore != null) {
            try {
                restorePreferences(prefs, defaultsBefore);
                restorePreferences(packPrefs, packsBefore);
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
            try {
                instrumentation.runOnMainSync(() -> {
                    ThemePacks.invalidateCachedSnapshot();
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                });
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }
        try {
            deleteTree(fixtureDirectory);
            assertFalse("Fixture directory removed", fixtureDirectory.exists());
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
        if (failure instanceof Exception exception) throw exception;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new AssertionError("Cleanup failed", failure);
    }

    @Test public void signatureDialogAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                instrumentation.runOnMainSync(() -> SignatureInfoDialog.show(host, realApk));
                View dialog = requireDialog(context.getString(R.string.signature_info));
                assertSignatureDialog(dialog, theme, customFont, defaultStyles);
                clickButton(dialog, android.R.id.button1);
                finishHost();
            }
        }
    }

    @Test public void missingFileShowsEmptySignatureSheet() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launch();
        File missing = new File(fixtureDirectory, "no-such.apk");
        instrumentation.runOnMainSync(() -> SignatureInfoDialog.show(host, missing));
        View dialog = requireDialog(context.getString(R.string.signature_info));
        awaitButtonHeight(dialog, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertEquals("File row names the missing file", "no-such.apk",
                    rowValue(dialog, context.getString(R.string.signature_file)));
            assertNotNull("Empty-cert row present",
                    findTextView(dialog, context.getString(R.string.no_signature_found)));
            TextView close = dialog.findViewById(android.R.id.button1);
            assertEquals("Close action text", context.getString(R.string.close), close.getText().toString());
            assertNotNull("Close font present", close.getTypeface());
        });
        clickButton(dialog, android.R.id.button1);
    }

    private void assertSignatureDialog(View dialog, String theme, boolean customFont,
                                       Map<String, Integer> defaultStyles) throws Exception {
        awaitButtonHeight(dialog, android.R.id.button1);
        awaitButtonHeight(dialog, android.R.id.button2);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
            assertEquals("Requested light/dark configuration applied",
                    BuiltInThemes.LIGHT_ID.equals(theme) ? Configuration.UI_MODE_NIGHT_NO
                            : Configuration.UI_MODE_NIGHT_YES,
                    host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
            if (BuiltInThemes.BLACK_ID.equals(theme)) {
                assertEquals("Black theme retains a black dialog surface", Color.BLACK,
                        MaterialColors.getColor(dialog,
                                com.google.android.material.R.attr.colorSurface, Color.WHITE));
            }
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Exact title", context.getString(R.string.signature_info),
                    title.getText().toString());
            assertEquals("File row value is the APK name", realApk.getName(),
                    rowValue(dialog, context.getString(R.string.signature_file)));
            String scheme = rowValue(dialog, context.getString(R.string.signature_scheme));
            assertNotNull("Scheme row present", scheme);
            assertFalse("Scheme row is not empty", scheme.isEmpty() || scheme.equals("—"));
            assertEquals("Status row is verified for the signed regression APK",
                    context.getString(R.string.sig_status_verified),
                    rowValue(dialog, context.getString(R.string.signature_status)));
            String owner = rowValue(dialog, context.getString(R.string.sig_owner));
            assertNotNull("Owner row present", owner);
            assertFalse("Owner value non-empty", owner.isEmpty() || owner.equals("—"));
            assertNotNull("MD5 row present", rowValue(dialog, "MD5"));
            assertNotNull("SHA256 row present", rowValue(dialog, "SHA256"));

            TextView close = dialog.findViewById(android.R.id.button1);
            TextView copy = dialog.findViewById(android.R.id.button2);
            assertEquals("Close action text", context.getString(R.string.close), close.getText().toString());
            assertEquals("Copy action text", context.getString(R.string.copy), copy.getText().toString());
            assertHorizontalActions(close, copy);
            Typeface selectedFont = AppFont.typeface(host);
            if (customFont) {
                assertNotNull("Bundled app font loaded", selectedFont);
                assertFalse("Bundled app font differs from default", Typeface.DEFAULT.equals(selectedFont));
            } else {
                assertNull("Default app font has no custom override", selectedFont);
            }
            assertFont(title, theme + "/title", customFont, selectedFont, defaultStyles);
            TextView fileLabel = findTextView(dialog, context.getString(R.string.signature_file));
            assertFont(fileLabel, theme + "/file-label", customFont, selectedFont, defaultStyles);
            TextView statusValue = findTextView(dialog, context.getString(R.string.sig_status_verified));
            assertFont(statusValue, theme + "/status-value", customFont, selectedFont, defaultStyles);
            assertFont(close, theme + "/close", customFont, selectedFont, defaultStyles);
        });

        // Format switches reformat the hex digests live.
        TextView md5Value = findRowValueView(dialog, "MD5");
        assertNotNull("MD5 value view present", md5Value);
        String initialMd5 = md5Value.getText().toString();
        assertTrue("MD5 starts colon-separated uppercase: " + initialMd5,
                initialMd5.contains(":") && initialMd5.equals(initialMd5.toUpperCase(java.util.Locale.US)));
        List<MaterialSwitch> switches = all(dialog, MaterialSwitch.class);
        assertEquals("Two format switches", 2, switches.size());
        assertTrue("Colon switch starts on", switches.get(0).isChecked());
        assertTrue("Case switch starts on", switches.get(1).isChecked());
        assertTrue("Format switches meet the 48dp target height",
                switches.get(0).getMinimumHeight() >= dp(48));

        instrumentation.runOnMainSync(switches.get(0)::performClick);
        String noColon = md5Value.getText().toString();
        assertEquals("Colon toggle removes separators", initialMd5.replace(":", ""), noColon);
        instrumentation.runOnMainSync(switches.get(1)::performClick);
        assertEquals("Case toggle lowercases", noColon.toLowerCase(java.util.Locale.US),
                md5Value.getText().toString());
    }

    private String rowValue(View dialog, String label) {
        TextView value = findRowValueView(dialog, label);
        return value == null ? null : value.getText().toString();
    }

    private TextView findRowValueView(View root, String label) {
        TextView labelView = findTextView(root, label);
        if (labelView == null || !(labelView.getParent() instanceof ViewGroup row)) return null;
        for (int i = 0; i < row.getChildCount(); i++) {
            if (row.getChildAt(i) instanceof TextView candidate && candidate != labelView) {
                return candidate;
            }
        }
        return null;
    }

    // ---------- harness ----------

    private void configureAppearance(String theme, boolean customFont) throws InterruptedException {
        finishHost();
        SharedPreferences.Editor edit = prefs.edit()
                .putString(ThemeRegistry.PREF_KEY, theme)
                .remove(ThemeRegistry.ACCENT_PREF_KEY)
                .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putString("working_mode", "non_root");
        if (customFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launch() throws InterruptedException {
        host = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                        StorageManagerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("Host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
    }

    private void finishHost() throws InterruptedException {
        StorageManagerActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissHostDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("Host did not finish destroying", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void dismissHostDialogs(StorageManagerActivity closing) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != closing || root == closing.getWindow().peekDecorView()) continue;
            try {
                Field field = root.getClass().getDeclaredField("mWindow");
                field.setAccessible(true);
                if (!(field.get(root) instanceof Window window)) continue;
                Window.Callback callback = window.getCallback();
                while (callback instanceof WindowCallbackWrapper wrapper) callback = wrapper.getWrapped();
                if (callback instanceof Dialog dialog) dialog.dismiss();
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
    }

    private static Activity ownerActivity(View root) {
        Context current = root.getContext();
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    private View requireDialog(String title) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("Dialog did not appear: " + title, () -> {
            View root = findDialog(title);
            if (root == null || !root.isLaidOut() || root.isLayoutRequested()) return false;
            found.set(root);
            return true;
        });
        return found.get();
    }

    private View findDialog(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || root == host.getWindow().peekDecorView()) continue;
            TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (candidate != null && title.contentEquals(candidate.getText())) return root;
        }
        return null;
    }

    private void clickButton(View dialog, int id) throws Exception {
        awaitButtonHeight(dialog, id);
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button handled", button.performClick());
        });
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    private void awaitButtonHeight(View dialog, int id) throws Exception {
        await("Button did not reach 48dp: " + id, () -> {
            View button = dialog.findViewById(id);
            return button != null && button.isLaidOut() && button.getHeight() >= dp(48);
        });
    }

    private void assertFont(TextView text, String role, boolean customFont,
                            Typeface selectedFont, Map<String, Integer> defaultStyles) {
        assertNotNull("Typeface present: " + role, text.getTypeface());
        if (customFont) {
            Integer originalStyle = defaultStyles.get(role);
            assertNotNull("Default-font emphasis captured: " + role, originalStyle);
            assertEquals("Bundled font preserves original emphasis: " + role,
                    originalStyle.intValue(), text.getTypeface().getStyle());
            assertEquals("Chrome uses bundled app font: " + role,
                    Typeface.create(selectedFont, originalStyle), text.getTypeface());
        } else {
            defaultStyles.put(role, text.getTypeface().getStyle());
        }
    }

    private void assertHorizontalActions(TextView first, TextView second) {
        assertTrue("Actions share a button bar", first.getParent() instanceof LinearLayout);
        assertEquals("Actions share the same button bar", first.getParent(), second.getParent());
        assertEquals("Dialog helper keeps actions horizontal", LinearLayout.HORIZONTAL,
                ((LinearLayout) first.getParent()).getOrientation());
        assertTrue("Action is at least 48dp high", first.getHeight() >= dp(48));
        assertTrue("Action is at least 48dp high", second.getHeight() >= dp(48));
    }

    private TextView findTextView(View root, String text) {
        for (TextView candidate : all(root, TextView.class)) {
            if (text.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private void await(String description, BooleanSupplier condition) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean ready = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            Thread.sleep(50);
        }
        throw new AssertionError(description);
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(root, type, out);
        return out;
    }

    private static <T extends View> void collect(View view, Class<T> type, List<T> out) {
        if (type.isInstance(view)) out.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), type, out);
        }
    }

    private static void deleteTree(File root) throws Exception {
        if (root == null || !root.exists()) return;
        try (Stream<java.nio.file.Path> stream = Files.walk(root.toPath())) {
            stream.sorted((a, b) -> b.compareTo(a)).forEach(path -> path.toFile().delete());
        }
    }

    private static Throwable appendFailure(Throwable previous, Throwable next) {
        if (previous == null) return next;
        previous.addSuppressed(next);
        return previous;
    }

    private static void restorePreferences(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof String text) edit.putString(key, text);
            else if (value instanceof Boolean flag) edit.putBoolean(key, flag);
            else if (value instanceof Integer number) edit.putInt(key, number);
            else if (value instanceof Long number) edit.putLong(key, number);
            else if (value instanceof Float number) edit.putFloat(key, number);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add((String) item);
                edit.putStringSet(key, strings);
            }
        }
        assertTrue("Original preferences restored", edit.commit());
    }
}
