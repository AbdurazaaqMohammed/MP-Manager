package io.github.abdurazaaqmohammed.ui.player.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.util.TypedValue;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.viewer.PlayerManager;

/**
 * Media-player PiP button (§8.69/§8.102): 48dp target and visible/tinted
 * affordance in light/dark/black, real PiP entry hides the chrome, and
 * relaunching expands back to full screen with chrome restored. Skipped by
 * assumption without the PiP system feature.
 */
public class MediaPlayerPipInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private File clip;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private String savedTheme;
    private int min48Px;
    private MediaPlayerActivity current;
    private final AtomicReference<Boolean> reportedPip = new AtomicReference<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        Assume.assumeTrue("Requires PiP feature",
                PipSupport.isSupported(Build.VERSION.SDK_INT,
                        context.getPackageManager().hasSystemFeature(
                                PackageManager.FEATURE_PICTURE_IN_PICTURE)));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);
        savedTheme = ThemeRegistry.getCurrentId(context);
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }
        // Extension alone makes the item a video item; playback will error,
        // which is fine — the PiP affordance keys off item.isVideo.
        clip = new File(context.getCacheDir(), "pip-fixture-clip.mp4");
        try (FileOutputStream out = new FileOutputStream(clip)) {
            out.write(new byte[1024]);
        }
    }

    @After public void tearDown() {
        if (current != null && !current.isDestroyed()) {
            instrumentation.runOnMainSync(() -> current.finish());
            instrumentation.waitForIdleSync();
        }
        instrumentation.runOnMainSync(() -> {
            PlayerManager.getInstance(context).clearQueue();
            if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
            if (prefsBefore != null) restore(prefs, prefsBefore);
        });
        instrumentation.waitForIdleSync();
        if (clip != null && clip.exists()) clip.delete();
    }

    @Test public void pipButtonAcrossThemesEnterAndExpand() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            verifyTheme(theme);
        }
    }

    private void verifyTheme(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        current = (MediaPlayerActivity) instrumentation.startActivitySync(
                new Intent(context, MediaPlayerActivity.class)
                        .putExtra("play_path", clip.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();

        reportedPip.set(null);
        instrumentation.runOnMainSync(() -> current.addOnPictureInPictureModeChangedListener(
                info -> reportedPip.set(info.isInPictureInPictureMode())));
        View pipButton = pollPipButtonVisible(20_000);
        assertNotNull("PiP button visible for video item in " + theme, pipButton);
        assertTrue("PiP button width >= 48dp in " + theme + ": " + pipButton.getWidth(),
                pipButton.getWidth() >= min48Px);
        assertTrue("PiP button height >= 48dp in " + theme + ": " + pipButton.getHeight(),
                pipButton.getHeight() >= min48Px);
        assertEquals(context.getString(R.string.picture_in_picture),
                pipButton.getContentDescription().toString());
        verifyF6Triage(theme);
        capture("pip-paged-" + theme, pipButton);

        instrumentation.runOnMainSync(pipButton::performClick);
        assertTrue("Activity enters PiP in " + theme, pollInPip(true, 15_000));
        View toolbar = current.findViewById(R.id.toolbar);
        assertEquals("Chrome hidden in PiP", View.GONE, toolbar.getVisibility());
        capture("pip-active-" + theme, pipButton);

        // Relaunching the activity expands PiP back to full screen.
        instrumentation.runOnMainSync(() -> context.startActivity(
                new Intent(context, MediaPlayerActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        assertTrue("PiP expands back to full screen in " + theme, pollInPip(false, 15_000));
        assertEquals("Chrome restored after expand", View.VISIBLE, toolbar.getVisibility());

        instrumentation.runOnMainSync(() -> current.finish());
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (!current.isDestroyed() && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        instrumentation.waitForIdleSync();
        current = null;
    }

    /**
     * F6 triage (§8.69/§8.111): the toolbar subtitle uses the
     * {@code colorOnSurfaceVariant} token (theme-dependent), while the seek
     * overlay keeps its intentional translucent-black scrim and dimmed-white
     * text over arbitrary video frames in every theme.
     */
    private void verifyF6Triage(String theme) {
        AtomicReference<String> failure = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            androidx.appcompat.widget.Toolbar toolbar =
                    current.findViewById(R.id.toolbar);
            TypedValue variant = new TypedValue();
            current.getTheme().resolveAttribute(
                    com.google.android.material.R.attr.colorOnSurfaceVariant, variant, true);
            toolbar.setSubtitle("f6-probe");
            android.widget.TextView subtitleView = findTextView(toolbar, "f6-probe");
            if (subtitleView == null || subtitleView.getCurrentTextColor() != variant.data) {
                failure.set("subtitle color "
                        + (subtitleView == null ? "<none>"
                                : Integer.toHexString(subtitleView.getCurrentTextColor()))
                        + " != colorOnSurfaceVariant " + Integer.toHexString(variant.data));
                return;
            }
            toolbar.setSubtitle(null);
            View overlay = current.findViewById(R.id.seekOverlay);
            if (!(overlay.getBackground() instanceof ColorDrawable scrim)
                    || scrim.getColor() != 0xB3000000) {
                failure.set("seek overlay scrim is not intentional #B3000000");
                return;
            }
            android.widget.TextView seekTarget = current.findViewById(R.id.seekTargetText);
            if (seekTarget.getCurrentTextColor() != 0xFFCCCCCC) {
                failure.set("seek target text is not intentional #CCCCCC: "
                        + Integer.toHexString(seekTarget.getCurrentTextColor()));
            }
        });
        assertTrue("F6 triage in " + theme + ": " + failure.get(), failure.get() == null);
    }

    private static android.widget.TextView findTextView(View view, String text) {
        if (view instanceof android.widget.TextView textView
                && text.contentEquals(textView.getText())) {
            return textView;
        }
        if (view instanceof android.view.ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                android.widget.TextView found = findTextView(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View pollPipButtonVisible(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View button = current.findViewById(R.id.btnPip);
                if (button != null && button.getVisibility() == View.VISIBLE
                        && button.getWidth() > 0) {
                    found.set(button);
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        return null;
    }

    private boolean pollInPip(boolean expected, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean inPip = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> inPip.set(current.isInPictureInPictureMode()));
            if (inPip.get() == expected && Boolean.valueOf(expected).equals(reportedPip.get())) return true;
            Thread.sleep(200);
        }
        return false;
    }

    private void capture(String name, View button) throws Exception {
        Thread.sleep(800);
        instrumentation.waitForIdleSync();
        Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try {
            File directory = new File(context.getExternalFilesDir(null), "media_pip");
            assertTrue(directory.isDirectory() || directory.mkdirs());
            try (FileOutputStream out = new FileOutputStream(new File(directory, name + ".png"))) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
        } finally {
            screenshot.recycle();
        }
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}
