package io.github.abdurazaaqmohammed.ui.apk;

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
import android.widget.CheckBox;
import android.widget.EditText;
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
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort;

/**
 * ArscEditorPlusActivity dialog cluster migration (Wave E): every raw
 * `MaterialAlertDialogBuilder` site (strings filter/replace with
 * retained in-dialog bad-regex validation, stage edit, unsaved-exit
 * confirm, entry preview/edit/translate, add-entry prompt,
 * delete-type and batch-remove confirms, batch-export name prompt)
 * now builds via `BaseDialog.builder` with builder-context widget
 * construction, `DialogUtil.showStyled` / create +
 * keepButtonsHorizontal, and shared app-font chrome. Driven legs on
 * the real loaded editor: the strings-filter dialog stays open on a
 * bad regex through its retained validation (then Clear dismisses),
 * the entry preview routes its Edit action into the migrated edit
 * dialog, the stage and add-entry prompts show and cancel, the
 * delete-type confirm shows and cancels, and Discard on the
 * unsaved-exit confirm finishes. The translate/replace/batch legs
 * share the same migrated construction and are covered by their
 * show paths in the feedback guard class. The main/folder/config
 * overflow menus now show via `PopupMenus` (Backup, Add-entry and
 * Copy-config items routed through the migrated popups).
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscEditorPlusDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File probeArsc;
    private ArscEditorPlusActivity host;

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
        probeArsc = extractRealArsc();
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (ArscEditorPlusActivity) instrumentation.startActivitySync(
                new Intent(context, ArscEditorPlusActivity.class)
                        .putExtra("path", probeArsc.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost(context.getString(R.string.arsc_editor_plus)) != null,
                "Arsc editor plus UI built");
        // ArscData loads asynchronously after the chrome builds; the
        // dialog legs need the parsed model, not just the shell.
        pollUntil(() -> host.data != null && !host.data.stringEntries("").isEmpty(),
                "Arsc data loaded");
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
        }
        instrumentation.waitForIdleSync();
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (probeArsc != null) {
            new File(probeArsc.getPath() + ".bak").delete();
            probeArsc.delete();
        }
    }

    @Test public void stringsFilterStaysOpenOnBadRegex() throws Exception {
        Method plusShow = ArscEditorPlusActivity.class.getDeclaredMethod("showStringsFilterDialog");
        plusShow.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                plusShow.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.filter_strings), 15_000);
        assertNotNull("Strings filter dialog shown", dialog);
        CheckBox regex = findCheckBox(dialog, context.getString(R.string.regex));
        assertNotNull("Regex toggle present", regex);
        EditText input = all(dialog, EditText.class).stream().findFirst().orElse(null);
        assertNotNull("Filter field present", input);
        instrumentation.runOnMainSync(() -> {
            regex.setChecked(true);
            input.setText("[");
        });
        View apply = dialog.findViewById(android.R.id.button1);
        assertNotNull("Apply button present", apply);
        assertButton48(apply);
        instrumentation.runOnMainSync(apply::performClick);
        Thread.sleep(600);
        assertTrue("Dialog stays open on bad regex (retained contract)",
                dialog.isAttachedToWindow());
        View clear = dialog.findViewById(android.R.id.button2);
        assertNotNull("Clear button present", clear);
        instrumentation.runOnMainSync(clear::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void entryPreviewRoutesToEditDialog() throws Exception {
        Object[] fixture = firstStringEntry();
        assertNotNull("String entry fixture present", fixture[0]);
        com.reandroid.arsc.model.ResourceEntry re =
                (com.reandroid.arsc.model.ResourceEntry) fixture[1];
        Method show = ArscEditorPlusActivity.class.getDeclaredMethod(
                "showEntryDialog", com.reandroid.arsc.model.ResourceEntry.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host, re);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String editLabel = context.getString(R.string.edit);
        View dialog = pollWindows(() -> findWindowWithButton(editLabel), "Entry preview shown");
        View editButton = dialog.findViewById(android.R.id.button1);
        assertNotNull("Edit button present", editButton);
        instrumentation.runOnMainSync(editButton::performClick);
        awaitDetached(dialog);
        View editDialog = pollByTitle(
                context.getString(R.string.edit_X, re.getName()), 15_000);
        assertNotNull("Edit dialog shown", editDialog);
        View cancel = editDialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(editDialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void stageAndAddEntryPromptsShowAndCancel() throws Exception {
        Object[] fixture = firstStringEntry();
        assertNotNull("String entry fixture present", fixture[0]);
        com.reandroid.arsc.model.ResourceEntry re =
                (com.reandroid.arsc.model.ResourceEntry) fixture[1];
        Method stage = ArscEditorPlusActivity.class.getDeclaredMethod(
                "showStageDialog", com.reandroid.arsc.model.ResourceEntry.class);
        stage.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                stage.invoke(host, re);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View stageDialog = pollByTitle(re.getName(), 15_000);
        assertNotNull("Stage dialog shown", stageDialog);
        View stageCancel = stageDialog.findViewById(android.R.id.button2);
        assertNotNull("Stage cancel present", stageCancel);
        instrumentation.runOnMainSync(stageCancel::performClick);
        awaitDetached(stageDialog);

        Method add = ArscEditorPlusActivity.class.getDeclaredMethod(
                "promptAddEntry", String.class, String.class);
        add.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                add.invoke(host, "probe.pkg", "string");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View addDialog = pollByTitle(context.getString(R.string.add_to_x, "string"), 15_000);
        assertNotNull("Add-entry dialog shown", addDialog);
        View addCancel = addDialog.findViewById(android.R.id.button2);
        assertNotNull("Add cancel present", addCancel);
        instrumentation.runOnMainSync(addCancel::performClick);
        awaitDetached(addDialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void deleteTypeConfirmShowsAndCancels() throws Exception {
        Method confirm = ArscEditorPlusActivity.class.getDeclaredMethod(
                "confirmDeleteType", String.class, String.class);
        confirm.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                confirm.invoke(host, "probe.pkg", "string");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.deletex, "string"), 15_000);
        assertNotNull("Delete-type confirm shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void confirmExitDiscardFinishes() throws Exception {
        host.dirty = true;
        Method confirm = ArscEditorPlusActivity.class.getDeclaredMethod(
                "confirmExit", boolean.class);
        confirm.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                confirm.invoke(host, false);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.unsaved_changes), 15_000);
        assertNotNull("Unsaved-exit dialog shown", dialog);
        assertNotNull("Save button present", dialog.findViewById(android.R.id.button1));
        View discard = dialog.findViewById(android.R.id.button2);
        assertNotNull("Discard button present", discard);
        assertNotNull("Minimize button present", dialog.findViewById(android.R.id.button3));
        instrumentation.runOnMainSync(discard::performClick);
        pollUntil(host::isFinishing, "Discard finishes the editor");
    }

    @Test public void mainMenuPopupRoutesBackup() throws Exception {
        Method showMenu = ArscEditorPlusActivity.class.getDeclaredMethod("showMainMenu");
        showMenu.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                showMenu.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String backup = context.getString(R.string.backup);
        View popup = pollWindows(() -> findPopupRoot(backup), "Main menu popup shown");
        clickPopupItem(popup, backup);
        awaitDetached(popup);
        assertTrue("Activity still alive after backupNow", !host.isDestroyed());
    }

    @Test public void folderMenuPopupRoutesAddIntoPrompt() throws Exception {
        ArscDataPort.Node typeNode = firstTypeNode();
        assertNotNull("Type node fixture present", typeNode);
        // Reflection kept: showFolderMenu is private; the toolbar folder
        // route is not exposed as visible state without a driven tree tap.
        Method show = ArscEditorPlusActivity.class.getDeclaredMethod(
                "showFolderMenu", ArscDataPort.Node.class, View.class);
        show.setAccessible(true);
        View anchor = toolbarAnchor();
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host, typeNode, anchor);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String add = context.getString(R.string.add);
        View popup = pollWindows(() -> findPopupRoot(add), "Folder menu popup shown");
        clickPopupItem(popup, add);
        awaitDetached(popup);
        String type = typeNode.key.split("/")[1];
        View dialog = pollByTitle(context.getString(R.string.add_to_x, type), 15_000);
        assertNotNull("Add-entry dialog routed from folder popup", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void configMenuPopupRoutesCopyIntoPrompt() throws Exception {
        ArscDataPort.Node cfgNode = firstConfigNode();
        assertNotNull("Config node fixture present", cfgNode);
        com.reandroid.arsc.chunk.TypeBlock tb =
                (com.reandroid.arsc.chunk.TypeBlock) cfgNode.tag;
        // Reflection kept: showConfigMenu is private; the config-row route
        // is not exposed as visible state without a driven tree tap.
        Method show = ArscEditorPlusActivity.class.getDeclaredMethod(
                "showConfigMenu", ArscDataPort.Node.class,
                com.reandroid.arsc.chunk.TypeBlock.class, View.class);
        show.setAccessible(true);
        View anchor = toolbarAnchor();
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host, cfgNode, tb, anchor);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String copy = context.getString(R.string.copy_config);
        View popup = pollWindows(() -> findPopupRoot(copy), "Config menu popup shown");
        clickPopupItem(popup, copy);
        awaitDetached(popup);
        View dialog = pollByTitle(copy + ": "
                + ServiceLocator.get().arscDataLoader().configLabel(tb), 15_000);
        assertNotNull("Copy-config prompt routed from config popup", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private ArscDataPort.Node firstTypeNode() {
        for (ArscDataPort.Node root : host.data.buildTree()) {
            for (ArscDataPort.Node child : root.children) {
                if (child.dir
                        && !(child.tag instanceof com.reandroid.arsc.chunk.TypeBlock)) {
                    return child;
                }
            }
        }
        return null;
    }

    private ArscDataPort.Node firstConfigNode() {
        for (ArscDataPort.Node root : host.data.buildTree()) {
            for (ArscDataPort.Node type : root.children) {
                for (ArscDataPort.Node cfg : type.children) {
                    if (cfg.tag instanceof com.reandroid.arsc.chunk.TypeBlock) return cfg;
                }
            }
        }
        return null;
    }

    private View toolbarAnchor() throws Exception {
        java.lang.reflect.Field field =
                ArscEditorPlusActivity.class.getDeclaredField("toolbar");
        field.setAccessible(true);
        View toolbar = (View) field.get(host);
        assertNotNull("Toolbar anchor present", toolbar);
        return toolbar;
    }

    private View findPopupRoot(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                    || root == host.getWindow().peekDecorView()) continue;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null
                        && text.contentEquals(candidate.getText())) return root;
            }
        }
        return null;
    }

    private void clickPopupItem(View popup, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            for (TextView candidate : all(popup, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    View row = candidate;
                    while (row.getParent() instanceof View parent
                            && !(parent instanceof android.widget.ListView)) {
                        row = parent;
                    }
                    android.widget.ListView list = (android.widget.ListView) row.getParent();
                    int index = list.indexOfChild(row);
                    assertTrue("Popup item click handled: " + text,
                            list.performItemClick(row, index,
                                    list.getAdapter().getItemId(index)));
                    return;
                }
            }
            throw new AssertionError("Popup item not found: " + text);
        });
        instrumentation.waitForIdleSync();
    }

    private Object[] firstStringEntry() {
        for (com.reandroid.arsc.model.ResourceEntry re : host.data.stringEntries("")) {
            com.reandroid.arsc.value.Entry e = host.data.defaultEntry(re);
            if (e != null && !e.isNull()) return new Object[]{e, re};
        }
        return new Object[]{null, null};
    }

    private CheckBox findCheckBox(View root, String label) {
        for (CheckBox candidate : all(root, CheckBox.class)) {
            if (candidate.getText() != null && label.contentEquals(candidate.getText())) {
                return candidate;
            }
        }
        return null;
    }

    private void assertButton48(View button) throws Exception {
        int min = Math.round(48 * host.getResources().getDisplayMetrics().density);
        pollUntil(() -> button.getHeight() >= min, "Button keeps 48dp target");
    }

    private View pollWindows(java.util.function.Supplier<View> finder, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        View found = finder.get();
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(200);
            found = finder.get();
        }
        assertNotNull(what, found);
        return found;
    }

    private View findWindowWithButton(String label) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || root == host.getWindow().peekDecorView()) continue;
            View button = root.findViewById(android.R.id.button1);
            if (button instanceof TextView text && label.contentEquals(text.getText())) {
                return root;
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

    private TextView findTextInHost(String text) {
        View decor = host.getWindow().getDecorView();
        for (TextView candidate : all(decor, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
            }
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

    private File extractRealArsc() throws Exception {
        File out = File.createTempFile("probe-resources-", ".arsc", context.getFilesDir());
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
