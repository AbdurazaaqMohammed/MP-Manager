package io.github.abdurazaaqmohammed.ui.editor.arsc;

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
import io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTranslationActivity;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine;

/**
 * ArscTranslationActivity dialog cluster migration (Wave E): every raw
 * `MaterialAlertDialogBuilder` site (generate-dictionary multi-choice,
 * direction/source pickers, add-language package picker and prompt,
 * unsaved-exit confirm) now builds via `BaseDialog.builder` with
 * builder-context construction where a custom view exists,
 * `DialogUtil.showHorizontal` / create + keepButtonsHorizontal, and
 * shared app-font chrome. The four in-dialog validation sites keep
 * their retained dialog-window `Extensions` feedback per the
 * TranslationMode precedent. Driven legs on the real loaded editor:
 * the generate-dictionary and add-language dialogs stay open on
 * empty validation (retained contract), the direction picker shows
 * and cancels, and Discard on the unsaved-exit confirm finishes.
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscTranslationDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private final List<Activity> launched = new ArrayList<>();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File arscFixture;
    private ArscTranslationActivity host;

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
        arscFixture = extractArsc();
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = launch(new Intent(context, ArscTranslationActivity.class)
                .putExtra("path", arscFixture.getAbsolutePath()));
        pollUntil(() -> host.getWindow() != null
                        && host.getWindow().peekDecorView() != null,
                "Translation UI built");
        // loadArsc runs behind a ProgressManager on the io executor; the
        // dialog legs need the parsed model and its config list.
        pollUntil(() -> fieldValue(host, "data") != null, "Arsc loaded");
        pollUntil(() -> {
            Object configs = fieldValue(host, "configs");
            return configs instanceof List<?> list && !list.isEmpty();
        }, "Configs loaded");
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
        if (arscFixture != null) arscFixture.delete();
    }

    @Test public void generateDictionaryStaysOpenOnEmptySelection() throws Exception {
        Method show = ArscTranslationActivity.class.getDeclaredMethod("showGenerateDictionaryDialog");
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> invoke(show));
        View dialog = pollByTitle(context.getString(R.string.arsc_generate_dictionary), 15_000);
        assertNotNull("Generate-dictionary dialog shown", dialog);
        View ok = dialog.findViewById(android.R.id.button1);
        assertNotNull("OK button present", ok);
        assertNotNull("Format toggle present", dialog.findViewById(android.R.id.button3));
        instrumentation.runOnMainSync(ok::performClick);
        Thread.sleep(600);
        assertTrue("Dialog stays open on empty selection (retained contract)",
                dialog.isAttachedToWindow());
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void directionPickerShowsAndCancels() throws Exception {
        List<ArscTranslationEngine.ConfigEntry> selected = new ArrayList<>();
        selected.add(new ArscTranslationEngine.ConfigEntry(
                "probe.pkg", "", "[DEFAULT]", "probe.pkg", 0, 0));
        selected.add(new ArscTranslationEngine.ConfigEntry(
                "probe.pkg", "-ar", "ar", "probe.pkg", 0, 0));
        Method resolve = ArscTranslationActivity.class.getDeclaredMethod(
                "resolveSourceAndGenerate", List.class, String.class);
        resolve.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                resolve.invoke(host, selected, ArscTranslationEngine.FORMAT_MTD);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.arsc_generate_dict_direction), 15_000);
        assertNotNull("Direction picker shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void addLanguageStaysOpenOnEmptyInput() throws Exception {
        Method prompt = ArscTranslationActivity.class.getDeclaredMethod(
                "promptAddLanguageForPackage", String.class);
        prompt.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                prompt.invoke(host, new Object[]{null});
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.arsc_add_language), 15_000);
        assertNotNull("Add-language dialog shown", dialog);
        View ok = dialog.findViewById(android.R.id.button1);
        assertNotNull("OK button present", ok);
        instrumentation.runOnMainSync(ok::performClick);
        Thread.sleep(600);
        assertTrue("Dialog stays open on empty language (retained contract)",
                dialog.isAttachedToWindow());
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void confirmExitDiscardFinishes() throws Exception {
        Field dirty = ArscTranslationActivity.class.getDeclaredField("dirty");
        dirty.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                dirty.setBoolean(host, true);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Method confirm = ArscTranslationActivity.class.getDeclaredMethod("confirmExit");
        confirm.setAccessible(true);
        instrumentation.runOnMainSync(() -> invoke(confirm));
        View dialog = pollByTitle(context.getString(R.string.unsaved_changes), 15_000);
        assertNotNull("Unsaved-exit dialog shown", dialog);
        assertNotNull("Save button present", dialog.findViewById(android.R.id.button1));
        View discard = dialog.findViewById(android.R.id.button2);
        assertNotNull("Discard button present", discard);
        assertNotNull("Cancel button present", dialog.findViewById(android.R.id.button3));
        instrumentation.runOnMainSync(discard::performClick);
        pollUntil(host::isFinishing, "Discard finishes the editor");
    }

    private void invoke(Method method) {
        try {
            method.invoke(host);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private Object fieldValue(Object owner, String name) {
        try {
            Field field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private ArscTranslationActivity launch(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        ArscTranslationActivity launchedActivity =
                (ArscTranslationActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        launched.add(launchedActivity);
        return launchedActivity;
    }

    private File extractArsc() throws Exception {
        File out = new File(context.getCacheDir(), "probe-resources.arsc");
        try (ZipFile zip = new ZipFile(new File(context.getApplicationInfo().sourceDir))) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if ("resources.arsc".equals(entry.getName())) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, out.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    return out;
                }
            }
        }
        throw new AssertionError("resources.arsc not found in the test APK");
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
