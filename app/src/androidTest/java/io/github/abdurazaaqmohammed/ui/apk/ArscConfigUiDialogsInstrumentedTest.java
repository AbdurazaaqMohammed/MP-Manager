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
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;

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
import java.util.Iterator;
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
 * ArscConfigUi migration (Wave E): the three raw
 * `MaterialAlertDialogBuilder` sites (delete-config confirm,
 * copy/rename qualifier prompt, merge-collision confirm) now build
 * via `BaseDialog.builder` with builder-context construction,
 * `DialogUtil.showStyled` / create + focus-on-show +
 * keepButtonsHorizontal, and shared app-font chrome; the config-row
 * action menu now shows via `PopupMenus` instead of a raw
 * `PopupMenu`. Driven legs on the real loaded editor: delete confirm
 * shows/cancels, copy and rename prompts show/cancel, the
 * merge-collision confirm shows/cancels, and the themed popup opens
 * from a real anchor with its Copy action routing into the migrated
 * prompt (then cancelled). Destructive actions are never confirmed.
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscConfigUiDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File probeArsc;
    private ArscEditorActivity host;
    private TypeBlock block;
    private String label;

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
        host = (ArscEditorActivity) instrumentation.startActivitySync(
                new Intent(context, ArscEditorActivity.class)
                        .putExtra("path", probeArsc.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost(context.getString(R.string.arsc_editor)) != null,
                "Arsc editor UI built");
        pollUntil(() -> host.data != null && !host.data.stringEntries("").isEmpty(),
                "Arsc data loaded");
        block = firstTypeBlock(host.data);
        assertNotNull("Type block fixture available", block);
        label = ServiceLocator.get().arscDataLoader().configLabel(block);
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
        if (probeArsc != null) probeArsc.delete();
    }

    @Test public void deleteConfirmShowsAndCancels() throws Exception {
        instrumentation.runOnMainSync(() ->
                ArscConfigUi.confirmDeleteConfig(host, host.data, block, null));
        View dialog = pollByTitle(context.getString(R.string.deletex, label), 15_000);
        assertNotNull("Delete-config confirm shown", dialog);
        assertNotNull("Delete button present", dialog.findViewById(android.R.id.button1));
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void copyAndRenamePromptsShowAndCancel() throws Exception {
        instrumentation.runOnMainSync(() ->
                ArscConfigUi.promptCopyConfig(host, host.data, block, null));
        View copy = pollByTitle(context.getString(R.string.copy_config) + ": " + label, 15_000);
        assertNotNull("Copy-config prompt shown", copy);
        View copyCancel = copy.findViewById(android.R.id.button2);
        assertNotNull("Copy cancel present", copyCancel);
        instrumentation.runOnMainSync(copyCancel::performClick);
        awaitDetached(copy);

        instrumentation.runOnMainSync(() ->
                ArscConfigUi.promptRenameConfig(host, host.data, block, null));
        View rename = pollByTitle(context.getString(R.string.rename_config) + ": " + label, 15_000);
        assertNotNull("Rename-config prompt shown", rename);
        View renameCancel = rename.findViewById(android.R.id.button2);
        assertNotNull("Rename cancel present", renameCancel);
        instrumentation.runOnMainSync(renameCancel::performClick);
        awaitDetached(rename);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void mergeCollisionShowsAndCancels() throws Exception {
        // Reflection kept: confirmMergeCollision is private and the merge
        // path needs a real EXISTS result; no visible-state route exists.
        Method merge = ArscConfigUi.class.getDeclaredMethod(
                "confirmMergeCollision", Activity.class, ArscDataPort.class, TypeBlock.class,
                String.class, String.class, boolean.class, Runnable.class);
        merge.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                merge.invoke(null, host, host.data, block, "-ar", label, true, null);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(label, 15_000);
        assertNotNull("Merge-collision confirm shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void configMenuRoutesCopyIntoPrompt() throws Exception {
        View anchor = first(host.getWindow().getDecorView(), MaterialToolbar.class);
        assertNotNull("Anchor view present", anchor);
        instrumentation.runOnMainSync(() ->
                ArscConfigUi.showSimpleConfigMenu(host, host.data, block, anchor, null));
        View popupRoot = pollWindows(() -> findPopupRoot(context.getString(android.R.string.copy)),
                "Config popup shown");
        clickPopupItem(popupRoot, context.getString(android.R.string.copy));
        View prompt = pollByTitle(context.getString(R.string.copy_config) + ": " + label, 15_000);
        assertNotNull("Copy prompt routed from popup", prompt);
        View cancel = prompt.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(prompt);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private static TypeBlock firstTypeBlock(ArscDataPort data) {
        for (PackageBlock pkg : data.packages()) {
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                Iterator<TypeBlock> blocks = spec.getTypeBlocks();
                while (blocks.hasNext()) {
                    TypeBlock block = blocks.next();
                    if (block != null) return block;
                }
            }
        }
        return null;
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
            StringBuilder seen = new StringBuilder();
            for (TextView candidate : all(popup, TextView.class)) {
                seen.append('[').append(candidate.getText()).append(']');
            }
            throw new AssertionError("Popup item not found: " + text + " seen=" + seen);
        });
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

    private File extractRealArsc() throws Exception {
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
