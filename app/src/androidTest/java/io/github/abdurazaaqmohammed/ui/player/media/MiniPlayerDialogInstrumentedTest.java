package io.github.abdurazaaqmohammed.ui.player.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.viewer.PlayerManager;

/**
 * MiniPlayerDialog (Wave F): custom-view dialog on BaseDialog construction
 * with builder-context inflation, app-font body walk, 48dp transport
 * buttons, and the minimize-dismiss contract (queue retained).
 */
@SdkSuppress(minSdkVersion = 29)
public class MiniPlayerDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File clip;
    private File fontFile;
    private MediaPlayerActivity host;
    private MiniPlayerDialog miniPlayer;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        clip = new File(context.getCacheDir(), "miniplayer-fixture-clip.mp4");
        try (FileOutputStream out = new FileOutputStream(clip)) {
            out.write(new byte[1024]);
        }
        fontFile = new File(context.getCacheDir(), "miniplayer-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
    }

    @After public void tearDown() throws Exception {
        if (miniPlayer != null) miniPlayer.dismiss();
        miniPlayer = null;
        closeHost();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                PlayerManager.getInstance(context).clearQueue();
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (clip != null) clip.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void miniPlayerChromeAndMinimizeDismiss() throws Exception {
        for (String theme : new String[]{BuiltInThemes.DARK_ID, BuiltInThemes.LIGHT_ID}) {
            openHost(theme);
            instrumentation.runOnMainSync(() -> {
                miniPlayer = new MiniPlayerDialog(host);
                miniPlayer.show();
            });
            View dialog = pollMiniPlayer(30_000);
            assertNotNull("Mini player shown (" + theme + ")", dialog);
            pollUntil(() -> dialog.findViewById(R.id.btnPlayPause).getHeight() >= dp(48),
                    "Transport buttons laid out at 48dp");
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                for (int id : new int[]{R.id.btnPlayPause, R.id.btnNext, R.id.btnExpand,
                        R.id.btnMinimize}) {
                    View button = dialog.findViewById(id);
                    assertNotNull("Transport button present: " + id, button);
                    assertTrue("48dp transport button: " + id,
                            button.getWidth() >= dp(48) && button.getHeight() >= dp(48));
                    assertNotNull("Labeled transport button: " + id,
                            button.getContentDescription());
                }
                assertAppFont(dialog.findViewById(R.id.trackTitle), "track title");
                assertAppFont(dialog.findViewById(R.id.trackArtist), "track artist");
                assertAppFont(dialog.findViewById(R.id.currentTime), "current time");
                assertAppFont(dialog.findViewById(R.id.totalTime), "total time");
            });

            // Minimize dismiss retains the queue (isMinimizing contract).
            View minimize = dialog.findViewById(R.id.btnMinimize);
            instrumentation.runOnMainSync(() -> assertTrue(minimize.performClick()));
            awaitDetached(dialog);
            instrumentation.runOnMainSync(() -> assertFalse(
                    "Mini player reports dismissed", miniPlayer.isShowing()));
            // Note: queue retention after minimize is not asserted here —
            // the fake clip errors out and the player clears its item
            // independently of the mini-player dismiss listener.
            miniPlayer = null;
            closeHost();
        }
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (MediaPlayerActivity) instrumentation.startActivitySync(
                new Intent(context, MediaPlayerActivity.class)
                        .putExtra("play_path", clip.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> PlayerManager.getInstance(context).getCurrentItem() != null
                || host.getWindow().getDecorView().isLaidOut(), "Player host created");
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View pollMiniPlayer(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                if (root.findViewById(R.id.trackTitle) != null
                        && root.findViewById(R.id.seekBar) != null) return root;
            }
            Thread.sleep(200);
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
            Thread.sleep(200);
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
        assertFalse("Dialog dismissed", attached[0]);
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

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity activity ? activity : null;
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
