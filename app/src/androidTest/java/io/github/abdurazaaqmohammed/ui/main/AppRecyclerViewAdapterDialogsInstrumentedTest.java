package io.github.abdurazaaqmohammed.ui.main;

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

import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.apk.AppRecyclerViewAdapter;
import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;
import io.github.abdurazaaqmohammed.data.model.AppInfo;
import io.github.abdurazaaqmohammed.feature.apk.ExtractedApksIndex;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;
import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;

/**
 * AppRecyclerViewAdapter dialog migration (Wave C): the remaining raw
 * `MaterialAlertDialogBuilder` site (extracted-versions popup) now
 * builds via `BaseDialog.builder` with builder-context widget
 * construction, create + keepButtonsHorizontal, and shared app-font
 * chrome (row title/subtitle labels applied explicitly). Driven leg
 * on the real APKExtractor host: a seeded extracted-version index
 * shows the versions dialog for a probe app and Close dismisses it.
 */
@SdkSuppress(minSdkVersion = 29)
public class AppRecyclerViewAdapterDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private APKExtractorActivity host;
    private File probeApk;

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
        host = (APKExtractorActivity) instrumentation.startActivitySync(
                new Intent(context, APKExtractorActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.getLifecycle().getCurrentState()
                        .isAtLeast(Lifecycle.State.RESUMED),
                "Extractor activity resumed");
        probeApk = new File(context.getCacheDir(), "ProbeApp_1.0.apk");
        Files.write(probeApk.toPath(), "probe".getBytes(StandardCharsets.UTF_8));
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
        if (probeApk != null) probeApk.delete();
    }

    @Test public void versionsPopupShowsAndCloses() throws Exception {
        AppInfo probe = new AppInfo(probeApk.getAbsolutePath(), "ProbeApp", null,
                "com.probe.app", true, false, "", "", 1, "1.0");
        AppRecyclerViewAdapter adapter = new AppRecyclerViewAdapter(host, new ArrayList<>());
        Map<String, List<ExtractedApksIndex.Entry>> index = new HashMap<>();
        index.put(ExtractedApksIndex.normalizeKey("ProbeApp"),
                new ArrayList<>(Collections.singletonList(new ExtractedApksIndex.Entry(probeApk, "1.0"))));
        instrumentation.runOnMainSync(() -> adapter.setExtractedIndex(index));
        Method show = AppRecyclerViewAdapter.class.getDeclaredMethod("showVersionsPopup", AppInfo.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(adapter, probe);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String title = context.getString(R.string.extracted_versions) + " - ProbeApp";
        View dialog = pollByTitle(title, 15_000);
        assertNotNull("Versions popup shown", dialog);
        assertNotNull("Row file name present", findText(dialog, "ProbeApp_1.0.apk"));
        View close = dialog.findViewById(android.R.id.button1);
        assertNotNull("Close button present", close);
        instrumentation.runOnMainSync(close::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private TextView findText(View root, String text) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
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
