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
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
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
 * TranslationMode edit dialog (Wave E, guarded modder tree, one dialog
 * only): shared construction through {@code BaseDialog}/{@code MpFields}/
 * {@code UiButtons} with a bounded scroll body and explicit app-font
 * chrome, plus the preserved pending-value prefill and OK-apply contract.
 * <p>
 * The remaining TranslationMode dialogs (service), the rest of the editor
 * page chrome, unconfirmed in-dialog draft retention across recreation
 * (confirmed translations retained in view state are asserted), large-font
 * behavior and real TalkBack acceptance remain open. The API/App button
 * actions are not exercised (chrome only); {@code translateSingle} and
 * {@code launchTranslationApp} are untouched by this slice.
 * <p>
 * Deviation from an empty first-open field: {@code getPendingValue} falls
 * back to the original when nothing is pending, so the first-open field
 * shows the captured original; that preserved contract is asserted here.
 */
@SdkSuppress(minSdkVersion = 29)
public class TranslationEditDialogInstrumentedTest {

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
    private String expectedOriginal;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getFilesDir(), "translation-edit-fixture");
        fixtureFile = new File(fixtureDir, "strings.json");
        fontFile = new File(context.getFilesDir(), "translation-edit-font.ttf");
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
        // edit dialogs; restore the previous value in tearDown.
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

    @Test public void editChromeAndCancelAcrossThemes() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            // Fresh activity per theme: retained translations are
            // per-activity, so each launch starts from the empty prefill
            // fallback (the original string).
            openHost(theme);
            int n = pollLoaded();
            assertEquals("Loaded count", 30, n);
            View dialog = openFirstRowEdit();
            assertEditChrome(dialog, theme, expectedOriginal);

            setFieldText(dialog, R.string.translation_hint, "Hola");
            clickButton(dialog, android.R.id.button2);
            awaitDetached(dialog);
            pollSubtitleExact("0/30");
            closeHost();
            assertTrue("Fixture JSON bytes unchanged for " + theme,
                    Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
        }
        assertTrue("Fixture JSON bytes unchanged after all themes",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    @Test public void editApplyPrefillsAndRestoresAcrossRecreation() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        openHost(BuiltInThemes.DARK_ID);
        int n = pollLoaded();
        assertEquals("Loaded count", 30, n);

        View dialog = openFirstRowEdit();
        String firstOriginal = expectedOriginal;
        assertNotNull("Captured first-row original", firstOriginal);
        setFieldText(dialog, R.string.translation_hint, "Hola");
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        pollSubtitleExact("1/30");

        View reopened = openFirstRowEdit();
        assertEquals("Captured original stable on reopen", firstOriginal, expectedOriginal);
        assertTranslationText(reopened, "Hola");
        assertOriginalView(reopened, firstOriginal);
        clickButton(reopened, android.R.id.button2);
        awaitDetached(reopened);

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
        // Retained translations survive recreation through the retained
        // view state, so the restored subtitle is the applied "1/30".
        pollSubtitleExact("1/30");

        View restoredEdit = openFirstRowEdit();
        assertTranslationText(restoredEdit, "Hola");
        clickButton(restoredEdit, android.R.id.button2);
        awaitDetached(restoredEdit);
        closeHost();
        assertTrue("Fixture JSON bytes unchanged (edits stay in memory)",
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

    private void pollSubtitleExact(String expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        String[] last = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                CharSequence subtitle = null;
                if (host != null && host.getSupportActionBar() != null) {
                    subtitle = host.getSupportActionBar().getSubtitle();
                }
                last[0] = subtitle == null ? null : subtitle.toString().trim();
            });
            if (expected.equals(last[0])) return;
            Thread.sleep(200);
        }
        fail("Timed out waiting for subtitle " + expected + "; last=" + last[0]);
    }

    private View openFirstRowEdit() throws Exception {
        String title = host.getString(R.string.translation_string_n, 1);
        View[] holderRef = {null};
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                holderRef[0] = null;
                RecyclerView listView = host.findViewById(R.id.translation_list);
                if (listView != null) {
                    RecyclerView.ViewHolder holder =
                            listView.findViewHolderForAdapterPosition(0);
                    if (holder != null) holderRef[0] = holder.itemView;
                }
            });
            if (holderRef[0] != null) break;
            Thread.sleep(200);
        }
        assertNotNull("First translation row holder shown", holderRef[0]);
        View holderView = holderRef[0];
        instrumentation.runOnMainSync(() -> {
            expectedOriginal = null;
            for (TextView candidate : all(holderView, TextView.class)) {
                CharSequence text = candidate.getText();
                if (text != null && !text.toString().trim().isEmpty()) {
                    expectedOriginal = text.toString();
                    break;
                }
            }
            assertNotNull("First-row original captured", expectedOriginal);
            holderView.performClick();
        });
        instrumentation.waitForIdleSync();
        View dialog = pollByTitle(title, 5_000);
        if (dialog == null) {
            instrumentation.runOnMainSync(() -> {
                for (View candidate : all(holderView, View.class)) {
                    if (candidate != holderView && candidate.isClickable()
                            && candidate.performClick()) {
                        break;
                    }
                }
            });
            instrumentation.waitForIdleSync();
            dialog = pollByTitle(title, 15_000);
        }
        assertNotNull("Edit dialog shown", dialog);
        return dialog;
    }

    private void assertEditChrome(View dialog, String theme, String expectedInput)
            throws Exception {
        MaterialButton[] apiApp = new MaterialButton[2];
        View[] actions = new View[2];
        instrumentation.runOnMainSync(() -> {
            assertEquals("Requested theme applied", theme,
                    ThemeRegistry.appliedBaseId(host));
            assertFalse("Nested scroll descendant present",
                    all(dialog, NestedScrollView.class).isEmpty());
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertNotNull("Edit title", title);
            assertEquals("Edit title text",
                    host.getString(R.string.translation_string_n, 1),
                    title.getText().toString());
            assertAppFont(title, "edit title");

            TextView originalView = originalViewIn(dialog);
            assertNotNull("Original view present", originalView);
            assertEquals("Original view text", expectedOriginal,
                    originalView.getText().toString());
            assertTrue("Original view selectable", originalView.isTextSelectable());
            assertAppFont(originalView, "original view");

            TextInputLayout translationBox = fieldByHint(dialog, R.string.translation_hint);
            assertEquals("Translation field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                    translationBox.getBoxBackgroundMode());
            assertNotNull("Translation edit", translationBox.getEditText());
            assertEquals("Translation field prefill", expectedInput,
                    translationBox.getEditText().getText().toString());
            assertAppFont(translationBox.getEditText(), "translation input");

            apiApp[0] = buttonByText(dialog, "API");
            assertNotNull("API button present", apiApp[0]);
            assertAppFont(apiApp[0], "API button");
            apiApp[1] = buttonByText(dialog, host.getString(R.string.app));
            assertNotNull("App button present", apiApp[1]);
            assertAppFont(apiApp[1], "App button");

            actions[0] = dialog.findViewById(android.R.id.button1);
            assertNotNull("OK button present", actions[0]);
            assertAppFont((TextView) actions[0], "edit ok button");
            actions[1] = dialog.findViewById(android.R.id.button2);
            assertNotNull("Cancel button present", actions[1]);
            assertAppFont((TextView) actions[1], "edit cancel button");
        });
        instrumentation.waitForIdleSync();
        assertHeight48(apiApp[0], "API button");
        assertHeight48(apiApp[1], "App button");
        assertHeight48(actions[0], "OK button");
        assertHeight48(actions[1], "Cancel button");
    }

    private void assertOriginalView(View dialog, String expected) throws Exception {
        instrumentation.runOnMainSync(() -> {
            TextView originalView = originalViewIn(dialog);
            assertNotNull("Original view present after reopen", originalView);
            assertEquals("Original view text after reopen", expected,
                    originalView.getText().toString());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertTranslationText(View dialog, String expected) throws Exception {
        instrumentation.runOnMainSync(() -> assertEquals("Translation field text", expected,
                fieldByHint(dialog, R.string.translation_hint)
                        .getEditText().getText().toString()));
        instrumentation.waitForIdleSync();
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

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertHeight48(View target, String role) throws Exception {
        assertNotNull(role + " present for height poll", target);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] tall = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() ->
                    tall[0] = target.getHeight() >= dp(48));
            if (tall[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Action keeps a 48dp target: " + role, tall[0]);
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

    private TextView originalViewIn(View dialog) {
        for (TextView candidate : all(dialog, TextView.class)) {
            if (candidate instanceof EditText) continue;
            CharSequence text = candidate.getText();
            if (text != null && expectedOriginal != null
                    && expectedOriginal.contentEquals(text)
                    && candidate.isTextSelectable()) {
                return candidate;
            }
        }
        return null;
    }

    private MaterialButton buttonByText(View dialog, String text) {
        for (MaterialButton candidate : all(dialog, MaterialButton.class)) {
            CharSequence label = candidate.getText();
            if (label != null && (text.contentEquals(label)
                    || text.equalsIgnoreCase(label.toString()))) {
                return candidate;
            }
        }
        return null;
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
