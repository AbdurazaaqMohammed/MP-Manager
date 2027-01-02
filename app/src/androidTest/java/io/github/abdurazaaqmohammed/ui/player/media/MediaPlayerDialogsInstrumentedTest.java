package io.github.abdurazaaqmohammed.ui.player.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.SeekBar;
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
 * MediaPlayer dialog tail (Wave F): player-settings chain on shared
 * construction — settings items, skip-duration single-choice, subtitles
 * list, subtitle-settings list and the delay stepper — with app-font
 * chrome on titles and list rows. The codec offer/license/progress/
 * failure dialogs share the construction; their triggers need a missing
 * codec pack / download flow and are not device-driven here.
 */
@SdkSuppress(minSdkVersion = 29)
public class MediaPlayerDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File clip;
    private File fontFile;
    private MediaPlayerActivity host;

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
        clip = new File(context.getCacheDir(), "dialog-fixture-clip.mp4");
        writeSilentWav(clip, 10);
        fontFile = new File(context.getCacheDir(), "mediaplayer-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> {
            assertTrue(prefs.edit()
                    .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
            PlayerManager manager = PlayerManager.getInstance(context);
            manager.setSkipDuration(5000);
            manager.setSubtitleDelayMs(0);
        });
        AppFont.invalidate();
    }

    @After public void tearDown() throws Exception {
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

    @Test public void playerSettingsChromeAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            View settings = pollSettingsButton();
            instrumentation.runOnMainSync(() -> assertTrue(settings.performClick()));
            View dialog = pollByTitle(host.getString(R.string.player_settings), 30_000);
            assertNotNull("Player settings shown (" + theme + ")", dialog);
            pollListReady(dialog);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                        "player settings title");
                ListView list = firstList(dialog);
                assertEquals("Five settings rows", 5, list.getChildCount());
                for (int i = 0; i < list.getChildCount(); i++) {
                    assertAppFont((TextView) list.getChildAt(i), "settings row " + i);
                }
                TextView last = (TextView) list.getChildAt(list.getChildCount() - 1);
                assertEquals(host.getString(R.string.close_player), last.getText().toString());
            });
            pressBack(dialog);
            awaitDetached(dialog);
            closeHost();
        }
    }

    @Test public void settingsChainSkipSubtitlesDelay() throws Exception {
        openHost(BuiltInThemes.DARK_ID);
        PlayerManager manager = PlayerManager.getInstance(context);

        // Settings -> skip duration (single-choice) -> 10s persists.
        openPlayerSettings();
        clickListItem(dialogByTitle(host.getString(R.string.player_settings)), 1);
        View skip = pollByTitle(host.getString(R.string.skip_duration), 30_000);
        assertNotNull("Skip-duration dialog shown", skip);
        pollListReady(skip);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(skip.findViewById(androidx.appcompat.R.id.alertTitle), "skip title");
            ListView list = firstList(skip);
            assertEquals("Four duration rows", 4, list.getChildCount());
            assertAppFont((TextView) list.getChildAt(1), "skip row");
            assertEquals("10s label", "10s",
                    ((TextView) list.getChildAt(1)).getText().toString());
        });
        clickListItem(skip, 1);
        awaitDetached(skip);
        pollUntil(() -> manager.getSkipDuration() == 10000, "Skip duration persisted 10s");

        // Settings -> subtitles -> subtitle settings -> delay row -> +100ms.
        pollUntil(() -> !host.findViewById(R.id.btnSettings).isShown(),
                "Playback controls hide after inactivity");
        openPlayerSettings();
        View settings = dialogByTitle(host.getString(R.string.player_settings));
        clickListItem(settings, 2);
        View subtitles = pollByTitle(host.getString(R.string.subtitles), 30_000);
        assertNotNull("Subtitles dialog shown", subtitles);
        pollListReady(subtitles);
        final int[] lastIndex = {0};
        instrumentation.runOnMainSync(() -> {
            assertAppFont(subtitles.findViewById(androidx.appcompat.R.id.alertTitle),
                    "subtitles title");
            ListView list = firstList(subtitles);
            lastIndex[0] = list.getChildCount() - 1;
            TextView last = (TextView) list.getChildAt(lastIndex[0]);
            assertEquals(host.getString(R.string.subtitle_settings), last.getText().toString());
            assertAppFont(last, "subtitle-settings row");
        });
        clickListItem(subtitles, lastIndex[0]);

        View subSettings = pollByTitle(host.getString(R.string.subtitle_settings), 30_000);
        assertNotNull("Subtitle settings shown", subSettings);
        pollListReady(subSettings);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(subSettings.findViewById(androidx.appcompat.R.id.alertTitle),
                    "subtitle settings title");
            ListView list = firstList(subSettings);
            assertEquals("Seven subtitle-setting rows", 7, list.getChildCount());
            TextView delay = (TextView) list.getChildAt(2);
            assertTrue("Delay row label carries the delay value",
                    delay.getText().toString().contains(
                            host.getString(R.string.subtitle_delay).replace(":", "")));
            assertAppFont(delay, "delay row");
        });
        clickListItem(subSettings, 2);

        View delayPicker = pollByTitlePrefix(host.getString(R.string.subtitle_delay), 30_000);
        assertNotNull("Delay picker shown", delayPicker);
        pollListReady(delayPicker);
        clickListItem(delayPicker, 1); // +100ms
        pollUntil(() -> manager.getSubtitleDelayMs() == 100, "Delay +100ms persisted");

        // The picker callback dismisses and reopens subtitle settings.
        View reopened = pollByTitle(host.getString(R.string.subtitle_settings), 30_000);
        assertNotNull("Subtitle settings reopened after delay change", reopened);
        pressBack(reopened);
        awaitDetached(reopened);
        closeHost();
    }

    private View dialogByTitle(String title) throws Exception {
        View dialog = pollByTitle(title, 30_000);
        assertNotNull("Dialog shown: " + title, dialog);
        pollListReady(dialog);
        return dialog;
    }

    private void openPlayerSettings() throws Exception {
        View settings = pollSettingsButton();
        instrumentation.runOnMainSync(() -> assertTrue(settings.performClick()));
        instrumentation.waitForIdleSync();
    }

    private View pollSettingsButton() throws Exception {
        android.graphics.Rect videoBounds = new android.graphics.Rect();
        instrumentation.runOnMainSync(() -> {
            View button = host.findViewById(R.id.btnSettings);
            View video = host.findViewById(R.id.videoContainer);
            if (button != null && !button.isShown() && video != null) {
                video.getGlobalVisibleRect(videoBounds);
            }
        });
        if (!videoBounds.isEmpty()) {
            instrumentation.runOnMainSync(() -> {
                View video = host.findViewById(R.id.videoContainer);
                long now = SystemClock.uptimeMillis();
                android.view.MotionEvent tap = android.view.MotionEvent.obtain(now, now,
                        android.view.MotionEvent.ACTION_DOWN, video.getWidth() / 2f,
                        video.getHeight() / 2f, 0);
                tap.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                try {
                    assertTrue("Video receives tap down", video.dispatchTouchEvent(tap));
                    tap.setAction(android.view.MotionEvent.ACTION_UP);
                    assertTrue("Video receives tap up", video.dispatchTouchEvent(tap));
                } finally {
                    tap.recycle();
                }
            });
        }
        pollUntil(() -> {
            View button = host.findViewById(R.id.btnSettings);
            return button != null && button.isShown();
        }, "Settings button visible");
        return host.findViewById(R.id.btnSettings);
    }

    private void clickListItem(View dialog, int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = firstList(dialog);
            assertNotNull("Dialog list present", list);
            assertTrue("List item click handled: " + position,
                    list.performItemClick(list.getChildAt(position), position, position));
        });
        instrumentation.waitForIdleSync();
    }

    // A valid silent WAV (the player sniffs content despite the .mp4 name)
    // so playback position is observable without an encoder fixture.
    private static void writeSilentWav(File file, int seconds) throws Exception {
        int sampleRate = 8000;
        int dataBytes = sampleRate * seconds * 2;
        java.nio.ByteBuffer header = java.nio.ByteBuffer.allocate(44)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        header.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        header.putInt(36 + dataBytes);
        header.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        header.put("fmt ".getBytes(StandardCharsets.US_ASCII));
        header.putInt(16);
        header.putShort((short) 1);
        header.putShort((short) 1);
        header.putInt(sampleRate);
        header.putInt(sampleRate * 2);
        header.putShort((short) 2);
        header.putShort((short) 16);
        header.put("data".getBytes(StandardCharsets.US_ASCII));
        header.putInt(dataBytes);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(header.array());
            out.write(new byte[dataBytes]);
        }
    }

    @Test public void playbackPositionSurvivesRecreation() throws Exception {
        openHost(BuiltInThemes.DARK_ID);
        pollUntil(() -> PlayerManager.getInstance(context).getCurrentPosition() > 300,
                "Playback advancing");
        int[] before = {0};
        instrumentation.runOnMainSync(() ->
                before[0] = PlayerManager.getInstance(context).getCurrentPosition());
        assertTrue("Position captured before recreation", before[0] > 300);

        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                MediaPlayerActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            MediaPlayerActivity restored = (MediaPlayerActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Player recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        pollUntil(() -> PlayerManager.getInstance(context).getCurrentPosition() >= before[0],
                "Position survived recreation");
        instrumentation.runOnMainSync(() -> {
            SeekBar seek = host.findViewById(R.id.seekBar);
            assertNotNull("Seek bar present", seek);
            assertTrue("Seek bar reflects restored position", seek.getProgress() > 0);
        });
    }

    private void pressBack(View dialog) throws Exception {
        androidx.test.uiautomator.UiDevice device =
                androidx.test.uiautomator.UiDevice.getInstance(instrumentation);
        androidx.test.uiautomator.UiObject2 tutorial = device.findObject(
                androidx.test.uiautomator.By.res("com.android.systemui", "immersive_cling_title"));
        if (tutorial != null) {
            androidx.test.uiautomator.UiObject2 confirm = device.findObject(
                    androidx.test.uiautomator.By.res("com.android.systemui", "ok"));
            assertNotNull("Immersive tutorial confirmation present", confirm);
            confirm.click();
        }
        pollUntil(dialog::hasWindowFocus, "Dialog owns the focused window");
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (MediaPlayerActivity) instrumentation.startActivitySync(
                new Intent(context, MediaPlayerActivity.class)
                        .putExtra("play_path", clip.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            pollUntil(host::isDestroyed, "Player activity destroyed before the next launch");
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        return pollDialog(title, timeoutMs, false);
    }

    private View pollByTitlePrefix(String prefix, long timeoutMs) throws InterruptedException {
        return pollDialog(prefix, timeoutMs, true);
    }

    private View pollDialog(String title, long timeoutMs, boolean prefix)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                String text = candidate.getText().toString();
                if (prefix ? text.startsWith(title) : title.contentEquals(text)) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void pollListReady(View dialog) throws Exception {
        pollUntil(() -> {
            ListView list = firstList(dialog);
            return list != null && list.getChildCount() > 0
                    && list.getChildAt(0).getHeight() > 0;
        }, "Dialog list laid out");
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

    private ListView firstList(View root) {
        List<ListView> lists = all(root, ListView.class);
        return lists.isEmpty() ? null : lists.get(0);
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

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity activity ? activity : null;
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
            else if (value instanceof java.util.Set<?> set) {
                java.util.Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
