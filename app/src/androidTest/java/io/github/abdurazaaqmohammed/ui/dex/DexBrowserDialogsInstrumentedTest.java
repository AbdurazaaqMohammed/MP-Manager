package io.github.abdurazaaqmohammed.ui.dex;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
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

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.dex.DexBrowserActivity;
import io.github.abdurazaaqmohammed.re.dex.DexBrowserDecompiler;

/**
 * DexBrowserActivity dialog cluster migration (Wave E): all four raw
 * `MaterialAlertDialogBuilder` sites (detail-error confirm, class
 * detail viewer, decompile progress, decompiled-Java viewer) now
 * build via `BaseDialog.builder` with builder-context widget
 * construction, `DialogUtil.showHorizontal` / create +
 * keepButtonsHorizontal, and shared app-font chrome. Driven legs on
 * the real launched browser over the app APK itself: a
 * missing class routes to the migrated error confirm, a real class
 * (DexBrowserActivity itself) routes to the migrated detail viewer
 * (Close dismisses; decompile/copy actions not invoked), the
 * decompile progress dialog shows and its Cancel settles it, and the
 * decompiled-Java viewer shows and closes. Monospace code/detail
 * bodies are preserved intentionally.
 */
@SdkSuppress(minSdkVersion = 29)
public class DexBrowserDialogsInstrumentedTest {

    private static final String REAL_TYPE =
            "Lio/github/abdurazaaqmohammed/ui/dex/DexBrowserActivity;";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File probeDex;
    private DexBrowserActivity host;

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
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);
        // Launch against the app APK itself: DexBrowserActivity may live in
        // any of its dex files, and describe/analyze extract across all of
        // them (a lone extracted classes.dex may not contain the class).
        probeDex = new File(context.getApplicationInfo().sourceDir);
        host = (DexBrowserActivity) instrumentation.startActivitySync(
                new Intent(context, DexBrowserActivity.class)
                        .putExtra(DexBrowserActivity.EXTRA_APK, probeDex.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> first(host.getWindow().getDecorView(), MaterialToolbar.class) != null,
                "Toolbar present");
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
        // probeDex now points at the installed app APK; never delete it.
    }

    @Test public void missingClassDetailShowsErrorDialog() throws Exception {
        Method showDetail = DexBrowserActivity.class.getDeclaredMethod(
                "showDetail", io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort.ClassInfo.class);
        showDetail.setAccessible(true);
        io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort.ClassInfo missing =
                new io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort.ClassInfo(
                        "Lcom/probe/Missing;", "classes.dex", 0, 0, null, null);
        instrumentation.runOnMainSync(() -> {
            try {
                showDetail.invoke(host, missing);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle("Lcom/probe/Missing;", 20_000);
        assertNotNull("Detail-error dialog shown", dialog);
        View close = dialog.findViewById(android.R.id.button1);
        assertNotNull("Close button present", close);
        instrumentation.runOnMainSync(close::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void realClassDetailShowsViewer() throws Exception {
        Method showDetail = DexBrowserActivity.class.getDeclaredMethod(
                "showDetail", io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort.ClassInfo.class);
        showDetail.setAccessible(true);
        io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort.ClassInfo real =
                new io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort.ClassInfo(
                        REAL_TYPE, "classes.dex", 0, 0, null, null);
        instrumentation.runOnMainSync(() -> {
            try {
                showDetail.invoke(host, real);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollWindows(() -> findWindowWithButton(
                context.getString(R.string.decompile_to_java_engine)), "Detail viewer shown");
        assertNotNull("Decompile action present", dialog.findViewById(android.R.id.button1));
        assertNotNull("Copy-name action present", dialog.findViewById(android.R.id.button3));
        View close = dialog.findViewById(android.R.id.button2);
        assertNotNull("Close button present", close);
        instrumentation.runOnMainSync(close::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void decompileProgressShowsAndCancels() throws Exception {
        var originalGateway = io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway();
        var originalPort = io.github.abdurazaaqmohammed.app.ServiceLocator.get().viewerReDexBrowsePort();
        java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch cancelled = new java.util.concurrent.CountDownLatch(1);
        var controlled = java.lang.reflect.Proxy.newProxyInstance(originalPort.getClass().getClassLoader(),
                new Class<?>[]{io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("decompileClass")) {
                        started.countDown();
                        try { new java.util.concurrent.CountDownLatch(1).await(); }
                        catch (InterruptedException stopped) { cancelled.countDown(); throw new java.io.IOException(stopped); }
                    }
                    try { return method.invoke(originalPort, args); }
                    catch (java.lang.reflect.InvocationTargetException cause) { throw cause.getCause(); }
                });
        var gateway = (io.github.abdurazaaqmohammed.re.api.ReGateway) java.lang.reflect.Proxy.newProxyInstance(
                originalGateway.getClass().getClassLoader(),
                new Class<?>[]{io.github.abdurazaaqmohammed.re.api.ReGateway.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("viewerReDexBrowsePort")) return controlled;
                    try { return method.invoke(originalGateway, args); }
                    catch (java.lang.reflect.InvocationTargetException cause) { throw cause.getCause(); }
                });
        io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.bind(gateway);
        try {
        Method decompile = DexBrowserActivity.class.getDeclaredMethod(
                "decompileClassToJava", String.class, String.class);
        decompile.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                decompile.invoke(host, REAL_TYPE, "classes.dex");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        // The decompile action now opens an engine chooser first.
        // Select the first engine (JADX) to reach the progress dialog.
        View chooser = pollByTitle(context.getString(R.string.decompile_engine_title), 15_000);
        assertNotNull("Decompile engine chooser shown", chooser);
        ListView engines = first(chooser, ListView.class);
        assertNotNull("Decompile engine list present", engines);
        instrumentation.runOnMainSync(() -> engines.performItemClick(
                engines.getChildAt(0), 0, engines.getAdapter().getItemId(0)));
        assertTrue("Controlled decompile started", started.await(15, java.util.concurrent.TimeUnit.SECONDS));
        View dialog = pollByTitle(context.getString(R.string.decompiling), 15_000);
        assertNotNull("Decompile progress shown", dialog);
        View cancel = dialog.findViewById(R.id.cancelButton);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Cancel interrupts the worker", cancelled.await(15, java.util.concurrent.TimeUnit.SECONDS));
        assertTrue("Activity still alive after cancel", !host.isDestroyed());
        } finally {
            io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.bind(originalGateway);
        }
    }

    @Test public void decompiledViewerShowsAndCloses() throws Exception {
        Method show = DexBrowserActivity.class.getDeclaredMethod(
                "showDecompiledJavaDialog", String.class, String.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host, "Lcom/probe/Probe;", "class Probe {}");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String title = DexBrowserDecompiler.descriptorToDotName("Lcom/probe/Probe;");
        View dialog = pollByTitle(title, 15_000);
        assertNotNull("Decompiled viewer shown", dialog);
        assertNotNull("Save button present", dialog.findViewById(android.R.id.button2));
        assertNotNull("Copy button present", dialog.findViewById(android.R.id.button3));
        View close = dialog.findViewById(android.R.id.button1);
        assertNotNull("Close button present", close);
        instrumentation.runOnMainSync(close::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private File extractRealDex() throws Exception {
        File out = new File(context.getCacheDir(), "probe-classes.dex");
        try (ZipFile zip = new ZipFile(new File(context.getApplicationInfo().sourceDir))) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if ("classes.dex".equals(entry.getName())) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, out.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    return out;
                }
            }
        }
        throw new AssertionError("classes.dex not found in the app APK");
    }

    private View pollWindows(java.util.function.Supplier<View> finder, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 20_000;
        View found = finder.get();
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(200);
            found = finder.get();
        }
        assertNotNull(what, found);
        return found;
    }

    private View findWindowWithButton(String label) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                    || root == host.getWindow().peekDecorView()) continue;
            View button = root.findViewById(android.R.id.button1);
            if (button instanceof TextView text && label.contentEquals(text.getText())) {
                return root;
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
                if (candidate == null || !title.contentEquals(candidate.getText())) candidate = root.findViewById(R.id.operationLabel);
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

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
    }

    private static <T extends View> T first(View root, Class<T> type) {
        if (root == null) return null;
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = first(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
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
