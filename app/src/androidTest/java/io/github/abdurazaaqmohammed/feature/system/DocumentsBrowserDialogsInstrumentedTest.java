package io.github.abdurazaaqmohammed.feature.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.SidebarPins;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.system.DocumentsBrowserActivity;

/**
 * DocumentsBrowserActivity dialog tail: the row long-press actions dialog
 * and the edit-pin-label dialog on `BaseDialog` with builder-context
 * construction and app-font chrome. Seeded with a fake granted tree whose
 * provider does not answer (the row title falls back to the authority);
 * the no-picker feedback path needs a device without a DocumentsUI and is
 * not driven here.
 */
@SdkSuppress(minSdkVersion = 29)
public class DocumentsBrowserDialogsInstrumentedTest {

    private static final String PREFS = "documents_browser";
    private static final String KEY_TREES = "granted_trees";
    private static final String TREE_URI = "content://com.example.provider/tree/primary%3Aprobe";
    private static final String AUTHORITY = "com.example.provider";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private SharedPreferences docsPrefs;
    private Map<String, ?> prefsBefore;
    private Map<String, ?> docsBefore;
    private File fontFile;
    private DocumentsBrowserActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        docsPrefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefsBefore = new HashMap<>(prefs.getAll());
        docsBefore = new HashMap<>(docsPrefs.getAll());
        // Non-root startup so the activity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "documents-browser-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        Set<String> trees = new HashSet<>();
        trees.add(TREE_URI);
        assertTrue(docsPrefs.edit().putStringSet(KEY_TREES, trees).commit());
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (DocumentsBrowserActivity) instrumentation.startActivitySync(
                new Intent(context, DocumentsBrowserActivity.class)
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
                restore(docsPrefs, docsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void listScrollRestoredAcrossRecreation() throws Exception {
        Set<String> trees = new HashSet<>();
        for (int i = 0; i < 40; i++) {
            trees.add("content://com.example.provider/tree/primary%3Aprobe" + i);
        }
        assertTrue(docsPrefs.edit().putStringSet(KEY_TREES, trees).commit());
        instrumentation.runOnMainSync(() -> host.finish());
        instrumentation.waitForIdleSync();
        host = (DocumentsBrowserActivity) instrumentation.startActivitySync(
                new Intent(context, DocumentsBrowserActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> {
            RecyclerView list = host.findViewById(R.id.docs_list);
            return list != null && list.getAdapter() != null && list.getAdapter().getItemCount() >= 40;
        }, "Seeded tree rows rendered");
        instrumentation.runOnMainSync(() -> {
            RecyclerView list = host.findViewById(R.id.docs_list);
            list.scrollBy(0, list.getHeight() / 2);
        });
        int[] firstBefore = {-1};
        long scrollDeadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < scrollDeadline && firstBefore[0] <= 0) {
            instrumentation.runOnMainSync(() -> firstBefore[0] = firstVisible(host));
            if (firstBefore[0] <= 0) Thread.sleep(200);
        }
        assertTrue("List scrolled before recreation (firstVisible="
                + firstBefore[0] + ")", firstBefore[0] > 0);
        final int expectedFirst = firstBefore[0];

        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                DocumentsBrowserActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            DocumentsBrowserActivity restored = (DocumentsBrowserActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Documents browser recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        pollUntil(() -> firstVisible(host) == expectedFirst, "Scroll restored after recreation");
    }

    private static int firstVisible(DocumentsBrowserActivity activity) {
        RecyclerView list = activity.findViewById(R.id.docs_list);
        if (list == null || !(list.getLayoutManager() instanceof LinearLayoutManager manager)) {
            return -1;
        }
        return manager.findFirstVisibleItemPosition();
    }

    @Test public void rowActionsEditLabelAndForget() throws Exception {
        pollUntil(() -> findTextInHost(AUTHORITY) != null, "Seeded tree row rendered");

        // Long-press actions: title/items/cancel chrome.
        openRowActions();
        View actions = pollByTitle(AUTHORITY, 30_000);
        assertNotNull("Row actions dialog shown", actions);
        pollUntil(() -> findTextExact(actions, context.getString(R.string.edit)) != null
                        && findTextExact(actions, context.getString(R.string.docs_forget)) != null,
                "Row action items rendered");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(actions.findViewById(androidx.appcompat.R.id.alertTitle),
                    "actions title");
            assertAppFont(actions.findViewById(android.R.id.button2), "actions cancel");
        });
        pollUntil(() -> {
            Button cancel = actions.findViewById(android.R.id.button2);
            return cancel != null && cancel.isLaidOut() && cancel.getHeight() >= dp48();
        }, "Actions cancel at least 48dp");

        // Edit label: builder-context input seeded with the row title, OK persists.
        clickListItem(actions, 1);
        View edit = pollByTitle(context.getString(R.string.edit), 30_000);
        assertNotNull("Edit label dialog shown", edit);
        pollUntil(() -> findEditText(edit) != null, "Label input rendered");
        EditText input = findEditText(edit);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Label input seeded with the row title", AUTHORITY,
                    input.getText().toString());
            assertAppFont(input, "label input");
            assertTrue("Label input built under the dialog builder context",
                    input.getContext() != host);
            assertAppFont(edit.findViewById(androidx.appcompat.R.id.alertTitle), "edit title");
            assertAppFont(edit.findViewById(android.R.id.button1), "edit OK");
            assertAppFont(edit.findViewById(android.R.id.button3), "edit reset");
            assertAppFont(edit.findViewById(android.R.id.button2), "edit cancel");
            input.setText("ProbeLabel");
        });
        clickButton(edit, android.R.id.button1);
        awaitDetached(edit);
        pollUntil(() -> SidebarPins.getLabels(context).values().stream()
                        .anyMatch("ProbeLabel"::equals),
                "Custom label persisted through SidebarPins");
        pollUntil(() -> findTextInHost("ProbeLabel") != null,
                "Row reloads with the custom label");

        // Forget removes the granted tree and empties the list.
        openRowActions();
        View actionsAgain = pollByTitle("ProbeLabel", 30_000);
        assertNotNull("Row actions reshown with the new title", actionsAgain);
        clickListItem(actionsAgain, 2);
        awaitDetached(actionsAgain);
        pollUntil(() -> !docsPrefs.getStringSet(KEY_TREES, Set.of()).contains(TREE_URI),
                "Forget removes the granted tree");
        pollUntil(() -> {
            View empty = host.findViewById(R.id.docs_empty);
            return empty != null && empty.getVisibility() == View.VISIBLE;
        }, "Forgotten row empties the list");
    }

    private void openRowActions() throws Exception {
        TextView rowTitle = findTextInHost(AUTHORITY) != null
                ? findTextInHost(AUTHORITY) : findTextInHost("ProbeLabel");
        assertNotNull("Tree row present", rowTitle);
        instrumentation.runOnMainSync(() -> {
            View row = clickableAncestor(rowTitle);
            assertNotNull("Clickable row present", row);
            assertTrue("Row long-click handled", row.performLongClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void clickListItem(View dialog, int index) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = all(dialog, ListView.class).stream().findFirst().orElse(null);
            assertNotNull("Dialog list present", list);
            assertTrue("List has item " + index, list.getChildCount() > index);
            assertTrue("List item click handled",
                    list.performItemClick(list.getChildAt(index), index, index));
        });
        instrumentation.waitForIdleSync();
    }

    private EditText findEditText(View root) {
        List<EditText> edits = all(root, EditText.class);
        return edits.isEmpty() ? null : edits.get(0);
    }

    private View clickableAncestor(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor.isClickable()) return cursor;
            cursor = cursor.getParent() instanceof View parent ? parent : null;
        }
        return null;
    }

    private int dp48() {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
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

    private TextView findTextExact(View root, String text) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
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
            if (timeoutMs <= 1) return null;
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
            Thread.sleep(150);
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
        throw new AssertionError("Dialog dismissed");
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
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
