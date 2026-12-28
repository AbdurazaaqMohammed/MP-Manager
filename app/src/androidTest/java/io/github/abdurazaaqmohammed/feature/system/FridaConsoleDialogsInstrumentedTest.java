package io.github.abdurazaaqmohammed.feature.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.EditText;

import com.google.android.material.materialswitch.MaterialSwitch;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;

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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.internal.RootManager;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.system.FridaConsoleActivity;

/**
 * FridaConsoleActivity dialog tail: the app-picker and sort dialogs on
 * `BaseDialog` with builder-context construction and app-font chrome, plus
 * `MpFeedback` routing. The activity finishes itself when no root is cached,
 * so the test seeds the RootManager cache to TRUE reflectively (restored in
 * teardown) and drives the picker with fabricated PackageInfos. The
 * console scrollback (text + offset) survives recreation via the bundle.
 */
@SdkSuppress(minSdkVersion = 29)
public class FridaConsoleDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private SharedPreferences activityPrefs;
    private Map<String, ?> prefsBefore;
    private Map<String, ?> activityPrefsBefore;
    private File fontFile;
    private FridaConsoleActivity host;
    private Boolean rootBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        activityPrefs = context.getSharedPreferences("FridaConsoleActivity", Context.MODE_PRIVATE);
        prefsBefore = new HashMap<>(prefs.getAll());
        activityPrefsBefore = new HashMap<>(activityPrefs.getAll());
        // Non-root startup so the activity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "frida-console-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        rootBefore = (Boolean) rootAvailableField().get(RootManager.getInstance(context));
        rootAvailableField().set(RootManager.getInstance(context), Boolean.TRUE);
        host = (FridaConsoleActivity) instrumentation.startActivitySync(
                new Intent(context, FridaConsoleActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost(context.getString(R.string.frida_console_browse_apps)) != null,
                "Console UI built (seeded root cache kept the activity alive)");
    }

    @Test public void inputsRestoredAcrossRecreation() throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                EditText packageView = fieldOf(host, "packageView");
                packageView.setText("com.probe.target");
                ((MaterialSwitch) fieldOf(host, "launchSwitch")).setChecked(false);
                ((MaterialSwitch) fieldOf(host, "eternalSwitch")).setChecked(true);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                FridaConsoleActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            FridaConsoleActivity restored = (FridaConsoleActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Console recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        pollUntil(() -> {
            try {
                EditText packageView = fieldOf(host, "packageView");
                return packageView.getText() != null
                        && "com.probe.target".contentEquals(packageView.getText())
                        && !((MaterialSwitch) fieldOf(host, "launchSwitch")).isChecked()
                        && ((MaterialSwitch) fieldOf(host, "eternalSwitch")).isChecked();
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }, "Package and switches restored");
    }

    @Test public void consoleScrollbackRestoredAcrossRecreation() throws Exception {
        StringBuilder seeded = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            seeded.append("frida-line-").append(i).append('\n');
        }
        final String expectedText = seeded.toString();
        instrumentation.runOnMainSync(() -> {
            try {
                TextView console = fieldOf(host, "console");
                console.setText(expectedText);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        pollUntil(() -> {
            try {
                TextView console = fieldOf(host, "console");
                ScrollView scroll = fieldOf(host, "consoleScroll");
                return console.getHeight() > 0 && scroll.getHeight() > 0
                        && console.getHeight() > scroll.getHeight();
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }, "Console content laid out taller than viewport");
        instrumentation.runOnMainSync(() -> {
            try {
                ScrollView scroll = fieldOf(host, "consoleScroll");
                scroll.scrollBy(0, scroll.getHeight() / 2);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        int[] before = {-1};
        pollUntil(() -> {
            try {
                ScrollView scroll = fieldOf(host, "consoleScroll");
                before[0] = scroll.getScrollY();
                return before[0] > 0;
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }, "Console scrolled");
        final int expectedScrollY = before[0];

        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                FridaConsoleActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            FridaConsoleActivity restored = (FridaConsoleActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Console recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        int[] actual = {-1, -1};
        pollUntil(() -> {
            try {
                TextView console = fieldOf(host, "console");
                ScrollView scroll = fieldOf(host, "consoleScroll");
                actual[0] = console.getText() == null ? -1 : console.getText().length();
                actual[1] = scroll.getScrollY();
                return expectedText.contentEquals(console.getText())
                        && Math.abs(actual[1] - expectedScrollY) <= 2;
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }, "Scrollback text and offset restored (textLen=" + actual[0]
                + " expectedLen=" + expectedText.length() + " scrollY=" + actual[1]
                + " expectedScrollY=" + expectedScrollY + ")");
    }

    @SuppressWarnings("unchecked")
    private static <T> T fieldOf(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        rootAvailableField().set(RootManager.getInstance(context), rootBefore);
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                restore(activityPrefs, activityPrefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void appPickerChromeAndSelect() throws Exception {
        View picker = showPicker();
        instrumentation.runOnMainSync(() -> {
            assertAppFont(picker.findViewById(androidx.appcompat.R.id.alertTitle),
                    "picker title");
            assertAppFont(picker.findViewById(android.R.id.button2), "picker cancel");
            EditText search = all(picker, EditText.class).stream().findFirst().orElse(null);
            assertNotNull("Search field present", search);
            assertAppFont(search, "picker search field");
            assertTrue("Picker body built under the dialog builder context",
                    search.getContext() != host);
        });
        pollUntil(() -> {
            Button cancel = picker.findViewById(android.R.id.button2);
            return cancel != null && cancel.isLaidOut() && cancel.getHeight() >= dp48();
        }, "Picker cancel at least 48dp");

        TextView alpha = findTextExact(picker, "Alpha");
        assertNotNull("Fabricated app row rendered", alpha);
        assertAppFontOnMain(alpha, "app row label");
        pollUntil(() -> {
            View row = alpha;
            for (int i = 0; i < 2 && row.getParent() instanceof View; i++) {
                row = (View) row.getParent();
            }
            return row.isLaidOut() && row.getHeight() >= dp48();
        }, "App rows at least 48dp");

        clickListItem(picker, 0);
        awaitDetached(picker);
        pollUntil(() -> {
            MaterialAutoCompleteTextView packageView = fieldValue("packageView");
            return packageView != null && "com.probe.alpha".contentEquals(packageView.getText());
        }, "Row click fills the package field");
    }

    @Test public void sortDialogPersistsChoice() throws Exception {
        View picker = showPicker();
        MaterialButton sortButton = findButtonContaining(picker,
                context.getString(R.string.frida_console_sort));
        assertNotNull("Sort button present", sortButton);
        instrumentation.runOnMainSync(() -> assertTrue("Sort button click handled",
                sortButton.performClick()));

        View sort = pollByTitle(context.getString(R.string.frida_console_sort), 30_000);
        assertNotNull("Sort dialog shown", sort);
        pollUntil(() -> findTextExact(sort,
                        context.getString(R.string.frida_console_sort_updated)) != null,
                "Sort options rendered");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(sort.findViewById(androidx.appcompat.R.id.alertTitle), "sort title");
            assertAppFont(sort.findViewById(android.R.id.button2), "sort cancel");
        });

        clickListItem(sort, 1);
        awaitDetached(sort);
        pollUntil(() -> host.getPreferences(Context.MODE_PRIVATE)
                        .getInt("frida_console_app_sort", -1) == 1,
                "Sort choice persisted");
        assertTrue("Picker survives the sort dialog",
                pollByTitle(context.getString(R.string.frida_console_pick_app), 1) != null);

        clickButton(picker, android.R.id.button2);
        awaitDetached(picker);
    }

    @Test public void invalidPackageDoesNotStartInjection() throws Exception {
        instrumentation.runOnMainSync(() -> {
            MaterialAutoCompleteTextView packageView = fieldValue("packageView");
            assertNotNull("Package field present", packageView);
            packageView.setText("bad pkg!");
            MaterialButton start = fieldValue("startButton");
            assertNotNull("Start button present", start);
            assertTrue("Start click handled", start.performClick());
        });
        Thread.sleep(600);
        instrumentation.runOnMainSync(() -> {
            MaterialButton start = fieldValue("startButton");
            MaterialButton stop = fieldValue("stopButton");
            assertTrue("Start stays enabled (nothing started)", start.isEnabled());
            assertFalse("Stop stays disabled (nothing running)", stop.isEnabled());
        });
        Field process = FridaConsoleActivity.class.getDeclaredField("process");
        process.setAccessible(true);
        assertEquals("No injection process spawned", null, process.get(host));
    }

    private View showPicker() throws Exception {
        Method display = FridaConsoleActivity.class.getDeclaredMethod(
                "displayAppPicker", List.class);
        display.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                display.invoke(host, List.of(fakeApp("com.probe.alpha", "Alpha"),
                        fakeApp("com.probe.beta", "Beta")));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View picker = pollByTitle(context.getString(R.string.frida_console_pick_app), 30_000);
        assertNotNull("App picker shown", picker);
        pollUntil(() -> findTextExact(picker, "Alpha") != null, "App rows rendered");
        return picker;
    }

    private static PackageInfo fakeApp(String pkg, String label) {
        PackageInfo info = new PackageInfo();
        info.packageName = pkg;
        ApplicationInfo ai = new ApplicationInfo();
        ai.packageName = pkg;
        ai.nonLocalizedLabel = label;
        info.applicationInfo = ai;
        return info;
    }

    private Field rootAvailableField() throws Exception {
        Field field = RootManager.class.getDeclaredField("rootAvailable");
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    private <T> T fieldValue(String name) {
        try {
            Field field = FridaConsoleActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(host);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private MaterialButton findButtonContaining(View root, String needle) {
        for (MaterialButton button : all(root, MaterialButton.class)) {
            if (button.getText() != null && button.getText().toString().contains(needle)) {
                return button;
            }
        }
        return null;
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
