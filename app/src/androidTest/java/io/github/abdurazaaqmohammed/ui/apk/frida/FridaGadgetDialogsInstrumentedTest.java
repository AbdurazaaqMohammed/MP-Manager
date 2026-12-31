package io.github.abdurazaaqmohammed.ui.apk.frida;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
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
import android.view.inspector.WindowInspector;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Proxy;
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
import io.github.abdurazaaqmohammed.re.api.FridaGadgetApi;
import io.github.abdurazaaqmohammed.re.api.FridaConfig;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.apk.frida.FridaGadgetDialog;
import io.github.abdurazaaqmohammed.ui.apk.frida.FridaGadgetBundleDialogs;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;

/**
 * Frida gadget patch dialog and download prompts over a MainActivity host with
 * synthetic targets/ABIs. The gadget dialog's modules row opens the real
 * FridaModuleDialog; Patch is never invoked. Download prompts are cancelled,
 * and the progress dialog is driven against a refused loopback URL so no
 * network download occurs.
 */
@SdkSuppress(minSdkVersion = 29)
public class FridaGadgetDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private SharedPreferences internalPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Map<String, ?> internalBefore;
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
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        internalBefore = new HashMap<>(internalPrefs.getAll());
        assertTrue("First-run state suppressed", internalPrefs.edit()
                .putBoolean("first_run_handled", true)
                .putBoolean("auto_backup_init_seen", true).commit());

        // Not cacheDir: MainActivity.onDestroy wipes every cache child (which
        // also keeps the engine bundle absent for the download-prompt test).
        fixtureDirectory = new File(context.getFilesDir(), "frida-gadget-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
        apkFile = new File(fixtureDirectory, "flutter.apk");
        ownedFiles.add(apkFile);
        Files.write(apkFile.toPath(), new byte[2048]);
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

    @Test public void gadgetDialogAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                List<ReGateway.Il2CppTarget> targets = List.of(
                        new ReGateway.Il2CppTarget("com.example.App",
                                ReGateway.Il2CppTarget.TARGET_APPLICATION),
                        new ReGateway.Il2CppTarget("com.example.MainActivity",
                                ReGateway.Il2CppTarget.TARGET_LAUNCHER));
                View dialog = openGadgetDialog(targets);
                assertGadgetDialog(dialog, targets, theme, customFont, defaultStyles);

                View modulesRow = dialog.findViewById(R.id.frida_modules_row);
                instrumentation.runOnMainSync(() ->
                        assertTrue("Modules row click handled", modulesRow.performClick()));
                View modules = requireDialog(context.getString(R.string.frida_modules_title));
                instrumentation.runOnMainSync(() -> {
                    TextView title = modules.findViewById(androidx.appcompat.R.id.alertTitle);
                    assertEquals("Exact modules title", context.getString(R.string.frida_modules_title),
                            title.getText().toString());
                    assertNotNull("Modules title font present", title.getTypeface());
                });
                clickButton(modules, android.R.id.button1);
                assertDialogOpen(context.getString(R.string.frida_gadget_title));
                clickButton(dialog, android.R.id.button2);
                finishHost();
            }
        }
    }

    @Test public void downloadPromptsAndRefusedDownload() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launch();

        // The stub api serves a refused loopback bundle URL, so the public
        // Download button drives the real progress dialog and the failure
        // reaches the public connectivity-error dialog. No real download.
        ReGateway realGateway = ReGatewayHolder.gateway();
        ReGatewayHolder.bind(stubFridaGatewayWithRefusedBundle());
        try {
            AtomicBoolean ready = new AtomicBoolean(false);
            instrumentation.runOnMainSync(() -> FridaGadgetBundleDialogs.ensureBundle(host, () -> ready.set(true)));
            View prompt = requireDialog(context.getString(R.string.frida_download_required));
            awaitButtonHeight(prompt, android.R.id.button1);
            instrumentation.runOnMainSync(() -> {
                TextView title = prompt.findViewById(androidx.appcompat.R.id.alertTitle);
                TextView message = prompt.findViewById(android.R.id.message);
                TextView download = prompt.findViewById(android.R.id.button1);
                TextView cancel = prompt.findViewById(android.R.id.button2);
                assertEquals("Exact download title", context.getString(R.string.frida_download_required),
                        title.getText().toString());
                assertEquals("Exact download message",
                        context.getString(R.string.frida_download_message, "~25"),
                        message.getText().toString());
                assertEquals("Download action", context.getString(R.string.download),
                        download.getText().toString());
                assertHorizontalActions(download, cancel);
                assertNotNull("Download title font present", title.getTypeface());
                assertNotNull("Download message font present", message.getTypeface());
                assertNotNull("Download action font present", download.getTypeface());
            });
            clickButton(prompt, android.R.id.button2);
            assertFalse("Cancelling the download prompt never signals ready", ready.get());

            // Public refused-download flow: the Download button opens the
            // progress dialog, the refused URL fails, and the connectivity
            // error dialog reports the failure.
            instrumentation.runOnMainSync(() -> FridaGadgetBundleDialogs.ensureBundle(host, () -> ready.set(true)));
            View retryPrompt = requireDialog(context.getString(R.string.frida_download_required));
            String progressTitle = context.getString(R.string.frida_downloading_engine);
            clickButton(retryPrompt, android.R.id.button1);

            AtomicReference<View> progressRef = new AtomicReference<>();
            await("Progress dialog did not appear", () -> {
                View root = findProgressDialog(progressTitle);
                if (root == null) return false;
                progressRef.set(root);
                return true;
            });
            View progress = progressRef.get();
            instrumentation.runOnMainSync(() -> {
                TextView operation = progress.findViewById(R.id.operationLabel);
                assertEquals("Exact progress operation label", progressTitle, operation.getText().toString());
                TextView title = progress.findViewById(R.id.dialogTitle);
                assertEquals("Exact progress title", progressTitle, title.getText().toString());
                TextView file = progress.findViewById(R.id.currentFile);
                assertEquals("Progress file name", "frida-gadget-bundle.zip", file.getText().toString());
                assertNotNull("Progress bar present", first(progress, ProgressBar.class));
                TextView cancel = progress.findViewById(R.id.cancelButton);
                assertEquals("Cancel action", context.getString(R.string.cancel), cancel.getText().toString());
            });
            await("Progress dialog did not dismiss after failure",
                    () -> findProgressDialog(progressTitle) == null);
            assertFalse("Failed download temp file cleaned up",
                    new File(host.getCacheDir(), "frida-gadget-bundle.zip").exists());

            View errorDialog = requireDialog(context.getString(R.string.frida_download_required));
            awaitButtonHeight(errorDialog, android.R.id.button2);
            instrumentation.runOnMainSync(() -> {
                TextView message = errorDialog.findViewById(android.R.id.message);
                // The reason segment carries the real socket failure message.
                // Assert the template host argument instead of a synthetic reason.
                assertTrue("Failure message reports the connectivity template",
                        message.getText().toString().contains("github.com"));
                assertNotNull("Failure message font present", message.getTypeface());
            });
            clickButton(errorDialog, android.R.id.button2);
            assertFalse("Refused download never signals ready", ready.get());
        } finally {
            ReGatewayHolder.bind(realGateway);
        }
    }

    /**
     * Opens the gadget dialog through the public showForApk entry point.
     * A stub gateway serves synthetic ABIs and targets while the dialog
     * opens; the real gateway binding is restored afterwards. The dialog
     * and its Target label are asserted as visible state.
     */
    private View openGadgetDialog(List<ReGateway.Il2CppTarget> targets) throws Exception {
        ReGateway realGateway = ReGatewayHolder.gateway();
        ReGatewayHolder.bind(stubFridaGateway(targets));
        View dialog;
        try {
            instrumentation.runOnMainSync(() ->
                    FridaGadgetDialog.showForApk(host, apkFile, apkFile.getName()));
            dialog = requireDialog(context.getString(R.string.frida_gadget_title));
        } finally {
            ReGatewayHolder.bind(realGateway);
        }
        return dialog;
    }

    private static ReGateway stubFridaGateway(List<ReGateway.Il2CppTarget> targets) {
        return (ReGateway) Proxy.newProxyInstance(
                ReGateway.class.getClassLoader(),
                new Class<?>[]{ReGateway.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "fridaGadgetAbis" -> List.of("arm64-v8a", "x86_64");
                    case "il2CppListTargets" -> targets;
                    case "fridaHasNativeLibDir" -> false;
                    case "toString" -> "stub-frida-gateway";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    /** Stub gateway whose engine bundle URL refuses on loopback port 1. */
    private static ReGateway stubFridaGatewayWithRefusedBundle() {
        FridaGadgetApi refusedBundle = (FridaGadgetApi) Proxy.newProxyInstance(
                FridaGadgetApi.class.getClassLoader(),
                new Class<?>[]{FridaGadgetApi.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isBundleReady" -> false;
                    case "bundleUrl" -> "https://127.0.0.1:1/engine.zip";
                    case "toString" -> "stub-refused-bundle-api";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return (ReGateway) Proxy.newProxyInstance(
                ReGateway.class.getClassLoader(),
                new Class<?>[]{ReGateway.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "fridaGadgetApi" -> refusedBundle;
                    case "toString" -> "stub-frida-gateway-refused-bundle";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    // ---------- gadget dialog contract ----------

    private void assertGadgetDialog(View dialog, List<ReGateway.Il2CppTarget> targets,
                                    String theme, boolean customFont,
                                    Map<String, Integer> defaultStyles) throws Exception {
        awaitButtonHeight(dialog, android.R.id.button1);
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
            assertEquals("Exact gadget title", context.getString(R.string.frida_gadget_title),
                    title.getText().toString());
            TextView desc = findTextView(dialog, context.getString(R.string.frida_gadget_desc));
            assertNotNull("Gadget description present", desc);

            TextInputLayout targetLayout = dialog.findViewById(R.id.frida_target_layout);
            assertEquals("Target label", context.getString(R.string.frida_target_label),
                    String.valueOf(targetLayout.getHint()));
            assertTrue("Target layout enabled with targets", targetLayout.isEnabled());
            TextView targetView = dialog.findViewById(R.id.frida_target);
            String expectedTarget = targets.get(0).className + " ("
                    + context.getString(R.string.frida_target_application) + ")";
            assertEquals("First target preselected", expectedTarget, targetView.getText().toString());

            ViewGroup abiBox = dialog.findViewById(R.id.frida_abis);
            assertEquals("One checkbox per ABI", 2, abiBox.getChildCount());
            MaterialCheckBox armBox = (MaterialCheckBox) abiBox.getChildAt(0);
            assertEquals("First ABI label", "arm64-v8a", armBox.getText().toString());
            assertTrue("ABI checkbox meets the 48dp target height",
                    armBox.getMinimumHeight() >= dp(48));

            TextView modulesSummary = dialog.findViewById(R.id.frida_modules_summary);
            assertEquals("Modules summary counts",
                    context.getString(R.string.frida_modules_summary, 0, FridaConfig.MODULES.length),
                    modulesSummary.getText().toString());
            assertTrue("Modules row is focusable", dialog.findViewById(R.id.frida_modules_row).isFocusable());

            MaterialSwitch debugLog = dialog.findViewById(R.id.frida_debug_log);
            assertTrue("Debug log starts on by default", debugLog.isChecked());
            MaterialCheckBox autosign = dialog.findViewById(R.id.autosign);
            assertEquals("Autosign reflects the saved pref",
                    prefs.getBoolean("autosign", true), autosign.isChecked());

            TextView patch = dialog.findViewById(android.R.id.button1);
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertEquals("Patch action text", context.getString(R.string.patch_apk),
                    patch.getText().toString());
            assertHorizontalActions(patch, cancel);
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/gadget/title", customFont, selectedFont, defaultStyles);
            assertFont(desc, theme + "/gadget/desc", customFont, selectedFont, defaultStyles);
            assertFont(targetView, theme + "/gadget/target", customFont, selectedFont, defaultStyles);
            assertFont(armBox, theme + "/gadget/abi", customFont, selectedFont, defaultStyles);
            assertFont(modulesSummary, theme + "/gadget/summary", customFont, selectedFont, defaultStyles);
            assertFont(debugLog, theme + "/gadget/debug", customFont, selectedFont, defaultStyles);
            assertFont(autosign, theme + "/gadget/autosign", customFont, selectedFont, defaultStyles);
            assertFont(patch, theme + "/gadget/patch", customFont, selectedFont, defaultStyles);
        });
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

    private void assertHorizontalActions(TextView first, TextView second) {
        assertTrue("Actions share a button bar", first.getParent() instanceof LinearLayout);
        assertEquals("Actions share the same button bar", first.getParent(), second.getParent());
        assertEquals("Dialog helper keeps actions horizontal", LinearLayout.HORIZONTAL,
                ((LinearLayout) first.getParent()).getOrientation());
        assertTrue("Action is at least 48dp high", first.getHeight() >= dp(48));
        assertTrue("Action is at least 48dp high", second.getHeight() >= dp(48));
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
                .remove("frida_gadget_config")
                .remove("frida_target");
        if (customFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launch() throws InterruptedException {
        host = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK_FALLBACK()));
        await("Main host did not become foreground", () -> host != null && !host.isDestroyed()
                && host.getWindow() != null && host.getWindow().getDecorView().isLaidOut());
    }

    private static int FLAG_ACTIVITY_CLEAR_TASK_FALLBACK() {
        return Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK;
    }

    private void finishHost() throws InterruptedException {
        MainActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            // No public API maps a window root back to its Dialog.
            // finishAndRemoveTask tears down every window the host owns.
            instrumentation.runOnMainSync(closing::finishAndRemoveTask);
            await("Main host did not finish destroying", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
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

    private void assertDialogOpen(String title) throws Exception {
        await("Dialog not open: " + title, () -> findDialog(title) != null);
    }

    private View findDialog(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || root == host.getWindow().peekDecorView()) continue;
            TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (candidate != null && title.contentEquals(candidate.getText())) return root;
        }
        return null;
    }

    /** Locates the transfer progress window by its custom dialog title view. */
    private View findProgressDialog(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown()) continue;
            TextView candidate = root.findViewById(R.id.dialogTitle);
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
