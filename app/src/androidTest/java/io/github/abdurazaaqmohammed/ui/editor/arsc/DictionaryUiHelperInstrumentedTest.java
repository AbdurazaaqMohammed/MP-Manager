package io.github.abdurazaaqmohammed.ui.editor.arsc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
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

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.re.translation.DictionaryUiHelper;
import io.github.abdurazaaqmohammed.re.translation.DictionaryUiHelper;

/**
 * Saved-dictionary manager/summary/delete dialogs (Wave E): shared
 * construction through {@code BaseDialog}/{@code DialogUtil} with explicit
 * app-font chrome. Fixtures live in a filesDir app dir selected through the
 * {@code app_path_dir} preference; MainActivity is only the dialog host.
 * Covers prioritized listing order, applyOnly callback/null-neutral
 * contracts, summary entry counts, long-press single delete (cancel and
 * confirmed refresh), and multi-delete no-selection keep-open.
 */
@SdkSuppress(minSdkVersion = 29)
public class DictionaryUiHelperInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File appDir;
    private File dictDir;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        appDir = new File(context.getFilesDir(), "dict-fixture-app");
        dictDir = new File(appDir, "dictionaries");
        fontFile = new File(context.getFilesDir(), "dict-fixture-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath());
        }
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("app_path_dir", appDir.getAbsolutePath())
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        resetFixture();
    }

    @After public void tearDown() throws Exception {
        closeHost();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        deleteTree(appDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void managerListsPrioritizedWithFontsAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            resetFixture();
            openHost(theme);
            List<File> applied = new ArrayList<>();
            View manager = showManager("zebra", false, applied::add);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                assertEquals("Preferred-prefix dictionaries list first",
                        List.of("zebra_one.json", "alpha.json", "beta.json"), listNames(manager));
                for (int i = 0; i < 3; i++) {
                    TextView row = rowAt(manager, i);
                    assertAppFont(row, "manager row " + i);
                }
                assertNotNull("Delete neutral present when not applyOnly",
                        manager.findViewById(android.R.id.button3));
                assertNotNull("Cancel present", manager.findViewById(android.R.id.button2));
            });

            // Long-press opens the single-delete confirmation; cancel keeps
            // both the manager and the file.
            longPressItem(manager, 1);
            View confirm = pollByTitle(host.getString(R.string.delete), 15_000);
            assertNotNull("Long-press delete confirmation shown", confirm);
            instrumentation.runOnMainSync(() -> assertEquals("Confirmation names the file",
                    host.getString(R.string.translation_delete_dictionary, "alpha.json"),
                    ((TextView) confirm.findViewById(android.R.id.message)).getText().toString()));
            clickButton(confirm, android.R.id.button2);
            awaitDetached(confirm);
            instrumentation.runOnMainSync(() -> assertTrue("Manager survives cancel",
                    manager.isShown()));
            assertTrue("Canceled delete keeps the file", new File(dictDir, "alpha.json").isFile());

            clickButton(manager, android.R.id.button2);
            awaitDetached(manager);
            assertTrue("Apply callback never fired", applied.isEmpty());
            closeHost();
        }
    }

    @Test public void summaryApplyOnlyAndDeleteFlows() throws Exception {
        resetFixture();
        openHost(BuiltInThemes.DARK_ID);

        // Summary: tap with no apply callback shows the entry count.
        View manager = showManager(null, false, null);
        clickItem(manager, 1); // beta.json in plain alphabetical order
        View summary = pollByTitle("beta.json", 30_000);
        assertNotNull("Summary dialog shown", summary);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Summary message is the parsed entry count",
                    host.getString(R.string.translation_dictionary_entry_count, 1),
                    ((TextView) summary.findViewById(android.R.id.message)).getText().toString());
            assertAppFont(summary.findViewById(android.R.id.message), "summary message");
        });
        clickButton(summary, android.R.id.button1);
        awaitDetached(summary);

        // applyOnly: no neutral delete; tapping applies and dismisses.
        List<File> applied = new ArrayList<>();
        View applyOnly = showManager("zebra", true, applied::add);
        instrumentation.runOnMainSync(() -> {
            View neutral = applyOnly.findViewById(android.R.id.button3);
            assertTrue("No delete neutral in applyOnly mode",
                    neutral == null || !neutral.isShown() || neutral.getWidth() == 0);
        });
        clickItem(applyOnly, 0);
        awaitDetached(applyOnly);
        assertEquals("ApplyOnly delivers the tapped file",
                List.of(new File(dictDir, "zebra_one.json")), applied);

        // Long-press single delete confirmed: file gone, manager refreshed.
        View manager2 = showManager(null, false, null);
        longPressItem(manager2, 0); // alpha.json alphabetically
        View confirm = pollByTitle(host.getString(R.string.delete), 15_000);
        assertNotNull("Single-delete confirmation shown", confirm);
        clickButton(confirm, android.R.id.button1);
        View refreshed = pollList(names -> names.equals(
                List.of("beta.json", "zebra_one.json")), 30_000);
        assertNotNull("Manager refreshed without the deleted file", refreshed);
        assertFalse("Deleted file removed", new File(dictDir, "alpha.json").exists());

        // Multi-delete via neutral: no selection keeps the dialog open.
        clickButton(refreshed, android.R.id.button3);
        View multi = pollByTitle(host.getString(R.string.delete), 15_000);
        assertNotNull("Multi-delete dialog shown", multi);
        clickButton(multi, android.R.id.button1);
        instrumentation.runOnMainSync(() -> assertTrue(
                "No-selection delete keeps the dialog open", multi.isShown()));
        assertTrue("Nothing deleted without selection",
                new File(dictDir, "beta.json").isFile());

        clickItem(multi, 0); // beta.json (alphabetical in the stale list)
        clickButton(multi, android.R.id.button1);
        View refreshed2 = pollList(names -> names.equals(
                List.of("zebra_one.json")), 30_000);
        assertNotNull("Manager refreshed after multi-delete", refreshed2);
        assertFalse("Checked file deleted", new File(dictDir, "beta.json").exists());

        clickButton(refreshed2, android.R.id.button2);
        awaitDetached(refreshed2);
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (MainActivity) instrumentation.startActivitySync(new Intent(context,
                MainActivity.class).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View showManager(String preferredPrefix, boolean applyOnly,
                             DictionaryUiHelper.OnDictionarySelected onApply) throws Exception {
        instrumentation.runOnMainSync(() -> DictionaryUiHelper.showDictionaryManager(
                host, preferredPrefix, applyOnly, onApply));
        View manager = pollByTitle(
                host.getString(R.string.translation_dictionary_manager), 30_000);
        assertNotNull("Dictionary manager shown", manager);
        return manager;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private interface ListNamesCheck { boolean test(List<String> names); }

    private View pollList(ListNamesCheck check, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                android.widget.AdapterView<?> list = findList(root);
                if (list == null) continue;
                boolean[] matches = {false};
                String[] names = new String[1];
                instrumentation.runOnMainSync(() -> {
                    List<String> current = listNames(root);
                    names[0] = String.valueOf(current);
                    matches[0] = check.test(current);
                });
                if (matches[0]) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private List<String> listNames(View dialogRoot) {
        ListView list = onlyList(dialogRoot);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < list.getAdapter().getCount(); i++) {
            names.add(String.valueOf(list.getAdapter().getItem(i)));
        }
        return names;
    }

    private void clickItem(View dialog, int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = onlyList(dialog);
            assertTrue("Item click handled", list.performItemClick(
                    rowView(list, position), position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private void longPressItem(View dialog, int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = onlyList(dialog);
            boolean handled = list.getOnItemLongClickListener().onItemLongClick(
                    list, rowView(list, position), position,
                    list.getAdapter().getItemId(position));
            assertTrue("Long-click handled", handled);
        });
        instrumentation.waitForIdleSync();
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] attached = {true};
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", root.isAttachedToWindow());
    }

    private TextView rowAt(View dialog, int position) {
        return rowView(onlyList(dialog), position).findViewById(android.R.id.text1);
    }

    private View rowView(ListView list, int position) {
        View row = list.getChildAt(position - list.getFirstVisiblePosition());
        assertNotNull("Rendered row " + position, row);
        return row;
    }

    private ListView onlyList(View root) {
        List<ListView> lists = all(root, ListView.class);
        assertEquals("One list in dialog", 1, lists.size());
        return lists.get(0);
    }

    private android.widget.AdapterView<?> findList(View root) {
        List<ListView> lists = all(root, ListView.class);
        return lists.isEmpty() ? null : lists.get(0);
    }

    private void assertAppFont(TextView view, String role) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private void resetFixture() throws Exception {
        deleteTree(appDir);
        Files.createDirectories(dictDir.toPath());
        Files.writeString(new File(dictDir, "alpha.json").toPath(),
                "{\"hello\":\"hola\",\"bye\":\"adios\"}", StandardCharsets.UTF_8);
        Files.writeString(new File(dictDir, "beta.json").toPath(),
                "{\"one\":\"uno\"}", StandardCharsets.UTF_8);
        Files.writeString(new File(dictDir, "zebra_one.json").toPath(),
                "{\"z\":\"z\"}", StandardCharsets.UTF_8);
    }

    private static void deleteTree(File directory) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        directory.delete();
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity activity ? activity : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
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
            while (input.read(buffer) != -1) { /* drain */ }
        }
        return "";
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
            else if (value instanceof java.util.Set<?> set) {
                java.util.Set<String> strings = new java.util.HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
