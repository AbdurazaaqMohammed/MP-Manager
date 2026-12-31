package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.ui.apk.MergeUtilHost;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import io.github.abdurazaaqmohammed.ui.apk.MergeUtil;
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
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import net.lingala.zip4j.model.FileHeader;

/**
 * MergeUtil dialog cluster migration (Wave C): both raw
 * `MaterialAlertDialogBuilder` sites in the antisplit flow (protected
 * app warning, AntiSplit options dialog) now build via
 * `BaseDialog.builder` with builder-context widget construction,
 * `DialogUtil.showStyled`, and shared app-font chrome (warning
 * and splits labels applied explicitly with bold preserved). Driven
 * legs on the real MainActivity host over a real two-entry zip:
 * the AntiSplit dialog shows and cancels for the plain path, and
 * shows its protection banner (then cancels) on the protected path.
 * The protected-warning entry dialog itself needs a detector-positive
 * fixture and shares the migrated construction.
 */
@SdkSuppress(minSdkVersion = 29)
public class MergeUtilDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File probeZip;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        probeZip = new File(context.getCacheDir(), "probe-splits.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(probeZip.toPath()))) {
            for (String name : new String[]{"base.apk", "split_config.arm64_v8a.apk"}) {
                zos.putNextEntry(new ZipEntry(name));
                zos.write("probe".getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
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
        if (probeZip != null) probeZip.delete();
    }

    @Test public void antisplitDialogShowsAndCancels() throws Exception {
        showInnerAndCancel(null);
    }

    @Test public void antisplitDialogWithProtectionBannerShowsAndCancels() throws Exception {
        View dialog = showInnerAndCancel("Probe protection summary");
        TextView banner = findTextContaining(dialog, "Probe protection summary");
        assertNotNull("Banner text present in dialog", banner);
        // Triaged intentional: warning orange has no Material 3 role
        // (same call as the F6 hidden-chip literal in AppOps layouts).
        assertEquals("Protection banner keeps intentional warning orange",
                0xFFFF9800, banner.getCurrentTextColor());
    }

    private View showInnerAndCancel(String protectionSummary) throws Exception {
        List<FileHeader> splits = new ArrayList<>();
        try (ZipFile zip = new ZipFile(probeZip)) {
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                FileHeader header = new FileHeader();
                header.setFileName(entries.nextElement().getName());
                splits.add(header);
            }
        }
        Method inner = MergeUtil.class.getDeclaredMethod(
                "showAntisplitDialogInner", File.class, MergeUtilHost.class, List.class,
                String.class, String.class);
        inner.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                inner.invoke(null, probeZip, host, splits, "base.apk", protectionSummary);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle("AntiSplit", 15_000);
        assertNotNull("AntiSplit dialog shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
        return dialog;
    }

    private TextView findTextContaining(View root, String part) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate.getText() != null && candidate.getText().toString().contains(part)) {
                return candidate;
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

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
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
