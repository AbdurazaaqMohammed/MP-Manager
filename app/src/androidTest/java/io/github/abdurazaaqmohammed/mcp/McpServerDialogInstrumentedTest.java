package io.github.abdurazaaqmohammed.mcp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.McpPrefs;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.mcp.McpServerActivity;

/**
 * MCP server panel (Wave F): BaseDialog construction with builder-context
 * MpFields input, shared horizontal action sizing, app-font dialog chrome,
 * 48dp page/dialog targets and MpFeedback-routed feedback (Toast path —
 * no keyboard in these legs, so feedback text itself is not asserted).
 * Drives the real add-rule flow (path field -> mode chooser -> rule row)
 * and the delete confirmation (cancel keeps, OK removes) over seeded
 * prefs, across light/dark/black for the page chrome leg. Unsaved
 * port/home edits and the page scroll survive plain recreation (the
 * rule rows are re-rendered on the recreated instance as the running
 * service's refresh would).
 */
@SdkSuppress(minSdkVersion = 29)
public class McpServerDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private McpServerActivity host;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fontFile = new File(context.getFilesDir(), "mcp-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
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
        if (fontFile != null) fontFile.delete();
    }

    @Test public void pageChromeAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            instrumentation.runOnMainSync(() -> {
                McpPrefs.setAuthEnabled(context, true);
                McpPrefs.setRulesJson(context, "[]");
            });
            openHost(theme);
            pollPageReady();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                View toolbar = host.findViewById(R.id.mcp_toolbar);
                boolean upLabelled = false;
                String up = host.getString(
                        androidx.appcompat.R.string.abc_action_bar_up_description);
                for (View child : all(toolbar, View.class)) {
                    CharSequence desc = child.getContentDescription();
                    if (desc != null && up.contentEquals(desc)) upLabelled = true;
                }
                assertTrue("Toolbar up description present", upLabelled);
                for (int id : new int[]{R.id.mcpToggle, R.id.mcpAddRule, R.id.mcpApply,
                        R.id.mcpAuthSwitch, R.id.mcpUrl, R.id.mcpToken}) {
                    View view = host.findViewById(id);
                    assertNotNull("View present: " + id, view);
                    assertTrue("48dp target: " + id + " h=" + view.getHeight(),
                            view.getHeight() >= dp(48));
                }
                assertAppFont(host.findViewById(R.id.mcpPort), "port input");
                assertAppFont(host.findViewById(R.id.mcpHome), "home input");
                assertAppFont(host.findViewById(R.id.mcpStatus), "status label");
                assertAppFont(host.findViewById(R.id.mcpAuthSwitch), "auth switch");
            });
            closeHost();
        }
    }

    @Test public void addRuleDialogAndModeChooser() throws Exception {
        instrumentation.runOnMainSync(() -> McpPrefs.setRulesJson(context, "[]"));
        openHost(BuiltInThemes.LIGHT_ID);
        pollPageReady();

        View addButton = host.findViewById(R.id.mcpAddRule);
        instrumentation.runOnMainSync(() -> assertTrue(addButton.performClick()));
        View dialog = pollByTitle(host.getString(R.string.mcp_add_rule), 30_000);
        assertNotNull("Add-rule dialog shown", dialog);
        pollDialogReady(dialog);

        final EditText[] inputHolder = new EditText[1];
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "add-rule title");
            List<TextInputLayout> fields = all(dialog, TextInputLayout.class);
            assertFalse("Outlined MpFields field present", fields.isEmpty());
            TextInputLayout field = fields.get(0);
            assertEquals("Field label is the path hint",
                    host.getString(R.string.mcp_rule_path_hint),
                    String.valueOf(field.getHint()));
            inputHolder[0] = field.getEditText();
            assertNotNull("Field edit text present", inputHolder[0]);
            assertAppFont(inputHolder[0], "path input");
            inputHolder[0].setText("/sdcard/mcp-test-rule");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);
        clickButton(dialog, android.R.id.button1);

        View modeDialog = pollByTitle(host.getString(R.string.mcp_rule_mode_title), 30_000);
        assertNotNull("Mode chooser shown", modeDialog);
        pollUntil(() -> firstList(modeDialog) != null
                && firstList(modeDialog).getChildCount() >= 3, "Mode rows laid out");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(modeDialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "mode title");
            ListView list = firstList(modeDialog);
            List<String> items = new ArrayList<>();
            for (int i = 0; i < list.getChildCount(); i++) {
                View child = list.getChildAt(i);
                if (child instanceof TextView text) {
                    items.add(String.valueOf(text.getText()));
                    assertAppFont(text, "mode item " + items.size());
                }
            }
            assertEquals("Mode items in order",
                    List.of(McpPathPolicy.MODE_RW, McpPathPolicy.MODE_RO,
                            McpPathPolicy.MODE_DENY).toString(), items.toString());
            assertTrue("Mode click handled",
                    list.performItemClick(list.getChildAt(1), 1, 1));
        });
        instrumentation.waitForIdleSync();
        pollUntil(() -> McpPrefs.getRulesJson(context).contains("/sdcard/mcp-test-rule")
                && McpPrefs.getRulesJson(context).contains("\"mode\":\"ro\""),
                "Rule persisted with ro mode");

        instrumentation.runOnMainSync(() -> {
            View container = host.findViewById(R.id.mcpRulesContainer);
            TextView row = textByValue(container,
                    host.getString(R.string.mcp_rule_row, "ro", "/sdcard/mcp-test-rule"));
            assertTrue("Rule row keeps a 48dp target", row.getHeight() >= dp(48));
            assertAppFont(row, "rule row");
        });
    }

    @Test public void deleteRuleConfirmationCancelAndConfirm() throws Exception {
        instrumentation.runOnMainSync(() -> McpPrefs.setRulesJson(context,
                "[{\"path\":\"/sdcard/seeded\",\"mode\":\"deny\"}]"));
        openHost(BuiltInThemes.LIGHT_ID);
        pollPageReady();
        // Rows render after a rule add; add one so the seeded row renders too.
        View addButton = host.findViewById(R.id.mcpAddRule);
        instrumentation.runOnMainSync(() -> assertTrue(addButton.performClick()));
        View dialog = pollByTitle(host.getString(R.string.mcp_add_rule), 30_000);
        assertNotNull("Add-rule dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            EditText input = all(dialog, TextInputLayout.class).get(0).getEditText();
            input.setText("/sdcard/second");
        });
        clickButton(dialog, android.R.id.button1);
        View modeDialog = pollByTitle(host.getString(R.string.mcp_rule_mode_title), 30_000);
        assertNotNull("Mode chooser shown", modeDialog);
        pollUntil(() -> firstList(modeDialog) != null
                && firstList(modeDialog).getChildCount() >= 3, "Mode rows laid out");
        instrumentation.runOnMainSync(() -> {
            ListView list = firstList(modeDialog);
            assertTrue(list.performItemClick(list.getChildAt(0), 0, 0));
        });
        instrumentation.waitForIdleSync();
        pollUntil(() -> McpPrefs.getRulesJson(context).contains("/sdcard/second"),
                "Second rule persisted");

        final View[] seededRow = new View[1];
        pollUntil(() -> {
            String label = host.getString(R.string.mcp_rule_row, "deny", "/sdcard/seeded");
            seededRow[0] = all(host.findViewById(R.id.mcpRulesContainer), TextView.class).stream()
                    .filter(view -> label.contentEquals(view.getText())).findFirst().orElse(null);
            return seededRow[0] != null && seededRow[0].isShown();
        }, "Seeded rule row rendered");
        instrumentation.runOnMainSync(() -> {
            assertTrue("Seeded row click handled", seededRow[0].performClick());
        });
        View confirm = pollByTitle(host.getString(R.string.mcp_delete_rule), 30_000);
        assertNotNull("Delete confirmation shown", confirm);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(confirm.findViewById(androidx.appcompat.R.id.alertTitle),
                    "delete title");
            assertAppFont(confirm.findViewById(android.R.id.message), "delete message");
            assertEquals(host.getString(R.string.mcp_delete_rule_msg),
                    String.valueOf(((TextView) confirm.findViewById(android.R.id.message))
                            .getText()));
        });
        assertButton48(confirm, android.R.id.button1);
        assertButton48(confirm, android.R.id.button2);

        clickButton(confirm, android.R.id.button2); // Cancel
        awaitDetached(confirm);
        instrumentation.runOnMainSync(() -> assertTrue("Cancel keeps the rule",
                McpPrefs.getRulesJson(context).contains("/sdcard/seeded")));

        instrumentation.runOnMainSync(() -> assertTrue(seededRow[0].performClick()));
        View confirm2 = pollByTitle(host.getString(R.string.mcp_delete_rule), 30_000);
        assertNotNull("Delete confirmation reshown", confirm2);
        clickButton(confirm2, android.R.id.button1); // OK
        instrumentation.waitForIdleSync();
        pollUntil(() -> !McpPrefs.getRulesJson(context).contains("/sdcard/seeded")
                && McpPrefs.getRulesJson(context).contains("/sdcard/second"),
                "Seeded rule removed, second kept");
    }

    @Test public void unsavedInputsAndScrollRestoredAcrossRecreation() throws Exception {
        StringBuilder rules = new StringBuilder("[");
        for (int i = 0; i < 40; i++) {
            if (i > 0) rules.append(',');
            rules.append("{\"path\":\"/probe/path").append(i).append("\",\"mode\":\"ro\"}");
        }
        rules.append(']');
        final String rulesJson = rules.toString();
        instrumentation.runOnMainSync(() -> McpPrefs.setRulesJson(context, rulesJson));
        openHost(BuiltInThemes.LIGHT_ID);
        pollPageReady();
        invokeRenderRules();
        pollUntil(() -> ((ViewGroup) host.findViewById(R.id.mcpRulesContainer))
                        .getChildCount() == 41,
                "Seeded rule rows rendered");
        instrumentation.runOnMainSync(() -> {
            ((EditText) host.findViewById(R.id.mcpPort)).setText("12345");
            ((EditText) host.findViewById(R.id.mcpHome)).setText("/probe/home");
        });
        pollUntil(() -> {
            ScrollView scroll = pageScroll();
            return scroll.getHeight() > 0 && scroll.getChildCount() > 0
                    && scroll.getChildAt(0).getHeight() > scroll.getHeight();
        }, "Page content taller than viewport");
        instrumentation.runOnMainSync(() -> {
            ScrollView scroll = pageScroll();
            scroll.scrollBy(0, scroll.getHeight() / 2);
        });
        int[] before = {-1};
        pollUntil(() -> {
            before[0] = pageScroll().getScrollY();
            return before[0] > 0;
        }, "Page scrolled");
        final int expectedScrollY = before[0];

        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                McpServerActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            McpServerActivity restored = (McpServerActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("MCP panel recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();

        String[] texts = {null, null};
        boolean[] inputsOk = {false};
        long inputsDeadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < inputsDeadline && !inputsOk[0]) {
            instrumentation.runOnMainSync(() -> {
                texts[0] = ((EditText) host.findViewById(R.id.mcpPort)).getText().toString();
                texts[1] = ((EditText) host.findViewById(R.id.mcpHome)).getText().toString();
                inputsOk[0] = "12345".equals(texts[0]) && "/probe/home".equals(texts[1]);
            });
            if (!inputsOk[0]) Thread.sleep(200);
        }
        assertTrue("Unsaved port/home restored (port=" + texts[0] + " home=" + texts[1] + ")",
                inputsOk[0]);

        invokeRenderRules();
        int[] diag = {-1};
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline
                && Math.abs(diag[0] - expectedScrollY) > 2) {
            instrumentation.runOnMainSync(() -> diag[0] = pageScroll().getScrollY());
            if (Math.abs(diag[0] - expectedScrollY) > 2) Thread.sleep(200);
        }
        assertTrue("Page scroll restored (scrollY=" + diag[0]
                + " expected=" + expectedScrollY + ")",
                Math.abs(diag[0] - expectedScrollY) <= 2);
    }

    private void invokeRenderRules() throws Exception {
        Method renderRules = McpServerActivity.class.getDeclaredMethod("renderRules");
        renderRules.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                renderRules.invoke(host);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private ScrollView pageScroll() {
        List<ScrollView> scrolls = all(host.getWindow().getDecorView(), ScrollView.class);
        assertFalse("Page ScrollView present", scrolls.isEmpty());
        return scrolls.get(0);
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (McpServerActivity) instrumentation.startActivitySync(new Intent(context,
                McpServerActivity.class).addFlags(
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

    private void pollPageReady() throws Exception {
        pollUntil(() -> {
            View add = host.findViewById(R.id.mcpAddRule);
            return add != null && add.getHeight() >= dp(48) && add.isShown();
        }, "MCP page laid out");
    }

    private void pollDialogReady(View dialog) throws Exception {
        pollUntil(() -> {
            View ok = dialog.findViewById(android.R.id.button1);
            return ok != null && ok.getHeight() >= dp(48);
        }, "Dialog actions laid out at 48dp");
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

    private ListView firstList(View root) {
        List<ListView> lists = all(root, ListView.class);
        return lists.isEmpty() ? null : lists.get(0);
    }

    private TextView textByValue(View root, String text) {
        for (TextView view : all(root, TextView.class)) {
            if (text.contentEquals(view.getText())) return view;
        }
        throw new AssertionError("Text missing: " + text);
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
            if (owner instanceof android.app.Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity activity ? activity : null;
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
                java.util.Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
