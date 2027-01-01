package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.files.SidebarAdapter;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * StorageUtil storage-row long-press menu (Wave A common utilities): the
 * last raw PopupMenu in the util layer goes through PopupMenus.show;
 * Open location navigates the pane to the storage path.
 */
@SdkSuppress(minSdkVersion = 29)
public class StorageUtilPopupInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private java.io.File fontFile;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new java.io.File(context.getFilesDir(), "storage-util-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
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
    }

    @Test public void storageRowLongPressMenuOpensLocation() throws Exception {
        List<StorageUtil.StorageInfo> infos = StorageUtil.getStorageInfos(host);
        assertFalse("Emulator exposes at least one storage", infos.isEmpty());
        String firstPath = infos.get(0).path;

        LinearLayout container = new LinearLayout(host);
        instrumentation.runOnMainSync(() -> {
            ((ViewGroup) host.findViewById(android.R.id.content)).addView(container);
            SidebarAdapter adapter =
                    (SidebarAdapter) ((androidx.recyclerview.widget.RecyclerView)
                            host.findViewById(R.id.sidebarList)).getAdapter();
            assertNotNull("Sidebar adapter present", adapter);
            adapter.setCollapsedState("storage", false);
            adapter.refreshStorage(infos);
            for (int i = 0; i < adapter.getItemCount(); i++) {
                SidebarAdapter.SidebarEntry entry = adapter.getEntry(i);
                if (entry != null && entry.type() == SidebarAdapter.EntryType.STORAGE) {
                    container.addView(adapter.getView(i, null, container));
                    break;
                }
            }
        });
        pollUntil(() -> container.getChildCount() > 0, "Storage rows populated");

        View firstRow = container.getChildAt(0);
        instrumentation.runOnMainSync(() -> {
            TextView name = firstRow.findViewById(R.id.tvStorageName);
            assertNotNull("Storage name present", name);
            assertEquals(infos.get(0).name, String.valueOf(name.getText()));
            assertAppFont(name, "storage name");
            assertTrue("Row long-press handled", firstRow.performLongClick());
        });

        View popup = pollPopupText(host.getString(R.string.manage_storage), 30_000);
        assertNotNull("Storage popup shown", popup);
        instrumentation.runOnMainSync(() -> {
            List<String> texts = popupTexts(popup);
            assertTrue("Manage storage row present: " + texts,
                    texts.contains(host.getString(R.string.manage_storage)));
            assertTrue("Open location row present: " + texts,
                    texts.contains(host.getString(R.string.open_location)));
        });

        clickPopupItem(popup, host.getString(R.string.open_location));
        pollUntil(() -> host.pane1Folder != null
                        && firstPath.equals(host.pane1Folder.getAbsolutePath()),
                "Pane navigated to the storage path; pane1=" + host.pane1Folder);
    }

    private void clickPopupItem(View popup, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = all(popup, ListView.class).get(0);
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                for (TextView candidate : all(row, TextView.class)) {
                    if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                        assertTrue(list.performItemClick(row, i,
                                list.getAdapter().getItemId(i)));
                        return;
                    }
                }
            }
            throw new AssertionError("Popup item not found: " + text
                    + "; texts=" + popupTexts(popup));
        });
        instrumentation.waitForIdleSync();
    }

    private List<String> popupTexts(View popup) {
        List<String> texts = new ArrayList<>();
        for (TextView text : all(popup, TextView.class)) {
            if (text.getText() != null) texts.add(text.getText().toString());
        }
        return texts;
    }

    private View pollPopupText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                for (TextView candidate : all(root, TextView.class)) {
                    if (candidate.getText() != null
                            && text.contentEquals(candidate.getText())) return root;
                }
            }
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
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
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
