package io.github.abdurazaaqmohammed.ui.apk.loginjection;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.ui.apk.loginjection.LogInjectionDialog;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.inspector.WindowInspector;
import android.widget.AutoCompleteTextView;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.abdurazaaqmohammed.domain.loginjection.LogInjector;

/**
 * #213: real MainActivity and attached AppCompat options window, with deterministic
 * scan counts. The shared aapt2 APK has a placeholder DEX, so scan/injection are
 * outside this UI test. Every Inject listener is replaced before any interaction;
 * touching that action only records its reachability and can never run injection.
 * Display size and system font scale are saved/restored; run serially on the
 * normal portrait regression device, like the existing real-host UI fixtures.
 */
@SdkSuppress(minSdkVersion = 29)
public class LogInjectionDialogInstrumentedTest {
    private static final String[] OPTION_KEYS = {
            "log_inject_constructors", "log_inject_static_init", "log_inject_skip_libraries",
            "log_inject_synthetic", "log_inject_exit", "log_inject_arguments",
            "log_inject_return_values", "log_inject_field_reads", "log_inject_field_writes"
    };
    private static final int[] OPTION_LABELS = {
            R.string.log_inject_constructors, R.string.log_inject_static_init,
            R.string.log_inject_skip_libraries, R.string.log_inject_synthetic,
            R.string.log_inject_exit, R.string.log_inject_arguments,
            R.string.log_inject_return_values, R.string.log_inject_field_reads,
            R.string.log_inject_field_writes
    };
    private static final boolean[] DEFAULTS = {
            true, false, true, false, true, false, false, false, false};
    // Return-values starts disabled (saved exit=false) but the draft loop
    // toggles exit on before reaching it, re-enabling it for its own tap.
    private static final boolean[] SAVED = {
            false, true, false, true, false, true, false, true, true};
    private static final int[] ACTION_IDS = {
            android.R.id.button2, android.R.id.button3, android.R.id.button1
    };

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final AtomicInteger guardedInjectClicks = new AtomicInteger();
    private final ConcurrentLinkedQueue<String> feedback = new ConcurrentLinkedQueue<>();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Map<String, ?> internalBefore;
    private MainActivity host;
    private String displaySizeBefore;
    private String fontScaleBefore;
    private boolean displayChanged;
    private boolean fontScaleChanged;
    private View dialogRoot;
    private File apkFixture;
    private File fontFixture;
    private Method showOptions;
    private String expectedSummary;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs().getAll());
        internalBefore = new HashMap<>(internalPrefs().getAll());
        displaySizeBefore = shellRead("wm size");
        fontScaleBefore = shellRead("settings get system font_scale");
        apkFixture = new File(context.getCacheDir(), "log-dialog-fixture.apk");
        fontFixture = new File(context.getCacheDir(), "log-dialog-font.ttf");
        try (InputStream input = instrumentation.getContext().getAssets().open("aapt2-fixture.apk")) {
            copy(input, apkFixture);
        }
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            copy(input, fontFixture);
        }
        // Same real-host grant as RefactorDialogInstrumentedTest: otherwise
        // MainActivity redirects to Settings and detaches its dialog windows.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            assertTrue(prefs.edit().putString(AppFont.PREF_KEY, fontFixture.getAbsolutePath())
                    .remove(ThemeRegistry.ACCENT_PREF_KEY)
                    .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                    .putBoolean(SettingsBackupHelper.PREF_AUTO_BACKUP_ENABLED, false).commit());
            // Suppress unrelated first-start setup without changing its process state.
            assertTrue(internalPrefs().edit().putBoolean("first_run_handled", true).commit());
            AppFont.invalidate();
        });
        showOptions = LogInjectionDialog.class.getDeclaredMethod("showOptions",
                ReHost.class, File.class, LogInjector.ScanResult.class);
        showOptions.setAccessible(true);
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) feedback.add(text.toString());
                }
            }
        });
    }

    @After public void tearDown() throws Exception {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        closeHost();
        if (displayChanged) {
            Matcher override = Pattern.compile("Override size: (\\d+x\\d+)").matcher(displaySizeBefore);
            shellRead("wm size " + (override.find() ? override.group(1) : "reset"));
        }
        if (fontScaleChanged) {
            if (fontScaleBefore.isEmpty() || "null".equals(fontScaleBefore)) {
                shellRead("settings delete system font_scale");
            } else {
                shellRead("settings put system font_scale " + Float.parseFloat(fontScaleBefore));
            }
        }
        if (defaultsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, defaultsBefore);
                restore(packPrefs(), packsBefore);
                restore(internalPrefs(), internalBefore);
                ThemePacks.invalidateCachedSnapshot();
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (apkFixture != null) apkFixture.delete();
        if (fontFixture != null) fontFixture.delete();
    }

    @Test public void attachedScrollBoundsKeepActionsReachableInShortNarrowAndLargeFontWindows()
            throws Exception {
        for (float scale : new float[]{1f, 1.3f}) {
            openHost(BuiltInThemes.DARK_ID, scale);
            instrumentation.runOnMainSync(() -> {
                SharedPreferences.Editor edit = prefs.edit();
                for (String key : OPTION_KEYS) edit.remove(key);
                assertTrue(edit.commit());
            });
            showDialog();
            instrumentation.runOnMainSync(() -> assertSwitches(DEFAULTS));
            // Change the available display while this real dialog is attached.
            // A forced EXACTLY-height dialog would exercise AppCompat's fixed
            // panel allocation instead of the normal wrap-content window.
            for (int[] size : new int[][]{{560, 320}, {320, 600}, {320, 480}}) {
                resizeWindow(size[0], size[1]);
                assertAttachedBounds();
                NestedScrollView scroll = scroll();
                instrumentation.runOnMainSync(() -> scroll.scrollTo(0, 0));
                settle(dialogRoot);
                instrumentation.runOnMainSync(() -> assertTrue("Long options body scrolls",
                        scroll.canScrollVertically(1)));
                reveal(option(OPTION_LABELS.length - 1));
                instrumentation.runOnMainSync(() -> {
                    assertTrue("Last field option is reachable", scroll.getScrollY() > 0);
                    assertFullyVisible(option(OPTION_LABELS.length - 1));
                    assertActions();
                });
                int clicksBefore = guardedInjectClicks.get();
                tap(action(android.R.id.button1));
                assertEquals("Visible Inject target receives guarded touch", clicksBefore + 1,
                        guardedInjectClicks.get());
                instrumentation.runOnMainSync(() -> assertTrue("Guarded action keeps test UI open",
                        dialogRoot.isAttachedToWindow()));
            }
            assertEquals("Every visible Inject target receives the guarded touch", 3,
                    guardedInjectClicks.get());
            tap(action(android.R.id.button2));
            awaitDetached();
            for (String key : OPTION_KEYS) assertFalse("Cancel keeps absent pref " + key, prefs.contains(key));
            closeHost();
        }
    }

    @Test public void summaryAndControlsUseAppFontAndDialogPaletteInLightDarkAndBlack()
            throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme, 1.3f);
            showDialog();
            resizeWindow(320, 480);
            instrumentation.runOnMainSync(() -> {
                TextView summary = text(dialogRoot, expectedSummary);
                assertNotNull("Summary is inside the scroll body", summary);
                assertNotSame("Summary uses the builder's themed context", host, summary.getContext());
                assertTrue("Summary is a descendant of the bounded scroll", isDescendant(summary, scroll()));
                assertEquals("Theme selection", theme, ThemeRegistry.getCurrentId(host));
                assertEquals("Large font reaches the real dialog", 1.3f,
                        summary.getResources().getConfiguration().fontScale, .01f);
                assertEquals("Summary follows dialog text token", MaterialColors.getColor(summary,
                        com.google.android.material.R.attr.colorOnSurface), summary.getCurrentTextColor());
                assertAppFont(summary);
                assertEquals("All entry/filter/exit/field controls remain",
                        OPTION_LABELS.length, all(dialogRoot, MaterialSwitch.class).size());
                for (int i = 0; i < OPTION_LABELS.length; i++) {
                    MaterialSwitch control = option(i);
                    assertAppFont(control);
                    assertTrue("Shared switch keeps 48dp target", control.getHeight() >= dp(48));
                    assertEquals("Switch keeps builder palette", MaterialColors.getColor(summary,
                                    com.google.android.material.R.attr.colorOnSurface),
                            MaterialColors.getColor(control,
                                    com.google.android.material.R.attr.colorOnSurface));
                }
                for (int id : ACTION_IDS) assertAppFont(action(id));
                assertActions();
            });
            captureTheme(theme);
            tap(action(android.R.id.button2));
            awaitDetached();
            assertEquals("Theme checks never submit", 0, guardedInjectClicks.get());
            closeHost();
        }
    }

    @Test public void cancelBackAndDetailsDiscardDraftsAndPreserveAllSavedOptions() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID, 1.3f);
        instrumentation.runOnMainSync(() -> {
            SharedPreferences.Editor edit = prefs.edit();
            for (int i = 0; i < OPTION_KEYS.length; i++) edit.putBoolean(OPTION_KEYS[i], SAVED[i]);
            assertTrue(edit.commit());
        });
        for (int exit : new int[]{android.R.id.button2, KeyEvent.KEYCODE_BACK, android.R.id.button3}) {
            showDialog();
            resizeWindow(360, 600);
            instrumentation.runOnMainSync(() -> assertSwitches(SAVED));
            for (int i = 0; i < OPTION_LABELS.length; i++) {
                MaterialSwitch control = option(i);
                reveal(control);
                tap(control);
                final int index = i;
                instrumentation.runOnMainSync(() -> assertEquals("Draft toggled", !SAVED[index],
                        control.isChecked()));
            }
            assertSavedOptions();
            if (exit == KeyEvent.KEYCODE_BACK) {
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            } else {
                feedback.clear();
                tap(action(exit));
            }
            awaitDetached();
            assertSavedOptions();
            if (exit == android.R.id.button3) awaitDetailsFeedback();
            showDialog();
            instrumentation.runOnMainSync(() -> assertSwitches(SAVED));
            tap(action(android.R.id.button2));
            awaitDetached();
            assertSavedOptions();
        }
        assertEquals("Dismissal tests never submit", 0, guardedInjectClicks.get());
    }

    @Test public void levelSelectRestoresSavedLevelAndCancelKeepsDraftUnsaved()
            throws Exception {
        openHost(BuiltInThemes.LIGHT_ID, 1.3f);
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("log_inject_level", "w").commit()));
        showDialog();
        resizeWindow(360, 600);
        instrumentation.runOnMainSync(() -> {
            assertNullNoSpinner();
            TextInputLayout field = levelField();
            assertNotNull("Level exposed select present", field);
            assertEquals("Level label is the field hint",
                    host.getString(R.string.log_inject_level), field.getHint().toString());
            assertEquals("Level select is outlined",
                    TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
            assertNotSame("Level field uses builder themed context", host, field.getContext());
            TextView input = field.getEditText();
            assertNotNull("Level input present", input);
            assertEquals("Saved level restored as initial selection",
                    host.getString(R.string.log_inject_level_warn), input.getText().toString());
            assertAppFont(input);
        });
        reveal(levelField());
        instrumentation.runOnMainSync(() -> assertTrue("Level field 48dp target",
                levelField().getHeight() >= dp(48)));
        selectLevel(4);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Draft selection changed in field",
                    host.getString(R.string.log_inject_level_error),
                    levelField().getEditText().getText().toString());
            assertEquals("Level draft not persisted before Run", "w",
                    prefs.getString("log_inject_level", null));
        });
        tap(action(android.R.id.button2));
        awaitDetached();
        assertEquals("Cancel leaves saved level untouched", "w",
                prefs.getString("log_inject_level", null));
        showDialog();
        instrumentation.runOnMainSync(() -> assertEquals("Reopen restores saved level",
                host.getString(R.string.log_inject_level_warn),
                levelField().getEditText().getText().toString()));
        tap(action(android.R.id.button2));
        awaitDetached();
        assertEquals("Level tests never submit", 0, guardedInjectClicks.get());
    }

    private void assertNullNoSpinner() {
        assertEquals("No platform Spinner remains", 0,
                all(dialogRoot, Spinner.class).size());
    }

    private TextInputLayout levelField() {
        String hint = host.getString(R.string.log_inject_level);
        for (TextInputLayout field : all(dialogRoot, TextInputLayout.class)) {
            if (field.getHint() != null && hint.contentEquals(field.getHint())) return field;
        }
        return null;
    }

    private void selectLevel(int position) throws Exception {
        reveal(levelField());
        AutoCompleteTextView input = (AutoCompleteTextView) levelField().getEditText();
        instrumentation.runOnMainSync(input::showDropDown);
        instrumentation.waitForIdleSync();
        ListView list = pollLevelDropdown(15_000);
        assertNotNull("Level dropdown shown", list);
        assertEquals("All five levels offered", 5, list.getAdapter().getCount());
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(position, null, list), position,
                list.getAdapter().getItemId(position)));
        instrumentation.waitForIdleSync();
        settle(dialogRoot);
    }

    private ListView pollLevelDropdown(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String first = host.getString(R.string.log_inject_level_verbose);
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == dialogRoot || root == host.getWindow().getDecorView()) continue;
                for (ListView list : all(root, ListView.class)) {
                    if (list.getAdapter() != null && list.getAdapter().getCount() == 5
                            && first.contentEquals(
                                    String.valueOf(list.getAdapter().getItem(0)))) {
                        return list;
                    }
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void openHost(String theme, float fontScale) throws Exception {
        fontScaleChanged = true;
        shellRead("settings put system font_scale " + fontScale);
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (Math.abs(context.getResources().getConfiguration().fontScale - fontScale) > .01f
                && SystemClock.uptimeMillis() < deadline) {
            instrumentation.waitForIdleSync();
            SystemClock.sleep(20);
        }
        assertEquals("System delivered the font configuration before host launch", fontScale,
                context.getResources().getConfiguration().fontScale, .01f);
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            assertEquals("MainActivity receives requested system font scale", fontScale,
                    host.getResources().getConfiguration().fontScale, .01f);
        });
    }

    private void showDialog() throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Previous window was dismissed", dialogRoot == null || !dialogRoot.isAttachedToWindow());
            LogInjector.ScanResult scan = new LogInjector.ScanResult();
            scan.classes = 31;
            scan.methods = 784;
            scan.dexFiles = 3;
            expectedSummary = host.getString(R.string.log_inject_summary,
                    scan.classes, scan.methods, scan.dexFiles);
            try {
                showOptions.invoke(null, host, apkFixture, scan);
            } catch (Exception error) {
                throw new AssertionError("Real showOptions failed", error);
            }
            dialogRoot = null;
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) == host && text(root, expectedSummary) != null) dialogRoot = root;
            }
            assertNotNull("Real AppCompat dialog attached", dialogRoot);
            guardedInjectClicks.set(0);
            // Replace, never wrap, the production positive listener before any
            // touch. This test cannot call saveOptions/run/LogInjector.inject.
            action(android.R.id.button1).setOnClickListener(v -> guardedInjectClicks.incrementAndGet());
        });
        settle(dialogRoot);
    }

    @SuppressWarnings("deprecation")
    private void resizeWindow(int widthDp, int heightDp) throws Exception {
        int width = dp(widthDp);
        int height = dp(heightDp);
        displayChanged = true;
        shellRead("wm size " + width + "x" + height);
        long deadline = SystemClock.uptimeMillis() + 5000;
        boolean[] resized = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                Point actual = new Point();
                host.getWindowManager().getDefaultDisplay().getRealSize(actual);
                resized[0] = actual.x == width && actual.y == height;
            });
            if (resized[0]) break;
            SystemClock.sleep(20);
        }
        assertTrue("Test display resized to requested bounds (use the normal portrait regression device)",
                resized[0]);
        settle(dialogRoot);
    }

    private void assertAttachedBounds() {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Window is attached", dialogRoot.isAttachedToWindow());
            Rect available = new Rect();
            host.getWindow().getDecorView().getWindowVisibleDisplayFrame(available);
            assertTrue("Attached window fits requested display width", dialogRoot.getWidth() <= available.width());
            assertTrue("Attached window fits requested display height", dialogRoot.getHeight() <= available.height());
            NestedScrollView scroll = scroll();
            assertTrue("Scroll retains a nonempty viewport", scroll.getHeight() > 0);
            assertTrue("Cap survives AppCompat attachment", scroll.getHeight()
                    <= Math.round(available.height() * .55f));
            assertFullyVisible(scroll);
            Rect viewport = bounds(scroll);
            int actionTop = Integer.MAX_VALUE;
            for (int id : ACTION_IDS) actionTop = Math.min(actionTop, bounds(action(id)).top);
            assertTrue("Options never cover shared actions", viewport.bottom <= actionTop);
            assertActions();
        });
    }

    private void assertActions() {
        int[] labels = {android.R.string.cancel, R.string.log_inject_docs, R.string.log_inject_run};
        List<Rect> actionBounds = new ArrayList<>();
        for (int i = 0; i < ACTION_IDS.length; i++) {
            TextView action = action(ACTION_IDS[i]);
            assertEquals("Action label", host.getString(labels[i]), action.getText().toString());
            assertTrue("Action enabled", action.isEnabled() && action.isClickable());
            assertTrue("48dp action target", action.getWidth() >= dp(48) && action.getHeight() >= dp(48));
            assertFullyVisible(action);
            assertNotNull("Laid-out action text", action.getLayout());
            for (int line = 0; line < action.getLineCount(); line++) {
                assertEquals("Action text is not ellipsized", 0, action.getLayout().getEllipsisCount(line));
            }
            Rect rectangle = bounds(action);
            for (Rect other : actionBounds) assertFalse("Actions do not overlap", Rect.intersects(other, rectangle));
            actionBounds.add(rectangle);
        }
    }

    private void assertFullyVisible(View view) {
        assertTrue("View is shown", view.isShown());
        Rect visible = new Rect();
        assertTrue("View has visible bounds", view.getGlobalVisibleRect(visible));
        assertEquals("Full visible width", view.getWidth(), visible.width());
        assertEquals("Full visible height", view.getHeight(), visible.height());
        Rect frame = new Rect();
        host.getWindow().getDecorView().getWindowVisibleDisplayFrame(frame);
        assertTrue("Target stays in host's visible window", frame.contains(bounds(view)));
        assertTrue("Target stays in attached dialog", bounds(dialogRoot).contains(bounds(view)));
    }

    private void assertSwitches(boolean[] values) {
        assertEquals("All nine switches remain", OPTION_LABELS.length,
                all(dialogRoot, MaterialSwitch.class).size());
        for (int i = 0; i < values.length; i++) {
            assertEquals("Initial state for " + OPTION_KEYS[i], values[i], option(i).isChecked());
        }
    }

    private void assertSavedOptions() {
        for (int i = 0; i < OPTION_KEYS.length; i++) {
            assertTrue("Saved key retained: " + OPTION_KEYS[i], prefs.contains(OPTION_KEYS[i]));
            assertEquals("Saved value retained: " + OPTION_KEYS[i], SAVED[i],
                    prefs.getBoolean(OPTION_KEYS[i], !SAVED[i]));
        }
    }

    private void assertAppFont(TextView view) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom font loaded", font);
        assertEquals("App font applied to " + view.getText(),
                Typeface.create(font, view.getTypeface().getStyle()), view.getTypeface());
    }

    private void reveal(View view) throws Exception {
        instrumentation.runOnMainSync(() -> view.requestRectangleOnScreen(
                new Rect(0, 0, view.getWidth(), view.getHeight()), true));
        settle(dialogRoot);
        instrumentation.runOnMainSync(() -> assertFullyVisible(view));
    }

    private void tap(View view) throws Exception {
        // reveal() smooth-scrolls and a resize relayout can still be settling;
        // tapping coordinates sampled mid-motion misses the target. Wait until
        // the global rect is stable across polls, then sample and tap at once.
        Rect previous = null;
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (SystemClock.uptimeMillis() < deadline) {
            Rect[] current = new Rect[1];
            instrumentation.runOnMainSync(() -> current[0] = bounds(view));
            if (current[0].equals(previous)) break;
            previous = current[0];
            SystemClock.sleep(30);
        }
        int[] location = new int[2];
        instrumentation.runOnMainSync(() -> {
            assertFullyVisible(view);
            view.getLocationOnScreen(location);
            location[0] += view.getWidth() / 2;
            location[1] += view.getHeight() / 2;
        });
        long now = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, location[0], location[1], 0);
        MotionEvent up = MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, location[0], location[1], 0);
        try {
            instrumentation.sendPointerSync(down);
            instrumentation.sendPointerSync(up);
        } finally {
            down.recycle();
            up.recycle();
        }
        instrumentation.waitForIdleSync();
    }

    private void settle(View root) throws Exception {
        // Shared actions post their responsive layout after show/width changes.
        for (int i = 0; i < 3; i++) {
            CountDownLatch frame = new CountDownLatch(1);
            instrumentation.runOnMainSync(() -> root.postOnAnimation(frame::countDown));
            assertTrue("Window frame completed", frame.await(5, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
        }
    }

    private void awaitDetached() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = dialogRoot.isAttachedToWindow());
            if (!attached[0]) return;
            SystemClock.sleep(20);
        }
        assertFalse("Dialog dismissed", attached[0]);
    }

    private void awaitDetailsFeedback() {
        String message = context.getString(R.string.log_inject_docs_message);
        String prefix = message.substring(0, Math.min(32, message.length()));
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (SystemClock.uptimeMillis() < deadline) {
            for (String value : feedback) if (value.contains(prefix)) return;
            SystemClock.sleep(20);
        }
        throw new AssertionError("Details feedback was not shown: " + feedback);
    }

    private void captureTheme(String theme) throws Exception {
        // The dialog enter animation blends the surface with the dimmed host
        // behind it, which can push the settled light surface (#CCD0D5,
        // luminance ~0.63) under the 0.5 threshold for a few frames. Poll
        // bounded screenshots, settling between attempts, until the rendered
        // surface matches the theme direction; all asserts below are unchanged.
        Bitmap screenshot = null;
        int[] sampled = new int[1];
        double[] sampledLuminance = new double[1];
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (true) {
            screenshot = instrumentation.getUiAutomation().takeScreenshot();
            assertNotNull("Attached-window screenshot", screenshot);
            Bitmap shot = screenshot;
            instrumentation.runOnMainSync(() -> {
                Rect body = bounds(scroll());
                sampled[0] = shot.getPixel(body.left + 2, body.centerY());
                sampledLuminance[0] = ColorUtils.calculateLuminance(sampled[0]);
            });
            boolean followsTheme = BuiltInThemes.LIGHT_ID.equals(theme)
                    ? sampledLuminance[0] > .5 : sampledLuminance[0] < .2;
            if (followsTheme || SystemClock.uptimeMillis() >= deadline) break;
            screenshot.recycle();
            screenshot = null;
            settle(dialogRoot);
        }
        try {
            int surface = sampled[0];
            double luminance = sampledLuminance[0];
            instrumentation.runOnMainSync(() -> {
                assertTrue("Rendered surface follows " + theme,
                        BuiltInThemes.LIGHT_ID.equals(theme) ? luminance > .5 : luminance < .2);
                TextView summary = text(dialogRoot, expectedSummary);
                assertTrue("Summary contrasts against the rendered dialog surface",
                        ColorUtils.calculateContrast(summary.getCurrentTextColor(), surface) >= 4.5);
            });
            File directory = new File(context.getExternalFilesDir(null), "log-injection-dialog");
            assertTrue(directory.isDirectory() || directory.mkdirs());
            try (FileOutputStream output = new FileOutputStream(new File(directory, theme + ".png"))) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output));
            }
        } finally {
            screenshot.recycle();
        }
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                if (dialogRoot != null && dialogRoot.isAttachedToWindow()) action(android.R.id.button2).performClick();
                host.finish();
            });
            instrumentation.waitForIdleSync();
        }
        host = null;
        dialogRoot = null;
    }

    private NestedScrollView scroll() {
        List<NestedScrollView> scrolls = all(dialogRoot, NestedScrollView.class);
        for (NestedScrollView scroll : scrolls) {
            if (text(scroll, expectedSummary) != null) return scroll;
        }
        throw new AssertionError("Options scroll viewport missing");
    }

    private MaterialSwitch option(int index) {
        String label = host.getString(OPTION_LABELS[index]);
        for (MaterialSwitch control : all(dialogRoot, MaterialSwitch.class)) {
            if (label.contentEquals(control.getText())) return control;
        }
        throw new AssertionError("Switch missing: " + label);
    }

    private TextView action(int id) { return dialogRoot.findViewById(id); }
    private int dp(int value) { return Math.round(value * host.getResources().getDisplayMetrics().density); }
    private SharedPreferences packPrefs() { return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE); }
    private SharedPreferences internalPrefs() {
        return context.getSharedPreferences(SettingsBackupHelper.INTERNAL_STATE_PREF, Context.MODE_PRIVATE);
    }

    private static Rect bounds(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    private static boolean isDescendant(View child, View ancestor) {
        while (child.getParent() instanceof View parent) {
            if (parent == ancestor) return true;
            child = parent;
        }
        return false;
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof ContextWrapper wrapper) {
            if (owner instanceof Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity activity ? activity : null;
    }

    private static TextView text(View root, String value) {
        for (TextView text : all(root, TextView.class)) {
            if (value.contentEquals(text.getText())) return text;
        }
        return null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) result.addAll(all(group.getChildAt(i), type));
        }
        return result;
    }

    private static void copy(InputStream input, File target) throws Exception {
        try (FileOutputStream output = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        }
        assertTrue("Fixture copied", target.isFile() && target.length() > 0);
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor);
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString("UTF-8").trim();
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
                @SuppressWarnings("unchecked") Set<String> values = (Set<String>) value;
                edit.putStringSet(entry.getKey(), values);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
