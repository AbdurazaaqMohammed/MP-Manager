package io.github.abdurazaaqmohammed.ui.editor.arsc;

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
import android.widget.TextView;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;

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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTextActivity;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort;

/**
 * ArscTextActivity dialog cluster migration (Wave E): all three raw
 * `MaterialAlertDialogBuilder` sites (reload discard confirm,
 * unsaved-exit confirm, dirty open-block confirm) now build via
 * `BaseDialog.builder` + `DialogUtil.showStyled` with shared
 * app-font chrome. Driven legs on the real loaded editor: the reload
 * confirm shows from the editor callback with a dirty buffer and
 * cancels; the dirty open-block confirm shows and cancels through its
 * neutral action; and Discard on the unsaved-exit confirm finishes.
 * Save/minimize actions keep their existing apply/park contracts and
 * are not driven here. The ID-preview `PopupWindow` rows now build
 * in the shared popup overlay context with token text color, app
 * font, and 48dp minimum height (helper-driven; the full popup drive
 * needs a selected ID in the editor).
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscTextDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private final List<Activity> launched = new ArrayList<>();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File arscFixture;
    private Intent hostIntent;
    private ArscTextActivity host;
    private TypeBlock block;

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
        // Suppress the post-load long-press hint dialog for this editor.
        context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(EditorLongPressHints.prefKey("arsc_text"), true).commit();
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        arscFixture = extractArsc();
        ArscDataPort data = ServiceLocator.get().arscDataLoader().load(arscFixture, null, null);
        block = firstTypeBlock(data);
        assertNotNull("Type block fixture available", block);
        instrumentation.runOnMainSync(AppFont::invalidate);
        hostIntent = ArscTextActivity.createIntent(context, data, block, "probe", null);
        host = launch(hostIntent);
        pollUntil(() -> host.getWindow() != null
                        && host.getWindow().peekDecorView() != null,
                "Arsc text UI built");
    }

    @After public void tearDown() throws Exception {
        for (Activity activity : launched) {
            if (activity != null && !activity.isDestroyed()) {
                instrumentation.runOnMainSync(activity::finish);
            }
        }
        launched.clear();
        instrumentation.waitForIdleSync();
        ArscTextActivity.discardSession(hostIntent);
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

    @Test public void reloadConfirmShowsAndCancels() throws Exception {
        setDirty(true);
        Object callback = editorCallback();
        assertNotNull("Editor callback present", callback);
        Method reload = callback.getClass().getMethod("onReloadRequested");
        reload.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                reload.invoke(callback);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.unsaved_changes), 15_000);
        assertNotNull("Reload discard confirm shown", dialog);
        assertNotNull("Reload button present", dialog.findViewById(android.R.id.button1));
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void openBlockDirtyConfirmCancels() throws Exception {
        setDirty(true);
        instrumentation.runOnMainSync(() -> host.openBlock(block, null));
        View dialog = pollByTitle(context.getString(R.string.unsaved_changes), 15_000);
        assertNotNull("Open-block dirty confirm shown", dialog);
        assertNotNull("Save button present", dialog.findViewById(android.R.id.button1));
        assertNotNull("Discard button present", dialog.findViewById(android.R.id.button2));
        View cancel = dialog.findViewById(android.R.id.button3);
        assertNotNull("Cancel (neutral) button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void confirmExitDiscardFinishes() throws Exception {
        setDirty(true);
        Method confirm = ArscTextActivity.class.getDeclaredMethod("confirmExit");
        confirm.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                confirm.invoke(host);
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

    @Test public void idPopupRowUsesOverlayContextTokensAnd48dp() throws Exception {
        Method menuRow = ArscTextActivity.class.getDeclaredMethod(
                "menuRow", Context.class, String.class);
        menuRow.setAccessible(true);
        TextView[] rowHolder = {null};
        instrumentation.runOnMainSync(() -> {
            Context popupContext =
                    new ContextThemeWrapper(host, R.style.AppTheme_PopupOverlay);
            try {
                rowHolder[0] = (TextView) menuRow.invoke(
                        host, popupContext, "ID  0x7f010000");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        TextView row = rowHolder[0];
        assertNotNull("ID popup row built", row);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Row text", "ID  0x7f010000", row.getText().toString());
            assertTrue("Row built in overlay context",
                    row.getContext() instanceof ContextThemeWrapper);
            assertEquals("Row text uses colorOnSurface token",
                    MaterialColors.getColor(row,
                            com.google.android.material.R.attr.colorOnSurface),
                    row.getCurrentTextColor());
            int min48 = Math.round(48 * host.getResources().getDisplayMetrics().density);
            assertTrue("Row minimum height keeps 48dp target",
                    row.getMinimumHeight() >= min48);
        });
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private void setDirty(boolean value) throws Exception {
        Field dirty = ArscTextActivity.class.getDeclaredField("bufferDirty");
        dirty.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                dirty.setBoolean(host, value);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private Object editorCallback() throws Exception {
        Field fragmentField = ArscTextActivity.class.getDeclaredField("fragment");
        fragmentField.setAccessible(true);
        Object fragment = fragmentField.get(host);
        if (fragment == null) return null;
        Field callbackField = fragment.getClass().getDeclaredField("callback");
        callbackField.setAccessible(true);
        return callbackField.get(fragment);
    }

    private ArscTextActivity launch(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        ArscTextActivity launchedActivity =
                (ArscTextActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        launched.add(launchedActivity);
        return launchedActivity;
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
