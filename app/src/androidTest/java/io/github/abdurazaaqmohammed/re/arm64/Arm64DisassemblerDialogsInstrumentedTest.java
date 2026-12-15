package io.github.abdurazaaqmohammed.re.arm64;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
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
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.tabs.TabLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Arm64DisassemblerActivity dialog cluster migration (Wave F): all
 * nineteen raw `MaterialAlertDialogBuilder` sites (unsupported-arch /
 * ELF-error confirms, go-to-address, patch-instruction, review
 * patches, export options, save-failed, patched-exported notice,
 * discard confirm, string/hex-row action pickers, hex patch,
 * hex go-to, disassembly search, AI prompt, pseudocode, Ghidra
 * decompile, file information, crypto tool) now build via
 * `BaseDialog.builder` with builder-context construction for the
 * top-level dialog widgets, `DialogUtil.showHorizontal` / create +
 * keepButtonsHorizontal, and shared app-font chrome. Driven legs on
 * the real loaded disassembler: go-to-address, disassembly-search,
 * and hex go-to dialogs show/cancel; the export-options picker
 * shows/cancels; the save-failed dialog shows/cancels; and the
 * unsupported-architecture confirm's Close finishes. The patch,
 * review, crypto, pseudocode, and Ghidra dialogs share the migrated
 * construction and need loaded instruction/function state to reach.
 * The ELF toolbar overflow menu now shows via `PopupMenus` (its Exit
 * item routed through the migrated popup). Secondary chrome labels
 * (status/counts/hints/chevrons and translucent header/item
 * backgrounds) resolve the `colorOnSurfaceVariant` token instead of
 * gray literals; code-area syntax colors keep their literals. The
 * selected tab survives recreation via the saved-state bundle (the
 * parked-minimize tab path shares the same apply point after load).
 */
@SdkSuppress(minSdkVersion = 29)
public class Arm64DisassemblerDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private final List<Activity> launched = new ArrayList<>();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File probeSo;
    private Arm64DisassemblerActivity host;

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
        probeSo = extractRealSo();
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = launch(probeSo.getAbsolutePath());
        pollUntil(() -> fieldValue("btnPatchModeToggle") != null, "Disassembler UI built");
    }

    @After public void tearDown() throws Exception {
        for (Activity activity : launched) {
            if (activity != null && !activity.isDestroyed()) {
                instrumentation.runOnMainSync(activity::finish);
            }
        }
        launched.clear();
        instrumentation.waitForIdleSync();
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (probeSo != null) probeSo.delete();
    }

    @Test public void goToDialogShowsAndCancels() throws Exception {
        showAndCancel("showGoToDialog", "Go to Address / Offset");
    }

    @Test public void disasmSearchDialogShowsAndCancels() throws Exception {
        showAndCancel("showDisasmSearchDialog", "Search in Function");
    }

    @Test public void hexGoToDialogShowsAndCancels() throws Exception {
        showAndCancel("showHexGoToDialog", "Go to File Offset");
    }

    @Test public void exportOptionsDialogShowsAndCancels() throws Exception {
        showAndCancel("showExportOptionsDialog", "Export Options");
    }

    @Test public void saveFailedDialogShowsAndCancels() throws Exception {
        Method show = Arm64DisassemblerActivity.class.getDeclaredMethod(
                "showSaveFailedDialog", Exception.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host, new Exception("probe save failure"));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle("Save Failed", 15_000);
        assertNotNull("Save-failed dialog shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void unsupportedArchCloseFinishes() throws Exception {
        Method show = Arm64DisassemblerActivity.class.getDeclaredMethod(
                "showUnsupportedElfDialog", boolean.class, int.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host, false, 0x28);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle("Unsupported Architecture", 15_000);
        assertNotNull("Unsupported-arch dialog shown", dialog);
        View close = dialog.findViewById(android.R.id.button2);
        assertNotNull("Close button present", close);
        instrumentation.runOnMainSync(close::performClick);
        pollUntil(host::isFinishing, "Close finishes the disassembler");
    }

    @Test public void elfToolbarMenuPopupRoutesExit() throws Exception {
        Method show = Arm64DisassemblerActivity.class.getDeclaredMethod("showElfToolbarMenu");
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String exit = context.getString(R.string.exit);
        View popup = pollWindows(() -> findPopupRoot(exit), "ELF toolbar popup shown");
        clickPopupItem(popup, exit);
        pollUntil(host::isFinishing, "Exit item finishes the disassembler");
    }

    private View findPopupRoot(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                    || root == host.getWindow().peekDecorView()) continue;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null
                        && text.contentEquals(candidate.getText())) return root;
            }
        }
        return null;
    }

    private void clickPopupItem(View popup, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            for (TextView candidate : all(popup, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    View row = candidate;
                    while (row.getParent() instanceof View parent
                            && !(parent instanceof android.widget.ListView)) {
                        row = parent;
                    }
                    android.widget.ListView list = (android.widget.ListView) row.getParent();
                    int index = list.indexOfChild(row);
                    assertTrue("Popup item click handled: " + text,
                            list.performItemClick(row, index,
                                    list.getAdapter().getItemId(index)));
                    return;
                }
            }
            throw new AssertionError("Popup item not found: " + text);
        });
        instrumentation.waitForIdleSync();
    }

    private View pollWindows(java.util.function.Supplier<View> finder, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        View found = finder.get();
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(200);
            found = finder.get();
        }
        assertNotNull(what, found);
        return found;
    }

    @Test public void selectedTabRestoredAcrossRecreation() throws Exception {
        instrumentation.runOnMainSync(() -> {
            TabLayout tabs = fieldValue("tabLayout");
            assertNotNull("Tab layout present", tabs);
            tabs.getTabAt(2).select();
        });
        instrumentation.waitForIdleSync();
        pollUntil(() -> {
            TabLayout tabs = fieldValue("tabLayout");
            return tabs != null && tabs.getSelectedTabPosition() == 2;
        }, "HexView tab selected");

        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                Arm64DisassemblerActivity.class.getName(), null, false);
        try {
            final Arm64DisassemblerActivity current = host;
            instrumentation.runOnMainSync(current::recreate);
            android.app.Activity restored =
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Host recreated", restored);
            assertTrue("Restored host type", restored instanceof Arm64DisassemblerActivity);
            host = (Arm64DisassemblerActivity) restored;
            launched.add(host);
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        pollUntil(() -> {
            TabLayout tabs = fieldValue("tabLayout");
            return tabs != null && tabs.getSelectedTabPosition() == 2;
        }, "HexView tab restored after recreation");
    }

    @Test public void secondaryLabelResolvesVariantToken() throws Exception {
        TextView status = fieldValue("tvStatusInfo");
        assertNotNull("Status label present", status);
        instrumentation.runOnMainSync(() -> assertEquals(
                "Status label uses colorOnSurfaceVariant token",
                MaterialColors.getColor(host,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF888888),
                status.getCurrentTextColor()));
    }

    private void showAndCancel(String methodName, String title) throws Exception {
        Method show = Arm64DisassemblerActivity.class.getDeclaredMethod(methodName);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(title, 15_000);
        assertNotNull(methodName + " dialog shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private Arm64DisassemblerActivity launch(String soPath) throws Exception {
        Intent intent = new Intent(context, Arm64DisassemblerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        if (soPath != null) {
            intent.putExtra(Arm64DisassemblerActivity.EXTRA_SO_PATH, soPath);
            intent.putExtra(Arm64DisassemblerActivity.EXTRA_ORIGINAL_PATH, soPath);
        }
        Arm64DisassemblerActivity launchedActivity =
                (Arm64DisassemblerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        launched.add(launchedActivity);
        return launchedActivity;
    }

    private File extractRealSo() throws Exception {
        File out = new File(context.getCacheDir(), "probe-lib.so");
        String primaryAbi = android.os.Build.SUPPORTED_ABIS.length > 0
                ? android.os.Build.SUPPORTED_ABIS[0] : "";
        ZipEntry fallback = null;
        try (ZipFile zip = new ZipFile(new File(context.getApplicationInfo().sourceDir))) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.getName().startsWith("lib/") || !entry.getName().endsWith(".so")) {
                    continue;
                }
                if (fallback == null) fallback = entry;
                if (entry.getName().startsWith("lib/" + primaryAbi + "/")) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, out.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    return out;
                }
            }
            if (fallback != null) {
                try (InputStream in = zip.getInputStream(fallback)) {
                    Files.copy(in, out.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                return out;
            }
        }
        throw new AssertionError("No bundled .so found in the test APK");
    }

    @SuppressWarnings("unchecked")
    private <T> T fieldValue(String name) {
        try {
            Field field = Arm64DisassemblerActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(host);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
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
            Thread.sleep(150);
        }
        return null;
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
