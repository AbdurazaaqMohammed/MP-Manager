package io.github.abdurazaaqmohammed.feature.system;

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
import android.view.accessibility.AccessibilityEvent;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.system.ToolsHubActivity;

/**
 * ToolsHubActivity dialogs/popups (Wave B): plugin-info dialog via the
 * toolbar MENU_INFO-equivalent action (id 3), and the tool long-press
 * menu via PopupMenus with sidebar toggle feedback through MpFeedback.
 * External-plugin/event/remove-pack dialogs share the construction but
 * need installed plugin/pack state. The hub search query and grid
 * scroll survive plain recreation (synchronous rows plus the async
 * pack rebuild re-applying the restored query).
 */
@SdkSuppress(minSdkVersion = 29)
public class ToolsHubDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private ToolsHubActivity host;
    private final ConcurrentLinkedQueue<String> toastTexts =
            new ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "tools-hub-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
        host = (ToolsHubActivity) instrumentation.startActivitySync(
                new Intent(context, ToolsHubActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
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

    @Test public void searchAndScrollRestoredAcrossRecreation() throws Exception {
        pollUntil(() -> gridAdapterCount() > 10, "Tool rows loaded");
        final int unfilteredCount = gridAdapterCount();
        String chosenQuery = null;
        int expectedCount = -1;
        for (String candidate : new String[]{"apk", "dex", "image", "file", "zip", "edit"}) {
            instrumentation.runOnMainSync(() -> ((EditText)
                    host.findViewById(R.id.tools_search)).setText(candidate));
            instrumentation.waitForIdleSync();
            int count = gridAdapterCount();
            if (count >= 8 && count < unfilteredCount) {
                chosenQuery = candidate;
                expectedCount = count;
                break;
            }
        }
        assertTrue("A candidate query filters to a scrollable subset (query="
                + chosenQuery + " count=" + expectedCount
                + " unfiltered=" + unfilteredCount + ")", chosenQuery != null);
        final String expectedQuery = chosenQuery;
        final int expectedFilteredCount = expectedCount;
        pollUntil(() -> grid().getHeight() > 0, "Tool grid laid out");
        instrumentation.runOnMainSync(() -> grid().scrollBy(0, grid().getHeight() / 2));
        int[] firstBefore = {-1};
        pollUntil(() -> {
            firstBefore[0] = firstVisible();
            return firstBefore[0] > 0;
        }, "Tool grid scrolled");
        final int expectedFirst = firstBefore[0];

        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                ToolsHubActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            ToolsHubActivity restored = (ToolsHubActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Tools hub recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();

        int[] diag = {-1, -1};
        String[] diagText = {null, null};
        boolean[] restoredOk = {false};
        long deadline = SystemClock.uptimeMillis() + 20_000;
        while (SystemClock.uptimeMillis() < deadline && !restoredOk[0]) {
            instrumentation.runOnMainSync(() -> {
                try {
                    diag[0] = gridAdapterCount();
                    diag[1] = firstVisible();
                    diagText[0] = fieldOf(host, "currentQuery");
                    CharSequence text = ((EditText) host.findViewById(R.id.tools_search))
                            .getText();
                    diagText[1] = text == null ? null : text.toString();
                    restoredOk[0] = diag[0] == expectedFilteredCount && diag[1] == expectedFirst
                            && expectedQuery.equals(diagText[0])
                            && expectedQuery.equals(diagText[1]);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            if (!restoredOk[0]) Thread.sleep(200);
        }
        assertTrue("Search and scroll restored (count=" + diag[0]
                + " expected=" + expectedCount + " firstVisible=" + diag[1]
                + " expectedFirst=" + expectedFirst + " query=" + diagText[0]
                + " searchText=" + diagText[1] + ")", restoredOk[0]);
    }

    private int gridAdapterCount() {
        RecyclerView.Adapter<?> adapter = grid().getAdapter();
        return adapter == null ? -1 : adapter.getItemCount();
    }

    private RecyclerView grid() {
        return host.findViewById(R.id.tools_grid);
    }

    private int firstVisible() {
        return ((GridLayoutManager) grid().getLayoutManager())
                .findFirstVisibleItemPosition();
    }

    @SuppressWarnings("unchecked")
    private static <T> T fieldOf(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    @Test public void pluginInfoDialogChrome() throws Exception {
        pollUntil(() -> toolbarsWithMenuItem(3).size() > 0, "Tools hub toolbar laid out");
        instrumentation.runOnMainSync(() -> assertTrue(
                toolbarsWithMenuItem(3).get(0).getMenu().performIdentifierAction(3, 0)));
        View dialog = pollByTitle(host.getString(R.string.plugin_info), 30_000);
        assertNotNull("Plugin info dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "plugin info title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Plugin info message", message);
            assertEquals(host.getString(R.string.plugin_infos),
                    String.valueOf(message.getText()));
            assertAppFont(message, "plugin info message");
            TextView ok = dialog.findViewById(android.R.id.button1);
            assertAppFont(ok, "plugin info OK");
        });
        assertButton48(dialog, android.R.id.button1);
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
    }

    @Test public void toolMenuPopupTogglesSidebarWithFeedback() throws Exception {
        String sidebarId = "test-tool-toggle";
        boolean presentBefore = invokeIsSidebarPresent(sidebarId);
        String addLabel = host.getString(presentBefore
                ? R.string.sidebar_remove_tool : R.string.sidebar_add_tool);
        MaterialButton anchor = new MaterialButton(host);
        instrumentation.runOnMainSync(() -> {
            ((ViewGroup) host.findViewById(android.R.id.content)).addView(anchor);
            invokeShowToolMenu(anchor, sidebarId);
        });
        View popup = pollPopupText(addLabel, 30_000);
        assertNotNull("Tool menu popup shown", popup);
        clickPopupItem(popup, addLabel);
        awaitDetached(popup);
        String expected = host.getString(presentBefore
                ? R.string.sidebar_tool_removed : R.string.sidebar_tool_added);
        pollUntil(() -> toastTexts.contains(expected) || decorTextShown(expected),
                "Sidebar-added feedback shown; toasts=" + toastTexts);
    }

    private List<MaterialToolbar> toolbarsWithMenuItem(int itemId) {
        List<MaterialToolbar> found = new ArrayList<>();
        for (MaterialToolbar toolbar : all(host.getWindow().getDecorView(), MaterialToolbar.class)) {
            if (toolbar.getMenu().findItem(itemId) != null) found.add(toolbar);
        }
        return found;
    }

    private boolean invokeIsSidebarPresent(String sidebarId) throws Exception {
        boolean[] result = {false};
        instrumentation.runOnMainSync(() -> {
            try {
                Method method = ToolsHubActivity.class.getDeclaredMethod(
                        "isSidebarPresent", String.class);
                method.setAccessible(true);
                result[0] = (Boolean) method.invoke(host, sidebarId);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return result[0];
    }

    private void invokeShowToolMenu(View anchor, String sidebarId) {
        try {
            Method method = ToolsHubActivity.class.getDeclaredMethod(
                    "showToolMenu", View.class, String.class, Runnable.class);
            method.setAccessible(true);
            method.invoke(host, anchor, sidebarId, null);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private boolean decorTextShown(String expected) {
        for (TextView text : all(host.getWindow().getDecorView(), TextView.class)) {
            if (text.getText() != null && expected.contentEquals(text.getText())) return true;
        }
        return false;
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
            throw new AssertionError("Popup item not found: " + text);
        });
        instrumentation.waitForIdleSync();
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

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", attached[0]);
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertButton48(View dialog, int id) throws Exception {
        pollUntil(() -> {
            View button = dialog.findViewById(id);
            return button != null && button.getHeight() >= dp(48) && isAppFont((TextView) button);
        }, "Button keeps 48dp + app font: " + id);
    }

    private boolean isAppFont(TextView view) {
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        if (font == null || view == null) return false;
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        return android.graphics.Typeface.create(font, style).equals(actual);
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

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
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
