package io.github.abdurazaaqmohammed.ui.viewer.compare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareAxmlActivity;

/**
 * CompareAxmlActivity feedback routing (Wave E): the single raw
 * `Toast.makeText` site (report copied confirmation) now routes
 * through `MpFeedback` helpers. These layouts have no bottom bar, so
 * presentation falls back to Toast; legs assert the observable
 * contracts — both helper overloads completing on the real launched
 * comparator. The copy leg needs a loaded comparison result and is
 * not driven here. Summary/empty labels in both axml layouts resolve
 * the `colorOnSurfaceVariant` token.
 */
@SdkSuppress(minSdkVersion = 29)
public class CompareAxmlFeedbackInstrumentedTest {

    private static final String MARKER = "probe-compare-axml-marker";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private CompareAxmlActivity host;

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
        host = (CompareAxmlActivity) instrumentation.startActivitySync(
                new Intent(context, CompareAxmlActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.findViewById(R.id.axml_summary) != null, "Summary view present");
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
        Method byText = CompareAxmlActivity.class.getDeclaredMethod(
                "feedback", CharSequence.class);
        byText.setAccessible(true);
        Method byRes = CompareAxmlActivity.class.getDeclaredMethod("feedback", int.class);
        byRes.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                byText.invoke(host, MARKER);
                byRes.invoke(host, R.string.axml_report_copied);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(400);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void summaryLabelsUseOnSurfaceVariantToken() throws Exception {
        instrumentation.runOnMainSync(() -> {
            int token = MaterialColors.getColor(host,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
            TextView summary = host.findViewById(R.id.axml_summary);
            assertNotNull("Axml summary present", summary);
            assertEquals("Summary uses colorOnSurfaceVariant token",
                    token, summary.getCurrentTextColor());
            TextView empty = host.findViewById(R.id.axml_empty);
            assertNotNull("Axml empty label present", empty);
            assertEquals("Empty label uses colorOnSurfaceVariant token",
                    token, empty.getCurrentTextColor());
            View files = LayoutInflater.from(host).inflate(
                    R.layout.activity_compare_axml_files, null);
            TextView detail = files.findViewById(R.id.axml_summary_detail);
            assertNotNull("Files summary detail present", detail);
            assertEquals("Files detail uses colorOnSurfaceVariant token",
                    token, detail.getCurrentTextColor());
            TextView filesEmpty = files.findViewById(R.id.axml_empty);
            assertNotNull("Files empty label present", filesEmpty);
            assertEquals("Files empty label uses colorOnSurfaceVariant token",
                    token, filesEmpty.getCurrentTextColor());
        });
    }

    @Test public void itemRowDetailLabelsUseOnSurfaceVariantToken() throws Exception {
        instrumentation.runOnMainSync(() -> {
            int token = MaterialColors.getColor(host,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
            View fileRow = LayoutInflater.from(host).inflate(R.layout.item_axml_file, null);
            TextView fileDetail = fileRow.findViewById(R.id.axml_file_detail);
            assertNotNull("File detail present", fileDetail);
            assertEquals("File detail uses colorOnSurfaceVariant token",
                    token, fileDetail.getCurrentTextColor());
            View changeRow = LayoutInflater.from(host).inflate(R.layout.item_axml_change, null);
            TextView changeDetail = changeRow.findViewById(R.id.axml_change_detail);
            assertNotNull("Change detail present", changeDetail);
            assertEquals("Change detail uses colorOnSurfaceVariant token",
                    token, changeDetail.getCurrentTextColor());
        });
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
