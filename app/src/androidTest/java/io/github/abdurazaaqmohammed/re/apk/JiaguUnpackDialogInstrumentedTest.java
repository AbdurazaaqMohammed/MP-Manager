package io.github.abdurazaaqmohammed.re.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/**
 * Jiagu unpack message dialogs (Wave C runtime review): not-protected,
 * no-dump and unpack-confirm paths over a crafted Jiagu-shaped APK (the
 * regression APK zip plus an assets/libjiagu entry, which is how
 * isJiagu detects protection). The unpack run itself is out of scope.
 */
@SdkSuppress(minSdkVersion = 29)
public class JiaguUnpackDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File craftedApk;
    private File dumpPkgRoot;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "jiagu-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();

        craftedApk = new File(context.getFilesDir(), "crafted-jiagu.apk");
        File ownApk = new File(context.getApplicationInfo().sourceDir);
        try (ZipFile zip = new ZipFile(ownApk);
             ZipOutputStream zout = new ZipOutputStream(new FileOutputStream(craftedApk))) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                zout.putNextEntry(new ZipEntry(entry.getName()));
                try (InputStream input = zip.getInputStream(entry)) {
                    FileUtils.copyFile(input, zout);
                }
                zout.closeEntry();
            }
            zout.putNextEntry(new ZipEntry("assets/libjiagu_x64.so"));
            zout.write(new byte[64]);
            zout.closeEntry();
        }
        assertTrue("Crafted APK is detected as Jiagu-shaped",
                JiaguUnpackEngine.isJiagu(craftedApk));

        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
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
        if (dumpPkgRoot != null && dumpPkgRoot.exists()) deleteTree(dumpPkgRoot);
        if (craftedApk != null) craftedApk.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void notProtectedAndNoDumpMessages() throws Exception {
        // Plain APK: not-protected message.
        File ownApk = new File(context.getApplicationInfo().sourceDir);
        instrumentation.runOnMainSync(() -> JiaguUnpackDialog.show(host, ownApk));
        View notProtected = pollByTitle(host.getString(R.string.jiagu_unpack), 30_000);
        assertNotNull("Not-protected dialog shown", notProtected);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(notProtected.findViewById(androidx.appcompat.R.id.alertTitle),
                    "not-protected title");
            TextView message = notProtected.findViewById(android.R.id.message);
            assertEquals(host.getString(R.string.jiagu_not_protected),
                    String.valueOf(message.getText()));
            assertAppFont(message, "not-protected message");
        });
        assertButton48(notProtected, android.R.id.button1);
        clickButton(notProtected, android.R.id.button1);
        awaitDetached(notProtected);

        // Crafted Jiagu APK with no dump: no-dump message + dumper action.
        String pkg = context.getPackageName();
        dumpPkgRoot = new File(context.getExternalFilesDir(null), "jiagu_dump/" + pkg);
        deleteTree(dumpPkgRoot);
        instrumentation.runOnMainSync(() -> JiaguUnpackDialog.show(host, craftedApk));
        View noDump = pollByTitle(host.getString(R.string.jiagu_unpack), 30_000);
        assertNotNull("No-dump dialog shown", noDump);
        instrumentation.runOnMainSync(() -> {
            TextView message = noDump.findViewById(android.R.id.message);
            assertNotNull("No-dump message", message);
            assertTrue("Message names the package: " + message.getText(),
                    message.getText().toString().contains(pkg));
            assertAppFont(message, "no-dump message");
            TextView dumper = noDump.findViewById(android.R.id.button1);
            assertEquals(host.getString(R.string.jiagu_open_dumper),
                    dumper.getText().toString());
            assertAppFont(dumper, "open-dumper action");
        });
        assertButton48(noDump, android.R.id.button1);
        assertButton48(noDump, android.R.id.button2);
        clickButton(noDump, android.R.id.button2);
        awaitDetached(noDump);
    }

    @Test public void confirmDialogWithSeededDumpCancelKeepsApk() throws Exception {
        String pkg = context.getPackageName();
        File dumpRun = new File(new File(context.getExternalFilesDir(null),
                "jiagu_dump/" + pkg), "20260101_120000");
        dumpPkgRoot = dumpRun.getParentFile();
        assertTrue(dumpRun.mkdirs());
        File dex = new File(dumpRun, "classes.dex");
        Files.write(dex.toPath(), new byte[128]);
        byte[] apkBefore = Files.readAllBytes(craftedApk.toPath());

        instrumentation.runOnMainSync(() -> JiaguUnpackDialog.show(host, craftedApk));
        View confirm = pollByTitle(host.getString(R.string.jiagu_unpack), 30_000);
        assertNotNull("Unpack confirm dialog shown", confirm);
        instrumentation.runOnMainSync(() -> {
            TextView message = confirm.findViewById(android.R.id.message);
            assertNotNull("Confirm message", message);
            String text = message.getText().toString();
            assertTrue("Message carries the dex count: " + text, text.contains("1"));
            assertTrue("Message carries the dump path: " + text,
                    text.contains(dumpRun.getAbsolutePath()));
            assertAppFont(message, "confirm message");
            TextView unpack = confirm.findViewById(android.R.id.button1);
            assertEquals(host.getString(R.string.jiagu_unpack), unpack.getText().toString());
            assertAppFont(unpack, "unpack action");
        });
        assertButton48(confirm, android.R.id.button1);
        assertButton48(confirm, android.R.id.button2);
        clickButton(confirm, android.R.id.button2);
        awaitDetached(confirm);
        assertTrue("Cancel leaves the crafted APK untouched",
                java.util.Arrays.equals(apkBefore, Files.readAllBytes(craftedApk.toPath())));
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
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
    }

    private static void deleteTree(File target) {
        File[] children = target.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        target.delete();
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
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
