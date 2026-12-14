package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.checkbox.MaterialCheckBox;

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
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * SplitDialog feedback routing (Wave C): every former
 * {@code Extensions.showMessage} site now routes through {@code MpFeedback}
 * anchored at the host bottom bar, and the four formerly hardcoded English
 * messages are localized resources. Driven through the public MainActivity
 * entry points (too-small guard, real split run) and the package-private
 * merge builder (no-parts-selected guard).
 */
@SdkSuppress(minSdkVersion = 29)
public class SplitFeedbackInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File fixtureDir;
    private MainActivity host;
    private AlertDialog dialog;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so MainActivity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "split-feedback-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        fixtureDir = new File(context.getCacheDir(), "split-feedback");
        if (!fixtureDir.exists() && !fixtureDir.mkdirs()) {
            throw new IllegalStateException("mkdirs");
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        if (dialog != null) {
            AlertDialog open = dialog;
            dialog = null;
            instrumentation.runOnMainSync(open::dismiss);
            instrumentation.waitForIdleSync();
        }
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
        if (fontFile != null) fontFile.delete();
        deleteTree(fixtureDir);
    }

    @Test public void tooSmallFileShowsLocalizedFeedback() throws Exception {
        File tiny = new File(fixtureDir, "tiny.bin");
        Files.writeString(tiny.toPath(), "x".repeat(100), StandardCharsets.UTF_8);

        instrumentation.runOnMainSync(() -> SplitDialog.showSplit(host, tiny));
        pollUntil(() -> findTextInHost(context.getString(R.string.split_too_small)) != null,
                "Too-small feedback shown");
        assertTrue("No split dialog for a too-small file",
                pollByTitle(context.getString(R.string.split_dialog_title), 1) == null);
        assertTrue("Original tiny file untouched", tiny.isFile());
    }

    @Test public void mergeWithNoPartsSelectedShowsFeedback() throws Exception {
        File part1 = new File(fixtureDir, "data.bin.001");
        File part2 = new File(fixtureDir, "data.bin.002");
        Files.writeString(part1.toPath(), "x".repeat(2000), StandardCharsets.UTF_8);
        Files.writeString(part2.toPath(), "y".repeat(2000), StandardCharsets.UTF_8);
        AtomicBoolean confirmed = new AtomicBoolean();
        AtomicReference<AlertDialog> shown = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> shown.set(SplitDialog.showMerge(host,
                List.of(part1, part2), new long[]{part1.length(), part2.length()},
                "data.bin", (parts, outFile, delete) -> confirmed.set(true))));
        dialog = shown.get();
        assertNotNull("Merge dialog shown", dialog);
        pollUntil(() -> dialog.isShowing()
                        && all(dialog.getWindow().getDecorView(), MaterialCheckBox.class).size() >= 3,
                "Merge form rendered");

        instrumentation.runOnMainSync(() -> {
            List<MaterialCheckBox> boxes = all(dialog.getWindow().getDecorView(),
                    MaterialCheckBox.class);
            boxes.get(0).setChecked(false);
            boxes.get(1).setChecked(false);
            assertTrue("Merge click handled",
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        });
        pollUntil(() -> findTextInHost(
                        context.getString(R.string.split_no_parts_selected)) != null,
                "No-parts-selected feedback shown");
        assertFalse("Merge never confirmed with no parts selected", confirmed.get());
        assertFalse("Merged output not created", new File(fixtureDir, "data.bin").exists());
        dialog = null;
    }

    @Test public void splitSuccessShowsFeedbackAndWritesPart() throws Exception {
        // >10MiB so the default 10MB preset yields two parts (the util
        // rejects single-part splits by contract).
        File data = new File(fixtureDir, "data.bin");
        Files.writeString(data.toPath(), "x".repeat(11 * 1024 * 1024), StandardCharsets.UTF_8);

        instrumentation.runOnMainSync(() -> SplitDialog.showSplit(host, data));
        View splitDialog = pollByTitle(context.getString(R.string.split_dialog_title), 30_000);
        assertNotNull("Split dialog shown", splitDialog);
        instrumentation.runOnMainSync(() -> {
            View splitButton = splitDialog.findViewById(android.R.id.button1);
            assertNotNull("Split button present", splitButton);
            assertTrue("Split click handled", splitButton.performClick());
        });

        String expected = context.getString(R.string.split_success, 2);
        pollUntil(() -> findTextInHost(expected) != null,
                "Split success feedback shown: " + expected);
        pollUntil(() -> new File(fixtureDir, "data.bin.001").isFile()
                        && new File(fixtureDir, "data.bin.002").isFile(),
                "Split parts written next to the original");
        assertTrue("Original kept (delete-original off)", data.isFile());
        assertEquals("Original size unchanged", 11L * 1024 * 1024, data.length());
        dialog = null;
    }

    private TextView findTextInHost(String text) {
        View decor = host.getWindow().getDecorView();
        for (TextView candidate : all(decor, TextView.class)) {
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
            if (timeoutMs <= 1) return null;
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
            Thread.sleep(120);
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

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.isDirectory() ? file.listFiles() : null;
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        file.delete();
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
