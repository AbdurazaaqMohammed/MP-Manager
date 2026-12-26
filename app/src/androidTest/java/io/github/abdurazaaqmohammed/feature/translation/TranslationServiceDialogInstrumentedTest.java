package io.github.abdurazaaqmohammed.feature.translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.AutoTranslateClient;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SavedDictionaryHelper;

/**
 * TranslationMode service dialog (Wave E, guarded modder tree, one dialog
 * only): shared construction through {@code BaseDialog}/{@code MpFields}
 * with a bounded scroll body and explicit app-font chrome, plus the
 * preserved provider/endpoint/key/model/dictionary preference contract.
 * <p>
 * The dialog is entered reflectively ({@code showServiceOptionsDialog}
 * with a null callback); the menu/auto-translate chain that normally
 * reaches it is not exercised, and auto-translate execution itself is
 * not exercised. The remaining TranslationMode dialogs and editor page
 * chrome, unconfirmed draft retention across recreation (only confirmed
 * saved preferences are asserted), large-font behavior and real
 * TalkBack acceptance remain open.
 */
@SdkSuppress(minSdkVersion = 29)
public class TranslationServiceDialogInstrumentedTest {

    private static final String[] VALUES = {
            "Apple", "Banana", "Cherry", "Delta", "Eagle", "Forest", "Garden",
            "Harbor", "Island", "Jungle", "Kitten", "Lemon", "Mango", "Nectar",
            "Ocean", "Penguin", "Quilt", "River", "Sunset", "Tiger", "Umber",
            "Violet", "Walnut", "Xenon", "Yellow", "Zebra", "Anchor", "Breeze",
            "Cinder", "Dune"
    };

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences hintPrefs;
    private boolean hintHad;
    private boolean hintBefore;
    private SharedPreferences translationPrefs;
    private boolean filterHad;
    private boolean filterBefore;
    private boolean lastFilterHad;
    private String lastFilterBefore;
    private boolean atProviderHad;
    private int atProviderBefore;
    private boolean atEndpointHad;
    private String atEndpointBefore;
    private boolean atKeyHad;
    private String atKeyBefore;
    private boolean atModelHad;
    private String atModelBefore;
    private boolean atDictionaryHad;
    private String atDictionaryBefore;
    private TranslationModeActivity host;
    private File fixtureDir;
    private File fixtureFile;
    private File fontFile;
    private String fixtureJson;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getFilesDir(), "translation-service-fixture");
        fixtureFile = new File(fixtureDir, "strings.json");
        fontFile = new File(context.getFilesDir(), "translation-service-font.ttf");
        fixtureJson = buildFixtureJson();
        if (fontFile.exists()) fontFile.delete();
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath());
        }
        // BaseActivity may redirect to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        // Suppress the post-load long-press hint dialog so it cannot mask the
        // service dialogs; restore the previous value in tearDown.
        hintPrefs = context.getSharedPreferences(
                EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        String hintKey = EditorLongPressHints.prefKey("translation_mode");
        hintHad = hintPrefs.contains(hintKey);
        hintBefore = hintPrefs.getBoolean(hintKey, false);
        instrumentation.runOnMainSync(() -> assertTrue(hintPrefs.edit()
                .putBoolean(hintKey, true).commit()));
        // Ensure the noise filter defaults on; restore it and the at_*
        // service keys afterwards.
        translationPrefs = context.getSharedPreferences("translation_prefs", Context.MODE_PRIVATE);
        filterHad = translationPrefs.contains("translation_filter_non_translatable");
        filterBefore = translationPrefs.getBoolean("translation_filter_non_translatable", true);
        lastFilterHad = translationPrefs.contains("translation_last_filter");
        lastFilterBefore = translationPrefs.getString("translation_last_filter", null);
        atProviderHad = translationPrefs.contains("at_provider");
        atProviderBefore = translationPrefs.getInt("at_provider", 0);
        atEndpointHad = translationPrefs.contains("at_endpoint");
        atEndpointBefore = translationPrefs.getString("at_endpoint", null);
        atKeyHad = translationPrefs.contains("at_key");
        atKeyBefore = translationPrefs.getString("at_key", null);
        atModelHad = translationPrefs.contains("at_model");
        atModelBefore = translationPrefs.getString("at_model", null);
        atDictionaryHad = translationPrefs.contains("at_dictionary");
        atDictionaryBefore = translationPrefs.getString("at_dictionary", null);
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .remove("translation_filter_non_translatable")
                .remove("translation_last_filter").commit()));
        resetFixture();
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
        if (hintPrefs != null) {
            String hintKey = EditorLongPressHints.prefKey("translation_mode");
            SharedPreferences.Editor edit = hintPrefs.edit();
            if (hintHad) edit.putBoolean(hintKey, hintBefore);
            else edit.remove(hintKey);
            edit.commit();
        }
        if (translationPrefs != null) {
            SharedPreferences.Editor edit = translationPrefs.edit();
            if (filterHad) edit.putBoolean("translation_filter_non_translatable", filterBefore);
            else edit.remove("translation_filter_non_translatable");
            if (lastFilterHad) edit.putString("translation_last_filter", lastFilterBefore);
            else edit.remove("translation_last_filter");
            if (atProviderHad) edit.putInt("at_provider", atProviderBefore);
            else edit.remove("at_provider");
            if (atEndpointHad) edit.putString("at_endpoint", atEndpointBefore);
            else edit.remove("at_endpoint");
            if (atKeyHad) edit.putString("at_key", atKeyBefore);
            else edit.remove("at_key");
            if (atModelHad) edit.putString("at_model", atModelBefore);
            else edit.remove("at_model");
            if (atDictionaryHad) edit.putString("at_dictionary", atDictionaryBefore);
            else edit.remove("at_dictionary");
            edit.commit();
        }
        deleteTree(fixtureDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void serviceChromeProviderSwitchAndSaveAcrossThemes() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            clearAtPrefs();
            openHost(theme);
            int n = pollLoaded();
            assertEquals("Loaded count", 30, n);
            View dialog = showService();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                assertFalse("Nested scroll descendant present",
                        all(dialog, NestedScrollView.class).isEmpty());
                TextInputLayout providerBox = fieldByHint(dialog, R.string.translation_provider);
                assertNotNull("Provider edit", providerBox.getEditText());
                assertTrue("Provider edit is an exposed select",
                        providerBox.getEditText() instanceof MaterialAutoCompleteTextView);
                assertEquals("Provider initially the default provider",
                        AutoTranslateClient.PROVIDER_NAMES[AutoTranslateClient.DEFAULT_PROVIDER],
                        providerBox.getEditText().getText().toString());
                assertAppFont(providerBox.getEditText(), "provider input");
                assertEquals("Dictionary field hidden for API provider", View.GONE,
                        fieldByHint(dialog, R.string.translation_dictionary_source)
                                .getVisibility());
                TextInputLayout endpointBox = fieldByHint(dialog, R.string.translation_endpoint);
                assertEquals("Endpoint defaults to the default provider endpoint",
                        AutoTranslateClient.defaultEndpoint(AutoTranslateClient.DEFAULT_PROVIDER),
                        endpointBox.getEditText().getText().toString());
                assertAppFont(endpointBox.getEditText(), "endpoint input");
                TextInputLayout keyBox = fieldByHint(dialog, R.string.translation_api_key);
                assertEquals("Key initially empty", "",
                        keyBox.getEditText().getText().toString());
                assertTrue("Key is a password field",
                        (keyBox.getEditText().getInputType()
                                & InputType.TYPE_TEXT_VARIATION_PASSWORD) != 0);
                assertAppFont(keyBox.getEditText(), "key input");
                assertEquals("Model field hidden for non-OpenAI provider", View.GONE,
                        fieldByHint(dialog, R.string.translation_model).getVisibility());
                TextView warning = textViewByText(dialog,
                        host.getString(R.string.translation_warning));
                assertEquals("Warning visible", View.VISIBLE, warning.getVisibility());
                assertEquals("Warning label uses the theme colorError token",
                        MaterialColors.getColor(warning.getContext(),
                                com.google.android.material.R.attr.colorError, 0xFFB3261E),
                        warning.getCurrentTextColor());
                assertAppFont(warning, "warning label");
                TextView targetInfo = textViewByText(dialog,
                        host.getString(R.string.translation_target_info, "en"));
                assertEquals("Target info visible", View.VISIBLE, targetInfo.getVisibility());
                assertEquals("Target info text",
                        host.getString(R.string.translation_target_info, "en"),
                        targetInfo.getText().toString());
                assertAppFont(targetInfo, "target info label");
                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Service title", title);
                assertAppFont(title, "service title");
                assertAppFont((TextView) dialog.findViewById(android.R.id.button1),
                        "service save button");
                assertAppFont((TextView) dialog.findViewById(android.R.id.button2),
                        "service cancel button");
            });
            assertButton48(dialog, android.R.id.button1);
            assertButton48(dialog, android.R.id.button2);

            dispatchProvider(dialog, AutoTranslateClient.PROVIDER_DICTIONARY);
            pollFieldVisibility(dialog, R.string.translation_dictionary_source, View.VISIBLE);
            pollFieldVisibility(dialog, R.string.translation_endpoint, View.GONE);
            pollFieldVisibility(dialog, R.string.translation_api_key, View.GONE);
            pollTextVisibility(dialog, host.getString(R.string.translation_warning), View.GONE);
            pollTextVisibility(dialog,
                    host.getString(R.string.translation_target_info, "en"), View.GONE);
            pollFieldVisibility(dialog, R.string.translation_model, View.GONE);

            dispatchProvider(dialog, 0);
            pollFieldVisibility(dialog, R.string.translation_dictionary_source, View.GONE);
            pollFieldVisibility(dialog, R.string.translation_endpoint, View.VISIBLE);
            pollFieldVisibility(dialog, R.string.translation_api_key, View.VISIBLE);
            pollTextVisibility(dialog, host.getString(R.string.translation_warning), View.VISIBLE);
            pollTextVisibility(dialog,
                    host.getString(R.string.translation_target_info, "en"), View.VISIBLE);
            pollFieldVisibility(dialog, R.string.translation_model, View.GONE);

            dispatchProvider(dialog, 0);
            setFieldText(dialog, R.string.translation_endpoint, "https://example.invalid/x");
            setFieldText(dialog, R.string.translation_api_key, "secret123");
            setFieldText(dialog, R.string.translation_model, "m1");
            clickButton(dialog, android.R.id.button1);
            awaitDetached(dialog);
            pollServicePrefs(0, "https://example.invalid/x", "secret123", "m1",
                    SavedDictionaryHelper.ALL_DICTIONARIES);

            View reopened = showService();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Provider prefilled from saved prefs",
                        AutoTranslateClient.PROVIDER_NAMES[0],
                        fieldByHint(reopened, R.string.translation_provider)
                                .getEditText().getText().toString());
                assertEquals("Endpoint prefilled from saved prefs",
                        "https://example.invalid/x",
                        fieldByHint(reopened, R.string.translation_endpoint)
                                .getEditText().getText().toString());
                assertEquals("Key prefilled from saved prefs", "secret123",
                        fieldByHint(reopened, R.string.translation_api_key)
                                .getEditText().getText().toString());
                assertEquals("Model prefilled from saved prefs", "m1",
                        fieldByHint(reopened, R.string.translation_model)
                                .getEditText().getText().toString());
            });

            setFieldText(reopened, R.string.translation_api_key, "other");
            clickButton(reopened, android.R.id.button2);
            awaitDetached(reopened);

            View reopenedAfterCancel = showService();
            instrumentation.runOnMainSync(() -> assertEquals(
                    "Cancel preserves the saved key", "secret123",
                    fieldByHint(reopenedAfterCancel, R.string.translation_api_key)
                            .getEditText().getText().toString()));
            clickButton(reopenedAfterCancel, android.R.id.button2);
            awaitDetached(reopenedAfterCancel);
            closeHost();
            assertTrue("Fixture JSON bytes unchanged for " + theme,
                    Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
        }
        assertTrue("Fixture JSON bytes unchanged after all themes",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    @Test public void servicePrefsRestoredAcrossRecreation() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        clearAtPrefs();
        openHost(BuiltInThemes.DARK_ID);
        int n = pollLoaded();
        assertEquals("Loaded count", 30, n);

        View dialog = showService();
        dispatchProvider(dialog, AutoTranslateClient.PROVIDER_OPENAI);
        pollFieldVisibility(dialog, R.string.translation_model, View.VISIBLE);
        pollFieldVisibility(dialog, R.string.translation_endpoint, View.VISIBLE);
        pollFieldVisibility(dialog, R.string.translation_api_key, View.VISIBLE);
        pollFieldVisibility(dialog, R.string.translation_dictionary_source, View.GONE);
        setFieldText(dialog, R.string.translation_api_key, "k2");
        setFieldText(dialog, R.string.translation_model, "gpt-x");
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        pollAtProvider(AutoTranslateClient.PROVIDER_OPENAI);

        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                TranslationModeActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(() -> host.recreate());
            android.app.Activity restored =
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Host recreated", restored);
            assertTrue("Restored host type",
                    restored instanceof TranslationModeActivity);
            host = (TranslationModeActivity) restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        int restoredCount = pollLoaded();
        assertEquals("Loaded count after recreation", 30, restoredCount);

        View reopened = showService();
        instrumentation.runOnMainSync(() -> {
            assertEquals("Provider restored from saved prefs",
                    AutoTranslateClient.PROVIDER_NAMES[AutoTranslateClient.PROVIDER_OPENAI],
                    fieldByHint(reopened, R.string.translation_provider)
                            .getEditText().getText().toString());
            TextInputLayout modelBox = fieldByHint(reopened, R.string.translation_model);
            assertEquals("Model restored visible", View.VISIBLE, modelBox.getVisibility());
            assertEquals("Model restored from saved prefs", "gpt-x",
                    modelBox.getEditText().getText().toString());
            assertEquals("Key restored from saved prefs", "k2",
                    fieldByHint(reopened, R.string.translation_api_key)
                            .getEditText().getText().toString());
        });
        clickButton(reopened, android.R.id.button2);
        awaitDetached(reopened);
        closeHost();
        assertTrue("Fixture JSON bytes unchanged (service prefs only)",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    private void clearAtPrefs() throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .remove("at_provider")
                .remove("at_endpoint")
                .remove("at_key")
                .remove("at_model")
                .remove("at_dictionary").commit()));
        instrumentation.waitForIdleSync();
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (TranslationModeActivity) instrumentation.startActivitySync(new Intent(context,
                TranslationModeActivity.class)
                .putExtra(TranslationModeActivity.EXTRA_JSON_FILE,
                        fixtureFile.getAbsolutePath())
                .putExtra(TranslationModeActivity.EXTRA_JSON_TITLE, "Fixture")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private int pollLoaded() throws Exception {
        Pattern pattern = Pattern.compile("^0/(\\d+)$");
        long deadline = SystemClock.uptimeMillis() + 30_000;
        int[] found = {-1};
        String[] last = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                found[0] = -1;
                CharSequence subtitle = null;
                if (host != null && host.getSupportActionBar() != null) {
                    subtitle = host.getSupportActionBar().getSubtitle();
                }
                last[0] = subtitle == null ? null : subtitle.toString().trim();
                if (last[0] != null) {
                    Matcher matcher = pattern.matcher(last[0]);
                    if (matcher.matches()) found[0] = Integer.parseInt(matcher.group(1));
                }
            });
            if (found[0] > 0) return found[0];
            Thread.sleep(200);
        }
        fail("Timed out waiting for loaded subtitle 0/N; last=" + last[0]);
        return -1;
    }

    private View showService() throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                Method method = TranslationModeActivity.class
                        .getDeclaredMethod("showServiceOptionsDialog", Runnable.class);
                method.setAccessible(true);
                method.invoke(host, (Runnable) null);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof RuntimeException runtime) throw runtime;
                if (cause instanceof Error error) throw error;
                throw new AssertionError("showServiceOptionsDialog failed", cause);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("showServiceOptionsDialog reflection failed", e);
            }
        });
        instrumentation.waitForIdleSync();
        View dialog = pollByTitle(host.getString(R.string.translation_service_options), 30_000);
        assertNotNull("Service dialog shown", dialog);
        return dialog;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && candidate.getText() != null
                        && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void dispatchProvider(View dialog, int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            MaterialAutoCompleteTextView input = (MaterialAutoCompleteTextView)
                    fieldByHint(dialog, R.string.translation_provider).getEditText();
            assertNotNull("Provider adapter present", input.getAdapter());
            // exposedSelect is created with a null ValueListener, so it
            // installs no OnItemClickListener; setText is the dispatch and
            // fires the provider TextWatcher, which runs syncProviderUi.
            input.setText(String.valueOf(input.getAdapter().getItem(position)), false);
            if (input.getOnItemClickListener() != null) {
                input.getOnItemClickListener().onItemClick(null, null, position,
                        input.getAdapter().getItemId(position));
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void pollFieldVisibility(View dialog, int hintRes, int expected)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        boolean[] matches = {false};
        int[] actual = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                actual[0] = fieldByHint(dialog, hintRes).getVisibility();
                matches[0] = actual[0] == expected;
            });
            if (matches[0]) return;
            Thread.sleep(100);
        }
        fail("Field visibility did not become " + expected + " for hint " + hintRes
                + "; actual=" + actual[0]);
    }

    private void pollTextVisibility(View dialog, String text, int expected)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        boolean[] matches = {false};
        int[] actual = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                actual[0] = textViewByText(dialog, text).getVisibility();
                matches[0] = actual[0] == expected;
            });
            if (matches[0]) return;
            Thread.sleep(100);
        }
        fail("Text visibility did not become " + expected + " for text: " + text
                + "; actual=" + actual[0]);
    }

    private void pollServicePrefs(int provider, String endpoint, String key, String model,
                                  String dictionary) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        boolean[] matches = {false};
        String[] last = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                int actualProvider = translationPrefs.getInt("at_provider", -1);
                String actualEndpoint = translationPrefs.getString("at_endpoint", null);
                String actualKey = translationPrefs.getString("at_key", null);
                String actualModel = translationPrefs.getString("at_model", null);
                String actualDictionary = translationPrefs.getString("at_dictionary", null);
                last[0] = "provider=" + actualProvider + ", endpoint=" + actualEndpoint
                        + ", key=" + actualKey + ", model=" + actualModel
                        + ", dictionary=" + actualDictionary;
                matches[0] = actualProvider == provider
                        && endpoint.equals(actualEndpoint)
                        && key.equals(actualKey)
                        && model.equals(actualModel)
                        && dictionary.equals(actualDictionary);
            });
            if (matches[0]) return;
            Thread.sleep(100);
        }
        fail("Service prefs did not match expected values; last=" + last[0]);
    }

    private void pollAtProvider(int expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        boolean[] matches = {false};
        int[] actual = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                actual[0] = translationPrefs.getInt("at_provider", -1);
                matches[0] = actual[0] == expected;
            });
            if (matches[0]) return;
            Thread.sleep(100);
        }
        fail("at_provider did not become " + expected + "; actual=" + actual[0]);
    }

    private void setFieldText(View dialog, int hintRes, String text) throws Exception {
        instrumentation.runOnMainSync(() ->
                fieldByHint(dialog, hintRes).getEditText().setText(text));
        instrumentation.waitForIdleSync();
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
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] tall = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                View button = dialog.findViewById(id);
                tall[0] = button != null && button.getHeight() >= dp(48);
            });
            if (tall[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Action keeps a 48dp target: " + id, tall[0]);
    }

    private void awaitDetached(View root) throws Exception {
        if (!pollDetached(root, 10_000)) {
            assertFalse("Dialog dismissed", root.isAttachedToWindow());
        }
    }

    private boolean pollDetached(View root, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return true;
            Thread.sleep(50);
        }
        instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
        return !attached[0];
    }

    private TextInputLayout fieldByHint(View root, int hintRes) {
        String hint = root.getContext().getString(hintRes);
        for (TextInputLayout field : all(root, TextInputLayout.class)) {
            if (field.getHint() != null && hint.contentEquals(field.getHint())) return field;
        }
        throw new AssertionError("Field missing: " + hint);
    }

    private TextView textViewByText(View root, String text) {
        for (TextView view : all(root, TextView.class)) {
            if (view.getText() != null && text.contentEquals(view.getText())) return view;
        }
        throw new AssertionError("TextView missing: " + text);
    }

    private void assertAppFont(TextView view, String role) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private void resetFixture() throws Exception {
        if (!fixtureDir.isDirectory()) Files.createDirectories(fixtureDir.toPath());
        Files.write(fixtureFile.toPath(), fixtureJson.getBytes(StandardCharsets.UTF_8));
    }

    private static String buildFixtureJson() {
        StringBuilder json = new StringBuilder("{");
        for (int i = 0; i < VALUES.length; i++) {
            if (i > 0) json.append(',');
            json.append("\"k");
            if (i + 1 < 10) json.append('0');
            json.append(i + 1).append("\":\"").append(VALUES[i]).append('"');
        }
        return json.append('}').toString();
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
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private static void deleteTree(File directory) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        directory.delete();
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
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
            else if (value instanceof java.util.Set<?> set) {
                java.util.Set<String> strings = new java.util.HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
