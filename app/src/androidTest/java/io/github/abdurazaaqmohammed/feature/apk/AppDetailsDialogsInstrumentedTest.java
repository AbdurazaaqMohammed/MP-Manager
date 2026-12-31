package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.ui.apk.AppDetailsDialog;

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
import android.graphics.drawable.ColorDrawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inspector.WindowInspector;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageDetails;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;

/**
 * AppDetailsDialog over a real APKExtractorActivity host with a synthetic
 * PackageDetails for the regression package itself: header, detail rows, action
 * rows, and the edit-mode organize toggle. No app action (extract/share/
 * launch/uninstall) is invoked; toggling visibility is persisted and then
 * restored with the preferences snapshot.
 */
@SdkSuppress(minSdkVersion = 29)
public class AppDetailsDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private APKExtractorActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private SharedPreferences internalPrefs;
    private SharedPreferences detailsConfigPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Map<String, ?> internalBefore;
    private Map<String, ?> detailsConfigBefore;
    private File fixtureDirectory;
    private File apkFile;
    private File fontFile;
    private final List<File> ownedFiles = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        internalPrefs = context.getSharedPreferences(
                SettingsBackupHelper.INTERNAL_STATE_PREF, Context.MODE_PRIVATE);
        detailsConfigPrefs = context.getSharedPreferences(
                AppDetailsConfig.PREF_NAME, Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        internalBefore = new HashMap<>(internalPrefs.getAll());
        detailsConfigBefore = new HashMap<>(detailsConfigPrefs.getAll());
        assertTrue("First-run state suppressed", internalPrefs.edit()
                .putBoolean("first_run_handled", true)
                .putBoolean("auto_backup_init_seen", true).commit());

        // Not cacheDir: APKExtractorActivity.onDestroy wipes every cache child.
        fixtureDirectory = new File(context.getFilesDir(), "app-details-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
        apkFile = new File(fixtureDirectory, "example.apk");
        ownedFiles.add(apkFile);
        Files.write(apkFile.toPath(), new byte[4096]);
        fontFile = new File(fixtureDirectory, "bundled-app-font.ttf");
        ownedFiles.add(fontFile);
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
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
                restorePreferences(internalPrefs, internalBefore);
                restorePreferences(detailsConfigPrefs, detailsConfigBefore);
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

    @Test public void detailsDialogAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                PackageDetails info = syntheticAppInfo();
                instrumentation.runOnMainSync(() -> AppDetailsDialog.show(host, info, null));
                View dialog = requireDialog();
                assertNormalMode(dialog, theme, customFont, defaultStyles);
                assertEditModeToggle(dialog);
                clickButton(dialog, android.R.id.button2);
                finishHost();
            }
        }
    }

    @Test public void rowDividerUsesOutlineVariantToken() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launch();
        Method addDivider = AppDetailsDialog.class.getDeclaredMethod(
                "addDivider", Context.class, LinearLayout.class);
        addDivider.setAccessible(true);
        View[] dividerHolder = {null};
        instrumentation.runOnMainSync(() -> {
            LinearLayout root = new LinearLayout(host);
            try {
                addDivider.invoke(null, host, root);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            assertEquals("One divider added", 1, root.getChildCount());
            dividerHolder[0] = root.getChildAt(0);
        });
        View divider = dividerHolder[0];
        assertNotNull("Divider built", divider);
        instrumentation.runOnMainSync(() -> {
            assertTrue("Divider background is a color drawable",
                    divider.getBackground() instanceof ColorDrawable);
            assertEquals("Divider uses colorOutlineVariant token",
                    MaterialColors.getColor(host,
                            com.google.android.material.R.attr.colorOutlineVariant, 0x22000000),
                    ((ColorDrawable) divider.getBackground()).getColor());
        });
        finishHost();
    }

    private void assertNormalMode(View dialog, String theme, boolean customFont,
                                  Map<String, Integer> defaultStyles) throws Exception {
        awaitButtonHeight(dialog, android.R.id.button2);
        await("Signature type did not resolve", () -> {
            TextView sig = findTextView(dialog, "…");
            return sig == null;
        });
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
            TextView name = findTextView(dialog, "Example App");
            assertNotNull("App name present", name);
            assertEquals("App name is bold", Typeface.BOLD, name.getTypeface().getStyle());
            TextView pkg = findTextView(dialog, context.getPackageName());
            assertNotNull("Package name present", pkg);
            ImageButton editBtn = findByContentDescription(dialog, context.getString(R.string.edit_app_details));
            assertNotNull("Edit button present", editBtn);
            assertTrue("Edit button minimum width is 48dp", editBtn.getMinimumWidth() >= dp(48));
            assertTrue("Edit button minimum height is 48dp", editBtn.getMinimumHeight() >= dp(48));

            TextView versionValue = findTextView(dialog, "v2.0 (200)");
            assertNotNull("Version row present", versionValue);
            TextView versionLabel = findTextView(dialog, context.getString(R.string.version_name));
            assertNotNull("Version label present", versionLabel);
            TextView actionsTitle = findTextView(dialog, context.getString(R.string.actions_label));
            assertNotNull("Actions header present", actionsTitle);

            TextView close = dialog.findViewById(android.R.id.button2);
            assertEquals("Close action text", context.getString(R.string.close), close.getText().toString());
            assertTrue("Close action is at least 48dp high", close.getHeight() >= dp(48));

            Typeface selectedFont = selectedFont(customFont);
            assertFont(name, theme + "/name", customFont, selectedFont, defaultStyles);
            assertFont(pkg, theme + "/pkg", customFont, selectedFont, defaultStyles);
            assertFont(versionLabel, theme + "/version-label", customFont, selectedFont, defaultStyles);
            assertFont(actionsTitle, theme + "/actions-title", customFont, selectedFont, defaultStyles);
            assertFont(close, theme + "/close", customFont, selectedFont, defaultStyles);
        });
    }

    private void assertEditModeToggle(View dialog) throws Exception {
        List<String> order = AppDetailsConfig.getOrder(host);
        assertFalse("Config order is populated", order.isEmpty());
        String firstId = order.get(0);
        assertFalse("First item starts visible", AppDetailsConfig.getHiddenKeys(host).contains(firstId));

        ImageButton editBtn = findByContentDescription(dialog, context.getString(R.string.edit_app_details));
        assertNotNull("Edit button present", editBtn);
        instrumentation.runOnMainSync(() -> assertTrue("Edit toggle handled", editBtn.performClick()));
        await("Edit mode info did not appear", () ->
                findTextView(dialog, context.getString(R.string.edit_app_details)) != null);
        View firstRow = firstEditRow(dialog, firstId);
        assertNotNull("First edit row present in edit mode", firstRow);
        instrumentation.runOnMainSync(() -> assertTrue("Row hide toggle handled", firstRow.performClick()));
        await("Item did not become hidden", () ->
                AppDetailsConfig.getHiddenKeys(host).contains(firstId));
        await("First edit row shows restore state", () -> {
            View row = findEditRow(dialog, firstId);
            return row != null && row.getContentDescription() != null
                    && row.getContentDescription().toString()
                            .startsWith(context.getString(R.string.restore_sidebar_item) + ":");
        });

        ImageButton doneBtn = findByContentDescription(dialog, context.getString(R.string.edit_app_details));
        assertNotNull("Done button present in edit mode", doneBtn);
        instrumentation.runOnMainSync(() -> assertTrue("Done toggle handled", doneBtn.performClick()));
        await("Normal mode did not return", () ->
                findTextView(dialog, "Example App") != null
                        && findTextView(dialog, context.getString(R.string.edit_app_details)) == null);
    }

    private View firstEditRow(View dialog, String firstId) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("First edit row did not appear in edit mode", () -> {
            View row = findEditRow(dialog, firstId);
            if (row == null || !row.isShown() || row.getContentDescription() == null) return false;
            if (!row.getContentDescription().toString().startsWith(context.getString(R.string.hide) + ":")) return false;
            found.set(row);
            return true;
        });
        return found.get();
    }

    private View findEditRow(View dialog, String id) {
        for (View candidate : all(dialog, View.class)) {
            if (id.equals(candidate.getTag()) && candidate.hasOnClickListeners()) return candidate;
        }
        return null;
    }

    private PackageDetails syntheticAppInfo() throws Exception {
        PackageDetails info = new PackageDetails(apkFile.getAbsolutePath(), "Example App",
                context.getPackageName(), true, false, "2.0", 200L);
        info.firstInstall = 1704067200000L;
        info.lastUpdate = 1704153600000L;
        return info;
    }

    private Typeface selectedFont(boolean customFont) {
        Typeface selectedFont = AppFont.typeface(host);
        if (customFont) {
            assertNotNull("Bundled app font loaded", selectedFont);
            assertFalse("Bundled app font differs from default", Typeface.DEFAULT.equals(selectedFont));
        } else {
            assertNull("Default app font has no custom override", selectedFont);
        }
        return selectedFont;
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

    private void awaitButtonHeight(View dialog, int id) throws Exception {
        await("Button did not reach 48dp: " + id, () -> {
            View button = dialog.findViewById(id);
            return button != null && button.isLaidOut() && button.getHeight() >= dp(48);
        });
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
                .putString("working_mode", "non_root")
                .remove("frida_gadget_config");
        if (customFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        assertTrue("Details order/hidden state reset per combo",
                detailsConfigPrefs.edit().clear().commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launch() throws InterruptedException {
        host = (APKExtractorActivity) instrumentation.startActivitySync(new Intent(context,
                        APKExtractorActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("Extractor host did not become foreground", () -> host != null && !host.isDestroyed()
                && host.getWindow() != null && host.getWindow().getDecorView().isLaidOut());
    }

    private void finishHost() throws InterruptedException {
        APKExtractorActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissHostDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("Extractor host did not finish destroying", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void dismissHostDialogs(APKExtractorActivity closing) {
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

    private View requireDialog() throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("Details dialog did not appear", () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown()
                        || root == host.getWindow().peekDecorView()) continue;
                if (findTextView(root, "Example App") != null && root.isLaidOut()
                        && !root.isLayoutRequested()) {
                    found.set(root);
                    return true;
                }
            }
            return false;
        });
        return found.get();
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

    private ImageButton findByContentDescription(View root, String description) {
        for (ImageButton candidate : all(root, ImageButton.class)) {
            CharSequence candidateDescription = candidate.getContentDescription();
            if (candidateDescription != null && description.contentEquals(candidateDescription)) {
                return candidate;
            }
        }
        return null;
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
