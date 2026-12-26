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
 * TranslationMode check dialog (Wave E, guarded modder tree, one dialog
 * only): shared construction through {@code BaseDialog} with explicit
 * app-font chrome via {@code applyChrome}, preserving the composed
 * message, the per-branch button sets and their listeners (including
 * the auto-fix re-check recursion and jump-first scroll + edit) from
 * the raw {@code MaterialAlertDialogBuilder} construction.
 * <p>
 * The auto-fix branch is not exercised here: the missing-placeholder
 * issue used below is not auto-fixable, and full-width repairs remain
 * JVM-covered. The remaining TranslationMode dialogs, the rest of the
 * editor chrome, unconfirmed draft retention across recreation
 * (confirmed translations and the error filter retained in view state
 * are asserted), large-font behavior and real TalkBack acceptance
 * remain open.
 */
@SdkSuppress(minSdkVersion = 29)
public class TranslationCheckDialogInstrumentedTest {

    private static final String FIXTURE_JSON =
            "{\"greeting\":\"Hello %s\",\"count\":\"Count %d items\","
                    + "\"c1\":\"Apple\",\"c2\":\"Banana\",\"c3\":\"Cherry\","
                    + "\"c4\":\"Delta\",\"c5\":\"Eagle\",\"c6\":\"Forest\","
                    + "\"c7\":\"Garden\",\"c8\":\"Harbor\",\"c9\":\"Island\","
                    + "\"c10\":\"Jungle\"}";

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
    private View openedEditDialog;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getFilesDir(), "translation-check-fixture");
        fixtureFile = new File(fixtureDir, "strings.json");
        fontFile = new File(context.getFilesDir(), "translation-check-font.ttf");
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
        // check/edit dialogs; restore the previous value in tearDown.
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

    @Test public void checkNoTranslationsAcrossThemes() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            int n = pollLoaded();

            View dialog = openCheck();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Check title", title);
                assertEquals("Check title text",
                        host.getString(R.string.translation_check),
                        title.getText().toString());
                assertAppFont(title, "check title");

                TextView message = dialog.findViewById(android.R.id.message);
                assertNotNull("Check message", message);
                assertEquals("Check message text",
                        host.getString(R.string.translation_check_message, n, 0, n),
                        message.getText().toString());
                assertAppFont(message, "check message");

                TextView ok = dialog.findViewById(android.R.id.button1);
                assertNotNull("OK button present", ok);
                assertEquals("OK button text", host.getString(android.R.string.ok),
                        ok.getText().toString());
                assertAppFont(ok, "check OK button");

                TextView jump = dialog.findViewById(android.R.id.button3);
                assertNotNull("Jump-first button present", jump);
                assertEquals("Jump-first button text",
                        host.getString(R.string.translation_jump_first),
                        jump.getText().toString());
                assertAppFont(jump, "jump-first button");

                View negative = dialog.findViewById(android.R.id.button2);
                assertTrue("Negative button absent in the no-mismatch branch",
                        negative == null || negative.getVisibility() == View.GONE);
            });
            instrumentation.waitForIdleSync();
            assertButton48(dialog, android.R.id.button1);
            assertButton48(dialog, android.R.id.button3);

            // Jump-first: the builder listener scrolls to the first
            // untranslated string and opens its edit dialog (the check
            // dialog dismisses through the default button behavior).
            clickButton(dialog, android.R.id.button3);
            awaitDetached(dialog);
            View edit = pollSecondaryDialog(15_000);
            assertNotNull("Edit dialog opened after jump-first", edit);
            clickButton(edit, android.R.id.button2);
            awaitDetached(edit);

            closeHost();
            assertTrue("Fixture JSON bytes unchanged for " + theme,
                    Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
        }
        assertTrue("Fixture JSON bytes unchanged after all themes",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    @Test public void placeholderMismatchShowErrorsAndRecreation() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        openHost(BuiltInThemes.DARK_ID);
        int n = pollLoaded();
        pollSubtitleExact("0/" + n, 15_000);

        String capturedOriginal = openFirstRowEditCaptureOriginal();
        assertEquals("First row must be the greeting in fixture order; "
                + "a different row order changes the captured original",
                "Hello %s", capturedOriginal);
        View edit = openedEditDialog;
        assertNotNull("Edit dialog opened from first row", edit);
        setFieldText(edit, R.string.translation_hint, "Hello");
        clickButton(edit, android.R.id.button1);
        awaitDetached(edit);
        pollSubtitleExact("1/" + n, 15_000);

        View dialog = openCheck();
        String expectedMessage = host.getString(
                        R.string.translation_check_message, n, 1, n - 1)
                + "\n" + host.getString(R.string.translation_check_placeholders, 1);
        instrumentation.runOnMainSync(() -> {
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Check message", message);
            assertEquals("Check message text with placeholder line",
                    expectedMessage, message.getText().toString());
            assertAppFont(message, "check message");

            TextView showErrors = dialog.findViewById(android.R.id.button1);
            assertNotNull("Show-errors button present", showErrors);
            assertEquals("Show-errors button text",
                    host.getString(R.string.translation_check_show_errors),
                    showErrors.getText().toString());
            assertAppFont(showErrors, "show-errors button");

            View neutral = dialog.findViewById(android.R.id.button3);
            assertTrue("Neutral button absent: a missing placeholder is not auto-fixable",
                    neutral == null || neutral.getVisibility() == View.GONE);

            TextView close = dialog.findViewById(android.R.id.button2);
            assertNotNull("Close button present", close);
            assertEquals("Close button text", host.getString(R.string.close),
                    close.getText().toString());
            assertAppFont(close, "close button");
        });
        instrumentation.waitForIdleSync();

        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        pollAdapterCount(1, 15_000);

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
        // Retained translations and the error filter survive recreation
        // through the retained view state.
        pollSubtitleExact("1/" + n, 30_000);
        pollAdapterCount(1, 15_000);

        View reopened = openCheck();
        instrumentation.runOnMainSync(() -> {
            TextView message = reopened.findViewById(android.R.id.message);
            assertNotNull("Check message after recreation", message);
            assertTrue("Check message still lists the placeholder mismatch",
                    message.getText().toString().contains(
                            host.getString(R.string.translation_check_placeholders, 1)));
        });
        instrumentation.waitForIdleSync();
        clickButton(reopened, android.R.id.button2);
        awaitDetached(reopened);

        closeHost();
        assertTrue("Fixture JSON bytes unchanged (edits stay in memory)",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    /**
     * The post-auto-translate format-check prompt (the raw-builder tail of
     * this screen): shared construction + chrome, Never-show persists the
     * skip pref, and OK hands off to the check dialog. The prompt entry is
     * private and its production trigger is auto-translate completion, so
     * the test seeds one placeholder mismatch through the edit dialog and
     * invokes it reflectively.
     */
    @Test public void formatCheckPromptChromeNeverShowAndOk() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        openHost(BuiltInThemes.DARK_ID);
        int n = pollLoaded();

        openFirstRowEditCaptureOriginal();
        View edit = openedEditDialog;
        assertNotNull("Edit dialog opened from first row", edit);
        setFieldText(edit, R.string.translation_hint, "Hello");
        clickButton(edit, android.R.id.button1);
        awaitDetached(edit);
        pollSubtitleExact("1/" + n, 15_000);

        // Private constant in the activity; literal kept in sync here.
        String skipKey = "translation_skip_format_check_prompt";
        instrumentation.runOnMainSync(() -> host.getSharedPreferences("translation_prefs", 0)
                .edit().remove(skipKey).commit());
        invokeFormatCheckPrompt();
        View prompt = pollByTitle(host.getString(R.string.translation_check), 30_000);
        assertNotNull("Format-check prompt shown", prompt);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(prompt.findViewById(androidx.appcompat.R.id.alertTitle),
                    "prompt title");
            TextView message = prompt.findViewById(android.R.id.message);
            assertNotNull("Prompt message", message);
            assertEquals("Prompt message text",
                    host.getString(R.string.translation_check_prompt_message, 1),
                    message.getText().toString());
            assertAppFont(message, "prompt message");
            TextView ok = prompt.findViewById(android.R.id.button1);
            assertEquals("Prompt OK text", host.getString(android.R.string.ok),
                    ok.getText().toString());
            assertAppFont(ok, "prompt OK");
            TextView cancel = prompt.findViewById(android.R.id.button2);
            assertEquals("Prompt Cancel text", host.getString(android.R.string.cancel),
                    cancel.getText().toString());
            assertAppFont(cancel, "prompt Cancel");
            TextView never = prompt.findViewById(android.R.id.button3);
            assertNotNull("Never-show button present", never);
            assertEquals("Never-show text",
                    host.getString(R.string.translation_never_show),
                    never.getText().toString());
            assertAppFont(never, "prompt Never show");
        });
        assertButton48(prompt, android.R.id.button1);
        assertButton48(prompt, android.R.id.button2);
        assertButton48(prompt, android.R.id.button3);

        clickButton(prompt, android.R.id.button3);
        awaitDetached(prompt);
        instrumentation.runOnMainSync(() -> assertTrue("Never-show persists the skip pref",
                host.getSharedPreferences("translation_prefs", 0)
                        .getBoolean(skipKey, false)));

        instrumentation.runOnMainSync(() -> host.getSharedPreferences("translation_prefs", 0)
                .edit().remove(skipKey).commit());
        invokeFormatCheckPrompt();
        View prompt2 = pollByTitle(host.getString(R.string.translation_check), 30_000);
        assertNotNull("Format-check prompt reshown", prompt2);
        clickButton(prompt2, android.R.id.button1);
        awaitDetached(prompt2);
        View check = pollByTitle(host.getString(R.string.translation_check), 30_000);
        assertNotNull("Check dialog opened from prompt OK", check);
        instrumentation.runOnMainSync(() -> {
            TextView message = check.findViewById(android.R.id.message);
            assertNotNull("Check message", message);
            assertTrue("Check message counts the mismatch",
                    message.getText().toString().contains(
                            host.getString(R.string.translation_check_placeholders, 1)));
        });
        clickButton(check, android.R.id.button2);
        awaitDetached(check);

        instrumentation.runOnMainSync(() -> host.getSharedPreferences("translation_prefs", 0)
                .edit().remove(skipKey).commit());
        closeHost();
        assertTrue("Fixture JSON bytes unchanged (edits stay in memory)",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    private void invokeFormatCheckPrompt() throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                java.lang.reflect.Method method = TranslationModeActivity.class
                        .getDeclaredMethod("maybePromptFormatCheckAfterAutoTranslate");
                method.setAccessible(true);
                method.invoke(host);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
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

    private View openCheck() throws Exception {
        instrumentation.runOnMainSync(() -> {
            MaterialToolbar toolbar = host.findViewById(R.id.translation_toolbar);
            assertNotNull("Translation toolbar present", toolbar);
            assertTrue("Check menu action handled",
                    toolbar.getMenu().performIdentifierAction(R.id.action_check, 0));
        });
        instrumentation.waitForIdleSync();
        View dialog = pollByTitle(host.getString(R.string.translation_check), 30_000);
        assertNotNull("Check dialog shown", dialog);
        return dialog;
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

    private void pollAdapterCount(int expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int[] last = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                last[0] = -1;
                RecyclerView list = host.findViewById(R.id.translation_list);
                if (list != null && list.getAdapter() != null) {
                    last[0] = list.getAdapter().getItemCount();
                }
            });
            if (last[0] == expected) return;
            Thread.sleep(200);
        }
        fail("Timed out waiting for adapter count " + expected + "; last=" + last[0]);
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

    private View pollSecondaryDialog(long timeoutMs) throws InterruptedException {
        String checkTitle = host.getString(R.string.translation_check);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null
                        || checkTitle.contentEquals(candidate.getText())) continue;
                if (root.findViewById(android.R.id.button1) == null) continue;
                return root;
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
        Files.write(fixtureFile.toPath(), FIXTURE_JSON.getBytes(StandardCharsets.UTF_8));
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
