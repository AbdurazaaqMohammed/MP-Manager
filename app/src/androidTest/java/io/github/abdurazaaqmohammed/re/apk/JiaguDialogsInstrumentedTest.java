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
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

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
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.apk.signing.JiaguDumpDialog;
import io.github.abdurazaaqmohammed.ui.apk.signing.JiaguUnpackDialog;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;

/**
 * Jiagu dump/unpack dialog chrome. The dump dialog is driven through whichever
 * branch this device takes (root-required notice, or the main form with its
 * app picker and invalid-package validation; a valid dump is never started).
 * The unpack entry point is driven with a plain zip lacking a manifest, which
 * surfaces the shared ErrorUtil dialog; the Jiagu-specific unpack message
 * dialogs need a crafted protected APK and are not executed here.
 */
@SdkSuppress(minSdkVersion = 29)
public class JiaguDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private StorageManagerActivity dumpHost;
    private MainActivity mainHost;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private SharedPreferences internalPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Map<String, ?> internalBefore;
    private File fixtureDirectory;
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
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        internalBefore = new HashMap<>(internalPrefs.getAll());
        // Suppress MainActivity's first-run/restore flows for the unpack test.
        assertTrue("First-run state suppressed", internalPrefs.edit()
                .putBoolean("first_run_handled", true)
                .putBoolean("auto_backup_init_seen", true).commit());

        fixtureDirectory = new File(context.getCacheDir(), "jiagu-dialogs-" + UUID.randomUUID());
        assertTrue("Private fixture directory created", fixtureDirectory.mkdir());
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
        for (Runnable cleanup : new Runnable[]{
                () -> finishQuietly(dumpHost), () -> finishQuietly(mainHost)}) {
            try {
                cleanup.run();
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }
        dumpHost = null;
        mainHost = null;
        if (defaultsBefore != null) {
            try {
                restorePreferences(prefs, defaultsBefore);
                restorePreferences(packPrefs, packsBefore);
                restorePreferences(internalPrefs, internalBefore);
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
        for (File file : ownedFiles) {
            try {
                if (file.exists() && !file.delete()) {
                    throw new AssertionError("Owned fixture removed: " + file.getName());
                }
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }
        try {
            if (fixtureDirectory != null && fixtureDirectory.exists()
                    && fixtureDirectory.list() != null && fixtureDirectory.list().length > 0) {
                try (var stream = Files.walk(fixtureDirectory.toPath())) {
                    stream.sorted((a, b) -> b.compareTo(a)).forEach(path -> path.toFile().delete());
                }
            }
            if (fixtureDirectory != null && fixtureDirectory.exists() && !fixtureDirectory.delete()) {
                throw new AssertionError("Private fixture directory removed");
            }
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
        if (failure instanceof Exception exception) throw exception;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new AssertionError("Cleanup failed", failure);
    }

    @Test public void dumpDialogAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launchDumpHost();
                boolean rootAvailable = isRootAvailable();
                instrumentation.runOnMainSync(() ->
                        JiaguDumpDialog.show(dumpHost, "com.example.prefill"));
                if (!rootAvailable) {
                    View dialog = requireDialog(dumpHost,
                            context.getString(R.string.jiagu_dumper_title));
                    assertRootRequiredDialog(dialog, theme, customFont, defaultStyles);
                    clickButton(dialog, android.R.id.button1);
                } else {
                    View dialog = requireDialog(dumpHost,
                            context.getString(R.string.jiagu_dumper_title));
                    assertMainDumpDialog(dialog, theme, customFont, defaultStyles);
                    clickButton(dialog, android.R.id.button2);
                }
                finishDumpHost();
            }
        }
    }

    @Test public void unpackPlainZipSurfacesErrorDialog() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launchMainHost();
        File zip = new File(fixtureDirectory, "plain.zip");
        ownedFiles.add(zip);
        try (ZipOutputStream output = new ZipOutputStream(new FileOutputStream(zip))) {
            output.putNextEntry(new ZipEntry("hello.txt"));
            output.write("hi".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            output.closeEntry();
        }
        instrumentation.runOnMainSync(() -> JiaguUnpackDialog.show(mainHost, zip));
        AtomicReference<View> found = new AtomicReference<>();
        await("Unpack error dialog did not appear", () -> {
            View dialog = findDialogContaining(mainHost, "No AndroidManifest.xml");
            if (dialog == null) return false;
            found.set(dialog);
            return true;
        });
        View errorDialog = found.get();
        instrumentation.runOnMainSync(() -> {
            TextView message = errorDialog.findViewById(android.R.id.message);
            assertNotNull("Error dialog message present", message);
            assertTrue("Error dialog reports the missing manifest",
                    message.getText().toString().contains("No AndroidManifest.xml"));
        });
        clickButton(errorDialog, android.R.id.button2);
    }

    // ---------- contracts ----------

    private void assertRootRequiredDialog(View dialog, String theme, boolean customFont,
                                          Map<String, Integer> defaultStyles) throws Exception {
        await("OK action did not reach 48dp", () -> {
            View ok = dialog.findViewById(android.R.id.button1);
            return ok != null && ok.isLaidOut() && ok.getHeight() >= dp(48);
        });
        instrumentation.runOnMainSync(() -> {
            assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(dumpHost));
            assertEquals("Requested light/dark configuration applied",
                    BuiltInThemes.LIGHT_ID.equals(theme) ? Configuration.UI_MODE_NIGHT_NO
                            : Configuration.UI_MODE_NIGHT_YES,
                    dumpHost.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
            if (BuiltInThemes.BLACK_ID.equals(theme)) {
                assertEquals("Black theme retains a black dialog surface", Color.BLACK,
                        MaterialColors.getColor(dialog,
                                com.google.android.material.R.attr.colorSurface, Color.WHITE));
            }
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView message = dialog.findViewById(android.R.id.message);
            TextView ok = dialog.findViewById(android.R.id.button1);
            assertEquals("Exact title", context.getString(R.string.jiagu_dumper_title),
                    title.getText().toString());
            assertEquals("Exact root-required message", context.getString(R.string.jiagu_root_required),
                    message.getText().toString());
            assertTrue("OK action is at least 48dp high", ok.getHeight() >= dp(48));
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/root/title", customFont, selectedFont, defaultStyles);
            assertFont(message, theme + "/root/message", customFont, selectedFont, defaultStyles);
            assertFont(ok, theme + "/root/ok", customFont, selectedFont, defaultStyles);
        });
    }

    private void assertMainDumpDialog(View dialog, String theme, boolean customFont,
                                      Map<String, Integer> defaultStyles) throws Exception {
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView cancel = dialog.findViewById(android.R.id.button2);
            TextView dumpStart = dialog.findViewById(android.R.id.button3);
            assertEquals("Exact title", context.getString(R.string.jiagu_dumper_title),
                    title.getText().toString());
            assertEquals("Dump start action", context.getString(R.string.jiagu_dump_start),
                    dumpStart.getText().toString());
            assertEquals("Cancel action", dumpHost.getString(android.R.string.cancel),
                    cancel.getText().toString());
            assertHorizontalActions(cancel, dumpStart);
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/main/title", customFont, selectedFont, defaultStyles);
            assertFont(cancel, theme + "/main/cancel", customFont, selectedFont, defaultStyles);
            assertFont(dumpStart, theme + "/main/start", customFont, selectedFont, defaultStyles);

            TextInputLayout pkgLayout = findLayoutByHint(dialog, context.getString(R.string.jiagu_package_hint));
            assertNotNull("Package field present", pkgLayout);
            TextView pkgInput = (TextView) pkgLayout.getEditText();
            assertEquals("Prefilled package", "com.example.prefill", pkgInput.getText().toString());
            assertFont(pkgInput, theme + "/main/package", customFont, selectedFont, defaultStyles);

            TextInputLayout waitLayout = findLayoutByHint(dialog, context.getString(R.string.jiagu_wait_hint));
            assertNotNull("Wait field present", waitLayout);
            assertEquals("Default wait", "15", waitLayout.getEditText().getText().toString());
            assertFont((TextView) waitLayout.getEditText(), theme + "/main/wait",
                    customFont, selectedFont, defaultStyles);

            TextInputLayout apkLayout = findLayoutByHint(dialog, context.getString(R.string.jiagu_apk_path_hint));
            assertNotNull("APK path field present", apkLayout);

            MaterialButton pick = findButtonByText(dialog, context.getString(R.string.jiagu_pick_app));
            assertNotNull("Pick-app button present", pick);
            assertTrue("Pick button is at least 48dp high", pick.getHeight() >= dp(48));
            assertFont(pick, theme + "/main/pick", customFont, selectedFont, defaultStyles);

            TextView log = findMonospaceText(dialog);
            assertNotNull("Monospace log view present", log);
            assertEquals("Log keeps normal style", Typeface.NORMAL, log.getTypeface().getStyle());
        });

        // App picker: lists installed packages, selection fills the field.
        List<String> packages = JiaguDumpEngine.installedPackages(context);
        MaterialButton pick = findButtonByText(dialog, context.getString(R.string.jiagu_pick_app));
        instrumentation.runOnMainSync(() -> assertTrue("Pick click handled", pick.performClick()));
        View picker = requireDialog(dumpHost, context.getString(R.string.jiagu_pick_app));
        instrumentation.runOnMainSync(() -> {
            TextView title = picker.findViewById(androidx.appcompat.R.id.alertTitle);
            assertFont(title, theme + "/picker/title", customFont,
                    AppFont.typeface(dumpHost), defaultStyles);
            ListView list = first(picker, ListView.class);
            assertNotNull("Picker list present", list);
            assertEquals("Picker lists every installed package",
                    packages.size(), list.getAdapter().getCount());
        });
        if (!packages.isEmpty()) {
            clickItem(picker, 0);
            await("Package field did not follow picker selection", () -> {
                TextInputLayout pkgLayout = findLayoutByHint(dialog, context.getString(R.string.jiagu_package_hint));
                return pkgLayout != null
                        && packages.get(0).contentEquals(pkgLayout.getEditText().getText());
            });
        } else {
            clickButton(picker, android.R.id.button2);
        }

        // Invalid package keeps the dialog open with the field error; no dump runs.
        instrumentation.runOnMainSync(() -> {
            TextInputLayout pkgLayout = findLayoutByHint(dialog, context.getString(R.string.jiagu_package_hint));
            pkgLayout.getEditText().setText("");
            View start = dialog.findViewById(android.R.id.button3);
            assertTrue("Dump start click handled", start.performClick());
        });
        await("Package error did not appear", () -> {
            TextInputLayout pkgLayout = findLayoutByHint(dialog, context.getString(R.string.jiagu_package_hint));
            return pkgLayout != null && pkgLayout.getError() != null
                    && context.getString(R.string.jiagu_invalid_package).contentEquals(pkgLayout.getError());
        });
        instrumentation.runOnMainSync(() -> assertTrue("Dialog stays open on invalid package",
                dialog.isShown()));
    }

    // ---------- harness ----------

    private boolean isRootAvailable() {
        AtomicBoolean ref = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> ref.set(PrivilegeManager.Root.isRootAvailable(dumpHost)));
        return ref.get();
    }

    private void configureAppearance(String theme, boolean customFont) throws InterruptedException {
        finishDumpHost();
        finishMainHost();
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

    private void launchDumpHost() throws InterruptedException {
        dumpHost = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                        StorageManagerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("Dump host did not become foreground",
                () -> !dumpHost.isDestroyed() && dumpHost.hasWindowFocus());
    }

    private void launchMainHost() throws InterruptedException {
        instrumentation.addMonitor(MainActivity.class.getName(), null, false);
        mainHost = null;
        // startActivitySync returns the started instance when a monitor matches.
        mainHost = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("Main host did not become foreground",
                () -> mainHost != null && !mainHost.isDestroyed()
                        && mainHost.getWindow() != null
                        && mainHost.getWindow().getDecorView().isLaidOut());
    }

    private void finishDumpHost() throws InterruptedException {
        if (dumpHost != null) {
            finishQuietly(dumpHost);
            dumpHost = null;
        }
    }

    private void finishMainHost() throws InterruptedException {
        if (mainHost != null) {
            finishQuietly(mainHost);
            mainHost = null;
        }
    }

    private void finishQuietly(Activity activity) {
        if (activity == null || activity.isDestroyed()) return;
        instrumentation.runOnMainSync(() -> {
            dismissHostDialogs(activity);
            activity.finishAndRemoveTask();
        });
        try {
            await("Host did not finish destroying", activity::isDestroyed);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        instrumentation.waitForIdleSync();
    }

    private void dismissHostDialogs(Activity closing) {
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

    private View requireDialog(Activity owner, String title) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("Dialog did not appear: " + title, () -> {
            View root = findDialog(owner, title);
            if (root == null || !root.isLaidOut() || root.isLayoutRequested()) return false;
            found.set(root);
            return true;
        });
        return found.get();
    }

    private View findDialog(Activity owner, String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != owner || !root.isShown() || root == owner.getWindow().peekDecorView()) continue;
            TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (candidate != null && title.contentEquals(candidate.getText())) return root;
        }
        return null;
    }

    private View findDialogContaining(Activity owner, String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != owner || !root.isShown() || root == owner.getWindow().peekDecorView()) continue;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null && candidate.getText().toString().contains(text)) return root;
            }
        }
        return null;
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button handled", button.performClick());
        });
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    private void clickItem(View dialog, int position) throws Exception {
        AtomicReference<ListView> found = new AtomicReference<>();
        await("Dialog list did not appear", () -> {
            for (ListView list : all(dialog, ListView.class)) {
                if (list.isShown() && list.getAdapter() != null && list.getAdapter().getCount() > position) {
                    found.set(list);
                    return true;
                }
            }
            return false;
        });
        await("Dialog item did not lay out", () -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Dialog item click handled",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private Typeface selectedFont(boolean customFont) {
        Typeface selectedFont = AppFont.typeface(dumpHost);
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

    private void assertHorizontalActions(TextView first, TextView second) {
        assertTrue("Actions share a button bar", first.getParent() instanceof LinearLayout);
        assertEquals("Actions share the same button bar", first.getParent(), second.getParent());
        assertEquals("Dialog helper keeps actions horizontal", LinearLayout.HORIZONTAL,
                ((LinearLayout) first.getParent()).getOrientation());
        assertTrue("Action is at least 48dp high", first.getHeight() >= dp(48));
        assertTrue("Action is at least 48dp high", second.getHeight() >= dp(48));
    }

    private TextInputLayout findLayoutByHint(View root, String hint) {
        for (TextInputLayout layout : all(root, TextInputLayout.class)) {
            if (hint.contentEquals(layout.getHint())) return layout;
        }
        return null;
    }

    private MaterialButton findButtonByText(View root, String text) {
        for (MaterialButton button : all(root, MaterialButton.class)) {
            if (text.contentEquals(button.getText())) return button;
        }
        return null;
    }

    private TextView findMonospaceText(View root) {
        for (TextView candidate : all(root, TextView.class)) {
            if (Typeface.MONOSPACE.equals(candidate.getTypeface())) return candidate;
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

    private static <T extends View> T first(View root, Class<T> type) {
        List<T> all = all(root, type);
        return all.isEmpty() ? null : all.get(0);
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
