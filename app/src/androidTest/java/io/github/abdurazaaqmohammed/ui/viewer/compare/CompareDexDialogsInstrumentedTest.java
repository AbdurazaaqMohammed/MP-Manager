package io.github.abdurazaaqmohammed.ui.viewer.compare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.ParcelFileDescriptor;
import android.view.LayoutInflater;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.github.difflib.text.DiffRow;
import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareDexActivity;

/**
 * CompareDexActivity dialog migration (Wave E): the remaining raw
 * `MaterialAlertDialogBuilder` site (selectable diff-text viewer)
 * now builds via `BaseDialog.builder` with builder-context widget
 * construction and shared app-font chrome after its existing
 * keepButtonsHorizontal pass; the monospace diff body and its
 * select-all/copy contracts are preserved. Driven leg on the real
 * loaded comparator: a seeded diff line shows in the migrated
 * viewer and Close dismisses it. The class-list summary label
 * resolves the `colorOnSurfaceVariant` token.
 */
@SdkSuppress(minSdkVersion = 29)
public class CompareDexDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private final List<Activity> launched = new ArrayList<>();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File leftDex;
    private File rightDex;
    private CompareDexActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so the activity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        leftDex = extractClassesDex("left.dex");
        rightDex = extractClassesDex("right.dex");
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = launch(CompareDexActivity.intent(context, List.of(leftDex), List.of(rightDex)));
        pollUntil(() -> fieldValue("searchInput") != null, "Compare UI built");
    }

    @After public void tearDown() throws Exception {
        for (Activity activity : launched) {
            if (activity != null && !activity.isDestroyed()) {
                instrumentation.runOnMainSync(activity::finish);
            }
        }
        launched.clear();
        instrumentation.waitForIdleSync();
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (leftDex != null) leftDex.delete();
        if (rightDex != null) rightDex.delete();
    }

    @Test public void unifiedRowLabelsUseThemeTokens() throws Exception {
        instrumentation.runOnMainSync(() -> {
            int variant = MaterialColors.getColor(host,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
            int onSurface = MaterialColors.getColor(host,
                    com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
            View row = LayoutInflater.from(host).inflate(R.layout.item_dex_diff_unified, null);
            TextView numOld = row.findViewById(R.id.unified_num_old);
            assertNotNull("Old line number present", numOld);
            assertEquals("Line number uses colorOnSurfaceVariant token",
                    variant, numOld.getCurrentTextColor());
            TextView textOld = row.findViewById(R.id.unified_text_old);
            assertNotNull("Old text present", textOld);
            assertEquals("Diff text uses colorOnSurface token",
                    onSurface, textOld.getCurrentTextColor());
            TextView numNew = row.findViewById(R.id.unified_num_new);
            assertNotNull("New line number present", numNew);
            assertEquals("Line number uses colorOnSurfaceVariant token",
                    variant, numNew.getCurrentTextColor());
            TextView textNew = row.findViewById(R.id.unified_text_new);
            assertNotNull("New text present", textNew);
            assertEquals("Diff text uses colorOnSurface token",
                    onSurface, textNew.getCurrentTextColor());
        });
    }

    @Test public void summaryLabelUsesOnSurfaceVariantToken() throws Exception {
        instrumentation.runOnMainSync(() -> {
            TextView summary = host.findViewById(R.id.dex_list_summary);
            assertNotNull("Dex summary present", summary);
            assertEquals("Summary uses colorOnSurfaceVariant token",
                    MaterialColors.getColor(host,
                            com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                    summary.getCurrentTextColor());
        });
    }

    @Test public void selectableDiffDialogShowsAndCloses() throws Exception {
        seedDiffLine();
        Method show = CompareDexActivity.class.getDeclaredMethod("showSelectableDiffDialog");
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.select_copy_text), 15_000);
        assertNotNull("Selectable diff dialog shown", dialog);
        assertNotNull("Copy button present", dialog.findViewById(android.R.id.button1));
        assertNotNull("Select-all button present", dialog.findViewById(android.R.id.button3));
        View close = dialog.findViewById(android.R.id.button2);
        assertNotNull("Close button present", close);
        instrumentation.runOnMainSync(close::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private void seedDiffLine() throws Exception {
        Class<?> diffLineClass = Class.forName(
                "io.github.abdurazaaqmohammed.domain.compare.core.LineDiff");
        Constructor<?> ctor = diffLineClass.getDeclaredConstructor(
                DiffRow.Tag.class, String.class, String.class, int.class, int.class);
        ctor.setAccessible(true);
        Object line = ctor.newInstance(DiffRow.Tag.INSERT, "", "+ probe line", 0, 1);
        instrumentation.runOnMainSync(() -> {
            try {
                Field field = CompareDexActivity.class.getDeclaredField("diffLines");
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                List<Object> lines = (List<Object>) field.get(host);
                lines.clear();
                lines.add(line);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private CompareDexActivity launch(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        CompareDexActivity launchedActivity =
                (CompareDexActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        launched.add(launchedActivity);
        return launchedActivity;
    }

    private File extractClassesDex(String name) throws Exception {
        File out = new File(context.getCacheDir(), name);
        try (ZipFile zip = new ZipFile(new File(context.getApplicationInfo().sourceDir))) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if ("classes.dex".equals(entry.getName())) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, out.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    return out;
                }
            }
        }
        throw new AssertionError("classes.dex not found in the test APK");
    }

    @SuppressWarnings("unchecked")
    private <T> T fieldValue(String name) {
        try {
            Field field = CompareDexActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(host);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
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
