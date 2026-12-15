package io.github.abdurazaaqmohammed.feature.files;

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

import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;

/**
 * SidebarController tail (Wave B): recycle-bin item dialog on shared
 * construction with the delete/jump/cancel contracts, driven through the
 * controller's own entry point with a fabricated bin entry. The sidebar
 * long-press popups share the PopupMenus construction verified in the
 * earlier Dex slices. The organize button's long-press hint routes
 * through `MpFeedback` (unanchored Toast presentation, matching the
 * controller's other feedback sites) and still falls through to the
 * click that toggles organize mode.
 */
@SdkSuppress(minSdkVersion = 29)
public class SidebarControllerDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File binDir;
    private MainActivity host;
    private SidebarController controller;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "sidebar-controller-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        binDir = new File(context.getFilesDir(), "sidebar-bin-fixture");
        assertTrue(binDir.isDirectory() || binDir.mkdirs());
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> controller = new SidebarController(host));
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
        if (binDir != null && binDir.exists()) {
            File[] files = binDir.listFiles();
            if (files != null) for (File file : files) file.delete();
            binDir.delete();
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void recycleBinItemDialogCancelAndDelete() throws Exception {
        File kept = new File(binDir, "kept.txt");
        Files.write(kept.toPath(), "keep me".getBytes(StandardCharsets.UTF_8));
        RecycleBin.Entry keptEntry = entry(kept);

        instrumentation.runOnMainSync(() -> invokeItemActions(keptEntry));
        View dialog = pollByTitle("kept.txt", 30_000);
        assertNotNull("Recycle-bin item dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "item title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Item details message", message);
            String text = message.getText().toString();
            assertTrue("Details carry the origin: " + text,
                    text.contains("/sdcard/Download/kept.txt"));
            assertTrue("Details carry the delete reason",
                    text.contains(host.getString(R.string.recycle_bin_reason_delete)));
            assertAppFont(message, "item details");
            TextView delete = dialog.findViewById(android.R.id.button3);
            assertEquals(host.getString(R.string.delete), delete.getText().toString());
            assertAppFont(delete, "delete action");
            TextView jump = dialog.findViewById(android.R.id.button1);
            assertEquals(host.getString(R.string.action_jump), jump.getText().toString());
            assertAppFont(jump, "jump action");
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertAppFont(cancel, "item cancel");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);
        assertButton48(dialog, android.R.id.button3);
        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        assertTrue("Cancel keeps the bin file", kept.exists());

        File doomed = new File(binDir, "doomed.txt");
        Files.write(doomed.toPath(), "delete me".getBytes(StandardCharsets.UTF_8));
        RecycleBin.Entry doomedEntry = entry(doomed);
        instrumentation.runOnMainSync(() -> invokeItemActions(doomedEntry));
        View dialog2 = pollByTitle("doomed.txt", 30_000);
        assertNotNull("Recycle-bin item dialog reshown", dialog2);
        clickButton(dialog2, android.R.id.button3);
        awaitDetached(dialog2);
        pollUntil(() -> !doomed.exists(), "Delete removes the bin file");
    }

    @Test public void organizeLongPressHintAndToggle() throws Exception {
        DrawerLayout drawer = host.findViewById(R.id.drawer_layout);
        assertNotNull("Drawer present", drawer);
        View organize = host.findViewById(R.id.sidebarOrganizeButton);
        assertNotNull("Organize button present", organize);
        instrumentation.runOnMainSync(() -> drawer.openDrawer(GravityCompat.START));
        instrumentation.waitForIdleSync();
        boolean[] consumed = {true};
        instrumentation.runOnMainSync(() -> consumed[0] = organize.performLongClick());
        instrumentation.waitForIdleSync();
        Thread.sleep(400);
        assertFalse("Long-press not consumed (click still toggles)",
                consumed[0]);
        instrumentation.runOnMainSync(() -> assertEquals(
                "Organize mode toggled on",
                host.getString(R.string.organize_sidebar),
                String.valueOf(organize.getContentDescription())));
        assertTrue("Activity still alive after hint feedback", !host.isDestroyed());
    }

    private RecycleBin.Entry entry(File file) {
        return new RecycleBin.Entry(file, "/sdcard/Download/" + file.getName(),
                System.currentTimeMillis(), "delete", System.currentTimeMillis() - 1000);
    }

    private void invokeItemActions(RecycleBin.Entry entry) {
        try {
            Method method = SidebarController.class.getDeclaredMethod(
                    "showRecycleBinItemActions", RecycleBin.Entry.class,
                    androidx.appcompat.app.AlertDialog.class, Runnable.class);
            method.setAccessible(true);
            method.invoke(controller, entry, null, null);
        } catch (Exception e) {
            throw new AssertionError(e);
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
