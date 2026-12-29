package io.github.abdurazaaqmohammed.feature.files;
import io.github.abdurazaaqmohammed.ui.files.FileEncryptionDialog;
import io.github.abdurazaaqmohammed.ui.files.FileToolsDialog;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Tools sheet + encrypt/decrypt password dialogs (Wave C, #251 intake):
 * builder-context construction, bounded scroll bodies, app-font chrome
 * (including the password fields whose input-type change resets the
 * typeface), 48dp rows/actions, disabled-row alpha, and keep-open
 * validation for the password prompts. The encrypt leg drives the real
 * worker to an on-disk round-trip, including a wrong-password decrypt
 * attempt that must produce no output.
 *
 * <p>Cancel behaviour for long crypt runs (the indeterminate
 * ProgressManager has no cancel control) remains as-is and open; this
 * class does not claim it.
 */
@SdkSuppress(minSdkVersion = 29)
public class FileToolsDialogInstrumentedTest {

    private static final byte[] PLAIN = "hello tools sheet\n".getBytes(StandardCharsets.UTF_8);
    private static final String PASSWORD = "abcd1234";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File fixtureDir;
    private File plainFile;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // filesDir, not cacheDir: MainActivity.onDestroy wipes cacheDir children.
        fixtureDir = new File(context.getFilesDir(), "file-tools-fixture");
        plainFile = new File(fixtureDir, "plain.txt");
        fontFile = new File(context.getFilesDir(), "file-tools-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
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
        closeHost();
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

    @Test public void toolsSheetChromeAndDispatchAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            AtomicReference<String> acted = new AtomicReference<>();
            List<FileToolsDialog.Tool> tools = List.of(
                    FileToolsDialog.Tool.section("Files"),
                    FileToolsDialog.Tool.item(FileToolsDialog.ENCRYPT, "Alpha tool",
                            R.drawable.tools_24px, true),
                    FileToolsDialog.Tool.item(FileToolsDialog.SPLIT, "Beta tool",
                            R.drawable.tools_24px, false),
                    FileToolsDialog.Tool.item(FileToolsDialog.MERGE, "Gamma tool",
                            R.drawable.tools_24px, true));
            instrumentation.runOnMainSync(
                    () -> FileToolsDialog.show(host, tools, acted::set));
            View sheet = pollByTitle(host.getString(R.string.file_tools_title), 30_000);
            assertNotNull("Tools sheet shown (" + theme + ")", sheet);

            pollSheetReady(sheet);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                List<NestedScrollView> scrolls = all(sheet, NestedScrollView.class);
                assertFalse("Sheet body is a bounded scroll view (" + theme + ")",
                        scrolls.isEmpty());
                int cap55 = Math.round(
                        host.getResources().getDisplayMetrics().heightPixels * 0.55f);
                assertTrue("Sheet scroll stays within the 55% cap",
                        scrolls.get(0).getHeight() <= cap55);
                assertAppFont(sheet.findViewById(androidx.appcompat.R.id.alertTitle),
                        "sheet title");

                TextView heading = textByValue(sheet, "Files");
                assertAppFont(heading, "section heading");
                assertEquals("Section heading keeps bold style",
                        Typeface.BOLD, heading.getTypeface().getStyle());

                LinearLayout alpha = rowByDescription(sheet, "Alpha tool");
                LinearLayout beta = rowByDescription(sheet, "Beta tool");
                assertTrue("Enabled row keeps a 48dp target", alpha.getHeight() >= dp(48));
                assertTrue("Disabled row keeps a 48dp target", beta.getHeight() >= dp(48));
                assertEquals("Enabled row alpha", 1f, alpha.getAlpha(), 0.001f);
                assertEquals("Disabled row alpha", 0.38f, beta.getAlpha(), 0.001f);
                assertTrue("Enabled row is enabled", alpha.isEnabled());
                assertFalse("Disabled row is disabled", beta.isEnabled());
                TextView alphaLabel = textByValue(sheet, "Alpha tool");
                assertAppFont(alphaLabel, "row label");
                ImageView alphaIcon = (ImageView) alpha.getChildAt(0);
                assertNotNull("Row icon tint present", alphaIcon.getImageTintList());
                assertEquals("Row icon tinted with the theme colorPrimary",
                        MaterialColors.getColor(alpha,
                                com.google.android.material.R.attr.colorPrimary),
                        alphaIcon.getImageTintList().getDefaultColor());
                assertFalse("Disabled row does not handle clicks", beta.performClick());
                assertNull("Disabled row fired no action", acted.get());
            });
            assertButton48(sheet, android.R.id.button2);

            instrumentation.runOnMainSync(() -> {
                LinearLayout alpha = rowByDescription(sheet, "Alpha tool");
                assertTrue("Enabled row click handled", alpha.performClick());
            });
            pollUntil(() -> FileToolsDialog.ENCRYPT.equals(acted.get()),
                    "Enabled row dispatched its tool id");
            awaitDetached(sheet);
            closeHost();
        }
    }

    @Test public void encryptDecryptValidationAndRoundTrip() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        AtomicBoolean encryptFinished = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> FileEncryptionDialog.showEncrypt(
                host, List.of(plainFile), () -> encryptFinished.set(true)));
        View encrypt = pollByTitle(host.getString(R.string.encrypt_password_title), 30_000);
        assertNotNull("Encrypt dialog shown", encrypt);

        instrumentation.runOnMainSync(() -> {
            List<NestedScrollView> scrolls = all(encrypt, NestedScrollView.class);
            assertFalse("Encrypt body is a bounded scroll view", scrolls.isEmpty());
            int cap55 = Math.round(
                    host.getResources().getDisplayMetrics().heightPixels * 0.55f);
            assertTrue("Encrypt scroll stays within the 55% cap",
                    scrolls.get(0).getHeight() <= cap55);
            TextInputLayout passwordBox = fieldByHint(encrypt, R.string.encrypt_password_hint);
            TextInputLayout confirmBox = fieldByHint(encrypt,
                    R.string.encrypt_password_confirm_hint);
            for (TextInputLayout box : new TextInputLayout[]{passwordBox, confirmBox}) {
                assertEquals("Password field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        box.getBoxBackgroundMode());
                assertAppFont(box.getEditText(), "password input");
                assertTrue("Password variation kept",
                        (box.getEditText().getInputType()
                                & InputType.TYPE_TEXT_VARIATION_PASSWORD) != 0);
                assertNotNull("Password masking kept",
                        box.getEditText().getTransformationMethod());
            }
            TextView summary = textByValue(encrypt, host.getResources().getQuantityString(
                    R.plurals.file_tools_selected, 1, 1));
            assertAppFont(summary, "encrypt summary");
            assertAppFont(encrypt.findViewById(androidx.appcompat.R.id.alertTitle),
                    "encrypt title");
        });
        assertButton48(encrypt, android.R.id.button1);
        assertButton48(encrypt, android.R.id.button2);

        // Empty password keeps the dialog open with a field error.
        clickButton(encrypt, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Empty password error",
                    host.getString(R.string.encrypt_password_required),
                    String.valueOf(fieldByHint(encrypt, R.string.encrypt_password_hint)
                            .getError()));
            assertTrue("Encrypt still shown after empty password", encrypt.isShown());
        });

        // Too-short password keeps the dialog open with a field error.
        instrumentation.runOnMainSync(() -> {
            fieldByHint(encrypt, R.string.encrypt_password_hint).getEditText().setText("abc");
            fieldByHint(encrypt, R.string.encrypt_password_confirm_hint).getEditText()
                    .setText("abd");
        });
        clickButton(encrypt, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Too-short password error",
                    host.getString(R.string.encrypt_password_too_short),
                    String.valueOf(fieldByHint(encrypt, R.string.encrypt_password_hint)
                            .getError()));
            assertTrue("Encrypt still shown after short password", encrypt.isShown());
        });

        // Mismatched confirmation keeps the dialog open with a field error.
        instrumentation.runOnMainSync(() -> {
            fieldByHint(encrypt, R.string.encrypt_password_hint).getEditText()
                    .setText(PASSWORD);
            fieldByHint(encrypt, R.string.encrypt_password_confirm_hint).getEditText()
                    .setText("abcd9999");
        });
        clickButton(encrypt, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Mismatch error",
                    host.getString(R.string.encrypt_password_mismatch),
                    String.valueOf(fieldByHint(encrypt,
                            R.string.encrypt_password_confirm_hint).getError()));
            assertTrue("Encrypt still shown after mismatch", encrypt.isShown());
        });

        // Matching passwords run the real worker and dismiss the prompt.
        instrumentation.runOnMainSync(() ->
                fieldByHint(encrypt, R.string.encrypt_password_confirm_hint).getEditText()
                        .setText(PASSWORD));
        clickButton(encrypt, android.R.id.button1);
        awaitDetached(encrypt);
        File encrypted = FileEncryptionTool.defaultEncryptedFile(plainFile);
        pollUntil(() -> encryptFinished.get() && encrypted.isFile(),
                "Encrypt worker produced the encrypted file");
        assertArrayEquals("Source bytes unchanged by encrypt",
                PLAIN, Files.readAllBytes(plainFile.toPath()));
        assertFalse("Encrypted bytes differ from the plaintext",
                PLAIN.length == (int) encrypted.length()
                        && java.util.Arrays.equals(PLAIN, Files.readAllBytes(encrypted.toPath())));

        // Wrong-password decrypt finishes without producing output. The
        // plaintext is removed first so a (buggy) success would be visible
        // as a recreated plain.txt.
        assertTrue("Fixture plaintext removed", plainFile.delete());
        AtomicBoolean wrongFinished = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> FileEncryptionDialog.showDecrypt(
                host, List.of(encrypted), () -> wrongFinished.set(true)));
        View decrypt = pollByTitle(host.getString(R.string.decrypt_password_title), 30_000);
        assertNotNull("Decrypt dialog shown", decrypt);
        instrumentation.runOnMainSync(() -> assertAppFont(
                fieldByHint(decrypt, R.string.encrypt_password_hint).getEditText(),
                "decrypt password input"));

        clickButton(decrypt, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Empty decrypt password error",
                    host.getString(R.string.encrypt_password_required),
                    String.valueOf(fieldByHint(decrypt, R.string.encrypt_password_hint)
                            .getError()));
            assertTrue("Decrypt still shown after empty password", decrypt.isShown());
        });

        instrumentation.runOnMainSync(() ->
                fieldByHint(decrypt, R.string.encrypt_password_hint).getEditText()
                        .setText("wrong-password"));
        clickButton(decrypt, android.R.id.button1);
        awaitDetached(decrypt);
        pollUntil(wrongFinished::get, "Wrong-password decrypt finished");
        assertFalse("Wrong password produced no decrypted file", plainFile.exists());

        // Correct password round-trips back to the original bytes.
        AtomicBoolean decryptFinished = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> FileEncryptionDialog.showDecrypt(
                host, List.of(encrypted), () -> decryptFinished.set(true)));
        View decryptAgain = pollByTitle(
                host.getString(R.string.decrypt_password_title), 30_000);
        assertNotNull("Decrypt dialog shown again", decryptAgain);
        instrumentation.runOnMainSync(() ->
                fieldByHint(decryptAgain, R.string.encrypt_password_hint).getEditText()
                        .setText(PASSWORD));
        clickButton(decryptAgain, android.R.id.button1);
        awaitDetached(decryptAgain);
        pollUntil(() -> decryptFinished.get() && plainFile.isFile(),
                "Decrypt worker restored the plaintext");
        assertArrayEquals("Round-tripped bytes match the original",
                PLAIN, Files.readAllBytes(plainFile.toPath()));
        closeHost();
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

    private void pollSheetReady(View sheet) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] ready = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                List<LinearLayout> rows = new ArrayList<>();
                for (LinearLayout row : all(sheet, LinearLayout.class)) {
                    if (row.getContentDescription() != null) rows.add(row);
                }
                ready[0] = rows.size() >= 3
                        && rows.stream().allMatch(r -> r.getHeight() >= dp(48));
            });
            if (ready[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Tools rows laid out at 48dp", ready[0]);
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 60_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(200);
        }
        assertTrue(what, condition.getAsBoolean());
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", attached[0]);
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
        boolean[] ready = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                TextView button = dialog.findViewById(id);
                ready[0] = button != null && button.getHeight() >= dp(48)
                        && isAppFont(button);
            });
            if (ready[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Action keeps a 48dp target with app font: " + id, ready[0]);
    }

    private LinearLayout rowByDescription(View root, String description) {
        for (LinearLayout row : all(root, LinearLayout.class)) {
            CharSequence candidate = row.getContentDescription();
            if (candidate != null && description.contentEquals(candidate)) return row;
        }
        throw new AssertionError("Row missing: " + description);
    }

    private TextInputLayout fieldByHint(View root, int hintRes) {
        String hint = host.getString(hintRes);
        for (TextInputLayout field : all(root, TextInputLayout.class)) {
            if (field.getHint() != null && hint.contentEquals(field.getHint())) return field;
        }
        throw new AssertionError("Field missing: " + hint);
    }

    private TextView textByValue(View root, String text) {
        for (TextView view : all(root, TextView.class)) {
            if (text.contentEquals(view.getText())) return view;
        }
        throw new AssertionError("Text missing: " + text);
    }

    private boolean isAppFont(TextView view) {
        Typeface font = AppFont.typeface(view.getContext());
        if (font == null) return false;
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        return Typeface.create(font, style).equals(actual);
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

    private void resetFixture() throws Exception {
        if (!fixtureDir.isDirectory()) Files.createDirectories(fixtureDir.toPath());
        Files.write(plainFile.toPath(), PLAIN);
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
                java.util.Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
