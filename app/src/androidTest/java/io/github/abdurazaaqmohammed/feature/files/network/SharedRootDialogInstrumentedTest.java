package io.github.abdurazaaqmohammed.feature.files.network;

import io.github.abdurazaaqmohammed.ui.files.network.SftpServerService;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.FtpController;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.network.sftp.SftpServerActivity;

/**
 * Message-only dialog trio (Wave C/A): the multi-select help dialog and the
 * shared-root SFTP confirmation in both its hosts (the FTP dialog's SFTP
 * start in {@link FtpController} and {@link SftpServerActivity}) on shared
 * BaseDialog construction. Cancel keeps the unconfirmed state and starts
 * nothing; Continue marks the root confirmed and starts the service.
 */
@SdkSuppress(minSdkVersion = 29)
public class SharedRootDialogInstrumentedTest {

    private static final String SFTP_PREFS = "sftp_server_settings";
    private static final String KEY_CONFIRMED_ROOT = "confirmed_shared_root";
    private static final String PASSWORD = "slice1-password-123";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private String confirmedBefore;
    private File fontFile;
    private MainActivity host;
    private SftpServerActivity sftpHost;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "shared-root-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        confirmedBefore = context.getSharedPreferences(SFTP_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_CONFIRMED_ROOT, null);
        instrumentation.runOnMainSync(() -> {
            assertTrue(prefs.edit()
                    .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
            assertTrue(context.getSharedPreferences(SFTP_PREFS, Context.MODE_PRIVATE)
                    .edit().remove(KEY_CONFIRMED_ROOT).commit());
        });
        AppFont.invalidate();
    }

    @After public void tearDown() throws Exception {
        stopSftpIfActive();
        if (sftpHost != null && !sftpHost.isDestroyed()) {
            instrumentation.runOnMainSync(() -> sftpHost.finish());
            instrumentation.waitForIdleSync();
        }
        sftpHost = null;
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                SharedPreferences.Editor edit = context
                        .getSharedPreferences(SFTP_PREFS, Context.MODE_PRIVATE).edit();
                if (confirmedBefore != null) edit.putString(KEY_CONFIRMED_ROOT, confirmedBefore);
                else edit.remove(KEY_CONFIRMED_ROOT);
                assertTrue("Shared-root pref restored", edit.commit());
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void multiSelectHelpDialogChrome() throws Exception {
        launchMain();
        instrumentation.runOnMainSync(() ->
                assertTrue(host.getMultiSelectController().executeSelectionAction("help")));
        View dialog = pollByTitle(host, host.getString(R.string.multi_select), 30_000);
        assertNotNull("Multi-select help dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "help title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Help message", message);
            assertEquals(host.getString(R.string.multiselect_hint),
                    String.valueOf(message.getText()));
            assertAppFont(message, "help message");
            TextView ok = dialog.findViewById(android.R.id.button1);
            assertNotNull("OK button", ok);
            assertEquals(host.getString(android.R.string.ok), String.valueOf(ok.getText()));
            assertAppFont(ok, "help OK");
        });
        assertButton48(dialog, android.R.id.button1);
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
    }

    @Test public void ftpSharedRootCancelAndContinue() throws Exception {
        launchMain();
        File external = Environment.getExternalStorageDirectory();
        assertTrue("Shared root needs confirmation before the drive",
                SftpServerService.needsSharedRootConfirmation(host, external));
        TextView toggle = new TextView(host);
        EditText[] fields = driveFtpStart(toggle);
        View dialog = pollByTitle(host,
                host.getString(R.string.sftp_server_share_all_title), 30_000);
        assertNotNull("FTP-hosted shared-root confirmation shown", dialog);
        assertSharedRootChrome(dialog, host);

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        assertTrue("Cancel keeps the root unconfirmed",
                SftpServerService.needsSharedRootConfirmation(host, external));
        assertFalse("Cancel starts no service", SftpServerService.isActive());

        fields = driveFtpStart(toggle);
        dialog = pollByTitle(host,
                host.getString(R.string.sftp_server_share_all_title), 30_000);
        assertNotNull("Shared-root confirmation reshown", dialog);
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        assertFalse("Continue marks the root confirmed",
                SftpServerService.needsSharedRootConfirmation(host, external));
        assertEquals("Continue flips the toggle to Stop",
                host.getString(R.string.stop), String.valueOf(toggle.getText()));
        pollUntil(SftpServerService::isActive, "SFTP service active after Continue");
    }

    @Test public void sftpActivitySharedRootCancelAndContinue() throws Exception {
        File external = Environment.getExternalStorageDirectory();
        sftpHost = (SftpServerActivity) instrumentation.startActivitySync(
                new Intent(context, SftpServerActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        assertTrue("Shared root needs confirmation before the drive",
                SftpServerService.needsSharedRootConfirmation(sftpHost, external));
        fillSftpForm("22342");
        invokeStartFromForm();
        View dialog = pollByTitle(sftpHost,
                sftpHost.getString(R.string.sftp_server_share_all_title), 30_000);
        assertNotNull("SFTP page shared-root confirmation shown", dialog);
        assertSharedRootChrome(dialog, sftpHost);

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        assertTrue("Cancel keeps the root unconfirmed",
                SftpServerService.needsSharedRootConfirmation(sftpHost, external));
        assertFalse("Cancel starts no service", SftpServerService.isActive());
        EditText password = sftpHost.findViewById(R.id.sftpServerPassword);
        assertEquals("Cancel keeps the typed password", PASSWORD,
                String.valueOf(password.getText()));

        invokeStartFromForm();
        dialog = pollByTitle(sftpHost,
                sftpHost.getString(R.string.sftp_server_share_all_title), 30_000);
        assertNotNull("Shared-root confirmation reshown", dialog);
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        assertFalse("Continue marks the root confirmed",
                SftpServerService.needsSharedRootConfirmation(sftpHost, external));
        assertEquals("Start clears the held password", "",
                String.valueOf(password.getText()));
        pollUntil(SftpServerService::isActive, "SFTP service active after Continue");
    }

    private void assertSharedRootChrome(View dialog, Activity owner) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "shared-root title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Shared-root message", message);
            assertEquals(owner.getString(R.string.sftp_server_share_all_message),
                    String.valueOf(message.getText()));
            assertAppFont(message, "shared-root message");
            TextView positive = dialog.findViewById(android.R.id.button1);
            assertNotNull("Continue button", positive);
            assertEquals(owner.getString(R.string.sftp_server_continue),
                    String.valueOf(positive.getText()));
            assertAppFont(positive, "shared-root continue");
            TextView negative = dialog.findViewById(android.R.id.button2);
            assertNotNull("Cancel button", negative);
            assertAppFont(negative, "shared-root cancel");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);
    }

    private EditText[] driveFtpStart(TextView toggle) throws Exception {
        EditText[] fields = {new EditText(host), new EditText(host), new EditText(host)};
        instrumentation.runOnMainSync(() -> {
            fields[0].setText("22341");
            fields[1].setText("mpmanager");
            fields[2].setText(PASSWORD);
            try {
                Method method = FtpController.class.getDeclaredMethod(
                        "startSftpFromDialog", EditText.class, EditText.class,
                        EditText.class, TextView.class);
                method.setAccessible(true);
                method.invoke(host.getFtp(), fields[0], fields[1], fields[2], toggle);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
        return fields;
    }

    private void fillSftpForm(String port) {
        EditText portInput = sftpHost.findViewById(R.id.sftpServerPort);
        EditText rootInput = sftpHost.findViewById(R.id.sftpServerRoot);
        EditText usernameInput = sftpHost.findViewById(R.id.sftpServerUsername);
        EditText passwordInput = sftpHost.findViewById(R.id.sftpServerPassword);
        instrumentation.runOnMainSync(() -> {
            portInput.setText(port);
            rootInput.setText(Environment.getExternalStorageDirectory().getAbsolutePath());
            usernameInput.setText("mpmanager");
            passwordInput.setText(PASSWORD);
        });
    }

    private void invokeStartFromForm() throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                Method method = SftpServerActivity.class.getDeclaredMethod(
                        "startServerFromForm");
                method.setAccessible(true);
                method.invoke(sftpHost);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void launchMain() {
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void stopSftpIfActive() throws Exception {
        if (!SftpServerService.isActive()) return;
        context.stopService(new Intent(context, SftpServerService.class));
        pollUntil(() -> !SftpServerService.isActive(), "SFTP service stopped");
    }

    private View pollByTitle(Activity owner, String title, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != owner || !root.isShown() || !root.isLaidOut()
                        || root == owner.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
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
        pollUntil(() -> {
            View button = dialog.findViewById(id);
            return button != null && button.getHeight() >= dp(48) && isAppFont((TextView) button);
        }, "Button keeps 48dp + app font: " + id);
    }

    private boolean isAppFont(TextView view) {
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        if (font == null || view == null) return false;
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        return android.graphics.Typeface.create(font, style).equals(actual);
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity act ? act : null;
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
