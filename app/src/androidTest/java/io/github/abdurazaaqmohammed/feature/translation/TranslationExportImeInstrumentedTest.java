package io.github.abdurazaaqmohammed.feature.translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerSupport;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity;

public class TranslationExportImeInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();
    private final UiDevice device = UiDevice.getInstance(instrumentation);
    private TranslationModeActivity host;
    private AlertDialog export;
    private int originalBarTop;
    private String savedHardwareKeyboardIme;

    @Before public void prepareKeyboard() throws Exception {
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        savedHardwareKeyboardIme = device.executeShellCommand(
                "settings get secure show_ime_with_hard_keyboard").trim();
        if (!"1".equals(savedHardwareKeyboardIme)) {
            device.executeShellCommand("settings put secure show_ime_with_hard_keyboard 1");
        }
    }

    @After public void restoreKeyboard() throws Exception {
        if (savedHardwareKeyboardIme == null) return;
        device.executeShellCommand("null".equals(savedHardwareKeyboardIme)
                ? "settings delete secure show_ime_with_hard_keyboard"
                : "settings put secure show_ime_with_hard_keyboard " + savedHardwareKeyboardIme);
    }

    @Test public void exportAndFolderPickerStayUsableAboveKeyboard() throws Exception {
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        SharedPreferences hints = context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, 0);
        String hint = EditorLongPressHints.prefKey("translation_mode");
        boolean hadHint = hints.contains(hint);
        boolean oldHint = hints.getBoolean(hint, false);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String pickerKey = FilePickerSupport.resolveLastPathPreferenceKey("last_entries_export_dir");
        String oldPath = prefs.getString(pickerKey, null);
        SharedPreferences translation = context.getSharedPreferences("translation_prefs", 0);
        String oldExport = translation.getString("last_entries_export_dir", null);
        File root = new File(context.getCacheDir(), "ime-" + SystemClock.uptimeMillis());
        File fixture = new File(root, "strings.json");
        File[] folders = new File[8];
        assertTrue(root.mkdir());
        try {
            for (int i = 0; i < folders.length; i++) {
                folders[i] = new File(root, "Folder-" + i);
                assertTrue(folders[i].mkdir());
            }
            try (FileOutputStream out = new FileOutputStream(fixture)) {
                out.write("{\"greeting\":\"Welcome to the application\"}".getBytes(StandardCharsets.UTF_8));
            }
            hints.edit().putBoolean(hint, true).apply();
            prefs.edit().putString(pickerKey, root.getAbsolutePath()).apply();
            launchExport(fixture);
            checkExport();
            checkPicker(root);
            checkRecreation();
        } finally {
            onMain(() -> {
                if (export != null) export.dismiss();
                if (host != null) host.finish();
            });
            instrumentation.waitForIdleSync();
            prefs.edit().putString(pickerKey, oldPath).apply();
            translation.edit().putString("last_entries_export_dir", oldExport).apply();
            if (hadHint) hints.edit().putBoolean(hint, oldHint).apply();
            else hints.edit().remove(hint).apply();
            fixture.delete();
            for (File folder : folders) if (folder != null) folder.delete();
            root.delete();
        }
    }

    private void onMain(Runnable action) {
        FutureTask<Void> task = new FutureTask<>(action, null);
        instrumentation.runOnMainSync(task);
        try {
            task.get();
        } catch (ExecutionException e) {
            throw new AssertionError(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private void launchExport(File fixture) {
        host = (TranslationModeActivity) instrumentation.startActivitySync(new Intent(context,
                TranslationModeActivity.class)
                .putExtra(TranslationModeActivity.EXTRA_JSON_FILE, fixture.getAbsolutePath())
                .putExtra(TranslationModeActivity.EXTRA_JSON_TITLE, "Fixture")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        find(By.text("0/1"));
        onMain(() -> {
            originalBarTop = barTop();
            try {
                Method getter = TranslationModeActivity.class.getDeclaredMethod("entriesHelper");
                getter.setAccessible(true);
                Object helper = getter.invoke(host);
                Method show = helper.getClass().getDeclaredMethod("showExportDialog");
                show.setAccessible(true);
                show.invoke(helper);
                Field active = helper.getClass().getDeclaredField("activeExportDialog");
                active.setAccessible(true);
                export = (AlertDialog) active.get(helper);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        device.waitForIdle();
    }

    private void checkExport() throws Exception {
        String longPath = "/storage/emulated/0/MP Manager/Translations/Project/strings-en.mtd";
        onMain(() -> {
            EditText field = editor(export.findViewById(R.id.entries_export_path_host));
            assertNotNull(field);
            field.setText(longPath);
        });
        reveal(R.id.entries_export_path_host);
        find(By.clazz(EditText.class).pkg(context.getPackageName())).click();
        int keyboard = keyboardTop();
        screenshot("export-path");
        onMain(() -> {
            EditText path = editor(export.findViewById(R.id.entries_export_path_host));
            assertEquals(longPath, path.getText().toString());
            assertTrue("Save path must wrap", path.getLineCount() > 1);
            assertEquals(0, path.getScrollX());
            for (int i = 0; i < path.getLineCount(); i++) {
                assertEquals(0, path.getLayout().getEllipsisCount(i));
            }
            assertVisible(path, keyboard);
        });
        for (int id : new int[]{R.id.entries_export_mtd, R.id.entries_export_json,
                R.id.entries_export_csv, R.id.entries_export_txt, R.id.entries_export_include_host,
                R.id.entries_export_folder_host}) {
            reveal(id);
            int top = keyboardTop();
            onMain(() -> assertVisible(export.findViewById(id), top));
            if (id == R.id.entries_export_mtd) screenshot("export-formats");
        }
        screenshot("export-folder-button");
        find(By.text(host.getString(R.string.translation_export_choose_folder))).click();
    }

    private void checkPicker(File root) throws Exception {
        BySelector folder = By.text(Pattern.compile("Folder-[0-7]"));
        find(folder);
        find(By.res(context.getPackageName(), "file_picker_search")).click();
        int keyboard = keyboardTop();
        screenshot("folder-filter");
        Rect list = find(By.res(context.getPackageName(), "file_picker_list")).getVisibleBounds();
        assertTrue("List must fit above IME: " + list, list.bottom <= keyboard);
        assertTrue("List must fit at least two rows: " + list, list.height() >= dp(96));
        UiObject2 child = find(folder);
        Rect row = child.getVisibleBounds();
        assertTrue("Folder name must be visible: " + row, list.contains(row) && row.height() >= dp(12));
        String name = child.getText();
        child.click();
        find(By.text(host.getString(R.string.select))).click();
        find(By.text(host.getString(R.string.translation_export_choose_folder)));
        onMain(() -> {
            EditText path = editor(export.findViewById(R.id.entries_export_path_host));
            assertEquals(new File(root, name), new File(path.getText().toString()).getParentFile());
        });
    }

    private void reveal(int id) {
        onMain(() -> {
            View view = export.findViewById(id);
            view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()), true);
        });
        device.waitForIdle();
    }

    private void checkRecreation() {
        String[] draft = new String[1];
        onMain(() -> draft[0] = editor(export.findViewById(R.id.entries_export_path_host)).getText().toString());
        TranslationModeActivity previous = host;
        onMain(previous::recreate);
        export = null;
        long deadline = SystemClock.uptimeMillis() + 15000;
        do {
            instrumentation.waitForIdleSync();
            onMain(() -> {
                for (android.app.Activity activity : ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED)) {
                    if (activity != previous && activity instanceof TranslationModeActivity restored) {
                        host = restored;
                        try {
                            Field helper = TranslationModeActivity.class.getDeclaredField("entriesHelper");
                            helper.setAccessible(true);
                            Object entries = helper.get(host);
                            if (entries == null) return;
                            Field active = entries.getClass().getDeclaredField("activeExportDialog");
                            active.setAccessible(true);
                            export = (AlertDialog) active.get(entries);
                        } catch (ReflectiveOperationException e) {
                            throw new AssertionError(e);
                        }
                    }
                }
            });
            if (export != null) break;
            SystemClock.sleep(50);
        } while (SystemClock.uptimeMillis() < deadline);
        assertTrue("Translation host recreated", previous != host);
        assertNotNull("Restored export dialog", export);
        onMain(() -> assertEquals(draft[0], editor(export.findViewById(
                R.id.entries_export_path_host)).getText().toString()));
    }

    private void assertVisible(View view, int keyboard) {
        Rect visible = new Rect();
        assertTrue(view + " must be visible", view.getLocalVisibleRect(visible));
        // TextInputLayout's inner EditText reports its box height in localVisibleRect.
        assertTrue(view + " must not be clipped", visible.height() >= view.getHeight() - 1);
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        assertTrue(view + " overlaps keyboard", location[1] + view.getHeight() <= keyboard);
    }

    private int keyboardTop() {
        long deadline = SystemClock.uptimeMillis() + 8000;
        while (SystemClock.uptimeMillis() < deadline) {
            device.waitForIdle();
            for (AccessibilityWindowInfo window : instrumentation.getUiAutomation().getWindows()) {
                if (window.getType() != AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
                Rect ime = new Rect();
                window.getBoundsInScreen(ime);
                if (ime.height() < dp(100)) continue;
                onMain(() -> {
                    assertEquals("Translation toolbar moved", originalBarTop, barTop(), dp(2));
                    assertTrue("Toolbar above IME: " + ime, barTop() >= ime.top);
                });
                return ime.top;
            }
            SystemClock.sleep(100);
        }
        fail("No soft keyboard. Enable the virtual keyboard on the emulator.");
        return -1;
    }

    private int barTop() {
        int[] location = new int[2];
        host.findViewById(R.id.btn_translate).getLocationOnScreen(location);
        return location[1];
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private UiObject2 find(BySelector selector) {
        UiObject2 result = device.wait(Until.findObject(selector), 15000);
        assertNotNull("Missing " + selector, result);
        return result;
    }

    private static EditText editor(View view) {
        if (view instanceof EditText input) return input;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                EditText input = editor(group.getChildAt(i));
                if (input != null) return input;
            }
        }
        return null;
    }

    private void screenshot(String name) throws Exception {
        if (!Boolean.parseBoolean(InstrumentationRegistry.getArguments().getString("imeScreenshots"))) return;
        Bitmap image = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(image);
        try (FileOutputStream out = context.openFileOutput(name + ".png", Context.MODE_PRIVATE)) {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, out));
        } finally {
            image.recycle();
        }
    }
}
