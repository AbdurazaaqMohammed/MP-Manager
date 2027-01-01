package io.github.abdurazaaqmohammed.ui.system.appops;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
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

import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * AppOpsDetailActivity dialog tail: activate/disable, clear-data and
 * uninstall confirmations plus the kernel-op, op-mode and standby-bucket
 * single-choice pickers on `BaseDialog` with shared chrome; feedback routes
 * through `MpFeedback`. Destructive positive actions are never confirmed —
 * only construction, chrome and cancel contracts are driven. The kernel/op
 * pickers are reached reflectively with fabricated entries. Secondary
 * labels (info titles, default mode badge) resolve the
 * `colorOnSurfaceVariant` token; semantic mode colors stay literal.
 * The search query and page scroll survive plain recreation (the
 * recreated instance's own async reload settles first, then the
 * fabricated rows are rebound as its populate completion would).
 */
@SdkSuppress(minSdkVersion = 29)
public class AppOpsDetailDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private AppOpsDetailActivity host;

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
        fontFile = new File(context.getFilesDir(), "appops-detail-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (AppOpsDetailActivity) instrumentation.startActivitySync(
                new Intent(context, AppOpsDetailActivity.class)
                        .putExtra("package_name", context.getPackageName())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> fieldValue("data") != null, "App details loaded");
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

    @Test public void searchAndScrollRestoredAcrossRecreation() throws Exception {
        rebindFabricatedData();
        pollUntil(() -> {
            NestedScrollView scroll = fieldValue("scrollView");
            return scroll.getHeight() > 0 && scroll.getChildCount() > 0
                    && scroll.getChildAt(0).getHeight() > scroll.getHeight();
        }, "Fabricated rows taller than viewport");
        instrumentation.runOnMainSync(() -> ((TextInputEditText)
                host.findViewById(R.id.detail_search_edit)).setText("probemarker"));
        pollUntil(() -> visibleSystemRows() == 40, "Marker filter applied (40 of 45)");
        instrumentation.runOnMainSync(() -> {
            NestedScrollView scroll = fieldValue("scrollView");
            scroll.scrollBy(0, scroll.getHeight() / 2);
        });
        int[] before = {-1};
        pollUntil(() -> {
            NestedScrollView scroll = fieldValue("scrollView");
            before[0] = scroll.getScrollY();
            return before[0] > 0;
        }, "Detail page scrolled");
        final int expectedScrollY = before[0];

        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                AppOpsDetailActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            AppOpsDetailActivity restored = (AppOpsDetailActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("AppOps detail recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        pollUntil(() -> fieldValue("data") != null, "Recreated instance reload settled");

        rebindFabricatedData();
        int[] diag = {-1, -1};
        boolean[] restoredOk = {false};
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline && !restoredOk[0]) {
            instrumentation.runOnMainSync(() -> {
                NestedScrollView scroll = fieldValue("scrollView");
                diag[0] = scroll.getScrollY();
                diag[1] = visibleSystemRows();
                CharSequence query = ((TextInputEditText)
                        host.findViewById(R.id.detail_search_edit)).getText();
                restoredOk[0] = Math.abs(diag[0] - expectedScrollY) <= 2
                        && diag[1] == 40
                        && query != null && "probemarker".contentEquals(query);
            });
            if (!restoredOk[0]) Thread.sleep(200);
        }
        assertTrue("Search and scroll restored after recreation (scrollY=" + diag[0]
                + " expected=" + expectedScrollY + " visibleRows=" + diag[1] + ")",
                restoredOk[0]);
    }

    private void rebindFabricatedData() throws Exception {
        io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsDetailInfo fabricated = new io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsDetailInfo();
        fabricated.packageName = context.getPackageName();
        fabricated.label = "ProbeApp";
        for (int i = 0; i < 40; i++) {
            fabricated.systemPermissions.add(new io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPermissionInfo(
                    "probe_perm_" + i, "probemarker Perm " + i, "Probe description",
                    false, false, "android:probe_op_" + i, "default", ""));
        }
        for (int i = 0; i < 5; i++) {
            fabricated.systemPermissions.add(new io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPermissionInfo(
                    "other_perm_" + i, "Other Perm " + i, "Other description",
                    false, false, "android:other_op_" + i, "default", ""));
        }
        instrumentation.runOnMainSync(() -> {
            try {
                Field data = AppOpsDetailActivity.class.getDeclaredField("data");
                data.setAccessible(true);
                data.set(host, fabricated);
                Method bindData = AppOpsDetailActivity.class.getDeclaredMethod("bindData");
                bindData.setAccessible(true);
                bindData.invoke(host);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private int visibleSystemRows() {
        android.widget.LinearLayout container = fieldValue("containerSystemPerms");
        int visible = 0;
        for (int i = 0; i < container.getChildCount(); i++) {
            if (container.getChildAt(i).getVisibility() == View.VISIBLE) visible++;
        }
        return visible;
    }

    @Test public void standbyBucketPickerChrome() throws Exception {
        invokeHost("showStandbyBucketPicker");
        View dialog = pollByTitle(context.getString(R.string.app_ops_standby_bucket), 30_000);
        assertNotNull("Standby picker shown", dialog);
        pollUntil(() -> findTextExact(dialog, "Active (10)") != null, "Bucket options rendered");
        assertChoiceDialogChrome(dialog, "standby picker");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    @Test public void opModeAndKernelPickersChrome() throws Exception {
        io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsEntryInfo op = new io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsEntryInfo(
                "android:probe_op", "ProbeOp", "probe description", "default", "", "");
        invokeHost("showOpModeDialog", new Class<?>[]{io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsEntryInfo.class}, op);
        View opDialog = pollByTitle("ProbeOp", 30_000);
        assertNotNull("Op-mode dialog shown", opDialog);
        pollUntil(() -> findTextExact(opDialog,
                        context.getString(R.string.app_ops_mode_allow)) != null,
                "Op-mode options rendered");
        assertChoiceDialogChrome(opDialog, "op-mode picker");
        clickButton(opDialog, android.R.id.button2);
        awaitDetached(opDialog);

        io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPermissionInfo perm = new io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPermissionInfo(
                "probe_perm", "ProbePerm", "Probe description", false, false,
                "android:probe_op", "allow", "");
        invokeHost("showKernelOpModeDialog",
                new Class<?>[]{io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPermissionInfo.class}, perm);
        View kernel = pollByTitle(
                context.getString(R.string.app_ops_kernel_op_title, "ProbePerm"), 30_000);
        assertNotNull("Kernel op dialog shown", kernel);
        pollUntil(() -> findTextExact(kernel,
                        context.getString(R.string.app_ops_mode_deny_hard)) != null,
                "Kernel options rendered");
        assertChoiceDialogChrome(kernel, "kernel op picker");
        clickButton(kernel, android.R.id.button2);
        awaitDetached(kernel);
    }

    @Test public void disableAndClearConfirmsChrome() throws Exception {
        View disableBtn = host.findViewById(R.id.btn_action_disable);
        assertNotNull("Disable button present", disableBtn);
        instrumentation.runOnMainSync(() -> assertTrue("Disable click handled",
                disableBtn.performClick()));
        View disable = pollByTitle(context.getString(R.string.app_ops_action_disable), 30_000);
        assertNotNull("Disable confirmation shown", disable);
        assertConfirmChrome(disable, "disable confirm");
        clickButton(disable, android.R.id.button2);
        awaitDetached(disable);

        View clearBtn = host.findViewById(R.id.btn_action_clear_data);
        assertNotNull("Clear-data button present", clearBtn);
        instrumentation.runOnMainSync(() -> assertTrue("Clear-data click handled",
                clearBtn.performClick()));
        View clear = pollByTitle(context.getString(R.string.app_ops_action_clear_data), 30_000);
        assertNotNull("Clear-data confirmation shown", clear);
        assertConfirmChrome(clear, "clear-data confirm");
        clickButton(clear, android.R.id.button2);
        awaitDetached(clear);
    }

    @Test public void refreshKeepsActivityAlive() throws Exception {
        View refresh = host.findViewById(R.id.detail_btn_refresh);
        assertNotNull("Refresh button present", refresh);
        instrumentation.runOnMainSync(() -> assertTrue("Refresh click handled",
                refresh.performClick()));
        pollUntil(() -> {
            View progress = host.findViewById(R.id.detail_progress);
            return progress != null && progress.getVisibility() == View.GONE;
        }, "Refresh reload completes");
        assertTrue("Activity still alive after refresh", !host.isDestroyed());
    }

    private void assertChoiceDialogChrome(View dialog, String role) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), role + " title");
            assertAppFont(dialog.findViewById(android.R.id.button1), role + " OK");
            assertAppFont(dialog.findViewById(android.R.id.button2), role + " cancel");
        });
        pollUntil(() -> {
            Button ok = dialog.findViewById(android.R.id.button1);
            Button cancel = dialog.findViewById(android.R.id.button2);
            return ok != null && cancel != null && ok.isLaidOut() && cancel.isLaidOut()
                    && ok.getHeight() >= dp48() && cancel.getHeight() >= dp48();
        }, role + " buttons at least 48dp");
    }

    private void assertConfirmChrome(View dialog, String role) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), role + " title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Confirm message present", message);
            assertAppFont(message, role + " message");
            assertTrue("Confirm message names the package",
                    message.getText().toString().contains(context.getPackageName()));
            assertAppFont(dialog.findViewById(android.R.id.button1), role + " OK");
            assertAppFont(dialog.findViewById(android.R.id.button2), role + " cancel");
        });
        pollUntil(() -> {
            Button ok = dialog.findViewById(android.R.id.button1);
            Button cancel = dialog.findViewById(android.R.id.button2);
            return ok != null && cancel != null && ok.isLaidOut() && cancel.isLaidOut()
                    && ok.getHeight() >= dp48() && cancel.getHeight() >= dp48();
        }, role + " buttons at least 48dp");
    }

    @Test public void permissionRowTitleUsesOnSurfaceToken() throws Exception {
        io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPermissionInfo perm = new io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPermissionInfo(
                "probe_perm", "ProbePerm", "Probe description", false, false,
                "android:probe_op", "allow", "");
        Method create = AppOpsDetailActivity.class.getDeclaredMethod("createPermissionRow",
                io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPermissionInfo.class, boolean.class);
        create.setAccessible(true);
        View[] rowHolder = {null};
        instrumentation.runOnMainSync(() -> {
            try {
                rowHolder[0] = (View) create.invoke(host, perm, false);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        TextView title = findTextExact(rowHolder[0], "ProbePerm");
        assertNotNull("Permission row title present", title);
        instrumentation.runOnMainSync(() -> assertEquals(
                "Permission title uses colorOnSurface token",
                MaterialColors.getColor(host,
                        com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                title.getCurrentTextColor()));
    }

    @Test public void secondaryLabelsResolveVariantToken() throws Exception {
        invokeHost("addInfoRow", new Class<?>[]{String.class, String.class},
                "Probe title", "Probe value");
        View containerInfo = fieldValue("containerInfo");
        assertNotNull("Info container present", containerInfo);
        TextView title = findTextExact(containerInfo, "Probe title");
        assertNotNull("Probe info row added", title);
        int expected = MaterialColors.getColor(host,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
        instrumentation.runOnMainSync(() -> assertEquals(
                "Info title uses colorOnSurfaceVariant token",
                expected, title.getCurrentTextColor()));

        Method getModeColor = AppOpsDetailActivity.class.getDeclaredMethod(
                "getModeColor", String.class);
        getModeColor.setAccessible(true);
        assertEquals("Default mode badge uses secondary token",
                expected, ((Integer) getModeColor.invoke(host, "default")).intValue());
        assertEquals("Allow mode uses the primary token",
                MaterialColors.getColor(host, com.google.android.material.R.attr.colorPrimary, Color.GREEN),
                ((Integer) getModeColor.invoke(host, "allow")).intValue());
    }

    private void invokeHost(String name, Class<?>[] types, Object... args) throws Exception {
        Method method = AppOpsDetailActivity.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                method.invoke(host, args);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void invokeHost(String name) throws Exception {
        invokeHost(name, new Class<?>[]{});
    }

    @SuppressWarnings("unchecked")
    private <T> T fieldValue(String name) {
        try {
            Field field = AppOpsDetailActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(host);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private int dp48() {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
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
            Thread.sleep(150);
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
