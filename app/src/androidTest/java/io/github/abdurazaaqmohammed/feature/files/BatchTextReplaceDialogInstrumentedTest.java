package io.github.abdurazaaqmohammed.feature.files;
import io.github.abdurazaaqmohammed.ui.files.BatchTextReplaceDialog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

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
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Batch text-replace dialog (Wave C #222): shared construction with builder
 * context ({@code MpFields} outlined fields and 48dp checkboxes, bounded
 * scroll body), keep-open validation (empty find / invalid regex), and the
 * scan → confirmation → apply flow over a fixture folder on a real
 * MainActivity host. Confirmation cancel keeps the form draft and leaves the
 * fixture bytes unchanged; Apply rewrites exactly the confirmed files.
 */
@SdkSuppress(minSdkVersion = 29)
public class BatchTextReplaceDialogInstrumentedTest {

    private static final String FIXTURE_TEXT = "alpha alpha\nbeta\n";
    private static final String REPLACED_TEXT = "gamma gamma\nbeta\n";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File fixtureDir;
    private File noteFile;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Not cacheDir: MainActivity.onDestroy wipes every cacheDir child.
        fixtureDir = new File(context.getFilesDir(), "batch-replace-fixture");
        noteFile = new File(fixtureDir, "note.txt");
        fontFile = new File(context.getFilesDir(), "batch-replace-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath());
        }
        // MainActivity redirects to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        resetFixture();
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fixtureDir != null) deleteTree(fixtureDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void formChromeAndValidationAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            resetFixture();
            View form = showForm();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                TextView target = null;
                for (TextView text : all(form, TextView.class)) {
                    if (text.getText() != null && text.getText().toString().contains(
                            fixtureDir.getAbsolutePath())) target = text;
                }
                assertNotNull("Target path shown", target);
                assertAppFont(target, "target label");
                TextInputLayout findBox = fieldByHint(form, R.string.batch_replace_find);
                TextInputLayout replaceBox = fieldByHint(form, R.string.batch_replace_with);
                assertEquals("Find field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        findBox.getBoxBackgroundMode());
                assertEquals("Replace field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        replaceBox.getBoxBackgroundMode());
                assertAppFont(findBox.getEditText(), "find input");
                assertAppFont(replaceBox.getEditText(), "replace input");
                MaterialCheckBox regex = checkByText(form, R.string.regex);
                MaterialCheckBox matchCase = checkByText(form, R.string.match_case);
                MaterialCheckBox subfolders = checkByText(form, R.string.batch_replace_subfolders);
                assertFalse("Regex unchecked by default", regex.isChecked());
                assertFalse("Match-case unchecked by default", matchCase.isChecked());
                assertTrue("Subfolders checked by default", subfolders.isChecked());
                for (MaterialCheckBox check : new MaterialCheckBox[]{regex, matchCase, subfolders}) {
                    assertAppFont(check, "checkbox " + check.getText());
                    assertTrue("Checkbox keeps 48dp target", check.getHeight() >= dp(48));
                }
            });

            clickButton(form, android.R.id.button1);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Empty find keeps form open with field error",
                        host.getString(R.string.batch_replace_empty_find),
                        String.valueOf(fieldByHint(form, R.string.batch_replace_find).getError()));
                assertTrue("Form still shown", form.isShown());
            });

            instrumentation.runOnMainSync(() -> {
                fieldByHint(form, R.string.batch_replace_find).getEditText().setText("([");
                fieldByHint(form, R.string.batch_replace_with).getEditText().setText("x");
                checkByText(form, R.string.regex).setChecked(true);
            });
            clickButton(form, android.R.id.button1);
            final String expectedRegexError = expectedInvalidRegexError("([");
            instrumentation.runOnMainSync(() -> {
                assertEquals("Invalid regex keeps form open with field error",
                        expectedRegexError,
                        String.valueOf(fieldByHint(form, R.string.batch_replace_find).getError()));
                assertTrue("Form still shown after invalid regex", form.isShown());
            });
            View regexError = pollByTitle(host.getString(R.string.invalid_regex), 30_000);
            assertNotNull("Invalid regex details dialog shown", regexError);
            clickButton(regexError, android.R.id.button1);
            assertEquals("Validation never touches the fixture", FIXTURE_TEXT, readNote());

            clickButton(form, android.R.id.button2);
            awaitDetached(form);
            assertEquals("Cancel leaves the fixture unchanged", FIXTURE_TEXT, readNote());

            View reopened = showForm();
            instrumentation.runOnMainSync(() -> assertEquals("Reopened form starts empty",
                    "", fieldByHint(reopened, R.string.batch_replace_find)
                            .getEditText().getText().toString()));
            clickButton(reopened, android.R.id.button2);
            awaitDetached(reopened);
            closeHost();
        }
    }

    @Test public void confirmationCancelKeepsDraftAndApplyRewritesFixture() throws Exception {
        openHost(BuiltInThemes.DARK_ID);
        View form = showForm();
        fillForm(form, "alpha", "gamma");
        clickButton(form, android.R.id.button1);

        View confirmation = pollByTitle(
                host.getString(R.string.batch_replace_confirm_title), 30_000);
        assertNotNull("Confirmation shown after scan", confirmation);
        instrumentation.runOnMainSync(() -> {
            TextView message = confirmation.findViewById(android.R.id.message);
            assertEquals("Confirmation states occurrences and files",
                    host.getString(R.string.batch_replace_confirm, 2, 1),
                    message.getText().toString());
            assertAppFont(message, "confirmation message");
            assertTrue("Form remains underneath the confirmation", form.isShown());
        });
        assertButton48(confirmation, android.R.id.button1);
        assertButton48(confirmation, android.R.id.button2);
        assertEquals("Scan alone does not modify the fixture", FIXTURE_TEXT, readNote());

        clickButton(confirmation, android.R.id.button2);
        awaitDetached(confirmation);
        instrumentation.runOnMainSync(() -> {
            assertTrue("Form survives confirmation cancel", form.isShown());
            assertEquals("Draft find text retained after confirmation cancel", "alpha",
                    fieldByHint(form, R.string.batch_replace_find).getEditText().getText().toString());
            assertEquals("Draft replace text retained after confirmation cancel", "gamma",
                    fieldByHint(form, R.string.batch_replace_with).getEditText().getText().toString());
        });
        assertEquals("Confirmation cancel leaves the fixture unchanged",
                FIXTURE_TEXT, readNote());

        clickButton(form, android.R.id.button1);
        View reconfirmation = pollByTitle(
                host.getString(R.string.batch_replace_confirm_title), 30_000);
        assertNotNull("Second scan shows the confirmation again", reconfirmation);
        clickButton(reconfirmation, android.R.id.button1);
        awaitDetached(form);
        pollNoteText(REPLACED_TEXT, 30_000);
        assertEquals("Apply rewrites exactly the confirmed occurrences",
                REPLACED_TEXT, readNote());
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (MainActivity) instrumentation.startActivitySync(new Intent(context,
                MainActivity.class).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View showForm() throws Exception {
        // Seed the pane fields in the same main-thread block that shows the
        // dialog, so a late pane load cannot swap the target folder.
        instrumentation.runOnMainSync(() -> {
            host.pane1Folder = fixtureDir;
            host.lastPaneSelected = 1;
            BatchTextReplaceDialog.show(host);
        });
        View form = pollByTitle(host.getString(R.string.batch_replace), 30_000);
        assertNotNull("Batch replace form shown", form);
        return form;
    }

    private void fillForm(View form, String find, String replacement) throws Exception {
        instrumentation.runOnMainSync(() -> {
            fieldByHint(form, R.string.batch_replace_find).getEditText().setText(find);
            fieldByHint(form, R.string.batch_replace_with).getEditText().setText(replacement);
        });
    }

    private String expectedInvalidRegexError(String pattern) {
        try {
            Pattern.compile(pattern, Pattern.CASE_INSENSITIVE);
            return host.getString(R.string.invalid_regex);
        } catch (PatternSyntaxException e) {
            return e.getIndex() >= 0
                    ? host.getString(R.string.invalid_regex_at_index, e.getIndex())
                    : host.getString(R.string.invalid_regex);
        }
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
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
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] attached = {true};
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", root.isAttachedToWindow());
    }

    private TextInputLayout fieldByHint(View root, int hintRes) {
        String hint = host.getString(hintRes);
        for (TextInputLayout field : all(root, TextInputLayout.class)) {
            if (field.getHint() != null && hint.contentEquals(field.getHint())) return field;
        }
        throw new AssertionError("Field missing: " + hint);
    }

    private MaterialCheckBox checkByText(View root, int labelRes) {
        String label = host.getString(labelRes);
        for (MaterialCheckBox check : all(root, MaterialCheckBox.class)) {
            if (label.contentEquals(check.getText())) return check;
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
        Files.write(noteFile.toPath(), FIXTURE_TEXT.getBytes(StandardCharsets.UTF_8));
    }

    private String readNote() throws Exception {
        return new String(Files.readAllBytes(noteFile.toPath()), StandardCharsets.UTF_8);
    }

    private void pollNoteText(String expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (expected.equals(readNote())) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Fixture was not rewritten; content: " + readNote());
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
