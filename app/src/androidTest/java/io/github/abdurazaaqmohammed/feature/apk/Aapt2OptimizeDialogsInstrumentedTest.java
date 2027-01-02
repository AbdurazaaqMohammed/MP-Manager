package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.ui.apk.Aapt2OptimizeDialog;
import io.github.abdurazaaqmohammed.ui.apk.Aapt2DecompileDialog;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2Profile;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ApkSpecs;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2Optimizer;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ProfileManager;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;

/**
 * Aapt2OptimizeDialog tail: main form, multi-select chooser, profile
 * manager/editor, delete-confirm and binary-install dialogs on
 * `BaseDialog`/`showHorizontal` with shared chrome; profile-saved and
 * install feedback via `MpFeedback`. Driven reflectively with fabricated
 * specs over a MainActivity host. The consent test confirms the normal download.
 */
@SdkSuppress(minSdkVersion = 29)
public class Aapt2OptimizeDialogsInstrumentedTest {

    private static final String PROFILE_NAME = "ProbeProfile";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File fixtureApk;
    private File fixtureDir;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so MainActivity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "aapt2-dialogs-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        fixtureDir = new File(context.getCacheDir(), "aapt2-dialogs");
        if (!fixtureDir.exists() && !fixtureDir.mkdirs()) {
            throw new IllegalStateException("mkdirs");
        }
        fixtureApk = new File(fixtureDir, "probe.apk");
        Files.writeString(fixtureApk.toPath(), "probe", StandardCharsets.UTF_8);
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        deleteProbeProfile();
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
        deleteTree(fixtureDir);
    }

    @Test public void mainDialogAndChooserChrome() throws Exception {
        View dialog = showMainDialog();
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "main dialog title");
            assertAppFont(dialog.findViewById(android.R.id.button1), "optimize button");
            assertAppFont(dialog.findViewById(android.R.id.button2), "cancel button");
        });
        pollUntil(() -> {
            Button opt = dialog.findViewById(android.R.id.button1);
            Button cancel = dialog.findViewById(android.R.id.button2);
            return opt != null && cancel != null && opt.isLaidOut() && cancel.isLaidOut()
                    && opt.getHeight() >= dp48() && cancel.getHeight() >= dp48();
        }, "Main dialog buttons at least 48dp");

        View densitiesLayout = dialog.findViewById(R.id.aapt2_densities_layout);
        assertNotNull("Densities field present", densitiesLayout);
        instrumentation.runOnMainSync(() -> assertTrue("Densities field click handled",
                densitiesLayout.performClick()));
        View chooser = pollByTitle(context.getString(R.string.aapt2_densities), 30_000);
        assertNotNull("Multi-select chooser shown", chooser);
        pollUntil(() -> findTextExact(chooser, "hdpi") != null, "Density options rendered");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(chooser.findViewById(androidx.appcompat.R.id.alertTitle),
                    "chooser title");
            assertAppFont(chooser.findViewById(android.R.id.button1), "chooser OK");
            assertAppFont(chooser.findViewById(android.R.id.button2), "chooser cancel");
        });
        clickButton(chooser, android.R.id.button2);
        awaitDetached(chooser);

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    @Test public void profileManagerEditAndSaveFeedback() throws Exception {
        View dialog = showMainDialog();
        View manage = dialog.findViewById(R.id.aapt2_manage_profiles);
        assertNotNull("Manage profiles button present", manage);
        instrumentation.runOnMainSync(() -> assertTrue("Manage click handled",
                manage.performClick()));

        View manager = pollByTitle(context.getString(R.string.aapt2_profile_manage), 30_000);
        assertNotNull("Profile manager shown", manager);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(manager.findViewById(androidx.appcompat.R.id.alertTitle),
                    "manager title");
            assertAppFont(manager.findViewById(android.R.id.button1), "manager OK");
            assertAppFont(manager.findViewById(android.R.id.button3), "manager add");
        });
        clickButton(manager, android.R.id.button3);

        View edit = pollByTitle(context.getString(R.string.aapt2_profile_add), 30_000);
        assertNotNull("Edit-profile dialog shown", edit);
        pollUntil(() -> edit.findViewById(R.id.aapt2_profile_name) != null,
                "Profile name field rendered");
        EditText nameField = edit.findViewById(R.id.aapt2_profile_name);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(edit.findViewById(androidx.appcompat.R.id.alertTitle), "edit title");
            assertAppFont(nameField, "profile name field");
            assertTrue("Edit form built under the dialog builder context",
                    nameField.getContext() != host);
            nameField.setText(PROFILE_NAME);
        });
        clickButton(edit, android.R.id.button1);
        awaitDetached(edit);
        pollUntil(() -> new Aapt2ProfileManager(host).getProfiles().stream()
                        .anyMatch(p -> PROFILE_NAME.equals(p.getName())),
                "Profile persisted under the edited name");
        pollUntil(() -> findTextInHost(context.getString(R.string.aapt2_profile_saved)) != null,
                "Profile-saved feedback shown");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    @Test public void binaryInstallConfirmChrome() throws Exception {
        Assume.assumeFalse("Binary already downloaded on this device",
                Aapt2BinaryManager.isReady(host));
        Method ensure = Aapt2OptimizeDialog.class.getDeclaredMethod("ensureBinaryThenStart",
                MainActivity.class, File.class, Aapt2Optimizer.Options.class, boolean.class);
        ensure.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                ensure.invoke(null, host, fixtureApk,
                        new Aapt2Optimizer.Options("", "", "", "", ""), false);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.aapt2_install_title), 30_000);
        assertNotNull("Binary install confirmation shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "install title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Install message present", message);
            assertAppFont(message, "install message");
            assertAppFont(dialog.findViewById(android.R.id.button1), "download button");
            assertAppFont(dialog.findViewById(android.R.id.button2), "cancel button");
        });
        pollUntil(() -> {
            Button download = dialog.findViewById(android.R.id.button1);
            Button cancel = dialog.findViewById(android.R.id.button2);
            return download != null && cancel != null && download.isLaidOut()
                    && cancel.isLaidOut()
                    && download.getHeight() >= dp48() && cancel.getHeight() >= dp48();
        }, "Install dialog buttons at least 48dp");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    @Test public void binaryConsentCancelThenDownloadRunsReadyCallback() throws Exception {
        File binaryDir = new File(Aapt2BinaryManager.baseDir(context),
                io.github.abdurazaaqmohammed.privilege.internal.NativeToolManager.deviceAbi());
        File installed = new File(binaryDir, "aapt2");
        File saved = new File(binaryDir, "aapt2-consent-backup");
        assertFalse("No earlier backup remains", saved.exists());
        boolean hadBinary = installed.exists();
        if (hadBinary) assertTrue("Existing binary saved", installed.renameTo(saved));
        java.util.concurrent.atomic.AtomicInteger ready = new java.util.concurrent.atomic.AtomicInteger();
        try {
            instrumentation.runOnMainSync(() -> Aapt2DecompileDialog.ensureBinaryThen(host, ready::incrementAndGet));
            View cancel = pollByTitle(context.getString(R.string.aapt2_install_title), 30_000);
            assertNotNull("Consent appears before download", cancel);
            clickButton(cancel, android.R.id.button2);
            awaitDetached(cancel);
            assertEquals("Cancel does not run the callback", 0, ready.get());
            assertFalse("Cancel does not install the binary", installed.exists());
            instrumentation.runOnMainSync(() -> Aapt2DecompileDialog.ensureBinaryThen(host, ready::incrementAndGet));
            View consent = pollByTitle(context.getString(R.string.aapt2_install_title), 30_000);
            assertNotNull("Consent appears again", consent);
            clickButton(consent, android.R.id.button1);
            long deadline = SystemClock.uptimeMillis() + 180_000;
            while (ready.get() == 0 && SystemClock.uptimeMillis() < deadline) Thread.sleep(200);
            String[] messages = {""};
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (ownerActivity(root) != host || !root.isShown()) continue;
                    TextView message = root.findViewById(android.R.id.message);
                    if (message != null) messages[0] += " " + message.getText();
                }
            });
            assertEquals("Verified download runs the callback once. Dialog messages:" + messages[0],
                    1, ready.get());
            assertTrue("Normal download installs a verified binary", Aapt2BinaryManager.isReady(context));
        } finally {
            if (hadBinary) {
                if (installed.exists()) assertTrue("Test binary removed", installed.delete());
                assertTrue("Earlier binary restored", saved.renameTo(installed));
            }
        }
    }

    private View showMainDialog() throws Exception {
        Aapt2ApkSpecs.Specs specs = new Aapt2ApkSpecs.Specs(
                Set.of("hdpi", "xhdpi"), Set.of("en"), Set.of("arm64-v8a"));
        Method show = Aapt2OptimizeDialog.class.getDeclaredMethod("showDialog",
                MainActivity.class, UIHelper.class, File.class, Aapt2ApkSpecs.Specs.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(null, host, new UIHelper(host), fixtureApk, specs);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.aapt2_optimize), 30_000);
        assertNotNull("Main optimize dialog shown", dialog);
        return dialog;
    }

    private void deleteProbeProfile() {
        try {
            Aapt2ProfileManager manager = new Aapt2ProfileManager(context);
            List<Aapt2Profile> profiles = manager.getProfiles();
            for (int i = profiles.size() - 1; i >= 0; i--) {
                if (PROFILE_NAME.equals(profiles.get(i).getName())) manager.delete(i);
            }
        } catch (Exception ignored) {
        }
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
            Thread.sleep(120);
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

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.isDirectory() ? file.listFiles() : null;
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        file.delete();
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
