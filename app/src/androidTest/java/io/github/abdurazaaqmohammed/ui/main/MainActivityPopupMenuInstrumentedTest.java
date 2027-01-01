package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginHost;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * MainActivity popup tail (Wave B): the last two raw {@code PopupMenu}
 * constructions — the hidden-files menu and the plugin toolbar-actions
 * menu — now go through {@code PopupMenus.show}. Driven legs: hidden-file
 * checkable toggles persist prefs (manual checked handling preserved) and
 * the toolbar-actions rows dedup by entry id (dispatch itself needs an
 * installed plugin package and is out of scope here).
 */
@SdkSuppress(minSdkVersion = 29)
public class MainActivityPopupMenuInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putBoolean("show_system_hidden", false)
                .putBoolean("show_manually_hidden", true).commit()));
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        dismissFloatingWindows();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                ThemeRegistry.reload(context);
            });
        }
    }

    @Test public void hiddenFilesMenuTogglesPersistPrefs() throws Exception {
        View anchor = host.findViewById(R.id.bottomBar);
        assertNotNull("Anchor present", anchor);
        instrumentation.runOnMainSync(() -> host.zipBindOps.showHiddenFilesMenu(anchor));
        View popup = pollPopup(30_000);
        assertNotNull("Hidden-files popup shown", popup);
        ListView list = popupList(popup);
        assertTrue("System-hidden row rendered",
                rowTexts(list).contains(host.getString(R.string.menu_show_system_hidden)));
        assertTrue("Manual-hidden row rendered",
                rowTexts(list).contains(host.getString(R.string.menu_show_manual_hidden)));

        clickRowContaining(list, host.getString(R.string.menu_show_system_hidden));
        awaitDetached(popup);
        assertTrue("System-hidden pref flipped on",
                prefs.getBoolean("show_system_hidden", false));

        instrumentation.runOnMainSync(() -> host.zipBindOps.showHiddenFilesMenu(anchor));
        popup = pollPopup(30_000);
        assertNotNull("Hidden-files popup reshown", popup);
        clickRowContaining(popupList(popup),
                host.getString(R.string.menu_show_manual_hidden));
        awaitDetached(popup);
        assertFalse("Manual-hidden pref flipped off",
                prefs.getBoolean("show_manually_hidden", false));
    }

    @Test public void toolbarActionsMenuDedupsById() throws Exception {
        PluginHost.ExternalPlugin alpha = fakePlugin("com.example.alpha", "alpha-plugin");
        PluginHost.ExternalPlugin beta = fakePlugin("com.example.beta", "beta-plugin");
        List<ExternalActions.Entry> entries = new ArrayList<>();
        entries.add(fakeEntry(alpha, "ext:alpha", "Alpha action"));
        entries.add(fakeEntry(alpha, "ext:alpha", "Duplicate action"));
        entries.add(fakeEntry(beta, "ext:beta", "Beta action"));

        View anchor = host.findViewById(R.id.bottomBar);
        assertNotNull("Anchor present", anchor);
        instrumentation.runOnMainSync(() -> {
            try {
                Method method = MainActivity.class.getDeclaredMethod(
                        "presentToolbarActionsMenu", View.class, List.class);
                method.setAccessible(true);
                method.invoke(host, anchor, entries);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        View popup = pollPopup(30_000);
        assertNotNull("Toolbar-actions popup shown", popup);
        ListView list = popupList(popup);
        assertEquals("Duplicate ids collapse to one row", 2, list.getAdapter().getCount());
        Set<String> texts = rowTexts(list);
        assertTrue("First title kept", texts.contains("Alpha action"));
        assertTrue("Second entry rendered", texts.contains("Beta action"));
        assertFalse("Duplicate title dropped", texts.contains("Duplicate action"));

        clickRowAt(list, 0);
        awaitDetached(popup);
        dismissFloatingWindows();
    }

    private PluginHost.ExternalPlugin fakePlugin(String pkg, String pluginId)
            throws Exception {
        Constructor<PluginHost.ExternalPlugin> ctor = PluginHost.ExternalPlugin.class
                .getDeclaredConstructor(String.class, String.class, String.class,
                        CharSequence.class, Bundle.class);
        ctor.setAccessible(true);
        return ctor.newInstance(pkg, pkg + ".EntryActivity", pluginId, pkg, null);
    }

    private ExternalActions.Entry fakeEntry(PluginHost.ExternalPlugin plugin,
                                             String id, String title) throws Exception {
        Constructor<ExternalActions.Entry> ctor = ExternalActions.Entry.class
                .getDeclaredConstructor(PluginHost.ExternalPlugin.class, String.class,
                        String.class);
        ctor.setAccessible(true);
        return ctor.newInstance(plugin, id, title);
    }

    private View pollPopup(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                ListView list = first(root, ListView.class);
                if (list != null && list.getAdapter() != null
                        && list.getAdapter().getCount() > 0) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private ListView popupList(View popup) {
        ListView list = first(popup, ListView.class);
        assertNotNull("Popup list present", list);
        return list;
    }

    private Set<String> rowTexts(ListView list) {
        Set<String> texts = new HashSet<>();
        for (int i = 0; i < list.getChildCount(); i++) {
            for (TextView text : all(list.getChildAt(i), TextView.class)) {
                if (text.getText() != null) texts.add(text.getText().toString());
            }
        }
        return texts;
    }

    private void clickRowContaining(ListView list, String needle) throws Exception {
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                for (TextView text : all(row, TextView.class)) {
                    if (text.getText() != null && needle.contentEquals(text.getText())) {
                        assertTrue("Row click handled",
                                list.performItemClick(row, i, list.getAdapter().getItemId(i)));
                        return;
                    }
                }
            }
            throw new AssertionError("Row not found containing: " + needle);
        });
        instrumentation.waitForIdleSync();
    }

    private void clickRowAt(ListView list, int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View row = list.getChildAt(position);
            assertNotNull("Row present at " + position, row);
            assertTrue("Row click handled",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Popup dismissed", attached[0]);
    }

    /** Dismisses any consent/dialog window a clicked hook entry may have raised. */
    private void dismissFloatingWindows() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 3_000;
        while (SystemClock.uptimeMillis() < deadline) {
            View target = null;
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (host != null && ownerActivity(root) == host && root.isShown()
                        && root != host.getWindow().peekDecorView()
                        && root.findViewById(androidx.appcompat.R.id.alertTitle) != null) {
                    target = root;
                    break;
                }
            }
            if (target == null) return;
            View cancel = target.findViewById(android.R.id.button2);
            View button = cancel != null ? cancel : target.findViewById(android.R.id.button1);
            if (button == null) return;
            View clicked = button;
            instrumentation.runOnMainSync(() -> clicked.performClick());
            instrumentation.waitForIdleSync();
            Thread.sleep(200);
        }
    }

    private static Activity ownerActivity(View root) {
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

    private static <T extends View> T first(View root, Class<T> type) {
        List<T> found = all(root, type);
        return found.isEmpty() ? null : found.get(0);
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
