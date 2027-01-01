package io.github.abdurazaaqmohammed.ui.common.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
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
import io.github.abdurazaaqmohammed.plugins.themes.LocalThemes;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * ThemeEditorDialog manager cluster (Wave B intake #205): builder-context
 * manager/new-menu/actions/delete dialogs with app-font chrome, a bounded
 * scroll body and 48dp rows/targets. Seeded through a tiny imported theme
 * document (same fixture shape as {@link ThemeEditorDialogInstrumentedTest});
 * the editor body itself remains a later slice.
 */
@SdkSuppress(minSdkVersion = 29)
public class ThemeEditorManagerInstrumentedTest {

    private static final String THEME_NAME = "ManagerProbe";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;
    private String seededId;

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
        fontFile = new File(context.getFilesDir(), "theme-manager-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        String document = "{\"format\":1,\"type\":\"mp-manager-theme\","
                + "\"name\":\"" + THEME_NAME + "\"}";
        LocalThemes.ImportResult result;
        try (InputStream in = new ByteArrayInputStream(
                document.getBytes(StandardCharsets.UTF_8))) {
            result = LocalThemes.importTheme(context, in);
        }
        assertNotNull("Seed import failed: " + result.error, result.theme);
        seededId = result.theme.id;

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
        if (seededId != null) {
            LocalThemes.delete(context, seededId);
            seededId = null;
        }
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                reloadThemeRegistry();
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void managerChromeMenusAndDeleteCancel() throws Exception {
        View manager = showManager();
        instrumentation.runOnMainSync(() -> {
            assertAppFont(manager.findViewById(androidx.appcompat.R.id.alertTitle),
                    "manager title");
            assertAppFont(manager.findViewById(android.R.id.button2), "manager cancel");
            assertAppFont(manager.findViewById(android.R.id.button3), "manager new button");
        });
        pollUntil(() -> {
            Button neutral = manager.findViewById(android.R.id.button3);
            Button negative = manager.findViewById(android.R.id.button2);
            return neutral != null && negative != null
                    && neutral.isLaidOut() && negative.isLaidOut()
                    && neutral.getHeight() >= dp48() && negative.getHeight() >= dp48();
        }, "Manager buttons at least 48dp");

        TextView rowTitle = findTextExact(manager, THEME_NAME);
        assertNotNull("Seeded theme row rendered", rowTitle);
        assertAppFontOnMain(rowTitle, "manager row title");
        pollUntil(() -> {
            View row = managerRow(manager);
            return row != null && row.isLaidOut() && row.getHeight() >= dp48();
        }, "Manager rows at least 48dp");

        NestedScrollView scroll = climbScroll(rowTitle);
        assertNotNull("Bounded scroll body present", scroll);
        NestedScrollView boundedScroll = scroll;
        pollUntil(() -> boundedScroll.getHeight() > 0 && boundedScroll.isLaidOut(),
                "Manager body laid out");
        int cap55 = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        instrumentation.runOnMainSync(() ->
                assertTrue("Scroll body respects the 55% cap (height="
                                + boundedScroll.getHeight() + ", cap=" + cap55 + ")",
                        boundedScroll.getHeight() <= cap55 + 2));

        // New-theme menu over the manager; cancelling it leaves the manager up.
        clickButton(manager, android.R.id.button3);
        View menu = pollByTitle(context.getString(R.string.theme_editor_new), 30_000);
        assertNotNull("New-theme menu shown", menu);
        pollUntil(() -> findTextExact(menu,
                        context.getString(R.string.theme_editor_from_current)) != null
                && findTextExact(menu,
                        context.getString(R.string.theme_editor_preset_dark)) != null,
                "New-theme menu items rendered");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(menu.findViewById(androidx.appcompat.R.id.alertTitle), "menu title");
            assertAppFont(menu.findViewById(android.R.id.button2), "menu cancel");
        });
        clickButton(menu, android.R.id.button2);
        awaitDetached(menu);
        pollUntil(() -> manager.isAttachedToWindow(), "Manager survives menu cancel");

        // Theme actions over the manager.
        View actions = openActions(manager);
        pollUntil(() -> findTextExact(actions,
                        context.getString(R.string.theme_editor_apply)) != null
                && findTextExact(actions,
                        context.getString(R.string.theme_editor_duplicate)) != null,
                "Theme action items rendered");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(actions.findViewById(androidx.appcompat.R.id.alertTitle),
                    "actions title");
            assertAppFont(actions.findViewById(android.R.id.button2), "actions cancel");
        });
        clickButton(actions, android.R.id.button2);
        awaitDetached(actions);

        // Delete confirmation; cancelling keeps the seeded theme.
        View actionsAgain = openActions(manager);
        clickListItem(actionsAgain, 4);
        View confirm = pollByTitle(context.getString(R.string.theme_editor_delete), 30_000);
        assertNotNull("Delete confirmation shown", confirm);
        pollUntil(() -> {
            TextView message = confirm.findViewById(android.R.id.message);
            return message != null && message.getText() != null
                    && message.getText().toString().contains(THEME_NAME);
        }, "Delete message names the theme");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(confirm.findViewById(androidx.appcompat.R.id.alertTitle),
                    "delete title");
            assertAppFont(confirm.findViewById(android.R.id.message), "delete message");
            assertAppFont(confirm.findViewById(android.R.id.button1), "delete confirm");
            assertAppFont(confirm.findViewById(android.R.id.button2), "delete cancel");
        });
        clickButton(confirm, android.R.id.button2);
        awaitDetached(confirm);
        pollUntil(() -> LocalThemes.list(context).stream()
                        .anyMatch(theme -> seededId.equals(theme.id)),
                "Seeded theme survives delete cancel");

        clickButton(manager, android.R.id.button2);
        awaitDetached(manager);
    }

    @Test public void deleteConfirmReopensEmptyManager() throws Exception {
        View manager = showManager();
        assertNotNull("Seeded row present", findTextExact(manager, THEME_NAME));
        View actions = openActions(manager);
        clickListItem(actions, 4);
        View confirm = pollByTitle(context.getString(R.string.theme_editor_delete), 30_000);
        assertNotNull("Delete confirmation shown", confirm);

        clickButton(confirm, android.R.id.button1);
        awaitDetached(confirm);
        // The reopen replaces the stale manager inside showManager, so a
        // title poll alone can capture the outgoing dialog; rescan until a
        // manager window actually shows the empty state without the row.
        View reopened = pollManagerWithoutSeed(30_000);
        assertNotNull("Reopened manager omits the deleted row",
                reopened);
        pollUntil(() -> LocalThemes.list(context).stream()
                        .noneMatch(theme -> seededId.equals(theme.id)),
                "Seeded theme deleted");

        clickButton(reopened, android.R.id.button2);
        awaitDetached(reopened);
    }

    private View showManager() throws Exception {
        instrumentation.runOnMainSync(() -> ThemeEditorDialog.show(host, null, null, null));
        View manager = pollByTitle(context.getString(R.string.my_themes), 30_000);
        assertNotNull("Theme manager shown", manager);
        pollUntil(() -> findTextExact(manager, THEME_NAME) != null
                || findTextContaining(manager,
                        context.getString(R.string.theme_editor_empty)) != null,
                "Manager list settled");
        return manager;
    }

    private View openActions(View manager) throws Exception {
        clickListItem(manager, 0);
        View actions = pollByTitle(THEME_NAME, 30_000);
        assertNotNull("Theme actions shown", actions);
        return actions;
    }

    private View managerRow(View manager) {
        TextView title = findTextExact(manager, THEME_NAME);
        if (title == null) return null;
        View row = title;
        for (int i = 0; i < 2 && row.getParent() instanceof View; i++) {
            row = (View) row.getParent();
        }
        return row;
    }

    private void clickListItem(View dialog, int index) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = all(dialog, ListView.class).stream().findFirst().orElse(null);
            assertNotNull("Dialog list present", list);
            assertTrue("List has item " + index, list.getChildCount() > index);
            View child = list.getChildAt(index);
            assertTrue("List item click handled", list.performItemClick(child, index, index));
        });
        instrumentation.waitForIdleSync();
    }

    private int dp48() {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
    }

    private void reloadThemeRegistry() {
        io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.reload(context);
    }

    private NestedScrollView climbScroll(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor instanceof NestedScrollView found) return found;
            cursor = (View) cursor.getParent();
        }
        return null;
    }

    private void assertAppFontOnMain(TextView view, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertAppFont(view, role));
    }

    private View pollManagerWithoutSeed(long timeoutMs) throws InterruptedException {
        String title = context.getString(R.string.my_themes);
        String empty = context.getString(R.string.theme_editor_empty);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (!title.contentEquals(candidate.getText())) continue;
                if (findTextExact(root, THEME_NAME) == null
                        && LocalThemes.list(context).stream().noneMatch(theme -> seededId.equals(theme.id))
                        && (LocalThemes.list(context).isEmpty() == (findTextContaining(root, empty) != null))) {
                    return root;
                }
            }
            Thread.sleep(200);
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

    private TextView findTextContaining(View root, String needle) {
        if (needle == null || needle.isEmpty()) return null;
        for (TextView text : all(root, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) {
                return text;
            }
        }
        return null;
    }

    private TextView findTextExact(View root, String text) {
        if (text == null) return null;
        for (TextView view : all(root, TextView.class)) {
            if (view.getText() != null && text.contentEquals(view.getText())) {
                return view;
            }
        }
        return null;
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
