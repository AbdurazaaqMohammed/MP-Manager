package io.github.abdu.ui.main;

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
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.data.prefs.McpPrefs;
import io.github.abdu.ui.mcp.McpServerActivity;
import io.github.abdu.ui.main.MainActivity;

/**
 * TalkBack/RTL gate (Wave A): accessibility-node semantics TalkBack
 * speaks on a migrated settings surface (MCP auth switch checkable state
 * + persistence, labeled port field, toggle button), and RTL mirroring
 * of the START sidebar drawer under a forced RTL decor. Real TalkBack
 * speech/gesture acceptance still needs a human pass; these legs assert
 * the node/layout contracts it reads.
 */
@SdkSuppress(minSdkVersion = 29)
public class TalkBackRtlGateInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity mainHost;
    private McpServerActivity mcpHost;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> McpPrefs.setAuthEnabled(context, true));
    }

    @After public void tearDown() throws Exception {
        if (mcpHost != null && !mcpHost.isDestroyed()) {
            instrumentation.runOnMainSync(() -> mcpHost.finish());
            instrumentation.waitForIdleSync();
        }
        if (mainHost != null && !mainHost.isDestroyed()) {
            instrumentation.runOnMainSync(() -> mainHost.finish());
            instrumentation.waitForIdleSync();
        }
        mcpHost = null;
        mainHost = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
        }
    }

    @Test public void mcpSwitchAndFieldAccessibilityNodes() throws Exception {
        mcpHost = (McpServerActivity) instrumentation.startActivitySync(
                new Intent(context, McpServerActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> mcpHost.findViewById(R.id.mcpAuthSwitch) != null
                && mcpHost.findViewById(R.id.mcpAuthSwitch).isShown(), "MCP panel laid out");

        instrumentation.runOnMainSync(() -> {
            View switchView = mcpHost.findViewById(R.id.mcpAuthSwitch);
            AccessibilityNodeInfo node = switchView.createAccessibilityNodeInfo();
            assertTrue("Auth switch is checkable for TalkBack", node.isCheckable());
            assertTrue("Auth switch starts checked (pref seeded true)", node.isChecked());
            assertEquals("Switch label is its text",
                    mcpHost.getString(R.string.mcp_auth_switch),
                    String.valueOf(node.getText()));
            assertTrue("Token visible while auth on",
                    mcpHost.findViewById(R.id.mcpToken).getVisibility() == View.VISIBLE);

            View port = mcpHost.findViewById(R.id.mcpPort);
            AccessibilityNodeInfo portNode = port.createAccessibilityNodeInfo();
            assertEquals("Port field hint is spoken",
                    mcpHost.getString(R.string.port),
                    String.valueOf(portNode.getHintText()));

            View toggle = mcpHost.findViewById(R.id.mcpToggle);
            AccessibilityNodeInfo toggleNode = toggle.createAccessibilityNodeInfo();
            assertTrue("Start/stop button is clickable", toggleNode.isClickable());
            assertEquals("Toggle label matches action string",
                    mcpHost.getString(R.string.mcp_start),
                    String.valueOf(toggleNode.getText()));

            // Toggle off: node state, pref and token visibility follow.
            // (performClick returns false for this MaterialSwitch in the
            // harness; setChecked drives the same listener path.)
            ((android.widget.CompoundButton) switchView).setChecked(false);
            AccessibilityNodeInfo offNode = switchView.createAccessibilityNodeInfo();
            assertFalse("Auth switch unchecked after toggle", offNode.isChecked());
            assertFalse("Auth pref persisted off", McpPrefs.authEnabled(mcpHost));
            assertEquals("Token hidden while auth off", View.GONE,
                    mcpHost.findViewById(R.id.mcpToken).getVisibility());
        });
    }

    @Test public void rtlDecorMirrorsStartDrawerToRightEdge() throws Exception {
        mainHost = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();

        instrumentation.runOnMainSync(() -> {
            assertFalse("DrawerLayout present",
                    mainHost.drawerLayout == null);
            mainHost.getWindow().getDecorView().setLayoutDirection(
                    View.LAYOUT_DIRECTION_RTL);
            mainHost.getWindow().getDecorView().requestLayout();
        });
        instrumentation.waitForIdleSync();
        Thread.sleep(800);

        instrumentation.runOnMainSync(() -> {
            View decor = mainHost.getWindow().getDecorView();
            assertEquals("Decor reports RTL", View.LAYOUT_DIRECTION_RTL,
                    decor.getLayoutDirection());
            View drawer = mainHost.findViewById(R.id.sidebar_drawer);
            assertNotNull("Sidebar drawer present", drawer);
            // START gravity mirrors to the right edge under RTL: the
            // (closed, translated) drawer lays out on the right half.
            assertTrue("START drawer laid out at the right edge under RTL: left="
                            + drawer.getLeft() + " parentW="
                            + ((View) drawer.getParent()).getWidth(),
                    drawer.getLeft() >= ((View) drawer.getParent()).getWidth() / 2);
        });
        instrumentation.runOnMainSync(() -> decorResetRtl(mainHost));
    }

    private void decorResetRtl(MainActivity activity) {
        activity.getWindow().getDecorView().setLayoutDirection(
                View.LAYOUT_DIRECTION_INHERIT);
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
