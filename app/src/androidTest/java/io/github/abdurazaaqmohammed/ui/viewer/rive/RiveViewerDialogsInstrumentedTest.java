package io.github.abdurazaaqmohammed.ui.viewer.rive;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.ContextWrapper;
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

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntimeFiles;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntimeLibs;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Rive viewer dialogs (Wave F #236): the download-consent dialog, the MIT
 * license dialog reached from it (returning to consent on dismiss) and the
 * not-downloaded status after cancelling consent, across light/dark/black on
 * a real {@link RiveViewerActivity} host. The runtime library is deliberately
 * absent (moved aside in {@link #setUp()}) so the consent path is
 * deterministic; the Download button itself is never clicked, so no
 * network/download runs in this test. The platform-spinner to
 * exposed-select replacement, populated-viewer controls and playback
 * restoration remain open.
 */
@SdkSuppress(minSdkVersion = 29)
public class RiveViewerDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private String fontPrefBefore;
    private boolean fontPrefBeforePresent;
    private RiveViewerActivity host;
    private File fixtureDir;
    private File fixtureFile;
    private File fontFile;
    private File libFile;
    private File libBackup;
    private boolean libMovedAside;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        fontPrefBeforePresent = prefs.contains(AppFont.PREF_KEY);
        fontPrefBefore = prefs.getString(AppFont.PREF_KEY, null);
        fixtureDir = new File(context.getFilesDir(), "rive-fixture");
        fixtureFile = new File(fixtureDir, "test.riv");
        fontFile = new File(context.getFilesDir(), "rive-dialogs-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath());
        }
        // Harmless here (the viewer never redirects on it), kept from the
        // BatchTextReplace scaffolding this test is adapted from.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();

        String abi = RiveRuntimeFiles.chooseAbi(android.os.Build.SUPPORTED_ABIS);
        Assume.assumeTrue("No supported Rive ABI on this device", abi != null);
        libFile = new File(new File(new File(context.getNoBackupFilesDir(), "rive"),
                RiveRuntimeFiles.VERSION), abi + "/" + RiveRuntimeFiles.LIB_NAME);
        libBackup = new File(libFile.getParentFile(), libFile.getName() + ".test-bak");
        if (libFile.isFile()) {
            libFile.setWritable(true);
            if (libBackup.exists()) {
                libBackup.setWritable(true);
                assertTrue("Stale Rive runtime backup deleted", libBackup.delete());
            }
            assertTrue("Rive runtime library moved aside for test",
                    libFile.renameTo(libBackup));
            libMovedAside = true;
        }
        assertFalse("Rive runtime not installed while moved aside",
                RiveRuntimeLibs.isInstalled(context));
        Assume.assumeFalse("Rive runtime already loaded in this process",
                RiveRuntimeLibs.isLoaded());

        if (!fixtureDir.isDirectory()) Files.createDirectories(fixtureDir.toPath());
        Files.write(fixtureFile.toPath(), "not a real riv".getBytes(StandardCharsets.UTF_8));
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefs != null) {
            instrumentation.runOnMainSync(() -> {
                SharedPreferences.Editor edit = prefs.edit();
                if (fontPrefBeforePresent) {
                    edit.putString(AppFont.PREF_KEY, fontPrefBefore);
                } else {
                    edit.remove(AppFont.PREF_KEY);
                }
                assertTrue("Font preference restored", edit.commit());
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fixtureDir != null) deleteTree(fixtureDir);
        if (fontFile != null) fontFile.delete();
        if (libMovedAside && libBackup != null && libBackup.isFile()) {
            if (libFile.exists()) {
                libFile.setWritable(true);
                libFile.delete();
            }
            libBackup.setWritable(true);
            assertTrue("Rive runtime library restored", libBackup.renameTo(libFile));
        }
    }

    @Test public void consentLicenseCancelAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            View consent = pollDialogByTitle(
                    host.getString(R.string.rive_download_title), 30_000);
            assertNotNull("Download consent shown", consent);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                TextView title = consent.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Consent title present", title);
                assertEquals("Consent title text",
                        host.getString(R.string.rive_download_title),
                        title.getText().toString());
                assertAppFont(title, "consent title");
                TextView message = consent.findViewById(android.R.id.message);
                assertNotNull("Consent message present", message);
                assertEquals("Consent message text",
                        host.getString(R.string.rive_download_message),
                        message.getText().toString());
                assertAppFont(message, "consent message");
                assertDialogButton(consent, android.R.id.button3,
                        R.string.rive_license, "License button");
                assertDialogButton(consent, android.R.id.button2,
                        android.R.string.cancel, "Cancel button");
                assertDialogButton(consent, android.R.id.button1,
                        R.string.download, "Download button");
            });
            assertButton48(consent, android.R.id.button3);
            assertButton48(consent, android.R.id.button2);
            assertButton48(consent, android.R.id.button1);

            clickButton(consent, android.R.id.button3);
            awaitDetached(consent);

            View license = pollDialogByTitle(host.getString(R.string.rive_license), 30_000);
            assertNotNull("License dialog shown", license);
            instrumentation.runOnMainSync(() -> {
                TextView title = license.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("License title present", title);
                assertEquals("License title text", host.getString(R.string.rive_license),
                        title.getText().toString());
                assertAppFont(title, "license title");
                assertFalse("License body wraps in a scroll view",
                        all(license, NestedScrollView.class).isEmpty());
                TextView notice = textContaining(license,
                        "Rive runtime " + RiveRuntimeFiles.VERSION);
                assertNotNull("License notice text present", notice);
                assertAppFont(notice, "license notice");
                assertDialogButton(license, android.R.id.button1,
                        android.R.string.ok, "OK button");
            });
            assertButton48(license, android.R.id.button1);

            clickButton(license, android.R.id.button1);
            awaitDetached(license);

            View consentAgain = pollDialogByTitle(
                    host.getString(R.string.rive_download_title), 15_000);
            assertNotNull("Consent re-shown after license dismissed", consentAgain);
            clickButton(consentAgain, android.R.id.button2);
            awaitDetached(consentAgain);

            pollStatusNotDownloaded(host.getString(R.string.rive_not_downloaded));
            closeHost();
        }
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        Intent intent = RiveViewerActivity.intent(context, fixtureFile, "test.riv");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        host = (RiveViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View pollDialogByTitle(String title, long timeoutMs) throws InterruptedException {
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

    private void assertDialogButton(View dialog, int id, int labelRes, String role) {
        TextView button = dialog.findViewById(id);
        assertNotNull(role + " present", button);
        assertEquals(role + " label", host.getString(labelRes), button.getText().toString());
        assertAppFont(button, role);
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

    private void pollStatusNotDownloaded(String expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] shown = {false};
            instrumentation.runOnMainSync(() -> {
                TextView status = host.findViewById(R.id.riveStatus);
                shown[0] = status != null && status.getVisibility() == View.VISIBLE
                        && expected.contentEquals(status.getText());
            });
            if (shown[0]) return;
            Thread.sleep(100);
        }
        instrumentation.runOnMainSync(() -> {
            TextView status = host.findViewById(R.id.riveStatus);
            assertNotNull("Status view present", status);
            assertEquals("Status visible after cancel", View.VISIBLE, status.getVisibility());
            assertEquals("Status text after cancel", expected, status.getText().toString());
        });
    }

    private void assertAppFont(TextView view, String role) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static TextView textContaining(View root, String needle) {
        for (TextView text : all(root, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) {
                return text;
            }
        }
        return null;
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof ContextWrapper wrapper) {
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
}
