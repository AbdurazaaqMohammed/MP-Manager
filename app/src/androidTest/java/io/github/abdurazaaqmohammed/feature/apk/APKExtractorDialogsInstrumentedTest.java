package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.CompoundButton;
import android.widget.ListView;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageDetails;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;

/**
 * APKExtractorActivity dialog cluster migration (Wave C): every raw
 * `MaterialAlertDialogBuilder` site (finished, sign-warning, settings,
 * extract-options grid, sort filter, split chooser, launch-activity
 * picker, root-action confirms, batch uninstall/elevated confirms,
 * protected-app warning) now builds via `BaseDialog.builder` with
 * shared app-font chrome + horizontal buttons centralized in
 * `styleAlertDialog` (or `DialogUtil.showHorizontal` for the direct
 * confirms). Driven legs on the real launched extractor: the settings
 * dialog opens (builder-context inflation + custom title) and its
 * sign toggle warning shows/cancels while settings stays open; the
 * sort-filter single-choice dialog shows and selection applies +
 * dismisses; the finished dialog shows from its public entry point;
 * and the batch-uninstall confirm shows and cancels. The
 * extract-options grid, split chooser, launch picker, root confirms,
 * and protected warning share the migrated construction and need
 * loaded app rows / root state to reach.
 */
@SdkSuppress(minSdkVersion = 29)
public class APKExtractorDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private APKExtractorActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root mode: root actions take the guarded feedback path.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (APKExtractorActivity) instrumentation.startActivitySync(
                new Intent(context, APKExtractorActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.getLifecycle().getCurrentState()
                        .isAtLeast(Lifecycle.State.RESUMED),
                "Extractor activity resumed");
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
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
    }

    @Test public void settingsDialogAndSignWarningShow() throws Exception {
        View settingsButton = host.findViewById(R.id.settingsButton);
        assertNotNull("Settings button present", settingsButton);
        instrumentation.runOnMainSync(settingsButton::performClick);
        View dialog = pollWindowWithText(context.getString(R.string.settings), 15_000);
        assertNotNull("Settings dialog shown", dialog);
        CompoundButton signToggle = dialog.findViewById(R.id.signToggle);
        assertNotNull("Sign toggle present", signToggle);
        instrumentation.runOnMainSync(() -> {
            signToggle.setChecked(false);
            signToggle.setChecked(true);
        });
        View warning = pollByTitle(context.getString(R.string.warning), 15_000);
        assertNotNull("Sign warning shown", warning);
        View warnCancel = warning.findViewById(android.R.id.button2);
        assertNotNull("Warning cancel present", warnCancel);
        instrumentation.runOnMainSync(warnCancel::performClick);
        awaitDetached(warning);
        assertTrue("Settings dialog still open after warning cancel",
                dialog.isAttachedToWindow());
        View close = dialog.findViewById(android.R.id.button1);
        assertNotNull("Settings close present", close);
        instrumentation.runOnMainSync(close::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void sortFilterDialogAppliesAndDismisses() throws Exception {
        View filterButton = host.findViewById(R.id.filterButton);
        assertNotNull("Filter button present", filterButton);
        instrumentation.runOnMainSync(filterButton::performClick);
        View dialog = pollWindowWithText(context.getString(R.string.name), 15_000);
        assertNotNull("Sort filter dialog shown", dialog);
        ListView list = first(dialog, ListView.class);
        assertNotNull("Sort list present", list);
        View row = list.getChildAt(1);
        assertNotNull("Second sort row present", row);
        instrumentation.runOnMainSync(() -> list.performItemClick(row, 1, 1));
        awaitDetached(dialog);
        Field sortMode = APKExtractorActivity.class.getDeclaredField("sortMode");
        sortMode.setAccessible(true);
        assertEquals("Sort mode applied", 1, sortMode.getInt(host));
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void finishedDialogShowsAndOkDismisses() throws Exception {
        Runnable showFinished = host.showFinishedDialog("/probe/out.apk");
        instrumentation.runOnMainSync(showFinished::run);
        View dialog = pollByTitle(context.getString(R.string.info), 15_000);
        assertNotNull("Finished dialog shown", dialog);
        View ok = dialog.findViewById(android.R.id.button1);
        assertNotNull("OK button present", ok);
        instrumentation.runOnMainSync(ok::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void batchUninstallConfirmShowsAndCancels() throws Exception {
        PackageDetails probe = new PackageDetails("/probe/probe.apk", "ProbeApp",
                "com.probe.app", true, false, "1.0", 1L);
        Method confirm = APKExtractorActivity.class.getDeclaredMethod(
                "confirmBatchUninstall", List.class);
        confirm.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                confirm.invoke(host, Collections.singletonList(probe));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.uninstall), 15_000);
        assertNotNull("Batch uninstall confirm shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private View pollWindowWithText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            View found = findWindowWithText(text);
            if (found != null) return found;
            Thread.sleep(150);
        }
        return null;
    }

    private View findWindowWithText(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                    || root == host.getWindow().peekDecorView()) continue;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    return root;
                }
            }
        }
        return null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(150);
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
        throw new AssertionError("Dialog dismissed");
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(150);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity act ? act : null;
    }

    private static <T extends View> T first(View root, Class<T> type) {
        if (root == null) return null;
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = first(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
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
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
