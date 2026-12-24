package io.github.abdurazaaqmohammed.feature.files;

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
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;

/**
 * FileSearchController dialog cluster migration (Wave C): all three
 * raw `MaterialAlertDialogBuilder` sites (file-search progress,
 * zip-search progress, XML search form) now build via
 * `BaseDialog.builder` with builder-context widget construction,
 * create + keepButtonsHorizontal, and the file's existing shared
 * app-font chrome; progress labels gain explicit app font (bold
 * count preserved). Driven legs on the real MainActivity host: the
 * XML search dialog shows and cancels, and a real file search shows
 * its migrated progress dialog whose Stop action settles it. The
 * zip-search progress dialog shares the migrated construction and
 * needs an archive pane to reach.
 */
@SdkSuppress(minSdkVersion = 29)
public class FileSearchDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private FileSearchController controller;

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
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        controller = new FileSearchController(host);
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
    }

    @Test public void xmlSearchDialogShowsAndCancels() throws Exception {
        instrumentation.runOnMainSync(controller::showXmlSearchDialog);
        View dialog = pollByTitle(context.getString(R.string.xml_search), 15_000);
        assertNotNull("XML search dialog shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void searchProgressShowsAndStopSettles() throws Exception {
        Method execute = FileSearchController.class.getDeclaredMethod(
                "executeSearch", String.class, boolean.class, boolean.class, boolean.class,
                String.class, long.class, long.class);
        execute.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                execute.invoke(controller, "probe", true, false, false, "", 0L, 0L);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.searching), 15_000);
        assertNotNull("Search progress shown", dialog);
        View stop = dialog.findViewById(android.R.id.button1);
        assertNotNull("Stop button present", stop);
        instrumentation.runOnMainSync(stop::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void searchScopeDialogAppearsForSelectedFolderAndOpensSearchForm() throws Exception {
        File fixture = new File(context.getFilesDir(), "scope-dialog-" + System.nanoTime());
        File picked = new File(fixture, "PickedFolder");
        File skipped = new File(fixture, "SkippedFolder");
        assertTrue(picked.mkdirs());
        assertTrue(skipped.mkdirs());
        writeTestFile(new File(picked, "inside.txt"), "needle");
        writeTestFile(new File(skipped, "outside.txt"), "needle");
        try {
            CountDownLatch bound = new CountDownLatch(1);
            instrumentation.runOnMainSync(() -> {
                host.lastPaneSelected = 1;
                host.loadFolderInPaneAsync(fixture, true, true, bound::countDown);
            });
            assertTrue("fixture pane bound", bound.await(30, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();

            instrumentation.runOnMainSync(() -> {
                MainFilesArrayAdapter adapter = (MainFilesArrayAdapter) host.getCurrentPane().getAdapter();
                assertNotNull("fixture adapter", adapter);
                int pickedPos = -1;
                for (int i = 1; i < adapter.values.length; i++) {
                    Object item = adapter.values[i];
                    if (item instanceof File f && "PickedFolder".equals(f.getName())) {
                        pickedPos = i;
                        break;
                    }
                }
                assertTrue("selected folder row present", pickedPos > 0);
                adapter.restoreSelection(Collections.singleton(pickedPos));
                controller.showSearchDialog();
            });

            String currentPathLabel = context.getString(R.string.search_in_current_path);
            String selectedLabel = context.getString(R.string.search_in_selected_items);
            View scopeDialog = pollForText(selectedLabel, 15_000);
            assertNotNull("search scope dialog shown", scopeDialog);
            TextView title = scopeDialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertNotNull("scope dialog title", title);
            assertEquals(context.getString(R.string.search), String.valueOf(title.getText()));
            List<String> texts = new ArrayList<>();
            for (TextView tv : all(scopeDialog, TextView.class)) {
                if (tv.getText() != null) texts.add(tv.getText().toString());
            }
            assertTrue("current path option present", texts.contains(currentPathLabel));
            assertTrue("selected items option present", texts.contains(selectedLabel));
            for (int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                View button = scopeDialog.findViewById(id);
                assertTrue("scope dialog has no visible action button",
                        button == null || button.getVisibility() != View.VISIBLE);
            }

            instrumentation.runOnMainSync(() -> {
                ListView list = scopeDialog.findViewById(android.R.id.list);
                assertNotNull("scope option list", list);
                assertEquals("scope list row count", 2, list.getAdapter().getCount());
                list.performItemClick(list.getChildAt(1), 1, list.getItemIdAtPosition(1));
            });
            awaitDetached(scopeDialog);
            View searchForm = pollForId(R.id.searchQuery, 15_000);
            assertNotNull("search form opened after choosing a scope", searchForm);
            instrumentation.runOnMainSync(() -> {
                View query = searchForm.findViewById(R.id.searchQuery);
                assertTrue(query instanceof EditText);
                View cancel = searchForm.findViewById(android.R.id.button2);
                assertNotNull("search form cancel button", cancel);
                cancel.performClick();
            });
            awaitDetached(searchForm);
        } finally {
            deleteRecursively(fixture);
        }
    }

    private static void writeTestFile(File file, String content) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private View pollForText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                for (TextView candidate : all(root, TextView.class)) {
                    if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                        return root;
                    }
                }
            }
            Thread.sleep(150);
        }
        return null;
    }

    private View pollForId(int id, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                if (root.findViewById(id) != null) return root;
            }
            Thread.sleep(150);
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
