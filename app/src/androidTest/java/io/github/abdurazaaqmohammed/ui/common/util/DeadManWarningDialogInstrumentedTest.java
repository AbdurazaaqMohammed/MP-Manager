package io.github.abdurazaaqmohammed.ui.common.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * DeadManWarningDialog countdown gate (Wave B): builder-context body with
 * app fonts and a bounded scroll; timer/bind/on-cancel contracts preserved
 * (positive disabled during countdown, enables with the proceed label;
 * Cancel routes to the cancellation callback; the neutral rules button
 * stacks the protected-rules dialog). The staging-confirm fallback dialog
 * (protection disabled) proceeds on OK.
 */
@SdkSuppress(minSdkVersion = 29)
public class DeadManWarningDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "deadman-warning-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath())
                .putBoolean(DeadManProtectionManager.PREF_DEAD_MAN_ENABLED, false)
                .commit()));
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

    @Test public void countdownGateEnablesThenProceeds() throws Exception {
        AtomicBoolean proceeded = new AtomicBoolean();
        AtomicBoolean cancelled = new AtomicBoolean();
        DeadManProtectionManager.RiskReport report = new DeadManProtectionManager.RiskReport(
                true, true, "Gate summary text",
                Collections.singletonList("reason one"),
                Collections.singletonList("/system/build.prop"), 2);
        DeadManWarningDialog.confirmReport(host, report, "Proceed now",
                () -> proceeded.set(true), () -> cancelled.set(true));
        View dialog = pollByTitle(context.getString(R.string.dead_man_title_critical), 30_000);
        assertNotNull("Countdown gate shown", dialog);

        TextView reasons = findTextContaining(dialog, "Gate summary text");
        assertNotNull("Summary rendered", reasons);
        assertAppFontOnMain(reasons, "gate summary");
        TextView hint = findTextContaining(dialog,
                context.getString(R.string.dead_man_countdown_hint, 2));
        assertNotNull("Countdown hint rendered", hint);
        assertAppFontOnMain(hint, "countdown hint");
        TextView targets = findTextContaining(dialog, "/system/build.prop");
        assertNotNull("Target rendered", targets);
        assertEquals("Targets keep intentional monospace",
                Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL), targets.getTypeface());
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "gate title");
            assertAppFont(dialog.findViewById(android.R.id.button2), "gate cancel");
            assertAppFont(dialog.findViewById(android.R.id.button3), "gate rules");
        });

        NestedScrollView scroll = climbScroll(reasons);
        assertNotNull("Bounded scroll body present", scroll);
        NestedScrollView boundedScroll = scroll;
        pollUntil(() -> boundedScroll.getHeight() > 0 && boundedScroll.isLaidOut(),
                "Gate body laid out");
        int cap55 = Math.round(
                context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        assertTrue("Scroll body respects the 55% cap (height=" + boundedScroll.getHeight()
                        + ", cap=" + cap55 + ")",
                boundedScroll.getHeight() <= cap55 + 2);

        pollUntil(() -> {
            Button positive = dialog.findViewById(android.R.id.button1);
            return positive != null && positive.isEnabled()
                    && "Proceed now".contentEquals(positive.getText());
        }, "Positive enables with the proceed label after the countdown");
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        assertTrue("Countdown completion proceeds", proceeded.get());
        assertFalse("Proceed does not cancel", cancelled.get());
    }

    @Test public void countdownGateCancelRoutesToCallback() throws Exception {
        AtomicBoolean proceeded = new AtomicBoolean();
        AtomicBoolean cancelled = new AtomicBoolean();
        DeadManProtectionManager.RiskReport report = new DeadManProtectionManager.RiskReport(
                true, false, "Second gate summary",
                Collections.singletonList("reason"), Collections.emptyList(), 30);
        DeadManWarningDialog.confirmReport(host, report, "Proceed now",
                () -> proceeded.set(true), () -> cancelled.set(true));
        View dialog = pollByTitle(context.getString(R.string.dead_man_title), 30_000);
        assertNotNull("Countdown gate shown", dialog);
        // Positive stays disabled during the long countdown.
        pollUntil(() -> {
            Button positive = dialog.findViewById(android.R.id.button1);
            return positive != null && !positive.isEnabled();
        }, "Positive disabled during countdown");
        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        assertTrue("Cancel routes to the cancellation callback", cancelled.get());
        assertFalse("Cancel does not proceed", proceeded.get());
    }

    @Test public void stagingConfirmOkProceedsWhenProtectionDisabled() throws Exception {
        AtomicBoolean proceeded = new AtomicBoolean();
        boolean accepted = DeadManWarningDialog.guardSystemWrite(
                host, "/system/etc/hosts", true, () -> proceeded.set(true));
        assertTrue("Staging guard takes the confirmation path", accepted);
        View dialog = pollByTitle(context.getString(R.string.editor_write_system), 30_000);
        assertNotNull("Staging confirmation shown", dialog);
        instrumentation.runOnMainSync(() -> {
            TextView message = dialog.findViewById(android.R.id.message);
            assertEquals(context.getString(R.string.editor_write_system_msg, "/system/etc/hosts"),
                    String.valueOf(message.getText()));
            assertAppFont(message, "staging message");
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "staging title");
            assertAppFont(dialog.findViewById(android.R.id.button1), "staging OK");
        });
        assertButton48(dialog, android.R.id.button1);
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        assertTrue("Staging OK proceeds", proceeded.get());
    }

    @Test public void neutralRulesButtonStacksRulesDialog() throws Exception {
        AtomicBoolean cancelled = new AtomicBoolean();
        DeadManProtectionManager.RiskReport report = new DeadManProtectionManager.RiskReport(
                true, false, "Rules gate summary",
                Collections.singletonList("reason"), Collections.emptyList(), 30);
        DeadManWarningDialog.confirmReport(host, report, "Proceed now",
                () -> { }, () -> cancelled.set(true));
        View dialog = pollByTitle(context.getString(R.string.dead_man_title), 30_000);
        assertNotNull("Countdown gate shown", dialog);
        clickButton(dialog, android.R.id.button3);
        View rules = pollByTitle(context.getString(R.string.dead_man_rules_title), 30_000);
        assertNotNull("Protected-rules dialog stacked", rules);
        clickButton(rules, android.R.id.button1);
        awaitDetached(rules);
        assertTrue("Gate still showing under the rules dialog",
                isAttached(dialog));
        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        assertTrue("Gate cancel still routes", cancelled.get());
    }

    private NestedScrollView climbScroll(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor instanceof NestedScrollView found) return found;
            cursor = (View) cursor.getParent();
        }
        return null;
    }

    private boolean isAttached(View view) throws Exception {
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = view.isAttachedToWindow());
        return ok[0];
    }

    private void assertAppFontOnMain(TextView view, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertAppFont(view, role));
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
                Typeface.create(font, style), actual);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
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
