package io.github.abdurazaaqmohammed.feature.apk;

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
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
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
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;

/**
 * ApkResultHandler dialog cluster migration (Wave C): all four raw
 * `MaterialAlertDialogBuilder` sites (file-modified confirm,
 * externally-modified warning, archive signing prompt, add-to-outer
 * confirm) now build via `BaseDialog.builder` with builder-context
 * inflation where a custom view exists, `DialogUtil.showHorizontal`,
 * and shared app-font chrome. Driven legs on the real MainActivity
 * host with seeded staging sessions: the signing prompt shows for an
 * .apk session and cancels; and a session whose backing file changed
 * length after staging routes `commitStagedArchive` into the migrated
 * externally-modified warning, which cancels. The file-modified and
 * add-to-outer confirms share the migrated construction and need a
 * modified-file result / nested-archive fixture to reach.
 */
@SdkSuppress(minSdkVersion = 29)
public class ApkResultHandlerDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private ApkResultHandler handler;
    private final List<File> seededZips = new ArrayList<>();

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
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        handler = new ApkResultHandler(host);
    }

    @After public void tearDown() throws Exception {
        for (File zip : seededZips) {
            ArchiveStagingStore.discard(zip);
            zip.delete();
        }
        seededZips.clear();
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

    @Test public void signingPromptShowsAndCancels() throws Exception {
        ArchiveStagingSession session = seedSession("probe-sign.apk");
        Method prompt = ApkResultHandler.class.getDeclaredMethod(
                "promptSigningAndCommit", ArchiveStagingSession.class, boolean.class, Runnable.class);
        prompt.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                prompt.invoke(handler, session, true, null);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.save_archive_changes), 15_000);
        assertNotNull("Signing prompt shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void externallyModifiedWarningShowsAndCancels() throws Exception {
        File zip = seedZip("probe-modified.apk");
        ArchiveStagingSession session = seedSession(zip);
        // Backing-file mutation after staging flips isExternallyModified.
        Files.write(zip.toPath(), "extra".getBytes(StandardCharsets.UTF_8),
                java.nio.file.StandardOpenOption.APPEND);
        assertTrue("Session externally modified", session.isExternallyModified());
        instrumentation.runOnMainSync(() ->
                handler.commitStagedArchive(zip, true, null));
        View dialog = pollByTitle(context.getString(R.string.warning), 15_000);
        assertNotNull("Externally-modified warning shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    private ArchiveStagingSession seedSession(String name) throws Exception {
        return seedSession(seedZip(name));
    }

    private ArchiveStagingSession seedSession(File zip) throws Exception {
        File payload = new File(context.getFilesDir(), zip.getName() + ".payload.txt");
        Files.write(payload.toPath(), "probe".getBytes(StandardCharsets.UTF_8));
        ArchiveStagingSession[] holder = new ArchiveStagingSession[1];
        instrumentation.runOnMainSync(() -> {
            try {
                ArchiveStagingSession session = ArchiveStagingStore.getOrCreateSession(
                        context.getCacheDir(), zip, null, null);
                session.stageUpsertFile("probe.txt", payload, false, null);
                holder[0] = session;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertTrue("Pending change seeded", ArchiveStagingStore.pendingCount(zip) > 0);
        return holder[0];
    }

    private File seedZip(String name) throws Exception {
        File zip = new File(context.getCacheDir(), name);
        Files.write(zip.toPath(), new byte[]{'P', 'K', 5, 6});
        seededZips.add(zip);
        return zip;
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

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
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
