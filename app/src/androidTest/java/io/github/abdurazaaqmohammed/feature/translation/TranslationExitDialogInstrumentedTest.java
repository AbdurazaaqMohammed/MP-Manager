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

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.appbar.MaterialToolbar;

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
 * TranslationMode exit-confirm and save-warning dialogs (Wave E, guarded
 * modder tree, two dialogs only): shared construction through
 * {@code BaseDialog} with explicit app-font chrome via {@code applyChrome},
 * preserving the listeners from the raw {@code MaterialAlertDialogBuilder}
 * constructions (Save calls {@code saveTranslations(true)}, Discard finishes,
 * Cancel dismisses; the warning's Check opens the check dialog, Never-show
 * persists the skip pref and saves, Save-anyway saves).
 * <p>
 * The warning dialog's Check and Never-show buttons are not clicked here:
 * the Save-anyway path is exercised. A clean exit shows no dialog by design.
 * The remaining TranslationMode/editor chrome, unconfirmed draft retention,
 * large-font behavior and real TalkBack acceptance remain open.
 */
@SdkSuppress(minSdkVersion = 29)
public class TranslationExitDialogInstrumentedTest {

    private static final String STRINGS_JSON =
            "{\"w01\":\"Apple\",\"w02\":\"Banana\",\"w03\":\"Cherry\","
                    + "\"w04\":\"Delta\",\"w05\":\"Eagle\",\"w06\":\"Forest\","
                    + "\"w07\":\"Garden\",\"w08\":\"Harbor\",\"w09\":\"Island\","
                    + "\"w10\":\"Jungle\",\"w11\":\"Kite\",\"w12\":\"Lemon\","
                    + "\"w13\":\"Mango\",\"w14\":\"Night\",\"w15\":\"Ocean\","
                    + "\"w16\":\"Panda\",\"w17\":\"Queen\",\"w18\":\"River\","
                    + "\"w19\":\"Solar\",\"w20\":\"Tiger\",\"w21\":\"Umber\","
                    + "\"w22\":\"Violet\",\"w23\":\"Window\",\"w24\":\"Yellow\","
                    + "\"w25\":\"Zebra\",\"w26\":\"Anchor\",\"w27\":\"Beacon\","
                    + "\"w28\":\"Cedar\",\"w29\":\"Desert\",\"w30\":\"Ember\"}";

    private static final String CHECK_JSON =
            "{\"greeting\":\"Hello %s\",\"count\":\"Count %d items\","
                    + "\"c1\":\"Apple\",\"c2\":\"Banana\",\"c3\":\"Cherry\","
                    + "\"c4\":\"Delta\",\"c5\":\"Eagle\",\"c6\":\"Forest\","
                    + "\"c7\":\"Garden\",\"c8\":\"Harbor\",\"c9\":\"Island\","
                    + "\"c10\":\"Jungle\"}";

    private static final String PREF_SKIP_FORMAT_CHECK_PROMPT =
            "translation_skip_format_check_prompt";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences hintPrefs;
    private boolean hintHad;
    private boolean hintBefore;
    private SharedPreferences translationPrefs;
    private Map<String, ?> translationPrefsBefore;
    private TranslationModeActivity host;
    private File fixtureDir;
    private File stringsFile;
    private File checkFile;
    private File fontFile;
    private View openedEditDialog;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getFilesDir(), "translation-exit-fixture");
        stringsFile = new File(fixtureDir, "strings.json");
        checkFile = new File(fixtureDir, "checkstrings.json");
        fontFile = new File(context.getFilesDir(), "translation-exit-font.ttf");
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
        // exit/edit dialogs; restore the previous value in tearDown.
        hintPrefs = context.getSharedPreferences(
                EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        String hintKey = EditorLongPressHints.prefKey("translation_mode");
        hintHad = hintPrefs.contains(hintKey);
        hintBefore = hintPrefs.getBoolean(hintKey, false);
        instrumentation.runOnMainSync(() -> assertTrue(hintPrefs.edit()
                .putBoolean(hintKey, true).commit()));
        // Snapshot the whole translation_prefs file, then ensure the noise
        // filter defaults on and the format-check prompt is not skipped;
        // the file is restored whole-file in tearDown.
        translationPrefs = context.getSharedPreferences("translation_prefs", Context.MODE_PRIVATE);
        translationPrefsBefore = new HashMap<>(translationPrefs.getAll());
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .remove("translation_filter_non_translatable")
                .remove("translation_last_filter")
                .remove(PREF_SKIP_FORMAT_CHECK_PROMPT).commit()));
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
        if (translationPrefs != null && translationPrefsBefore != null) {
            Map<String, ?> snapshot = translationPrefsBefore;
            instrumentation.runOnMainSync(() -> restore(translationPrefs, snapshot));
        }
        deleteTree(fixtureDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void exitConfirmCancelDiscardAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            resetFixture();
            clearSkipFormatCheckPrompt();
            byte[] stringsBefore = Files.readAllBytes(stringsFile.toPath());
            byte[] checkBefore = Files.readAllBytes(checkFile.toPath());
            openHost(theme, stringsFile);
            int n = pollLoaded();
            assertEquals("Plain-words fixture entry count", 30, n);
            applyFirstRowTranslation("Hola", n);

            triggerExit();
            View dialog = pollByTitle(host.getString(R.string.unsaved_changes), 30_000);
            assertNotNull("Exit-confirm dialog shown", dialog);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Exit-confirm title", title);
                assertEquals("Exit-confirm title text",
                        host.getString(R.string.unsaved_changes),
                        title.getText().toString());
                assertAppFont(title, "exit-confirm title");

                TextView message = dialog.findViewById(android.R.id.message);
                assertNotNull("Exit-confirm message", message);
                assertEquals("Exit-confirm message text",
                        host.getString(R.string.save_before_exit),
                        message.getText().toString());
                assertAppFont(message, "exit-confirm message");

                TextView save = dialog.findViewById(android.R.id.button1);
                assertNotNull("Save button present", save);
                assertEquals("Save button text", host.getString(R.string.save),
                        save.getText().toString());
                assertAppFont(save, "exit-confirm Save button");

                TextView discard = dialog.findViewById(android.R.id.button2);
                assertNotNull("Discard button present", discard);
                assertEquals("Discard button text", host.getString(R.string.discard),
                        discard.getText().toString());
                assertAppFont(discard, "exit-confirm Discard button");

                TextView cancel = dialog.findViewById(android.R.id.button3);
                assertNotNull("Cancel button present", cancel);
                assertEquals("Cancel button text", host.getString(android.R.string.cancel),
                        cancel.getText().toString());
                assertAppFont(cancel, "exit-confirm Cancel button");
            });
            instrumentation.waitForIdleSync();
            assertButton48(dialog, android.R.id.button1);
            assertButton48(dialog, android.R.id.button2);
            assertButton48(dialog, android.R.id.button3);

            // Cancel dismisses only: the host survives with its translation.
            clickButton(dialog, android.R.id.button3);
            awaitDetached(dialog);
            instrumentation.runOnMainSync(() -> {
                assertFalse("Host survives Cancel", host.isDestroyed());
                CharSequence subtitle = host.getSupportActionBar() == null
                        ? null : host.getSupportActionBar().getSubtitle();
                assertEquals("Subtitle still shows the applied translation",
                        "1/" + n, subtitle == null ? null : subtitle.toString().trim());
            });

            triggerExit();
            View again = pollByTitle(host.getString(R.string.unsaved_changes), 30_000);
            assertNotNull("Exit-confirm dialog reshown", again);
            clickButton(again, android.R.id.button2);
            assertTrue("Discard finishes the host", pollDestroyed(10_000));
            assertTrue("Plain fixture bytes unchanged for " + theme,
                    Arrays.equals(stringsBefore, Files.readAllBytes(stringsFile.toPath())));
            assertTrue("Check fixture bytes unchanged for " + theme,
                    Arrays.equals(checkBefore, Files.readAllBytes(checkFile.toPath())));
            closeHost();
        }
    }

    @Test public void saveWithPlaceholderWarningSavesAnyway() throws Exception {
        resetFixture();
        clearSkipFormatCheckPrompt();
        byte[] stringsBefore = Files.readAllBytes(stringsFile.toPath());
        openHost(BuiltInThemes.DARK_ID, checkFile);
        int n = pollLoaded();
        assertEquals("Check fixture entry count", 12, n);
        String capturedOriginal = applyFirstRowTranslation("Hello", n);
        assertEquals("First row must be the greeting in fixture order; "
                + "a different row order changes the captured original",
                "Hello %s", capturedOriginal);

        triggerExit();
        View confirm = pollByTitle(host.getString(R.string.unsaved_changes), 30_000);
        assertNotNull("Exit-confirm dialog shown", confirm);
        clickButton(confirm, android.R.id.button1);
        awaitDetached(confirm);

        View warning = pollByTitle(host.getString(R.string.translation_check), 30_000);
        assertNotNull("Save-warning dialog shown", warning);
        instrumentation.runOnMainSync(() -> {
            TextView title = warning.findViewById(androidx.appcompat.R.id.alertTitle);
            assertNotNull("Save-warning title", title);
            assertEquals("Save-warning title text",
                    host.getString(R.string.translation_check),
                    title.getText().toString());
            assertAppFont(title, "save-warning title");

            TextView message = warning.findViewById(android.R.id.message);
            assertNotNull("Save-warning message", message);
            assertEquals("Save-warning message text",
                    host.getString(R.string.translation_check_save_warning, 1),
                    message.getText().toString());
            assertAppFont(message, "save-warning message");

            TextView checkButton = warning.findViewById(android.R.id.button1);
            assertNotNull("Check button present", checkButton);
            assertEquals("Check button text",
                    host.getString(R.string.translation_check),
                    checkButton.getText().toString());
            assertAppFont(checkButton, "save-warning Check button");

            TextView saveAnyway = warning.findViewById(android.R.id.button2);
            assertNotNull("Save-anyway button present", saveAnyway);
            assertEquals("Save-anyway button text",
                    host.getString(R.string.translation_save_anyway),
                    saveAnyway.getText().toString());
            assertAppFont(saveAnyway, "save-warning Save-anyway button");

            TextView neverShow = warning.findViewById(android.R.id.button3);
            assertNotNull("Never-show button present", neverShow);
            assertEquals("Never-show button text",
                    host.getString(R.string.translation_never_show),
                    neverShow.getText().toString());
            assertAppFont(neverShow, "save-warning Never-show button");
        });
        instrumentation.waitForIdleSync();
        assertButton48(warning, android.R.id.button2);

        clickButton(warning, android.R.id.button2);
        awaitDetached(warning);
        assertTrue("Save-anyway writes and finishes the host", pollDestroyed(20_000));
        String saved = new String(Files.readAllBytes(checkFile.toPath()),
                StandardCharsets.UTF_8);
        assertTrue("Saved greeting is the plain translation",
                saved.contains("\"Hello\""));
        assertFalse("Saved greeting drops the placeholder",
                saved.contains("Hello %s"));
        assertTrue("Plain fixture bytes unchanged",
                Arrays.equals(stringsBefore, Files.readAllBytes(stringsFile.toPath())));
        closeHost();
    }

    @Test public void cleanExitAndCleanSaveFinish() throws Exception {
        // (i) Clean exit: no edits, so exit finishes with no dialog.
        resetFixture();
        clearSkipFormatCheckPrompt();
        byte[] stringsBefore = Files.readAllBytes(stringsFile.toPath());
        byte[] checkBefore = Files.readAllBytes(checkFile.toPath());
        openHost(BuiltInThemes.DARK_ID, stringsFile);
        int n = pollLoaded();
        assertEquals("Plain-words fixture entry count", 30, n);
        triggerExit();
        assertTrue("Clean exit finishes without a dialog", pollDestroyed(10_000));
        assertTrue("Plain fixture bytes unchanged after clean exit",
                Arrays.equals(stringsBefore, Files.readAllBytes(stringsFile.toPath())));
        assertTrue("Check fixture bytes unchanged after clean exit",
                Arrays.equals(checkBefore, Files.readAllBytes(checkFile.toPath())));
        closeHost();

        // (ii) Clean save: a plain-word translation has no placeholder
        // issues, so Save on the exit-confirm finishes directly with no
        // warning dialog in between.
        resetFixture();
        clearSkipFormatCheckPrompt();
        openHost(BuiltInThemes.DARK_ID, stringsFile);
        n = pollLoaded();
        assertEquals("Plain-words fixture entry count", 30, n);
        applyFirstRowTranslation("Hola", n);
        triggerExit();
        View confirm = pollByTitle(host.getString(R.string.unsaved_changes), 30_000);
        assertNotNull("Exit-confirm dialog shown", confirm);
        clickButton(confirm, android.R.id.button1);
        assertTrue("Clean save finishes the host with no warning",
                pollDestroyed(20_000));
        String saved = new String(Files.readAllBytes(stringsFile.toPath()),
                StandardCharsets.UTF_8);
        assertTrue("Saved translation written to the plain fixture",
                saved.contains("Hola"));
        closeHost();
    }

    private void openHost(String theme, File fixture) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (TranslationModeActivity) instrumentation.startActivitySync(new Intent(context,
                TranslationModeActivity.class)
                .putExtra(TranslationModeActivity.EXTRA_JSON_FILE,
                        fixture.getAbsolutePath())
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

    private void triggerExit() throws Exception {
        instrumentation.runOnMainSync(() -> {
            MaterialToolbar toolbar = host.findViewById(R.id.translation_toolbar);
            assertNotNull("Translation toolbar present", toolbar);
            assertTrue("Exit menu action handled",
                    toolbar.getMenu().performIdentifierAction(R.id.action_exit, 0));
        });
        instrumentation.waitForIdleSync();
    }

    private boolean pollDestroyed(long timeoutMs) throws Exception {
        TranslationModeActivity target = host;
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        boolean[] destroyed = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() ->
                    destroyed[0] = target != null && target.isDestroyed());
            if (destroyed[0]) return true;
            Thread.sleep(200);
        }
        return destroyed[0];
    }

    private void clearSkipFormatCheckPrompt() throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .remove(PREF_SKIP_FORMAT_CHECK_PROMPT).commit()));
        instrumentation.waitForIdleSync();
    }

    /**
     * Opens the first row's edit dialog, replaces its translation, confirms
     * with OK and waits for the {@code 1/N} subtitle. Returns the first
     * row's captured original text.
     */
    private String applyFirstRowTranslation(String value, int total) throws Exception {
        String capturedOriginal = openFirstRowEditCaptureOriginal();
        View edit = openedEditDialog;
        assertNotNull("Edit dialog opened from first row", edit);
        setFieldText(edit, R.string.translation_hint, value);
        clickButton(edit, android.R.id.button1);
        awaitDetached(edit);
        pollSubtitleExact("1/" + total, 15_000);
        return capturedOriginal;
    }

    /**
     * Clicks the first displayed row, captures its original text from the
     * row holder, and returns the captured original. The opened edit
     * dialog is left in {@link #openedEditDialog}.
     */
    private String openFirstRowEditCaptureOriginal() throws Exception {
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
        String[] captured = {null};
        instrumentation.runOnMainSync(() -> {
            for (TextView candidate : all(holderView, TextView.class)) {
                CharSequence text = candidate.getText();
                if (text != null && !text.toString().trim().isEmpty()) {
                    captured[0] = text.toString();
                    break;
                }
            }
            assertNotNull("First-row original captured", captured[0]);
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
        openedEditDialog = dialog;
        return captured[0];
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

    private void pollSubtitleExact(String expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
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
        Files.write(stringsFile.toPath(), STRINGS_JSON.getBytes(StandardCharsets.UTF_8));
        Files.write(checkFile.toPath(), CHECK_JSON.getBytes(StandardCharsets.UTF_8));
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
