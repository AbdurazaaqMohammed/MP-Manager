package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.preference.ListPreference;
import androidx.preference.ListPreferenceDialogFragmentCompat;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroupAdapter;
import androidx.preference.PreferenceManager;
import androidx.preference.SwitchPreferenceCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.material.appbar.MaterialToolbar;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SettingsFragment;

/** Dex settings chrome and unchanged preference behavior in the isolated regression package. */
@SdkSuppress(minSdkVersion = 30)
public class DexSettingsThemeInstrumentedTest {
    private static final String FRAGMENT_MARKER = "dex_settings_restoration_marker";
    private static final int DESTROY_TIMEOUT_SECONDS = 10;
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SettingsActivity activity;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> editorBefore;
    private Map<String, ?> packsBefore;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        defaultsBefore = new HashMap<>(defaults().getAll());
        editorBefore = new HashMap<>(editorPrefs().getAll());
        packsBefore = new HashMap<>(packPrefs().getAll());
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            assertTrue(defaults().edit().remove(ThemeRegistry.ACCENT_PREF_KEY)
                    .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY).commit());
            assertTrue(editorPrefs().edit().clear()
                    .putString("font_type", "normal").putString("font_size", "14")
                    .putBoolean("show_indent_guide", true).putBoolean("show_line_numbers", true)
                    .putBoolean("auto_complete", true).putBoolean("auto_complete_new_line_only", true)
                    .commit());
        });
    }

    @After public void tearDown() throws Exception {
        close();
        // Do not restore preference files while a timed-out activity could still be using them.
        if (defaultsBefore != null) {
            restore(editorPrefs(), editorBefore);
            restore(defaults(), defaultsBefore);
            restore(packPrefs(), packsBefore);
            ThemePacks.invalidateCachedSnapshot();
            instrumentation.runOnMainSync(() -> ThemeRegistry.reload(context));
        }
    }

    @Test public void renderedChromeAcrossBuiltInThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            open(theme);
            Bitmap screenshot = capture(theme);
            try {
                instrumentation.runOnMainSync(() -> {
                    MaterialToolbar toolbar = toolbar();
                    assertEquals(activity.getString(R.string.preferences), activity.getTitle());
                    assertEquals(activity.getString(R.string.preferences), toolbar.getTitle());
                    assertNotNull(toolbar.getNavigationIcon());
                    assertEquals(activity.getString(androidx.appcompat.R.string.abc_action_bar_up_description),
                            toolbar.getNavigationContentDescription());
                    assertTrue(toolbar.isShown());
                    assertTrue(toolbar.getHeight() > 0);
                    TextView title = shownText(toolbar, toolbar.getTitle());
                    assertNotNull("Rendered preferences title", title);
                    int surface = pixelAt(screenshot, toolbar, toolbar.getWidth() - 3,
                            toolbar.getHeight() / 2);
                    assertTrue("Title contrasts with the rendered toolbar in " + theme,
                            ColorUtils.calculateContrast(title.getCurrentTextColor(), surface) >= 4.5);
                    assertNotNull("Up icon is tinted", toolbar.getNavigationIconTint());
                    assertTrue("Up icon contrasts with the rendered toolbar in " + theme,
                            ColorUtils.calculateContrast(toolbar.getNavigationIconTint(), surface) >= 3.0);
                    assertNotNull(title.getLayout());
                    for (int line = 0; line < title.getLineCount(); line++) {
                        assertEquals("Title fits", 0, title.getLayout().getEllipsisCount(line));
                    }
                    assertSinglePreferenceViewport();
                    if (BuiltInThemes.BLACK_ID.equals(theme)) {
                        assertEquals("Black keeps its rendered page surface", Color.BLACK,
                                pixelAt(screenshot, activity.findViewById(R.id.linear1), 1, 1));
                    }
                });
            } finally {
                screenshot.recycle();
            }
            close();
        }
    }

    @Test public void recreationKeepsRestoredFragmentAndPersistedPreferenceCallbacks() throws Exception {
        open(BuiltInThemes.LIGHT_ID);
        clickPreference("auto_complete");
        instrumentation.runOnMainSync(() -> {
            assertFalse(SettingsFragment.autoCompleteEnabled(context));
            assertTrue(SettingsFragment.autoCompleteNewLineOnly(context));
            assertFalse(fragment().findPreference("auto_complete_new_line_only").isEnabled());
        });
        chooseFontSize("18");
        instrumentation.runOnMainSync(() -> {
            assertPreferenceState();
            Bundle arguments = new Bundle();
            arguments.putString(FRAGMENT_MARKER, "keep-this-fragment-state");
            fragment().setArguments(arguments);
        });

        // Exercise both explicit recreation and BaseActivity's saved-theme recreation path.
        for (Runnable action : new Runnable[]{() -> activity.recreate(),
                () -> ThemeRegistry.setCurrentId(context, BuiltInThemes.DARK_ID)}) {
            recreateBy(action);
            instrumentation.runOnMainSync(() -> {
                assertSinglePreferenceViewport();
                assertNotNull("Restored fragment arguments survive", fragment().getArguments());
                assertEquals("A replacement fragment would lose its saved arguments",
                        "keep-this-fragment-state", fragment().getArguments().getString(FRAGMENT_MARKER));
                assertPreferenceState();
            });
        }
        clickPreference("auto_complete");
        instrumentation.runOnMainSync(() -> {
            assertTrue(SettingsFragment.autoCompleteEnabled(context));
            assertTrue(fragment().findPreference("auto_complete_new_line_only").isEnabled());
        });
    }

    @Test public void preferenceRouteAndUpKeepStoredValuesOnReopen() throws Exception {
        open(BuiltInThemes.LIGHT_ID);
        clickPreference("show_indent_guide");
        instrumentation.runOnMainSync(() -> assertFalse(SettingsFragment.showIndentGuide(context)));
        // Observe the existing route without exercising or modifying the destination screen.
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                EditFloatingMenusActivity.class.getName(),
                new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true);
        try {
            clickPreference("floating_menu");
            assertEquals("The preference retains its floating-menu activity callback", 1, monitor.getHits());
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        awaitDestroyedAfter(() -> {
            assertSinglePreferenceViewport();
            assertEquals("Settings is active before Up", Stage.RESUMED,
                    ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity));
            View up = null;
            for (int i = 0; i < toolbar().getChildCount(); i++) {
                View child = toolbar().getChildAt(i);
                if (toolbar().getNavigationContentDescription().equals(child.getContentDescription())) {
                    up = child;
                    break;
                }
            }
            assertNotNull("Up has an accessible control", up);
            assertTrue(up.isShown());
            assertTrue(up.performClick());
        }, "Up destroys the settings activity");
        assertFalse(editorPrefs().getBoolean("show_indent_guide", true));
        open(BuiltInThemes.LIGHT_ID);
        instrumentation.runOnMainSync(() -> {
            assertSinglePreferenceViewport();
            SwitchPreferenceCompat indent = fragment().findPreference("show_indent_guide");
            assertFalse("Reopening reads the same preference file and key", indent.isChecked());
            assertFalse(SettingsFragment.showIndentGuide(context));
        });
    }

    private void assertPreferenceState() {
        assertEquals("editor_prefs", fragment().getPreferenceManager().getSharedPreferencesName());
        ListPreference size = fragment().findPreference("font_size");
        assertEquals("18", size.getValue());
        assertEquals("The existing preference-change listener updates the summary", size.getEntry(), size.getSummary());
        assertEquals("18", editorPrefs().getString("font_size", null));
        assertEquals(18, SettingsFragment.getFontSize(context));
        SwitchPreferenceCompat complete = fragment().findPreference("auto_complete");
        assertFalse(complete.isChecked());
        assertFalse(editorPrefs().getBoolean("auto_complete", true));
        assertFalse(fragment().findPreference("auto_complete_new_line_only").isEnabled());
    }

    private void assertSinglePreferenceViewport() {
        assertEquals("Exactly one settings fragment", 1,
                activity.getSupportFragmentManager().getFragments().size());
        assertEquals(R.id.linear1, fragment().getId());
        RecyclerView list = fragment().getListView();
        assertNotNull(list);
        assertTrue("Preference list is visible", list.isShown());
        assertTrue(list.getHeight() > 0);
        for (ViewParent parent = list.getParent(); parent instanceof View; parent = parent.getParent()) {
            assertFalse("Preferences own their scrolling", parent instanceof ScrollView);
            assertFalse("No extra scaffold scrolling", parent instanceof NestedScrollView);
        }
        View body = activity.findViewById(R.id.linear1);
        Rect root = bounds((View) toolbar().getParent());
        assertEquals("Toolbar meets the preference body", bounds(toolbar()).bottom, bounds(body).top);
        assertEquals("No unused footer below preferences", root.bottom, bounds(body).bottom);
    }

    private void clickPreference(String key) throws Exception {
        int[] position = new int[1];
        instrumentation.runOnMainSync(() -> {
            Preference preference = fragment().findPreference(key);
            assertNotNull("Existing preference key " + key, preference);
            PreferenceGroupAdapter adapter = (PreferenceGroupAdapter) fragment().getListView().getAdapter();
            position[0] = adapter.getPreferenceAdapterPosition(preference);
            assertTrue("Preference has a rendered row", position[0] >= 0);
            fragment().getListView().scrollToPosition(position[0]);
        });
        settle();
        instrumentation.runOnMainSync(() -> {
            RecyclerView.ViewHolder row = fragment().getListView()
                    .findViewHolderForAdapterPosition(position[0]);
            assertNotNull("Preference row is attached", row);
            assertTrue("Preference row is visible", row.itemView.isShown());
            assertTrue("Click the displayed preference row", row.itemView.performClick());
        });
        settle();
    }

    private void chooseFontSize(String value) throws Exception {
        clickPreference("font_size");
        ListView[] choices = new ListView[1];
        int[] position = new int[1];
        instrumentation.runOnMainSync(() -> {
            ListPreference preference = fragment().findPreference("font_size");
            position[0] = preference.findIndexOfValue(value);
            assertTrue(position[0] >= 0);
            ListPreferenceDialogFragmentCompat dialog = null;
            for (Fragment candidate : activity.getSupportFragmentManager().getFragments()) {
                if (candidate instanceof ListPreferenceDialogFragmentCompat) {
                    dialog = (ListPreferenceDialogFragmentCompat) candidate;
                }
            }
            assertNotNull("The existing list preference opens its dialog", dialog);
            assertTrue(dialog.getDialog() instanceof AlertDialog);
            choices[0] = ((AlertDialog) dialog.getDialog()).getListView();
            choices[0].setSelection(position[0]);
        });
        settle();
        instrumentation.runOnMainSync(() -> {
            View row = choices[0].getChildAt(position[0] - choices[0].getFirstVisiblePosition());
            assertNotNull("Font-size choice is displayed", row);
            assertTrue(row.isShown());
            assertTrue(choices[0].performItemClick(row, position[0],
                    choices[0].getAdapter().getItemId(position[0])));
        });
        settle();
    }

    private void recreateBy(Runnable action) throws Exception {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                SettingsActivity.class.getName(), null, false);
        try {
            SettingsActivity previous = activity;
            instrumentation.runOnMainSync(action);
            Activity restored = monitor.waitForActivityWithTimeout(10000);
            assertNotNull("Recreation completes", restored);
            assertNotSame(previous, restored);
            activity = (SettingsActivity) restored;
            settle();
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private void open(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        activity = (SettingsActivity) instrumentation.startActivitySync(
                new Intent(context, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        settle();
    }

    private void close() throws Exception {
        if (activity == null) return;
        SettingsActivity closing = activity;
        awaitDestroyedAfter(() -> {
            if (!closing.isDestroyed() && !closing.isFinishing()) closing.finish();
        }, "Settings reaches DESTROYED before restoring preferences");
    }

    private void awaitDestroyedAfter(Runnable action, String message) throws Exception {
        SettingsActivity closing = activity;
        CountDownLatch destroyed = new CountDownLatch(1);
        AtomicReference<Stage> lastStage = new AtomicReference<>();
        ActivityLifecycleCallback callback = (changed, stage) -> {
            if (changed == closing) {
                lastStage.set(stage);
                if (stage == Stage.DESTROYED) destroyed.countDown();
            }
        };
        instrumentation.runOnMainSync(() -> {
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
            lastStage.set(ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(closing));
            if (closing.isDestroyed()) destroyed.countDown();
        });
        try {
            // Observe before clicking Up: API 36 posts its finishAfterTransition callback.
            // Task removal can also wait for pending preference fsyncs during onStop.
            instrumentation.runOnMainSync(action);
            boolean completed = destroyed.await(DESTROY_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            assertTrue(message + " (last lifecycle stage: " + lastStage.get() + ")", completed);
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                assertTrue(message, closing.isDestroyed());
                assertEquals(Stage.DESTROYED,
                        ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(closing));
            });
            activity = null;
        } finally {
            instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance()
                    .removeLifecycleCallback(callback));
        }
    }

    private void settle() throws Exception {
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> activity.getSupportFragmentManager().executePendingTransactions());
        instrumentation.waitForIdleSync();
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.getWindow().getDecorView().postOnAnimation(() ->
                activity.getWindow().getDecorView().postOnAnimation(frames::countDown)));
        assertTrue("Settings frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.getUiAutomation().waitForIdle(500, 5000);
    }

    private Bitmap capture(String theme) throws Exception {
        settle();
        // Compositor fades can outlast accessibility events and completed view layouts.
        float windowScale = android.provider.Settings.Global.getFloat(context.getContentResolver(),
                android.provider.Settings.Global.WINDOW_ANIMATION_SCALE, 1f);
        float transitionScale = android.provider.Settings.Global.getFloat(context.getContentResolver(),
                android.provider.Settings.Global.TRANSITION_ANIMATION_SCALE, 1f);
        android.os.SystemClock.sleep(Math.min(2000,
                Math.max(0, Math.round(400 * Math.max(windowScale, transitionScale)))));
        instrumentation.waitForIdleSync();
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(bitmap);
        File directory = new File(context.getExternalFilesDir(null), "dex_settings");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        try (FileOutputStream output = new FileOutputStream(new File(directory, theme + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        }
        return bitmap;
    }

    private SettingsFragment fragment() {
        Fragment fragment = activity.getSupportFragmentManager().findFragmentById(R.id.linear1);
        assertTrue("Existing fragment container hosts Dex preferences", fragment instanceof SettingsFragment);
        return (SettingsFragment) fragment;
    }

    private MaterialToolbar toolbar() { return activity.findViewById(R.id._toolbar); }
    private SharedPreferences defaults() { return PreferenceManager.getDefaultSharedPreferences(context); }
    private SharedPreferences editorPrefs() { return context.getSharedPreferences("editor_prefs", Context.MODE_PRIVATE); }
    private SharedPreferences packPrefs() { return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE); }

    private static Rect bounds(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    private static int pixelAt(Bitmap bitmap, View view, int x, int y) {
        Rect rect = bounds(view);
        return bitmap.getPixel(rect.left + x, rect.top + y);
    }

    private static TextView shownText(View view, CharSequence text) {
        if (view instanceof TextView && view.isShown()
                && text.toString().contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = shownText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static void restore(SharedPreferences preferences, Map<String, ?> values) {
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Float) editor.putFloat(key, (Float) value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Set) editor.putStringSet(key, new HashSet<>((Set<String>) value));
        }
        assertTrue("Preferences restored", editor.commit());
    }
}
