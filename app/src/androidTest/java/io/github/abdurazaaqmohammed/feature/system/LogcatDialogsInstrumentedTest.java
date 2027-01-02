package io.github.abdurazaaqmohammed.feature.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.crash.AppCrash;
import io.github.abdurazaaqmohammed.feature.system.crash.CrashType;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.system.LogcatActivity;
import io.github.abdurazaaqmohammed.util.misc.LogcatReader;

/**
 * Real Logcat Settings dialog: defaults, deferred checkbox persistence, Cancel/Back/OK,
 * Material targets and app-font chrome across light/dark/black with default/custom fonts.
 * Launching Logcat starts its capture service; each owned launch is explicitly stopped
 * and awaited during cleanup. An already-running capture is left alone and skips this
 * suite. No Save/shortcut action or external log export is invoked. The only external
 * writes are the six requested screenshots under app external files/logcat-dialogs.
 */
@SdkSuppress(minSdkVersion = 29)
public class LogcatDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private LogcatActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private SharedPreferences hintPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Map<String, ?> hintsBefore;
    private File fontFile;
    private boolean ownsCapture;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        AtomicBoolean running = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> running.set(LogcatService.isRunning()));
        Assume.assumeFalse("Leave an existing capture session untouched", running.get());

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        hintPrefs = context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        hintsBefore = new HashMap<>(hintPrefs.getAll());
        assertTrue(hintPrefs.edit().putBoolean(EditorLongPressHints.prefKey("logcat"), true).commit());
        assertTrue(prefs.edit().putString("working_mode", "non_root")
                .remove(LogcatService.PREF_KEEP_RUNNING).remove(LogcatService.PREF_AUTO_START)
                .putBoolean(LogcatService.PREF_CRASH_JAVA, false)
                .putBoolean(LogcatService.PREF_CRASH_JNI, false)
                .putBoolean(LogcatService.PREF_CRASH_ANR, false).commit());
        instrumentation.runOnMainSync(LogcatService::clearCrashes);
        instrumentation.runOnMainSync(() -> ThemePacks.deactivate(context));

        fontFile = Files.createTempFile(context.getCacheDir().toPath(), "logcat-dialog-font-", ".ttf").toFile();
        try (InputStream in = context.getAssets().open("fonts/mono.ttf");
             OutputStream out = Files.newOutputStream(fontFile.toPath())) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        }
        applyAppearance(BuiltInThemes.LIGHT_ID, false);
    }

    @After public void tearDown() {
        // Restoration must follow both destruction and service shutdown, including
        // when an assertion failed while the dialog was still on screen.
        finishHostAndStopCapture();
        try {
            if (defaultsBefore != null) {
                restorePreferences(prefs, defaultsBefore);
                restorePreferences(packPrefs, packsBefore);
                restorePreferences(hintPrefs, hintsBefore);
                instrumentation.runOnMainSync(() -> LogcatService.applyCrashTypePrefs(context));
                instrumentation.runOnMainSync(() -> {
                    ThemePacks.invalidateCachedSnapshot();
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                });
            }
        } finally {
            if (fontFile != null) assertTrue("Private font fixture removed", fontFile.delete());
        }
    }

    @Test public void absentSettingsDefaultsAndCancelBackDoNotPersistDrafts() {
        launch();
        View dialog = openSettings();
        assertChoices(dialog, true, false);
        toggleChoices(dialog);
        assertChoices(dialog, false, true);
        assertCaptureKeysAbsent();
        tapBottom(dialog.findViewById(android.R.id.button2));
        assertDismissed(dialog);
        assertCaptureKeysAbsent();

        dialog = openSettings();
        assertChoices(dialog, true, false);
        toggleChoices(dialog);
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        assertDismissed(dialog);
        assertCaptureKeysAbsent();
        instrumentation.runOnMainSync(() -> assertTrue("Dismissal keeps viewer resumed",
                host.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)));
    }

    @Test public void settingsActionsFontsAndTargetsAcrossBuiltInThemes() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        String[] names = {"light", "dark", "black"};
        for (int i = 0; i < themes.length; i++) {
            Map<String, Integer> defaultStyles = new HashMap<>();
            for (boolean custom : new boolean[]{false, true}) {
                finishHostAndStopCapture();
                applyAppearance(themes[i], custom);
                assertTrue(prefs.edit().putBoolean(LogcatService.PREF_KEEP_RUNNING, true)
                        .putBoolean(LogcatService.PREF_AUTO_START, false).commit());
                launch();
                View dialog = openSettings();
                assertDialogAppearance(dialog, themes[i], custom, defaultStyles);
                assertChoices(dialog, true, false);
                saveScreenshot(names[i] + (custom ? "-custom" : "-default"));

                toggleChoices(dialog);
                assertChoices(dialog, false, true);
                assertCaptureValues(true, false);
                tapBottom(dialog.findViewById(android.R.id.button2));
                assertDismissed(dialog);
                assertCaptureValues(true, false);

                dialog = openSettings();
                assertChoices(dialog, true, false);
                toggleChoices(dialog);
                tapBottom(dialog.findViewById(android.R.id.button1));
                assertDismissed(dialog);
                assertCaptureValues(false, true);

                dialog = openSettings();
                assertChoices(dialog, false, true);
                toggleChoices(dialog);
                assertCaptureValues(false, true);
                tapBottom(dialog.findViewById(android.R.id.button1));
                assertDismissed(dialog);
                assertCaptureValues(true, false);

                dialog = openSettings();
                assertChoices(dialog, true, false);
                tapBottom(dialog.findViewById(android.R.id.button2));
                assertDismissed(dialog);
            }
        }
    }

    @Test public void crashDetailClearAndDeleteDialogs() throws Exception {
        applyAppearance(BuiltInThemes.LIGHT_ID, true);
        launch();
        AppCrash crash = new AppCrash(987654321L, "com.probe.crash", CrashType.JAVA,
                System.currentTimeMillis(), List.of());
        instrumentation.runOnMainSync(() -> host.onCrash(crash));
        await("Seeded crash visible", () -> visibleCrashCount() == 1);

        // Crash detail: builder-context chrome, bounded body, copy lands on the clipboard.
        invokeHost("showCrashDetail", new Class<?>[]{AppCrash.class}, crash);
        View detail = pollDialog(R.string.logcat_crash_detail);
        TextView content = findTextContaining(detail, "LogFox-style crash dump");
        assertNotNull("Crash dump body rendered", content);
        instrumentation.runOnMainSync(() -> {
            assertHostFont(detail.findViewById(androidx.appcompat.R.id.alertTitle),
                    "detail title");
            assertHostFont(detail.findViewById(android.R.id.button1), "detail copy");
            assertHostFont(detail.findViewById(android.R.id.button2), "detail save");
            assertHostFont(detail.findViewById(android.R.id.button3), "detail cancel");
            TextView info = findTextContaining(detail, "com.probe.crash");
            assertNotNull("Detail info line rendered", info);
            assertHostFont(info, "detail info");
        });
        NestedScrollView detailScroll = climbScroll(content);
        assertNotNull("Bounded detail body present", detailScroll);
        await("Detail body laid out", () -> detailScroll.getHeight() > 0 && detailScroll.isLaidOut());
        int cap55 = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        instrumentation.runOnMainSync(() -> assertTrue("Detail body within the 55% cap (height="
                        + detailScroll.getHeight() + ", cap=" + cap55 + ")",
                detailScroll.getHeight() <= cap55 + 2));
        tapBottom(detail.findViewById(android.R.id.button1));
        await("Detail copy on clipboard", () -> {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return false;
            ClipData clip = cm.getPrimaryClip();
            return clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null
                    && clip.getItemAt(0).getText().toString().contains("com.probe.crash");
        });
        assertDismissed(detail);

        // Clear-crashes confirmation (crashes tab): cancel keeps, OK clears.
        setSelectedTab(1);
        invokeHost("clearActiveTab", new Class<?>[]{});
        View clear = pollDialog(R.string.logcat_clear);
        instrumentation.runOnMainSync(() -> {
            assertHostFont(clear.findViewById(androidx.appcompat.R.id.alertTitle), "clear title");
            assertHostFont(clear.findViewById(android.R.id.message), "clear message");
            assertHostFont(clear.findViewById(android.R.id.button1), "clear OK");
            assertHostFont(clear.findViewById(android.R.id.button2), "clear cancel");
            assertEquals("Clear message rendered",
                    context.getString(R.string.logcat_crashes_clear_confirm),
                    ((TextView) clear.findViewById(android.R.id.message)).getText().toString());
        });
        tapBottom(clear.findViewById(android.R.id.button2));
        assertDismissed(clear);
        assertEquals("Cancel keeps the seeded crash", 1, visibleCrashCount());

        invokeHost("clearActiveTab", new Class<?>[]{});
        View clearAgain = pollDialog(R.string.logcat_clear);
        tapBottom(clearAgain.findViewById(android.R.id.button1));
        assertDismissed(clearAgain);
        await("Clear OK empties the crash list", () -> visibleCrashCount() == 0);

        // Crash delete via its popup menu: cancel keeps, OK removes.
        instrumentation.runOnMainSync(() -> host.onCrash(crash));
        await("Crash reseeded", () -> visibleCrashCount() == 1);
        openCrashMenuAndClickDelete(crash);
        View delete = pollDialog(R.string.logcat_crash_delete);
        instrumentation.runOnMainSync(() -> {
            assertHostFont(delete.findViewById(androidx.appcompat.R.id.alertTitle), "delete title");
            assertHostFont(delete.findViewById(android.R.id.message), "delete message");
            assertHostFont(delete.findViewById(android.R.id.button1), "delete OK");
            assertHostFont(delete.findViewById(android.R.id.button2), "delete cancel");
            assertTrue("Delete message names the package",
                    ((TextView) delete.findViewById(android.R.id.message)).getText().toString()
                            .contains("com.probe.crash"));
        });
        tapBottom(delete.findViewById(android.R.id.button2));
        assertDismissed(delete);
        assertEquals("Delete cancel keeps the crash", 1, visibleCrashCount());

        openCrashMenuAndClickDelete(crash);
        View deleteAgain = pollDialog(R.string.logcat_crash_delete);
        tapBottom(deleteAgain.findViewById(android.R.id.button1));
        assertDismissed(deleteAgain);
        await("Delete OK removes the crash", () -> visibleCrashCount() == 0);
    }

    private void openCrashMenuAndClickDelete(AppCrash crash) throws Exception {
        View[] anchor = new View[1];
        instrumentation.runOnMainSync(() -> anchor[0] =
                find(host.getWindow().getDecorView(), MaterialToolbar.class));
        assertNotNull("Toolbar anchor present", anchor[0]);
        invokeHost("showCrashMenu", new Class<?>[]{AppCrash.class, View.class}, crash, anchor[0]);
        AtomicReference<View> popup = new AtomicReference<>();
        await("Crash popup menu shown", () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                if (findText(root, context.getString(R.string.logcat_crash_delete)) != null) {
                    popup.set(root);
                    return true;
                }
            }
            return false;
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = find(popup.get(), ListView.class);
            assertNotNull("Popup list present", list);
            assertTrue("Popup has the delete item", list.getChildCount() > 3);
            assertTrue("Delete item click handled",
                    list.performItemClick(list.getChildAt(3), 3, 3));
        });
        instrumentation.waitForIdleSync();
    }

    private View pollDialog(int titleRes) {
        String title = context.getString(titleRes);
        AtomicReference<View> result = new AtomicReference<>();
        await("Dialog laid out: " + title, () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.hasWindowFocus()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (!title.contentEquals(candidate.getText())) continue;
                if (!candidate.isShown() || !candidate.isLaidOut() || candidate.isLayoutRequested()) {
                    continue;
                }
                result.set(root);
                return true;
            }
            return false;
        });
        return result.get();
    }

    private void invokeHost(String name, Class<?>[] types, Object... args) throws Exception {
        Method method = LogcatActivity.class.getDeclaredMethod(name, types);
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

    private int visibleCrashCount() {
        try {
            Field field = LogcatActivity.class.getDeclaredField("visibleCrashes");
            field.setAccessible(true);
            return ((List<?>) field.get(host)).size();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void setSelectedTab(int tab) throws Exception {
        Field field = LogcatActivity.class.getDeclaredField("selectedTab");
        field.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                field.setInt(host, tab);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private void assertHostFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        Typeface font = AppFont.typeface(host);
        assertNotNull("Custom app font loaded for " + role, font);
        int style = view.getTypeface() == null ? Typeface.NORMAL : view.getTypeface().getStyle();
        assertEquals("App font applied to " + role, Typeface.create(font, style),
                view.getTypeface());
    }

    private static TextView findTextContaining(View root, String needle) {
        if (root instanceof TextView text && text.getText() != null
                && text.getText().toString().contains(needle)) return text;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextContaining(group.getChildAt(i), needle);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static NestedScrollView climbScroll(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor instanceof NestedScrollView found) return found;
            cursor = cursor.getParent() instanceof View parent ? parent : null;
        }
        return null;
    }

    private void applyAppearance(String theme, boolean custom) {
        assertTrue("Close Logcat before invalidating its font/theme", host == null);
        SharedPreferences.Editor edit = prefs.edit().putString(ThemeRegistry.PREF_KEY, theme)
                .remove(ThemeRegistry.ACCENT_PREF_KEY).remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY);
        if (custom) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    @Test public void searchAndTabRestoredAcrossRecreation() throws Exception {
        launch();
        instrumentation.runOnMainSync(() -> {
            try {
                Field searchField = LogcatActivity.class.getDeclaredField("searchBox");
                searchField.setAccessible(true);
                EditText search = (EditText) searchField.get(host);
                search.setText("probe-filter");
                Method selectTab = LogcatActivity.class.getDeclaredMethod("selectTab", int.class);
                selectTab.setAccessible(true);
                selectTab.invoke(host, 1);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                LogcatActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            LogcatActivity restored = (LogcatActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Logcat recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        await("Search draft restored", () -> {
            try {
                Field searchField = LogcatActivity.class.getDeclaredField("searchBox");
                searchField.setAccessible(true);
                EditText search = (EditText) searchField.get(host);
                return search != null && search.getText() != null
                        && "probe-filter".contentEquals(search.getText());
            } catch (ReflectiveOperationException e) {
                return false;
            }
        });
        Field tabField = LogcatActivity.class.getDeclaredField("selectedTab");
        tabField.setAccessible(true);
        assertEquals("Crashes tab restored", 1, tabField.getInt(host));
    }

    private void launch() {
        ownsCapture = true;
        host = (LogcatActivity) instrumentation.startActivitySync(new Intent(context, LogcatActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("Viewer ready with its own capture", () -> {
            MaterialToolbar toolbar = find(host.getWindow().getDecorView(), MaterialToolbar.class);
            return host.hasWindowFocus()
                    && host.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)
                    && LogcatService.isRunning() && toolbar != null && toolbar.getMenu().findItem(2) != null;
        });
        instrumentation.runOnMainSync(() -> assertEquals("Capture stays restricted to this app",
                LogcatReader.Mode.OWN_APP, LogcatService.mode()));
    }

    private void finishHostAndStopCapture() {
        try {
            if (host != null) {
                LogcatActivity closing = host;
                instrumentation.runOnMainSync(() -> {
                    if (!closing.isDestroyed()) closing.finishAndRemoveTask();
                });
                await("Logcat task destroyed", closing::isDestroyed);
                host = null;
            }
        } finally {
            if (ownsCapture) {
                instrumentation.runOnMainSync(() -> LogcatService.stop(context));
                await("Owned capture service stopped", () -> !LogcatService.isRunning());
                instrumentation.waitForIdleSync();
                ownsCapture = false;
            }
        }
    }

    private View openSettings() {
        instrumentation.runOnMainSync(() -> {
            MaterialToolbar toolbar = find(host.getWindow().getDecorView(), MaterialToolbar.class);
            assertNotNull("Logcat toolbar present", toolbar);
            assertTrue("Real Settings menu action handled", toolbar.getMenu().performIdentifierAction(2, 0));
        });
        AtomicReference<View> result = new AtomicReference<>();
        await("Settings dialog laid out and focused", () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.hasWindowFocus()) continue;
                TextView title = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (title == null || !context.getString(R.string.logcat_settings).contentEquals(title.getText())) continue;
                for (View view : new View[]{title, choice(root, R.string.logcat_keep_running),
                        choice(root, R.string.logcat_auto_start), root.findViewById(android.R.id.button1),
                        root.findViewById(android.R.id.button2)}) {
                    if (view == null || !view.isShown() || !view.isLaidOut() || view.isLayoutRequested()) return false;
                }
                result.set(root);
                return true;
            }
            return false;
        });
        return result.get();
    }

    private void assertDialogAppearance(View dialog, String theme, boolean custom,
                                       Map<String, Integer> defaultStyles) {
        instrumentation.runOnMainSync(() -> {
            assertEquals("Requested theme applied", theme, ThemeRegistry.appliedBaseId(host));
            assertEquals("Requested night configuration applied", BuiltInThemes.LIGHT_ID.equals(theme)
                            ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES,
                    host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
            Typeface font = AppFont.typeface(host);
            if (custom) {
                assertNotNull("Custom font loaded", font);
                assertFalse("Fixture differs from default font", Typeface.DEFAULT.equals(font));
            }
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            String[] keys = {"title", "keepRunning", "autoStart", "ok", "cancel"};
            TextView[] chrome = {title, choice(dialog, R.string.logcat_keep_running),
                    choice(dialog, R.string.logcat_auto_start), dialog.findViewById(android.R.id.button1),
                    dialog.findViewById(android.R.id.button2)};
            for (int i = 0; i < chrome.length; i++) {
                TextView text = chrome[i];
                assertNotNull("Dialog chrome present: " + keys[i], text);
                assertTextFits(text);
                if (custom) {
                    assertNotNull("Default emphasis recorded: " + keys[i], defaultStyles.get(keys[i]));
                    int style = defaultStyles.get(keys[i]);
                    assertEquals("Dialog emphasis retained: " + keys[i], style, text.getTypeface().getStyle());
                    assertEquals("Dialog uses selected font: " + keys[i], Typeface.create(font, style), text.getTypeface());
                } else defaultStyles.put(keys[i], text.getTypeface().getStyle());
                if (i > 0) assertTargetFits(text);
            }
            for (int label : new int[]{R.string.logcat_keep_running, R.string.logcat_auto_start}) {
                MaterialCheckBox box = choice(dialog, label);
                assertTrue("Input inherits a dialog context", box.getContext() != host);
                assertEquals("Input inherits dialog surface token",
                        MaterialColors.getColor(title, com.google.android.material.R.attr.colorSurface),
                        MaterialColors.getColor(box, com.google.android.material.R.attr.colorSurface));
                AccessibilityNodeInfo node = box.createAccessibilityNodeInfo();
                try {
                    assertTrue("Settings input is checkable", node.isCheckable());
                    assertTrue("Settings input is clickable", node.isClickable());
                    assertEquals("Settings label exposed", context.getString(label), String.valueOf(node.getText()));
                } finally { node.recycle(); }
            }
        });
    }

    private void assertChoices(View dialog, boolean keepRunning, boolean autoStart) {
        instrumentation.runOnMainSync(() -> {
            assertEquals("Keep-running draft", keepRunning, choice(dialog, R.string.logcat_keep_running).isChecked());
            assertEquals("Auto-start draft", autoStart, choice(dialog, R.string.logcat_auto_start).isChecked());
        });
    }

    private void toggleChoices(View dialog) {
        for (int label : new int[]{R.string.logcat_keep_running, R.string.logcat_auto_start}) {
            AtomicReference<View> target = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> target.set(choice(dialog, label)));
            tapBottom(target.get());
        }
    }

    private void assertCaptureKeysAbsent() {
        assertFalse("Keep-running default remains absent", prefs.contains(LogcatService.PREF_KEEP_RUNNING));
        assertFalse("Auto-start default remains absent", prefs.contains(LogcatService.PREF_AUTO_START));
    }

    private void assertCaptureValues(boolean keepRunning, boolean autoStart) {
        assertEquals("Keep-running preference", keepRunning, prefs.getBoolean(LogcatService.PREF_KEEP_RUNNING, !keepRunning));
        assertEquals("Auto-start preference", autoStart, prefs.getBoolean(LogcatService.PREF_AUTO_START, !autoStart));
    }

    private void assertDismissed(View dialog) {
        await("Settings dialog dismissed", () -> !dialog.isAttachedToWindow());
    }

    private MaterialCheckBox choice(View root, int textRes) {
        TextView label = findText(root, context.getString(textRes));
        assertTrue("Material checkbox present: " + context.getString(textRes), label instanceof MaterialCheckBox);
        return (MaterialCheckBox) label;
    }

    private static void assertTextFits(TextView text) {
        assertNotNull("Text laid out: " + text.getText(), text.getLayout());
        for (int line = 0; line < text.getLineCount(); line++) {
            assertEquals("No ellipsis: " + text.getText(), 0, text.getLayout().getEllipsisCount(line));
        }
        assertTrue("Text fits vertically: " + text.getText(), text.getLayout().getHeight()
                <= text.getHeight() - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom());
    }

    private void assertTargetFits(View view) {
        int min = Math.round(48 * host.getResources().getDisplayMetrics().density);
        assertNotNull("Dialog target present", view);
        assertTrue("Target width at least 48dp", view.getWidth() >= min);
        assertTrue("Target height at least 48dp", view.getHeight() >= min);
        Rect visible = new Rect();
        assertTrue("Target visible", view.getGlobalVisibleRect(visible));
        assertEquals("Target fits horizontally", view.getWidth(), visible.width());
        assertEquals("Target fits vertically", view.getHeight(), visible.height());
        if (view instanceof TextView text) assertTextFits(text);
    }

    private void tapBottom(View view) {
        float[] point = new float[2];
        instrumentation.runOnMainSync(() -> {
            assertTargetFits(view);
            assertTrue("Target enabled", view.isEnabled());
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            point[0] = at[0] + view.getWidth() / 2f;
            point[1] = at[1] + view.getHeight() - 2 * host.getResources().getDisplayMetrics().density;
        });
        long down = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, point[0], point[1], 0);
            try { instrumentation.sendPointerSync(event); }
            finally { event.recycle(); }
        }
        instrumentation.waitForIdleSync();
    }

    private void saveScreenshot(String name) throws Exception {
        instrumentation.waitForIdleSync();
        // Window enter animations can continue after the dialog's layout is ready.
        SystemClock.sleep(300);
        Bitmap image = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull("Settings screenshot captured", image);
        try {
            File external = context.getExternalFilesDir(null);
            assertNotNull("App external files available", external);
            File directory = new File(external, "logcat-dialogs");
            assertTrue("Screenshot directory ready", directory.isDirectory() || directory.mkdirs());
            try (OutputStream out = new FileOutputStream(new File(directory, name + ".png"))) {
                assertTrue("Settings screenshot saved", image.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
        } finally { image.recycle(); }
    }

    private void await(String description, BooleanSupplier condition) {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean ready = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            SystemClock.sleep(50);
        }
        throw new AssertionError(description);
    }

    private static Activity ownerActivity(View root) {
        Context current = root.getContext();
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView label && text.contentEquals(label.getText())) return label;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void restorePreferences(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof String text) edit.putString(key, text);
            else if (value instanceof Boolean flag) edit.putBoolean(key, flag);
            else if (value instanceof Integer number) edit.putInt(key, number);
            else if (value instanceof Long number) edit.putLong(key, number);
            else if (value instanceof Float number) edit.putFloat(key, number);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add((String) item);
                edit.putStringSet(key, strings);
            }
        }
        assertTrue("Original preferences restored", edit.commit());
    }
}
