package io.github.abdu.feature.system;
import io.github.abdu.ui.system.SystemImageMountManager;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * SystemImageMountManager dialog tail: the image-options dialog on
 * `BaseDialog`/`showStyled` with shared chrome, and the
 * invalid-filesystem feedback routed through `MpFeedback` anchored at the
 * host bottom bar. Mount/open actions themselves are not driven.
 */
@SdkSuppress(minSdkVersion = 29)
public class SystemImageMountDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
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
        shellRead(instrumentation, "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "system-image-mount-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        fixtureDir = new File(context.getCacheDir(), "system-image-mount");
        if (!fixtureDir.exists() && !fixtureDir.mkdirs()) {
            throw new IllegalStateException("mkdirs");
        }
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

    @Test public void imageOptionsDialogChrome() throws Exception {
        File probe = new File(fixtureDir, "probe.iso");
        Files.writeString(probe.toPath(), "not a real iso", StandardCharsets.UTF_8);

        instrumentation.runOnMainSync(() ->
                SystemImageMountManager.showImageOptionsDialog(host, null, probe, "probe.iso", true));
        View dialog = pollByTitle(context.getString(R.string.image_explorer_title), 30_000);
        assertNotNull("Image options dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "options title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Options message present", message);
            assertAppFont(message, "options message");
            assertTrue("Options message rendered",
                    message.getText().length() > 0);
            assertAppFont(dialog.findViewById(android.R.id.button1), "browse button");
            assertAppFont(dialog.findViewById(android.R.id.button3), "open-with button");
            assertAppFont(dialog.findViewById(android.R.id.button2), "cancel button");
        });
        pollUntil(() -> {
            Button browse = dialog.findViewById(android.R.id.button1);
            Button openWith = dialog.findViewById(android.R.id.button3);
            Button cancel = dialog.findViewById(android.R.id.button2);
            return browse != null && openWith != null && cancel != null
                    && browse.isLaidOut() && openWith.isLaidOut() && cancel.isLaidOut()
                    && browse.getHeight() >= dp48(context) && openWith.getHeight() >= dp48(context)
                    && cancel.getHeight() >= dp48(context);
        }, "Image options buttons at least 48dp");

        clickButton(instrumentation, dialog, android.R.id.button2);
        awaitDetached(instrumentation, dialog);
    }

    @Test public void invalidFilesystemShowsFeedback() throws Exception {
        File plain = new File(fixtureDir, "plain.txt");
        Files.writeString(plain.toPath(), "just some text, definitely not a filesystem image",
                StandardCharsets.UTF_8);

        instrumentation.runOnMainSync(() ->
                SystemImageMountManager.openFilesystemImage(host, plain, true));
        pollUntil(() -> findTextInHost(
                        context.getString(R.string.mount_invalid_filesystem)) != null,
                "Invalid-filesystem feedback shown");
        assertTrue("No options dialog for an invalid filesystem",
                pollByTitle(context.getString(R.string.image_explorer_title), 1) == null);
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

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.isDirectory() ? file.listFiles() : null;
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        file.delete();
    }
}
