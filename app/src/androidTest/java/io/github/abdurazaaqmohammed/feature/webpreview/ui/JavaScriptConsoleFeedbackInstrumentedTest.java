package io.github.abdurazaaqmohammed.feature.webpreview.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry;
import io.github.abdurazaaqmohammed.feature.webpreview.tools.JavaScriptConsole;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * JavaScriptConsoleActivity feedback routing (Wave F): both raw
 * `Toast.makeText` sites (project-load failure post, copied-details
 * confirmation) now route through `MpFeedback` helpers. This layout
 * has no bottom bar, so presentation falls back to Toast; legs assert
 * the observable contracts — both helper overloads completing on the
 * real launched screen. The load-failure and details-copy legs need a
 * failing project load / a populated console entry and are not driven
 * here. Captured logs, the level filter, the search query and the
 * log-list scroll also survive plain recreation via the saved-state
 * bundle (previously only the minimize-parked path restored state).
 */
@SdkSuppress(minSdkVersion = 29)
public class JavaScriptConsoleFeedbackInstrumentedTest {

    private static final String MARKER = "probe-js-console-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private JavaScriptConsoleActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (JavaScriptConsoleActivity) instrumentation.startActivitySync(
                new Intent(context, JavaScriptConsoleActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.findViewById(R.id.jc_toolbar) != null, "Toolbar present");
    }

    @After public void tearDown() {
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

    @Test public void feedbackHelpersComplete() throws Exception {
        Method byText = JavaScriptConsoleActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = JavaScriptConsoleActivity.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(host, MARKER);
                byRes.invoke(host, R.string.wp_jc_copied);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void logsFilterSearchAndScrollRestoredAcrossRecreation() throws Exception {
        JavaScriptConsole console = fieldOf(host, "console");
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < 40; i++) {
                console.append(ConsoleLogEntry.LogLevel.WARN,
                        "probemarker-warn-" + i, "", 0, "", "", 0);
            }
            for (int i = 0; i < 5; i++) {
                console.append(ConsoleLogEntry.LogLevel.LOG,
                        "probemarker-log-" + i, "", 0, "", "", 0);
            }
            for (int i = 0; i < 5; i++) {
                console.append(ConsoleLogEntry.LogLevel.WARN,
                        "other-warn-" + i, "", 0, "", "", 0);
            }
        });
        pollUntil(() -> adapterCount() == 50, "All seeded entries shown");
        instrumentation.runOnMainSync(() -> {
            ((TextInputEditText) host.findViewById(R.id.jc_search_input))
                    .setText("probemarker");
            ((ChipGroup) host.findViewById(R.id.jc_filter_chips)).check(R.id.jc_chip_warn);
        });
        pollUntil(() -> adapterCount() == 40, "WARN + marker filter applied");
        pollUntil(() -> logList().getHeight() > 0, "Log list laid out");
        instrumentation.runOnMainSync(() -> logList().scrollBy(0, logList().getHeight() / 2));
        int[] firstBefore = {-1};
        pollUntil(() -> {
            firstBefore[0] = firstVisible();
            return firstBefore[0] > 0;
        }, "Log list scrolled");
        final int expectedFirst = firstBefore[0];

        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                JavaScriptConsoleActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            JavaScriptConsoleActivity restored = (JavaScriptConsoleActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("JS console recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();

        int[] diag = {-1, -1};
        boolean[] restoredOk = {false};
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline && !restoredOk[0]) {
            instrumentation.runOnMainSync(() -> {
                try {
                    diag[0] = adapterCount();
                    diag[1] = firstVisible();
                    Object level = fieldOf(host, "activeLevelFilter");
                    CharSequence query = ((TextInputEditText)
                            host.findViewById(R.id.jc_search_input)).getText();
                    restoredOk[0] = diag[0] == 40 && diag[1] == expectedFirst
                            && level == ConsoleLogEntry.LogLevel.WARN
                            && query != null && "probemarker".contentEquals(query);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            if (!restoredOk[0]) Thread.sleep(200);
        }
        assertTrue("Logs/filter/search/scroll restored (count=" + diag[0]
                + " expected=40 firstVisible=" + diag[1]
                + " expected=" + expectedFirst + ")", restoredOk[0]);
    }

    private int adapterCount() {
        try {
            Object adapter = fieldOf(host, "adapter");
            return ((RecyclerView.Adapter<?>) adapter).getItemCount();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private RecyclerView logList() {
        try {
            return fieldOf(host, "logList");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private int firstVisible() {
        return ((LinearLayoutManager) logList().getLayoutManager())
                .findFirstVisibleItemPosition();
    }

    @SuppressWarnings("unchecked")
    private static <T> T fieldOf(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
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
