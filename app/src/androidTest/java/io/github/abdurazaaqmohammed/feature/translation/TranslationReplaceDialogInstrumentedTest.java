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
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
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

/**
 * TranslationMode replace dialog (Wave E, guarded modder tree, one dialog
 * only): shared construction through {@code BaseDialog}/{@code MpFields}
 * with a bounded scroll body and explicit app-font chrome, plus the
 * preserved replace contract (empty find and bad regex keep the dialog
 * open, count toast, dirty flag).
 * <p>
 * The other TranslationMode dialogs (edit/service/language), draft
 * retention inside dialogs, large-font and TalkBack behavior remain open.
 */
@SdkSuppress(minSdkVersion = 29)
public class TranslationReplaceDialogInstrumentedTest {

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
        fixtureDir = new File(context.getFilesDir(), "translation-replace-fixture");
        fixtureFile = new File(fixtureDir, "strings.json");
        fontFile = new File(context.getFilesDir(), "translation-replace-font.ttf");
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
        // replace dialogs; restore the previous value in tearDown.
        hintPrefs = context.getSharedPreferences(
                EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        String hintKey = EditorLongPressHints.prefKey("translation_mode");
        hintHad = hintPrefs.contains(hintKey);
        hintBefore = hintPrefs.getBoolean(hintKey, false);
        instrumentation.runOnMainSync(() -> assertTrue(hintPrefs.edit()
                .putBoolean(hintKey, true).commit()));
        // Ensure the noise filter defaults on; restore both keys afterwards.
        translationPrefs = context.getSharedPreferences("translation_prefs", Context.MODE_PRIVATE);
        filterHad = translationPrefs.contains("translation_filter_non_translatable");
        filterBefore = translationPrefs.getBoolean("translation_filter_non_translatable", true);
        lastFilterHad = translationPrefs.contains("translation_last_filter");
        lastFilterBefore = translationPrefs.getString("translation_last_filter", null);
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
            edit.commit();
        }
        deleteTree(fixtureDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void replaceChromeAndValidationAcrossThemes() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            clearLastFilter();
            openHost(theme);
            int n = pollLoaded();
            assertEquals("Loaded count", 30, n);
            View dialog = openReplace();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                assertFalse("Nested scroll descendant present",
                        all(dialog, NestedScrollView.class).isEmpty());
                TextInputLayout findBox = fieldByHint(dialog, R.string.find);
                assertEquals("Find field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        findBox.getBoxBackgroundMode());
                assertNotNull("Find edit", findBox.getEditText());
                assertEquals("Find initially empty", "",
                        findBox.getEditText().getText().toString());
                assertAppFont(findBox.getEditText(), "replace find");
                TextInputLayout replaceBox = fieldByHint(dialog, R.string.replace_with);
                assertEquals("Replace-with field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        replaceBox.getBoxBackgroundMode());
                assertNotNull("Replace-with edit", replaceBox.getEditText());
                assertEquals("Replace-with initially empty", "",
                        replaceBox.getEditText().getText().toString());
                assertAppFont(replaceBox.getEditText(), "replace with");
                for (int labelRes : new int[]{R.string.match_case, R.string.translation_regex,
                        R.string.translation_exactly}) {
                    MaterialCheckBox box = checkByText(dialog, labelRes);
                    assertFalse("Checkbox initially unchecked: " + box.getText(), box.isChecked());
                    assertAppFont(box, "replace checkbox " + box.getText());
                }
                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Replace title", title);
                assertAppFont(title, "replace title");
                assertAppFont((TextView) dialog.findViewById(android.R.id.button1),
                        "replace apply button");
                assertAppFont((TextView) dialog.findViewById(android.R.id.button2),
                        "replace cancel button");
            });
            assertButton48(dialog, android.R.id.button1);
            assertButton48(dialog, android.R.id.button2);
            for (int labelRes : new int[]{R.string.match_case, R.string.translation_regex,
                    R.string.translation_exactly}) {
                assertCheckbox48(dialog, labelRes);
            }

            setFieldText(dialog, R.string.find, "([");
            setChecked(dialog, R.string.translation_regex, true);
            clickButton(dialog, android.R.id.button1);
            assertDialogShown(dialog, "Bad regex keeps replace dialog open");
            View regexError = pollByTitle(host.getString(R.string.invalid_regex), 30_000);
            assertNotNull("Invalid regex details dialog shown", regexError);
            clickButton(regexError, android.R.id.button1);

            setChecked(dialog, R.string.translation_regex, false);
            setFieldText(dialog, R.string.find, "");
            clickButton(dialog, android.R.id.button1);
            assertDialogShown(dialog, "Empty find keeps replace dialog open");
            clickButton(dialog, android.R.id.button2);
            awaitDetached(dialog);
            assertTrue("Fixture JSON bytes unchanged for " + theme,
                    Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
            closeHost();
        }
        assertTrue("Fixture JSON bytes unchanged after all themes",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    @Test public void replaceAppliesAndRestoresAcrossRecreation() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        openHost(BuiltInThemes.DARK_ID);
        int n = pollLoaded();
        assertEquals("Loaded count", 30, n);
        pollSubtitle("0/" + n, 15_000);

        View dialog = openReplace();
        setFieldText(dialog, R.string.find, "River");
        setFieldText(dialog, R.string.replace_with, "Stream");
        setChecked(dialog, R.string.match_case, true);
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        // The dirty subtitle count proves adapter.setTranslation ran.
        pollSubtitle("1/30", 15_000);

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
        // Post-recreate the retained translations are restored, so the
        // subtitle is "1/30" rather than the "0/N" pollLoaded waits for;
        // poll the exact subtitle instead.
        pollSubtitleExact("1/30", 15_000);

        View reopened = openReplace();
        instrumentation.runOnMainSync(() -> {
            assertEquals("Find empty on reopen", "",
                    fieldByHint(reopened, R.string.find).getEditText().getText().toString());
            assertEquals("Replace-with empty on reopen", "",
                    fieldByHint(reopened, R.string.replace_with)
                            .getEditText().getText().toString());
        });
        clickButton(reopened, android.R.id.button2);
        awaitDetached(reopened);
        closeHost();
        assertTrue("Fixture JSON bytes unchanged (replace only mutates "
                        + "in-memory pending values until Save)",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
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

    private void clearLastFilter() throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .remove("translation_last_filter").commit()));
        instrumentation.waitForIdleSync();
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

    private void pollSubtitle(String expected, long timeoutMs) throws Exception {
        pollSubtitleExact(expected, timeoutMs);
    }

    private void pollSubtitleExact(String expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String[] actual = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                CharSequence subtitle = null;
                if (host != null && host.getSupportActionBar() != null) {
                    subtitle = host.getSupportActionBar().getSubtitle();
                }
                actual[0] = subtitle == null ? null : subtitle.toString().trim();
            });
            if (expected.equals(actual[0])) return;
            Thread.sleep(100);
        }
        assertEquals("Subtitle", expected, actual[0]);
    }

    private View openReplace() throws Exception {
        instrumentation.runOnMainSync(() -> {
            MaterialToolbar toolbar = host.findViewById(R.id.translation_toolbar);
            assertNotNull("Translation toolbar present", toolbar);
            assertTrue("Replace menu action handled",
                    toolbar.getMenu().performIdentifierAction(R.id.action_replace, 0));
        });
        instrumentation.waitForIdleSync();
        View dialog = pollByTitle(host.getString(R.string.replace_in_all_strings), 30_000);
        assertNotNull("Replace dialog shown", dialog);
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

    private void setFieldText(View dialog, int hintRes, String text) throws Exception {
        instrumentation.runOnMainSync(() ->
                fieldByHint(dialog, hintRes).getEditText().setText(text));
        instrumentation.waitForIdleSync();
    }

    private void setChecked(View dialog, int labelRes, boolean checked) throws Exception {
        instrumentation.runOnMainSync(() -> checkByText(dialog, labelRes).setChecked(checked));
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

    private void assertDialogShown(View dialog, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(role,
                dialog.isShown() && dialog.isAttachedToWindow()));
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

    private void assertCheckbox48(View dialog, int labelRes) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] tall = {false};
        String[] role = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                MaterialCheckBox box = checkByText(dialog, labelRes);
                role[0] = String.valueOf(box.getText());
                tall[0] = box.getHeight() >= dp(48);
            });
            if (tall[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Checkbox keeps a 48dp target: " + role[0], tall[0]);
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

    private MaterialCheckBox checkByText(View root, int labelRes) {
        String label = root.getContext().getString(labelRes);
        for (MaterialCheckBox box : all(root, MaterialCheckBox.class)) {
            if (box.getText() != null && label.contentEquals(box.getText())) return box;
        }
        throw new AssertionError("Checkbox missing: " + label);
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
