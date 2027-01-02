package io.github.abdu.ui.viewer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.os.ParcelFileDescriptor;
import android.widget.TextView;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;

import androidx.preference.PreferenceManager;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.viewer.SharedEntryActivity;

/**
 * SharedEntryActivity feedback routing: every former
 * `Extensions.showMessage` site now routes through `MpFeedback`. This
 * layout has no bottom bar, so presentation falls back to Toast; legs
 * assert the observable contracts — the shared helper completing, and the
 * locate guard returning silently for a text-only share.
 */
@SdkSuppress(minSdkVersion = 29)
public class SharedEntryFeedbackInstrumentedTest {

    private static final String MARKER = "probe-shared-entry-marker";
    private static final String SHARED_TEXT = "probe shared text";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedEntryActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so the activity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (SharedEntryActivity) instrumentation.startActivitySync(
                new Intent(context, SharedEntryActivity.class)
                        .setAction(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, SHARED_TEXT)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> SHARED_TEXT.equals(fieldValue("sharedText")),
                "Shared text parsed");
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
    }

    @Test public void feedbackHelperCompletesWithoutDialog() throws Exception {
        Method feedback = SharedEntryActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        feedback.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                feedback.invoke(host, MARKER);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertFalse("Feedback helper shows no dialog", hasDialogWindow());
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void locateGuardReturnsSilentlyForTextOnlyShare() throws Exception {
        Method locate = SharedEntryActivity.class.getDeclaredMethod("openLocate");
        locate.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                locate.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertFalse("Locate guard shows no dialog", hasDialogWindow());
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void viewHandlerUsesOwnTask() throws Exception {
        ActivityInfo info = context.getPackageManager().getActivityInfo(
                new ComponentName(context, SharedEntryActivity.class), 0);
        assertEquals("Shared entry must use its own task",
                ActivityInfo.LAUNCH_SINGLE_TASK, info.launchMode);
        assertEquals("Shared entry task must stay in Recents",
                0, info.flags & ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS);
        assertEquals("Shared entry must not finish on leave",
                0, info.flags & ActivityInfo.FLAG_NO_HISTORY);
    }

    @Test public void newShareReplacesContentInExistingInstance() throws Exception {
        String next = "second shared text";
        instrumentation.runOnMainSync(() -> host.onNewIntent(
                new Intent(context, SharedEntryActivity.class)
                        .setAction(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, next)));
        instrumentation.waitForIdleSync();
        pollUntil(() -> next.equals(fieldValue("sharedText")), "New share text parsed");
        pollUntil(() -> next.contentEquals(
                        ((TextView) host.findViewById(R.id.sharedEntryName)).getText()),
                "New share text shown");
    }

    @Test public void toolbarNavigationIsLabeledClose() throws Exception {
        instrumentation.runOnMainSync(() -> {
            MaterialToolbar toolbar = host.findViewById(R.id.sharedEntryToolbar);
            assertNotNull("Shared-entry toolbar present", toolbar);
            assertEquals("Close icon labeled as close, not navigate-up",
                    context.getString(R.string.close),
                    String.valueOf(toolbar.getNavigationContentDescription()));
        });
    }

    @Test public void hintLabelsUseOnSurfaceVariantToken() throws Exception {
        instrumentation.runOnMainSync(() -> {
            TextView hint = host.findViewById(R.id.sharedEntryPathHint);
            assertNotNull("Path hint present", hint);
            assertEquals("Hint uses colorOnSurfaceVariant token",
                    MaterialColors.getColor(host,
                            com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                    hint.getCurrentTextColor());
            TextView meta = host.findViewById(R.id.sharedEntryMeta);
            assertNotNull("Meta label present", meta);
            assertEquals("Meta uses colorOnSurfaceVariant token",
                    MaterialColors.getColor(host,
                            com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                    meta.getCurrentTextColor());
        });
    }

    private boolean hasDialogWindow() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown()
                    || root == host.getWindow().peekDecorView()) continue;
            if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null) return true;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private <T> T fieldValue(String name) {
        try {
            Field field = SharedEntryActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(host);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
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
