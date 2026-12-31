package io.github.abdurazaaqmohammed.feature.files;
import io.github.abdurazaaqmohammed.ui.files.AxmlBulkReplaceDialog;

import static org.junit.Assert.assertArrayEquals;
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
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;

/**
 * Bulk AXML replace dialog (Wave C #224): shared builder context, exposed
 * selector, outlined fields, 48dp controls and app font across light/dark/black;
 * keep-open validation and mode help/hints; scan → confirmation → apply over
 * a binary AXML fixture ZIP in a real MainActivity pane. Confirmation cancel
 * retains the draft and ZIP bytes; Apply changes only the confirmed entry.
 * Recreation, large-font/short-window and TalkBack acceptance remain outside
 * these focused cases.
 */
@SdkSuppress(minSdkVersion = 29)
public class AxmlBulkReplaceDialogInstrumentedTest {

    private static final String CHANGED_ENTRY = "res/changed.xml";
    private static final String UNTOUCHED_ENTRY = "res/untouched.xml";
    private static final long ENTRY_TIME = 1704067200000L;

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File fixtureZip;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Not cacheDir: MainActivity.onDestroy wipes every cacheDir child.
        fixtureZip = new File(context.getFilesDir(), "axml-replace-fixture.zip");
        fontFile = new File(context.getFilesDir(), "axml-replace-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        // Without this grant MainActivity redirects to All-files-access settings.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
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
        if (fixtureZip != null) fixtureZip.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void formChromeAndValidationAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            resetFixture();
            byte[] before = Files.readAllBytes(fixtureZip.toPath());
            View form = showForm();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                TextView target = textByValue(form, host.getString(R.string.axml_replace_target,
                        fixtureZip.getAbsolutePath()));
                assertAppFont(target, "target label");
                TextInputLayout modeBox = fieldByHint(form, R.string.axml_replace_mode);
                assertTrue("Mode uses exposed select",
                        modeBox.getEditText() instanceof MaterialAutoCompleteTextView);
                assertEquals("First mode selected", host.getString(R.string.axml_replace_mode_text),
                        modeBox.getEditText().getText().toString());
                assertAppFont(modeBox.getEditText(), "mode selector");
                TextInputLayout findBox = fieldByHint(form, R.string.axml_replace_find);
                TextInputLayout replaceBox = fieldByHint(form, R.string.axml_replace_with);
                assertEquals("Find field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        findBox.getBoxBackgroundMode());
                assertEquals("Replace field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        replaceBox.getBoxBackgroundMode());
                assertAppFont(findBox.getEditText(), "find input");
                assertAppFont(replaceBox.getEditText(), "replace input");
                MaterialCheckBox regex = checkByText(form, R.string.regex);
                MaterialCheckBox matchCase = checkByText(form, R.string.match_case);
                assertFalse("Regex unchecked by default", regex.isChecked());
                assertFalse("Match-case unchecked by default", matchCase.isChecked());
                for (MaterialCheckBox check : new MaterialCheckBox[]{regex, matchCase}) {
                    assertAppFont(check, "checkbox " + check.getText());
                    assertTrue("Checkbox keeps 48dp target", check.getHeight() >= dp(48));
                }
                assertAppFont(textByValue(form, host.getString(R.string.axml_replace_mode_text_help)),
                        "mode help");
                assertAppFont(form.findViewById(androidx.appcompat.R.id.alertTitle), "form title");
            });
            assertButton48(form, android.R.id.button1);
            assertButton48(form, android.R.id.button2);

            clickButton(form, android.R.id.button1);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Empty find keeps form open with field error",
                        host.getString(R.string.axml_replace_empty_find),
                        String.valueOf(fieldByHint(form, R.string.axml_replace_find).getError()));
                assertTrue("Form still shown", form.isShown());
            });

            fillForm(form, "([", "x");
            instrumentation.runOnMainSync(() -> checkByText(form, R.string.regex).setChecked(true));
            clickButton(form, android.R.id.button1);
            final String expectedRegexError = expectedInvalidRegexError("([");
            instrumentation.runOnMainSync(() -> {
                assertEquals("Invalid regex keeps form open with field error",
                        expectedRegexError,
                        String.valueOf(fieldByHint(form, R.string.axml_replace_find).getError()));
                assertTrue("Form still shown after invalid regex", form.isShown());
            });
            View regexError = pollByTitle(host.getString(R.string.invalid_regex), 30_000);
            assertNotNull("Invalid regex details dialog shown", regexError);
            clickButton(regexError, android.R.id.button1);
            assertArrayEquals("Validation never touches the fixture", before,
                    Files.readAllBytes(fixtureZip.toPath()));

            instrumentation.runOnMainSync(() -> {
                TextView help = textByValue(form, host.getString(R.string.axml_replace_mode_text_help));
                selectMode(form, 2);
                assertEquals("Resource-ID mode help", host.getString(R.string.axml_replace_mode_res_id_help),
                        help.getText().toString());
                assertEquals("Resource-ID find placeholder", host.getString(R.string.axml_replace_find_res_id),
                        String.valueOf(fieldByHint(form, R.string.axml_replace_find).getPlaceholderText()));
                assertEquals("Resource-ID replace placeholder", host.getString(R.string.axml_replace_with_res_id),
                        String.valueOf(fieldByHint(form, R.string.axml_replace_with).getPlaceholderText()));
                assertEquals("Regex hidden for structural mode", View.GONE,
                        checkByText(form, R.string.regex).getVisibility());
                assertEquals("Match-case hidden for structural mode", View.GONE,
                        checkByText(form, R.string.match_case).getVisibility());
                selectMode(form, 0);
                assertEquals("Text mode help restored", host.getString(R.string.axml_replace_mode_text_help),
                        help.getText().toString());
                assertEquals("Text mode find placeholder restored", host.getString(R.string.axml_replace_find),
                        String.valueOf(fieldByHint(form, R.string.axml_replace_find).getPlaceholderText()));
                assertEquals("Text mode replace placeholder restored", host.getString(R.string.axml_replace_with),
                        String.valueOf(fieldByHint(form, R.string.axml_replace_with).getPlaceholderText()));
                assertEquals("Regex restored for text mode", View.VISIBLE,
                        checkByText(form, R.string.regex).getVisibility());
                assertEquals("Match-case restored for text mode", View.VISIBLE,
                        checkByText(form, R.string.match_case).getVisibility());
            });

            clickButton(form, android.R.id.button2);
            awaitDetached(form);
            assertArrayEquals("Cancel leaves the fixture unchanged", before,
                    Files.readAllBytes(fixtureZip.toPath()));
            closeHost();
        }
    }

    @Test public void confirmationCancelKeepsDraftAndApplyRewritesFixture() throws Exception {
        openHost(BuiltInThemes.DARK_ID);
        byte[] before = Files.readAllBytes(fixtureZip.toPath());
        byte[] untouched = readEntry(UNTOUCHED_ENTRY);
        View form = showForm();
        fillForm(form, "hello", "hi there");
        clickButton(form, android.R.id.button1);

        View confirmation = pollByTitle(
                host.getString(R.string.axml_replace_confirm_title), 30_000);
        assertNotNull("Confirmation shown after scan", confirmation);
        instrumentation.runOnMainSync(() -> {
            TextView message = confirmation.findViewById(android.R.id.message);
            assertNotNull("Confirmation message present", message);
            assertEquals("Confirmation states replacements and files",
                    host.getString(R.string.axml_replace_confirm, 1, 1),
                    message.getText().toString());
            assertAppFont(message, "confirmation message");
            assertAppFont(confirmation.findViewById(androidx.appcompat.R.id.alertTitle),
                    "confirmation title");
            assertTrue("Form remains underneath the confirmation", form.isShown());
        });
        assertButton48(confirmation, android.R.id.button1);
        assertButton48(confirmation, android.R.id.button2);
        assertArrayEquals("Scan alone does not modify the fixture", before,
                Files.readAllBytes(fixtureZip.toPath()));

        clickButton(confirmation, android.R.id.button2);
        awaitDetached(confirmation);
        instrumentation.runOnMainSync(() -> {
            assertTrue("Form survives confirmation cancel", form.isShown());
            assertEquals("Draft find text retained after confirmation cancel", "hello",
                    fieldByHint(form, R.string.axml_replace_find).getEditText().getText().toString());
            assertEquals("Draft replace text retained after confirmation cancel", "hi there",
                    fieldByHint(form, R.string.axml_replace_with).getEditText().getText().toString());
        });
        assertArrayEquals("Confirmation cancel leaves the fixture unchanged", before,
                Files.readAllBytes(fixtureZip.toPath()));

        clickButton(form, android.R.id.button1);
        View reconfirmation = pollByTitle(
                host.getString(R.string.axml_replace_confirm_title), 30_000);
        assertNotNull("Second scan shows the confirmation again", reconfirmation);
        clickButton(reconfirmation, android.R.id.button1);
        awaitDetached(form);
        pollRewritten(before, 30_000);
        assertFalse("Apply changes the ZIP bytes",
                Arrays.equals(before, Files.readAllBytes(fixtureZip.toPath())));
        byte[] changed = readEntry(CHANGED_ENTRY);
        assertTrue("Changed entry remains binary AXML", AxmlStringPoolPatcher.isBinary(changed));
        String changedText = new String(changed, StandardCharsets.ISO_8859_1);
        assertTrue("Apply writes the replacement", changedText.contains("hi there"));
        assertFalse("Apply removes the original text", changedText.contains("hello"));
        assertArrayEquals("Untouched entry preserved", untouched, readEntry(UNTOUCHED_ENTRY));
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
        // Show in the main-thread afterBind callback so a late pane load cannot
        // swap the fixture archive between adapter binding and target capture.
        instrumentation.runOnMainSync(() -> {
            host.lastPaneSelected = 1;
            host.loadZipFolderInPane(fixtureZip, "", true, false, () -> {
                host.lastPaneSelected = 1;
                assertTrue("Fixture pane uses the archive adapter",
                        host.getCurrentPane().getAdapter() instanceof MainFilesArrayAdapter);
                MainFilesArrayAdapter adapter =
                        (MainFilesArrayAdapter) host.getCurrentPane().getAdapter();
                assertTrue("Fixture pane is in ZIP", adapter.isInZip);
                assertTrue("Fixture pane contains ZIP entries", adapter.values.length > 0);
                assertTrue("Fixture pane entry identifies the archive",
                        adapter.values[0] instanceof ZipEntryInfo);
                assertEquals("Fixture archive bound", fixtureZip,
                        ((ZipEntryInfo) adapter.values[0]).getZipFile());
                AxmlBulkReplaceDialog.show(host);
            });
        });
        View form = pollByTitle(host.getString(R.string.axml_replace), 30_000);
        assertNotNull("Bulk AXML replace form shown", form);
        return form;
    }

    private void fillForm(View form, String find, String replacement) {
        instrumentation.runOnMainSync(() -> {
            fieldByHint(form, R.string.axml_replace_find).getEditText().setText(find);
            fieldByHint(form, R.string.axml_replace_with).getEditText().setText(replacement);
        });
    }

    private void selectMode(View form, int position) {
        MaterialAutoCompleteTextView input = (MaterialAutoCompleteTextView)
                fieldByHint(form, R.string.axml_replace_mode).getEditText();
        assertNotNull("Mode selection callback installed", input.getOnItemClickListener());
        // Dispatch the installed callback directly; popup rendering is covered
        // by shared exposed-select tests and is outside this dialog flow.
        input.setText(String.valueOf(input.getAdapter().getItem(position)), false);
        input.getOnItemClickListener().onItemClick(null, null, position,
                input.getAdapter().getItemId(position));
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
                TextView button = dialog.findViewById(id);
                tall[0] = button != null && button.getHeight() >= dp(48);
                if (tall[0]) assertAppFont(button, "action " + button.getText());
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

    private TextView textByValue(View root, String text) {
        for (TextView view : all(root, TextView.class)) {
            if (text.contentEquals(view.getText())) return view;
        }
        throw new AssertionError("Text missing: " + text);
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private void resetFixture() throws IOException {
        try (ZipOutputStream output = new ZipOutputStream(new FileOutputStream(fixtureZip))) {
            addEntry(output, CHANGED_ENTRY, document("hello", "android"), ZipEntry.STORED);
            addEntry(output, UNTOUCHED_ENTRY, document("other", "widget"), ZipEntry.DEFLATED);
        }
    }

    private static void addEntry(ZipOutputStream output, String name, byte[] bytes, int method)
            throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setMethod(method);
        entry.setTime(ENTRY_TIME);
        if (method == ZipEntry.STORED) {
            entry.setSize(bytes.length);
            CRC32 crc = new CRC32();
            crc.update(bytes);
            entry.setCrc(crc.getValue());
        }
        output.putNextEntry(entry);
        output.write(bytes);
        output.closeEntry();
    }

    private byte[] readEntry(String name) throws IOException {
        try (ZipFile zip = new ZipFile(fixtureZip)) {
            ZipEntry entry = zip.getEntry(name);
            assertNotNull("ZIP entry present: " + name, entry);
            try (InputStream input = zip.getInputStream(entry);
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                return output.toByteArray();
            }
        }
    }

    private void pollRewritten(byte[] before, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (!Arrays.equals(before, Files.readAllBytes(fixtureZip.toPath()))) {
                String changed = new String(readEntry(CHANGED_ENTRY), StandardCharsets.ISO_8859_1);
                if (changed.contains("hi there") && !changed.contains("hello")) return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Fixture ZIP was not rewritten with the confirmed replacement");
    }

    /** Minimal UTF-8 string-pool document copied from AxmlBulkReplaceEngineTest. */
    private static byte[] document(String... strings) {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] offsets = new int[strings.length];
        for (int i = 0; i < strings.length; i++) {
            offsets[i] = data.size();
            byte[] bytes = strings[i].getBytes(StandardCharsets.UTF_8);
            writeLength(data, strings[i].length());
            writeLength(data, bytes.length);
            data.write(bytes, 0, bytes.length);
            data.write(0);
        }
        int header = 28;
        int stringsStart = header + strings.length * 4;
        int total = stringsStart + data.size();
        ByteArrayOutputStream pool = new ByteArrayOutputStream();
        writeShort(pool, 0x0001);
        writeShort(pool, header);
        writeInt(pool, total);
        writeInt(pool, strings.length);
        writeInt(pool, 0);
        writeInt(pool, 0x100);
        writeInt(pool, stringsStart);
        writeInt(pool, 0);
        for (int offset : offsets) writeInt(pool, offset);
        byte[] payload = data.toByteArray();
        pool.write(payload, 0, payload.length);
        byte[] poolBytes = pool.toByteArray();

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeShort(body, 0x0003);
        writeShort(body, 8);
        writeInt(body, 8 + poolBytes.length);
        body.write(poolBytes, 0, poolBytes.length);
        return body.toByteArray();
    }

    private static void writeShort(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    private static void writeLength(ByteArrayOutputStream out, int value) {
        if (value < 0x80) {
            out.write(value);
        } else {
            out.write(0x80 | (value >> 8));
            out.write(value & 0xff);
        }
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
        out.write((value >> 16) & 0xff);
        out.write((value >> 24) & 0xff);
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

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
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
