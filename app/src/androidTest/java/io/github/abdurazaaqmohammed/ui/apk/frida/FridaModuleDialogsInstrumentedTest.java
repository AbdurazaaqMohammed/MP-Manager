package io.github.abdurazaaqmohammed.ui.apk.frida;

import io.github.abdurazaaqmohammed.re.api.FridaConfig;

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
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Frida hook-module configuration dialog and its six editor types over a
 * StorageManager host with a FridaConfig backed by the default preferences
 * (snapshotted and restored). Switch toggles persist immediately; each editor
 * round-trips a value into the in-memory config; Reset restores defaults.
 * No gadget patching, signing, or engine run is invoked.
 */
@SdkSuppress(minSdkVersion = 29)
public class FridaModuleDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private StorageManagerActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private File fixtureDirectory;
    private File fontFile;
    private final List<File> ownedFiles = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        assertTrue("Frida config cleared for determinism", prefs.edit()
                .remove("frida_gadget_config").commit());

        fixtureDirectory = new File(context.getFilesDir(), "frida-dialogs-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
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

    @Test public void moduleRowChevronPaddingIsRelative() throws Exception {
        launch();
        FridaConfig config = FridaConfig.load(host);
        java.lang.reflect.Constructor<FridaConfig.Module> moduleCtor =
                FridaConfig.Module.class.getDeclaredConstructor(
                        String.class, int.class, int.class, String.class, FridaConfig.Editor.class);
        moduleCtor.setAccessible(true);
        FridaConfig.Module module = moduleCtor.newInstance("probeFlag",
                R.string.frida_mod_ssl, R.string.frida_mod_ssl_desc, null,
                FridaConfig.Editor.LIST);
        Method moduleRow = FridaModuleDialog.class.getDeclaredMethod("moduleRow",
                Context.class, int.class, int.class, FridaConfig.class,
                FridaConfig.Module.class, Runnable.class);
        moduleRow.setAccessible(true);
        View[] rowHolder = {null};
        Runnable onChanged = () -> { };
        instrumentation.runOnMainSync(() -> {
            try {
                rowHolder[0] = (View) moduleRow.invoke(null, host, 10, 6, config, module,
                        onChanged);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        TextView chevron = findTextView(rowHolder[0], "\u22EF");
        assertNotNull("Chevron present", chevron);
        instrumentation.runOnMainSync(() -> {
            assertEquals("LTR chevron start padding", 6, chevron.getPaddingLeft());
            assertEquals("LTR chevron end padding", 0, chevron.getPaddingRight());
            chevron.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            chevron.forceLayout();
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            assertEquals("RTL chevron start padding moves to the right", 0,
                    chevron.getPaddingLeft());
            assertEquals("RTL chevron padsmall now on the right", 6,
                    chevron.getPaddingRight());
        });
    }

    @Test public void mainDialogAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                FridaConfig config = FridaConfig.load(host);
                config.setEnabled("sslPinningBypassEnabled", true);
                AtomicInteger changes = new AtomicInteger();
                instrumentation.runOnMainSync(() ->
                        FridaModuleDialog.show(host, config, changes::incrementAndGet));
                View dialog = requireDialog(context.getString(R.string.frida_modules_title));
                assertMainDialog(dialog, config, changes, theme, customFont, defaultStyles);
                clickButton(dialog, android.R.id.button1);
                finishHost();
            }
        }
    }

    @Test public void editorsRoundTripValuesAndResetRestoresDefaults() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launch();
        FridaConfig config = FridaConfig.load(host);
        config.reset(host);
        config.setEnabled("sslPinningBypassEnabled", true);
        config.save(host);
        AtomicInteger changes = new AtomicInteger();
        instrumentation.runOnMainSync(() ->
                FridaModuleDialog.show(host, config, changes::incrementAndGet));
        View main = requireDialog(context.getString(R.string.frida_modules_title));

        editGeoFixedMap(main, config, changes);
        editSuspiciousList(main, config, changes);
        editInstalledJson(main, config, changes);
        editDeviceId(main, config, changes);
        editSystemPropertyMap(main, config, changes);
        editRegisterNatives(main, config, changes);

        View mainAgain = requireDialog(context.getString(R.string.frida_modules_title));
        int beforeReset = changes.get();
        clickButton(mainAgain, android.R.id.button3);
        assertFalse("Reset turns every module off", config.isEnabled("sslPinningBypassEnabled"));
        assertTrue("Reset restores debug logging", config.getBoolean(FridaConfig.DEBUG_LOG_KEY, false));
        assertTrue("Reset notifies the change listener", changes.get() > beforeReset);
    }

    // ---------- main dialog ----------

    private void assertMainDialog(View dialog, FridaConfig config, AtomicInteger changes,
                                  String theme, boolean customFont,
                                  Map<String, Integer> defaultStyles) throws Exception {
        await("Main dialog actions did not reach 48dp", () -> {
            View ok = dialog.findViewById(android.R.id.button1);
            View reset = dialog.findViewById(android.R.id.button3);
            return ok != null && reset != null && ok.isLaidOut() && reset.isLaidOut()
                    && ok.getHeight() >= dp(48) && reset.getHeight() >= dp(48);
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
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Exact main title", context.getString(R.string.frida_modules_title),
                    title.getText().toString());
            TextView reset = dialog.findViewById(android.R.id.button3);
            TextView ok = dialog.findViewById(android.R.id.button1);
            assertEquals("Reset action", context.getString(R.string.frida_cfg_reset),
                    reset.getText().toString());
            assertEquals("OK action", host.getString(android.R.string.ok), ok.getText().toString());
            assertHorizontalActions(ok, reset);

            TextView engineHeader = findTextView(dialog, context.getString(R.string.frida_cfg_engine));
            assertNotNull("Engine section present", engineHeader);
            TextView bypassHeader = findTextView(dialog, context.getString(R.string.frida_cfg_bypasses));
            assertNotNull("Bypasses section present", bypassHeader);
            TextView debugLabel = findTextView(dialog, context.getString(R.string.frida_cfg_debug_log));
            assertNotNull("Debug log row present", debugLabel);
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/main/title", customFont, selectedFont, defaultStyles);
            assertFont(engineHeader, theme + "/main/engine-header", customFont, selectedFont, defaultStyles);
            assertFont(debugLabel, theme + "/main/debug-label", customFont, selectedFont, defaultStyles);
            assertFont(reset, theme + "/main/reset", customFont, selectedFont, defaultStyles);
            assertFont(ok, theme + "/main/ok", customFont, selectedFont, defaultStyles);
        });

        View sslRow = findSwitchRow(dialog, context.getString(R.string.frida_mod_ssl));
        MaterialSwitch sslSwitch = findSwitchInRow(sslRow);
        assertNotNull("SSL row switch present", sslSwitch);
        assertTrue("Preset SSL module starts enabled", sslSwitch.isChecked());

        View vpnRow = findSwitchRow(dialog, context.getString(R.string.frida_mod_vpn));
        MaterialSwitch vpnSwitch = findSwitchInRow(vpnRow);
        assertNotNull("VPN row switch present", vpnSwitch);
        assertFalse("VPN module starts disabled", vpnSwitch.isChecked());
        int before = changes.get();
        instrumentation.runOnMainSync(vpnSwitch::performClick);
        assertTrue("Toggle enables the VPN module in config", config.isEnabled("vpnProxyBypassEnabled"));
        assertTrue("Toggle notifies the change listener", changes.get() > before);
        JSONObject persisted = new JSONObject(
                prefs.getString("frida_gadget_config", "{}"));
        assertTrue("Toggle persisted immediately",
                persisted.optBoolean("vpnProxyBypassEnabled", false));
        instrumentation.runOnMainSync(vpnSwitch::performClick);
        assertFalse("Second toggle disables the VPN module", config.isEnabled("vpnProxyBypassEnabled"));
    }

    // ---------- editors ----------

    private void editGeoFixedMap(View main, FridaConfig config, AtomicInteger changes) throws Exception {
        clickRowByTitle(main, context.getString(R.string.frida_mod_geo));
        View editor = requireDialog(context.getString(R.string.frida_mod_geo));
        TextInputLayout operator = findLayoutByHint(editor, "Operator Name");
        assertNotNull("Operator field present", operator);
        instrumentation.runOnMainSync(() -> {
            TextView title = editor.findViewById(androidx.appcompat.R.id.alertTitle);
            assertNotNull("Editor title font present", title.getTypeface());
            operator.getEditText().setText("TestCarrier");
        });
        int before = changes.get();
        clickButton(editor, android.R.id.button1);
        assertEquals("Geo value saved to config", "TestCarrier",
                config.getValues("geoSpoofValues").optString("operatorName"));
        assertTrue("Geo save notifies the listener", changes.get() > before);
    }

    private void editSuspiciousList(View main, FridaConfig config, AtomicInteger changes) throws Exception {
        clickRowByTitle(main, context.getString(R.string.frida_mod_suspicious));
        View editor = requireDialog(context.getString(R.string.frida_mod_suspicious));
        TextView hint = findTextView(editor, context.getString(R.string.frida_cfg_one_per_line));
        assertNotNull("One-per-line hint present", hint);
        TextInputEditText input = first(editor, TextInputEditText.class);
        assertNotNull("List input present", input);
        instrumentation.runOnMainSync(() -> {
            assertNotNull("List hint font present", hint.getTypeface());
            input.setText("com.example.a\ncom.example.b\n");
        });
        clickButton(editor, android.R.id.button1);
        assertEquals("List saved with two entries", 2,
                config.getArray("suspiciousPackagesCustom").length());
        assertEquals("First list entry", "com.example.a",
                config.getArray("suspiciousPackagesCustom").optString(0));
    }

    private void editInstalledJson(View main, FridaConfig config, AtomicInteger changes) throws Exception {
        clickRowByTitle(main, context.getString(R.string.frida_mod_installed));
        View editor = requireDialog(context.getString(R.string.frida_mod_installed));
        TextInputEditText input = first(editor, TextInputEditText.class);
        assertNotNull("JSON input present", input);
        assertEquals("JSON input keeps monospace data font", Typeface.MONOSPACE, input.getTypeface());
        instrumentation.runOnMainSync(() ->
                input.setText("{\"com.example.pkg\":{\"versionName\":\"2.0\",\"uid\":\"10123\"}}"));
        clickButton(editor, android.R.id.button1);
        assertEquals("JSON object saved", "2.0",
                config.getValues("installedPackageSpoofValues")
                        .optJSONObject("com.example.pkg").optString("versionName"));
    }

    private void editDeviceId(View main, FridaConfig config, AtomicInteger changes) throws Exception {
        clickRowByTitle(main, context.getString(R.string.frida_mod_device_id));
        View editor = requireDialog(context.getString(R.string.frida_mod_device_id));
        TextView randomLabel = findTextView(editor, context.getString(R.string.frida_cfg_random_device_id));
        assertNotNull("Random-profile label present", randomLabel);
        MaterialSwitch randomSwitch = first(editor, MaterialSwitch.class);
        assertNotNull("Random-profile switch present", randomSwitch);
        TextInputLayout androidId = findLayoutByHint(editor, "Android Id");
        assertNotNull("Android ID field present", androidId);
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Random label font present", randomLabel.getTypeface());
            randomSwitch.performClick();
            androidId.getEditText().setText("abc123");
        });
        clickButton(editor, android.R.id.button1);
        assertTrue("Random-profile flag saved",
                config.getBoolean(FridaConfig.DEVICE_ID_RANDOM_KEY, false));
        assertEquals("Android ID saved", "abc123",
                config.getValues("deviceIdSpoofValues").optString("androidId"));
    }

    private void editSystemPropertyMap(View main, FridaConfig config, AtomicInteger changes) throws Exception {
        clickRowByTitle(main, context.getString(R.string.frida_mod_sys_prop));
        View editor = requireDialog(context.getString(R.string.frida_mod_sys_prop));
        int initialRemoves = countByContentDescription(editor, context.getString(R.string.delete));
        TextView add = findTextView(editor, context.getString(R.string.frida_cfg_add_property));
        assertNotNull("Add-property action present", add);
        assertTrue("Add action is at least 48dp high", add.getMinimumHeight() >= dp(48));
        instrumentation.runOnMainSync(() -> assertTrue("Add click handled", add.performClick()));
        await("Added KV row did not appear", () ->
                countByContentDescription(editor, context.getString(R.string.delete)) == initialRemoves + 1);
        ImageButton firstRemove = firstRemoveButton(editor);
        assertNotNull("Remove button present", firstRemove);
        instrumentation.runOnMainSync(() -> assertTrue("Remove click handled", firstRemove.performClick()));
        await("Removed KV row did not disappear", () ->
                countByContentDescription(editor, context.getString(R.string.delete)) == initialRemoves);
        List<TextInputEditText> inputs = all(editor, TextInputEditText.class);
        assertEquals("Two inputs per KV row", initialRemoves * 2, inputs.size());
        instrumentation.runOnMainSync(() -> {
            inputs.get(0).setText("ro.test.key");
            inputs.get(1).setText("testval");
        });
        clickButton(editor, android.R.id.button1);
        assertEquals("KV pair saved", "testval",
                config.getValues("systemPropertySpoofValues").optString("ro.test.key"));
    }

    private void editRegisterNatives(View main, FridaConfig config, AtomicInteger changes) throws Exception {
        clickRowByTitle(main, context.getString(R.string.frida_mod_register_natives));
        View editor = requireDialog(context.getString(R.string.frida_mod_register_natives));
        TextInputEditText filterInput = null;
        for (TextInputEditText candidate : all(editor, TextInputEditText.class)) {
            if (candidate.getMinLines() >= 2) filterInput = candidate;
        }
        assertNotNull("Class-filter multiline input present", filterInput);
        TextInputLayout symbolLayout = findLayoutByHint(editor, "Symbol Name");
        TextInputLayout offsetLayout = findLayoutByHint(editor, "Offset");
        assertNotNull("Symbol locator field present", symbolLayout);
        assertNotNull("Offset locator field present", offsetLayout);
        TextInputEditText filter = filterInput;
        instrumentation.runOnMainSync(() -> {
            filter.setText("com.example.Filter");
            symbolLayout.getEditText().setText("nativeInit");
            offsetLayout.getEditText().setText("0x1234");
        });
        clickButton(editor, android.R.id.button1);
        assertEquals("Class filter saved", "com.example.Filter",
                config.getArray(FridaConfig.REGISTER_NATIVES_FILTER_KEY).optString(0));
        assertEquals("Locator symbol saved", "nativeInit",
                config.getValues(FridaConfig.REGISTER_NATIVES_LOCATOR_KEY).optString("symbolName"));
        assertEquals("Locator offset saved", "0x1234",
                config.getValues(FridaConfig.REGISTER_NATIVES_LOCATOR_KEY).optString("offset"));
    }

    // ---------- row helpers ----------

    private View findSwitchRow(View dialog, String titleText) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("Switch row did not lay out: " + titleText, () -> {
            View current = findDialog(context.getString(R.string.frida_modules_title));
            if (current == null) return false;
            for (TextView text : all(current, TextView.class)) {
                if (!titleText.contentEquals(text.getText())) continue;
                View row = climbToSwitchRow(text);
                if (row != null && row.isLaidOut() && !row.isLayoutRequested()) {
                    found.set(row);
                    return true;
                }
            }
            return false;
        });
        return found.get();
    }

    private static View climbToSwitchRow(View view) {
        View current = view;
        while (current != null) {
            if (current instanceof ViewGroup group && first(group, MaterialSwitch.class) != null) {
                return current;
            }
            current = current.getParent() instanceof View parent ? parent : null;
        }
        return null;
    }

    private View findClickableRow(View dialog, String titleText) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("Module row did not lay out: " + titleText, () -> {
            View current = findDialog(context.getString(R.string.frida_modules_title));
            if (current == null) return false;
            for (TextView text : all(current, TextView.class)) {
                if (!titleText.contentEquals(text.getText())) continue;
                View row = climbToClickable(text);
                if (row != null && row.isLaidOut() && !row.isLayoutRequested()) {
                    found.set(row);
                    return true;
                }
            }
            return false;
        });
        return found.get();
    }

    private void clickRowByTitle(View dialog, String titleText) throws Exception {
        View row = findClickableRow(dialog, titleText);
        instrumentation.runOnMainSync(() -> assertTrue("Module row click handled", row.performClick()));
        instrumentation.waitForIdleSync();
    }

    private static View climbToClickable(View view) {
        View current = view;
        while (current != null) {
            if (current.hasOnClickListeners()) return current;
            current = current.getParent() instanceof View parent ? parent : null;
        }
        return null;
    }

    private MaterialSwitch findSwitchInRow(View row) {
        return first(row, MaterialSwitch.class);
    }

    private int countByContentDescription(View root, String description) {
        int count = 0;
        for (ImageButton button : all(root, ImageButton.class)) {
            if (description.contentEquals(button.getContentDescription())) count++;
        }
        return count;
    }

    private ImageButton firstRemoveButton(View root) {
        for (ImageButton button : all(root, ImageButton.class)) {
            if (context.getString(R.string.delete).contentEquals(button.getContentDescription())) {
                return button;
            }
        }
        return null;
    }

    // ---------- shared assertions ----------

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
        await("Dialog button did not reach 48dp: " + id, () -> {
            View button = dialog.findViewById(id);
            return button != null && button.isLaidOut() && button.getHeight() >= dp(48);
        });
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button handled", button.performClick());
        });
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    private TextInputLayout findLayoutByHint(View root, String hint) {
        for (TextInputLayout layout : all(root, TextInputLayout.class)) {
            if (layout.getHint() != null && hint.contentEquals(layout.getHint())) return layout;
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
